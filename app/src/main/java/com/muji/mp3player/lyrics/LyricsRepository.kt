package com.muji.mp3player.lyrics

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.muji.mp3player.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricCandidate(
    val id: String,
    val rawLrc: String,
    val isSynced: Boolean,
    val source: String,
    val score: Double
)

data class LyricsResult(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val source: String,
    val offsetMs: Long = 0L,
    val rawLrc: String = "",
    val candidates: List<LyricCandidate> = emptyList(),
    val activeCandidateIndex: Int = 0
)

private data class TrackFeatures(
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Long,
    val versionTag: String?,
    val prefersChinese: Boolean
)

class LyricsRepository(private val context: Context) {

    private val lyricsDir = File(context.filesDir, "lyrics").apply { if (!exists()) mkdirs() }

    private fun cacheFileFor(track: AudioTrack): File {
        val rawName = if (track.filePath.startsWith("content://")) {
            track.title
        } else {
            File(track.filePath).nameWithoutExtension
        }
        return File(lyricsDir, "v3_${rawName.hashCode()}.lrc")
    }

    suspend fun getLyrics(track: AudioTrack, forceRefresh: Boolean = false): LyricsResult? =
        withContext(Dispatchers.IO) {
            val cacheFile = cacheFileFor(track)

            // Stage 1: Check local .lrc cache (unless forced refresh)
            if (!forceRefresh && cacheFile.exists() && cacheFile.length() > 0) {
                val cached = cacheFile.readText()
                buildResultFromRaw(
                    raw = cached,
                    source = "本機快取",
                    candidates = listOf(LyricCandidate("cached", cached, isLikelySynced(cached), "本機快取", 100.0)),
                    activeIdx = 0
                )?.let { return@withContext it }
            }

            // Stage 1b: Extract track features (ID3 + Filename fallback)
            val features = extractTrackFeatures(track)

            // Stage 1c: Check embedded ID3 USLT/SYLT-like text or local VTT subtitles
            val localCandidates = mutableListOf<LyricCandidate>()
            findLocalVttCandidate(track)?.let { localCandidates.add(it) }

            // Stage 2: Concurrent multi-query to LRCLIB
            val remoteCandidates = fetchCandidatesConcurrently(features)
            val allRaw = localCandidates + remoteCandidates

            // Stage 3: Dual filtering (external + internal) & weighted scoring
            val ranked = allRaw
                .distinctBy { it.rawLrc.trim() }
                .filter { passesInternalSanity(it.rawLrc, it.isSynced) }
                .sortedByDescending { it.score }
                .take(5)

            if (ranked.isEmpty()) return@withContext null

            val best = ranked.first()
            cacheFile.writeText(best.rawLrc)
            buildResultFromRaw(
                raw = best.rawLrc,
                source = best.source,
                candidates = ranked,
                activeIdx = 0
            )
        }

    suspend fun searchByCustomQuery(track: AudioTrack, query: String): LyricsResult? =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext null

            val features = TrackFeatures(
                title = trimmed,
                artist = "",
                album = "",
                durationSec = (track.durationMs / 1000L).coerceAtLeast(0L),
                versionTag = null,
                prefersChinese = containsChinese(trimmed)
            )

            val allRaw = coroutineScope {
                val lrcLibJob = async { searchLrcLib(trimmed, features) }
                val neteaseJob = async { searchNetEase(features) }
                lrcLibJob.await() + neteaseJob.await()
            }

            val ranked = allRaw
                .distinctBy { it.rawLrc.trim() }
                .filter { passesInternalSanity(it.rawLrc, it.isSynced) }
                .sortedByDescending { it.score }
                .take(5)

            if (ranked.isEmpty()) return@withContext null

            val best = ranked.first()
            cacheFileFor(track).writeText(best.rawLrc)
            buildResultFromRaw(
                raw = best.rawLrc,
                source = best.source,
                candidates = ranked,
                activeIdx = 0
            )
        }

    suspend fun switchCandidate(track: AudioTrack, current: LyricsResult, nextIndex: Int): LyricsResult? =
        withContext(Dispatchers.IO) {
            val candidates = current.candidates
            if (candidates.isEmpty() || nextIndex !in candidates.indices) return@withContext null
            val chosen = candidates[nextIndex]
            cacheFileFor(track).writeText(chosen.rawLrc)
            buildResultFromRaw(
                raw = chosen.rawLrc,
                source = chosen.source,
                candidates = candidates,
                activeIdx = nextIndex
            )
        }

    suspend fun updateOffset(track: AudioTrack, current: LyricsResult, newOffsetMs: Long): LyricsResult =
        withContext(Dispatchers.IO) {
            val updatedRaw = applyOffsetTag(current.rawLrc, newOffsetMs)
            cacheFileFor(track).writeText(updatedRaw)
            val updatedCandidates = current.candidates.mapIndexed { idx, c ->
                if (idx == current.activeCandidateIndex) c.copy(rawLrc = updatedRaw) else c
            }
            buildResultFromRaw(
                raw = updatedRaw,
                source = current.source,
                candidates = updatedCandidates,
                activeIdx = current.activeCandidateIndex
            ) ?: current.copy(offsetMs = newOffsetMs, rawLrc = updatedRaw)
        }

    fun exportNormalizedLrc(track: AudioTrack, result: LyricsResult): String {
        val sb = StringBuilder()
        sb.append("[ti:${track.title.trim()}]\n")
        if (track.artist.isNotBlank()) {
            sb.append("[ar:${track.artist.trim()}]\n")
        }
        sb.append("[by:拾音 HIROI]\n")
        if (result.isSynced) {
            result.lines.forEach { line ->
                val t = line.timeMs.coerceAtLeast(0L)
                val totalSec = t / 1000L
                val min = totalSec / 60L
                val sec = totalSec % 60L
                val centis = (t % 1000L) / 10L
                sb.append("[%02d:%02d.%02d]%s\n".format(min, sec, centis, line.text))
            }
        } else {
            result.lines.forEach { line ->
                sb.append(line.text).append('\n')
            }
        }
        return sb.toString()
    }

    suspend fun importLrc(track: AudioTrack, rawContent: String): LyricsResult? =
        withContext(Dispatchers.IO) {
            val trimmed = rawContent.trim()
            if (trimmed.isEmpty()) return@withContext null
            val normalized = if (trimmed.contains("-->") && !isLikelySynced(trimmed)) {
                convertVttToLrc(trimmed).ifBlank { trimmed }
            } else {
                trimmed
            }
            cacheFileFor(track).writeText(normalized)
            val synced = isLikelySynced(normalized)
            buildResultFromRaw(
                raw = normalized,
                source = "手動匯入",
                candidates = listOf(LyricCandidate("imported", normalized, synced, "手動匯入", 100.0)),
                activeIdx = 0
            )
        }

    private fun extractTrackFeatures(track: AudioTrack): TrackFeatures {
        var album = ""
        var id3Title = ""
        var id3Artist = ""
        var id3DurationSec = track.durationMs / 1000L

        val retriever = MediaMetadataRetriever()
        runCatching {
            if (track.filePath.startsWith("content://")) {
                retriever.setDataSource(context, Uri.parse(track.filePath))
            } else {
                retriever.setDataSource(track.filePath)
            }
            id3Title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            id3Artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (durMs > 0) id3DurationSec = durMs / 1000L
        }
        runCatching { retriever.release() }

        var rawTitle = track.title.ifBlank { id3Title }
        var rawArtist = track.artist.ifBlank { id3Artist }

        // Regex fallback if artist is generic/missing and title is "Artist - Title"
        if ((rawArtist.isBlank() || rawArtist.equals("YouTube Audio", true)) && rawTitle.contains(" - ")) {
            val parts = rawTitle.split(" - ", limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                rawArtist = parts[0].trim()
                rawTitle = parts[1].trim()
            }
        }

        val versionMatch = VERSION_REGEX.find(rawTitle)?.value?.lowercase()
        val prefersChinese = containsChinese(rawTitle) || containsChinese(rawArtist)
        val cleanTitle = extractCoreTitle(rawTitle, prefersChinese, versionMatch)
        val cleanArtist = extractCoreArtist(rawArtist, prefersChinese)

        return TrackFeatures(
            title = cleanTitle,
            artist = cleanArtist,
            album = album.trim(),
            durationSec = id3DurationSec.coerceAtLeast(0L),
            versionTag = versionMatch,
            prefersChinese = prefersChinese
        )
    }

    private suspend fun fetchCandidatesConcurrently(features: TrackFeatures): List<LyricCandidate> =
        coroutineScope {
            val exactJob = async {
                if (features.durationSec > 0 && features.artist.isNotBlank()) {
                    fetchExactFromLrcLib(features)
                } else emptyList()
            }
            val searchWithArtistJob = async {
                if (features.artist.isNotBlank() && !features.artist.equals("YouTube", true)) {
                    searchLrcLib("${features.title} ${features.artist}", features)
                } else emptyList()
            }
            val searchTitleOnlyJob = async {
                searchLrcLib(features.title, features)
            }
            val neteaseJob = async {
                searchNetEase(features)
            }
            exactJob.await() + searchWithArtistJob.await() + searchTitleOnlyJob.await() + neteaseJob.await()
        }

    private fun fetchExactFromLrcLib(features: TrackFeatures): List<LyricCandidate> {
        val url = "https://lrclib.net/api/get?track_name=${encode(features.title)}" +
            "&artist_name=${encode(features.artist)}&duration=${features.durationSec}"
        val body = httpGet(url) ?: return emptyList()
        return runCatching {
            val obj = JSONObject(body)
            scoreLrcLibObject(obj, features, sourceLabel = "LRCLIB 精準")
        }.getOrDefault(emptyList())
    }

    private fun searchLrcLib(query: String, features: TrackFeatures): List<LyricCandidate> {
        val cleanQ = query.trim()
        if (cleanQ.isBlank()) return emptyList()
        val url = "https://lrclib.net/api/search?q=${encode(cleanQ)}"
        val body = httpGet(url) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(body)
            val list = mutableListOf<LyricCandidate>()
            for (i in 0 until min(arr.length(), 15)) {
                list.addAll(scoreLrcLibObject(arr.getJSONObject(i), features, sourceLabel = "LRCLIB"))
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun searchNetEase(features: TrackFeatures): List<LyricCandidate> {
        val q = features.title.trim()
        if (q.isBlank()) return emptyList()
        val searchUrl = "https://music.163.com/api/search/get/web?s=${encode(q)}&type=1&limit=4"
        val body = httpGet(searchUrl, referer = "https://music.163.com/") ?: return emptyList()
        return runCatching {
            val songs = JSONObject(body).optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
            val out = mutableListOf<LyricCandidate>()
            for (i in 0 until min(songs.length(), 4)) {
                val song = songs.getJSONObject(i)
                val id = song.optLong("id", 0L)
                if (id <= 0L) continue
                val candTitle = song.optString("name")
                val candDurSec = song.optLong("duration", 0L) / 1000L
                val artistsArr = song.optJSONArray("artists")
                val candArtist = if (artistsArr != null && artistsArr.length() > 0) {
                    artistsArr.getJSONObject(0).optString("name")
                } else ""

                val lyricUrl = "https://music.163.com/api/song/lyric?id=$id&lv=1"
                val lrcBody = httpGet(lyricUrl, referer = "https://music.163.com/") ?: continue
                val lrcText = JSONObject(lrcBody).optJSONObject("lrc")?.optString("lyric").orEmpty()
                if (lrcText.isBlank()) continue

                var score = similarity(features.title, candTitle) * 45.0
                if (features.artist.isNotBlank() && candArtist.isNotBlank()) {
                    score += similarity(features.artist, candArtist) * 20.0
                }
                if (features.durationSec > 0 && candDurSec > 0) {
                    val diff = abs(features.durationSec - candDurSec)
                    score += when {
                        diff <= 5 -> 20.0
                        diff <= 15 -> 10.0
                        diff <= 40 -> 0.0
                        else -> -12.0
                    }
                }
                val synced = isLikelySynced(lrcText)
                if (synced) score += 12.0
                if (features.prefersChinese && containsChinese(lrcText)) score += 22.0
                if (features.prefersChinese && !containsChinese(lrcText)) score -= 18.0

                out.add(
                    LyricCandidate(
                        id = "ne_$id",
                        rawLrc = lrcText,
                        isSynced = synced,
                        source = if (synced) "網易雲歌詞" else "網易雲 (純文字)",
                        score = score
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun scoreLrcLibObject(
        obj: JSONObject,
        features: TrackFeatures,
        sourceLabel: String
    ): List<LyricCandidate> {
        val candDuration = obj.optDouble("duration", -1.0).toLong()
        val candTitle = obj.optString("trackName")
        val candArtist = obj.optString("artistName")
        val candAlbum = obj.optString("albumName")

        var baseScore = 0.0
        baseScore += similarity(features.title, candTitle) * 45.0
        if (features.artist.isNotBlank() && !features.artist.equals("YouTube", true)) {
            baseScore += similarity(features.artist, candArtist) * 25.0
        }
        if (features.album.isNotBlank() && candAlbum.isNotBlank()) {
            baseScore += similarity(features.album, candAlbum) * 5.0
        }
        if (features.durationSec > 0 && candDuration > 0) {
            val diff = abs(features.durationSec - candDuration)
            baseScore += when {
                diff <= 5 -> 22.0
                diff <= 15 -> 12.0
                diff <= 35 -> 2.0
                else -> -12.0
            }
        }
        if (features.versionTag != null && candTitle.contains(features.versionTag, ignoreCase = true)) {
            baseScore += 8.0
        }

        val results = mutableListOf<LyricCandidate>()
        val synced = obj.optString("syncedLyrics")
        if (synced.isNotBlank()) {
            var s = baseScore + 15.0
            if (features.prefersChinese && containsChinese(synced)) s += 25.0
            if (features.prefersChinese && !containsChinese(synced)) s -= 20.0
            results.add(
                LyricCandidate(
                    id = obj.optString("id", candTitle),
                    rawLrc = synced,
                    isSynced = true,
                    source = sourceLabel,
                    score = s
                )
            )
        }

        val plain = obj.optString("plainLyrics")
        if (plain.isNotBlank()) {
            var s = baseScore
            if (features.prefersChinese && containsChinese(plain)) s += 20.0
            if (features.prefersChinese && !containsChinese(plain)) s -= 20.0
            results.add(
                LyricCandidate(
                    id = "${obj.optString("id", candTitle)}_plain",
                    rawLrc = plain,
                    isSynced = false,
                    source = "$sourceLabel (純文字)",
                    score = s
                )
            )
        }
        return results
    }

    private fun findLocalVttCandidate(track: AudioTrack): LyricCandidate? {
        if (track.filePath.startsWith("content://")) return null
        val mp3File = File(track.filePath)
        val parentDir = mp3File.parentFile ?: return null
        val baseName = mp3File.nameWithoutExtension
        val vttFile = parentDir.listFiles { f ->
            f.isFile && f.name.startsWith(baseName) && f.extension.equals("vtt", ignoreCase = true)
        }?.firstOrNull() ?: return null

        val converted = convertVttToLrc(vttFile.readText())
        if (converted.isBlank()) return null
        return LyricCandidate(
            id = "vtt_${baseName.hashCode()}",
            rawLrc = converted,
            isSynced = true,
            source = "YouTube 字幕",
            score = 45.0
        )
    }

    private fun passesInternalSanity(raw: String, isSynced: Boolean): Boolean {
        if (raw.isBlank()) return false
        if (!isSynced) return raw.lines().count { it.isNotBlank() } >= 3

        val parsed = parseLrcRaw(raw, offsetMs = 0L)
        if (parsed.size < 3) return false
        val firstTime = parsed.first().timeMs
        val lastTime = parsed.last().timeMs
        // Reject fake synced lyrics where all lines are [00:00.00] or span < 10s
        if (lastTime <= 0L || (lastTime - firstTime) < 10_000L) return false
        return true
    }

    private fun buildResultFromRaw(
        raw: String,
        source: String,
        candidates: List<LyricCandidate>,
        activeIdx: Int
    ): LyricsResult? {
        val offsetMs = extractOffsetMs(raw)
        val parsed = parseLrcRaw(raw, offsetMs = offsetMs)
        if (parsed.isNotEmpty()) {
            return LyricsResult(
                lines = parsed,
                isSynced = true,
                source = source,
                offsetMs = offsetMs,
                rawLrc = raw,
                candidates = candidates,
                activeCandidateIndex = activeIdx
            )
        }
        val plain = raw.lines()
            .filter { it.isNotBlank() && !it.trim().startsWith("[offset:", ignoreCase = true) }
            .map { LyricLine(0L, it.trim()) }
        if (plain.isNotEmpty()) {
            return LyricsResult(
                lines = plain,
                isSynced = false,
                source = source,
                offsetMs = offsetMs,
                rawLrc = raw,
                candidates = candidates,
                activeCandidateIndex = activeIdx
            )
        }
        return null
    }

    private fun httpGet(urlString: String, referer: String? = null): String? {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) HiroiMp3Player/1.1")
                if (referer != null) setRequestProperty("Referer", referer)
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun containsChinese(text: String): Boolean =
        text.any { it in '\u4E00'..'\u9FFF' }

    private fun extractCoreTitle(raw: String, prefersChinese: Boolean, versionTag: String?): String {
        val allBracketed = Regex("""《([^》]+)》""").findAll(raw)
            .map { it.groupValues[1].replace("#", "").trim() }
            .filter { it.isNotBlank() }
            .toList()
        // In titles like "《#时光代理人》第二季插曲《出借》", the LAST 《...》 is the song title
        val bracketed = allBracketed.lastOrNull()
        val base = (bracketed ?: raw)
            .replace(Regex("""【[^】]*】|\[[^\]]*\]|\([^)]*\)"""), " ")
            .replace(Regex("""#\S+"""), " ")
            .replace(Regex("""\b(Official|Music|Video|MV|Lyrics|Audio|HD|4K)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""[-–—|｜].*$"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        val core = if (prefersChinese) {
            val cjkOnly = base.replace(Regex("""[A-Za-z0-9']+"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cjkOnly.length >= 2) cjkOnly else base
        } else base

        val resolved = core.ifBlank { raw.trim() }
        return if (versionTag != null && !resolved.contains(versionTag, ignoreCase = true)) {
            "$resolved $versionTag"
        } else resolved
    }

    private fun extractCoreArtist(raw: String, prefersChinese: Boolean): String {
        val cleaned = raw
            .replace(Regex("""【[^】]*】|\[[^\]]*\]|\([^)]*\)"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (prefersChinese) {
            val cjkOnly = cleaned.replace(Regex("""[A-Za-z0-9']+"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cjkOnly.length >= 2) return cjkOnly
        }
        return cleaned
    }

    private fun similarity(a: String, b: String): Double {
        val s1 = a.lowercase().trim()
        val s2 = b.lowercase().trim()
        if (s1.isEmpty() || s2.isEmpty()) return 0.0
        if (s1 == s2) return 1.0
        val maxLen = max(s1.length, s2.length)
        val dist = levenshtein(s1, s2)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    companion object {
        private val VERSION_REGEX = Regex("""\b(Live|Remix|Acoustic|Cover|Ver\.?|Version|現場版)\b""", RegexOption.IGNORE_CASE)
        private val TIME_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
        private val OFFSET_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
        private val VTT_TIME_REGEX = Regex("""(?:(\d{2}):)?(\d{2}):(\d{2})\.(\d{3})\s*-->""")

        fun isLikelySynced(raw: String): Boolean = TIME_TAG_REGEX.containsMatchIn(raw)

        fun extractOffsetMs(raw: String): Long {
            return OFFSET_REGEX.find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        }

        fun applyOffsetTag(raw: String, offsetMs: Long): String {
            val cleaned = raw.lines().filterNot { OFFSET_REGEX.matches(it.trim()) }.joinToString("\n")
            return if (offsetMs == 0L) cleaned else "[offset:$offsetMs]\n$cleaned"
        }

        /**
         * Stage 4: Millisecond-level parser supporting multi-timestamp lines like [00:15.20][01:20.40]Text
         * and [offset:...] adjustment.
         */
        fun parseLrcRaw(lrcText: String, offsetMs: Long = 0L): List<LyricLine> {
            val result = mutableListOf<LyricLine>()
            lrcText.lines().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty() || OFFSET_REGEX.matches(line)) return@forEach
                val matches = TIME_TAG_REGEX.findAll(line).toList()
                if (matches.isEmpty()) return@forEach

                val text = line.replace(TIME_TAG_REGEX, "").trim()
                if (text.isEmpty()) return@forEach

                matches.forEach { match ->
                    val min = match.groupValues[1].toLongOrNull() ?: return@forEach
                    val sec = match.groupValues[2].toLongOrNull() ?: return@forEach
                    val fracRaw = match.groupValues[3]
                    val ms = when (fracRaw.length) {
                        0 -> 0L
                        1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                        else -> fracRaw.take(3).toLongOrNull() ?: 0L
                    }
                    val adjusted = ((min * 60 + sec) * 1000L + ms + offsetMs).coerceAtLeast(0L)
                    result.add(LyricLine(timeMs = adjusted, text = text))
                }
            }
            return result.sortedBy { it.timeMs }
        }

        /**
         * Stage 4: O(log N) binary search to locate active lyric line index for current playback ms.
         */
        fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
            if (lines.isEmpty() || positionMs < lines.first().timeMs) return -1
            var low = 0
            var high = lines.lastIndex
            var ans = -1
            while (low <= high) {
                val mid = (low + high) ushr 1
                if (lines[mid].timeMs <= positionMs) {
                    ans = mid
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            return ans
        }

        fun convertVttToLrc(vttText: String): String {
            val sb = StringBuilder()
            val lines = vttText.lines()
            var i = 0
            while (i < lines.size) {
                val timeMatch = VTT_TIME_REGEX.find(lines[i])
                if (timeMatch != null) {
                    val hrs = timeMatch.groupValues[1].toLongOrNull() ?: 0L
                    val mins = timeMatch.groupValues[2].toLongOrNull() ?: 0L
                    val secs = timeMatch.groupValues[3].toLongOrNull() ?: 0L
                    val ms = timeMatch.groupValues[4].toLongOrNull() ?: 0L
                    val totalMins = hrs * 60 + mins
                    val centis = ms / 10
                    i++
                    val textBuilder = StringBuilder()
                    while (i < lines.size && lines[i].isNotBlank()) {
                        val cleaned = lines[i].replace(Regex("<[^>]+>"), "").trim()
                        if (cleaned.isNotEmpty()) {
                            if (textBuilder.isNotEmpty()) textBuilder.append(" ")
                            textBuilder.append(cleaned)
                        }
                        i++
                    }
                    val caption = textBuilder.toString().trim()
                    if (caption.isNotEmpty()) {
                        sb.append("[%02d:%02d.%02d]%s\n".format(totalMins, secs, centis, caption))
                    }
                } else {
                    i++
                }
            }
            return sb.toString()
        }
    }
}
