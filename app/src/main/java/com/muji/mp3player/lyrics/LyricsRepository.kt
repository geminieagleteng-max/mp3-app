package com.muji.mp3player.lyrics

import android.content.Context
import com.muji.mp3player.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricsResult(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val source: String
)

class LyricsRepository(context: Context) {

    private val lyricsDir = File(context.filesDir, "lyrics").apply { if (!exists()) mkdirs() }

    private fun cacheFileFor(track: AudioTrack): File {
        val rawName = if (track.filePath.startsWith("content://")) {
            track.title
        } else {
            File(track.filePath).nameWithoutExtension
        }
        return File(lyricsDir, "v2_${rawName.hashCode()}.lrc")
    }

    suspend fun getLyrics(track: AudioTrack, forceRefresh: Boolean = false): LyricsResult? =
        withContext(Dispatchers.IO) {
            val cacheFile = cacheFileFor(track)
            if (!forceRefresh && cacheFile.exists() && cacheFile.length() > 0) {
                val cached = cacheFile.readText()
                val parsed = parseLrc(cached)
                if (parsed.isNotEmpty()) {
                    return@withContext LyricsResult(parsed, isSynced = true, source = "本機快取")
                }
                val plainLines = cached.lines().filter { it.isNotBlank() }
                    .map { LyricLine(0L, it.trim()) }
                if (plainLines.isNotEmpty()) {
                    return@withContext LyricsResult(plainLines, isSynced = false, source = "本機快取")
                }
            }

            // 1. Try LRCLIB exact match & search
            val lrcFromApi = fetchFromLrcLib(track)
            if (lrcFromApi != null) {
                cacheFile.writeText(lrcFromApi.first)
                val parsed = parseLrc(lrcFromApi.first)
                if (parsed.isNotEmpty()) {
                    return@withContext LyricsResult(parsed, isSynced = true, source = "LRCLIB")
                }
                val plain = lrcFromApi.first.lines().filter { it.isNotBlank() }
                    .map { LyricLine(0L, it.trim()) }
                if (plain.isNotEmpty()) {
                    return@withContext LyricsResult(plain, isSynced = false, source = "LRCLIB (純文字)")
                }
            }

            // 2. Fallback: look for .vtt subtitle downloaded alongside MP3
            val mp3File = File(track.filePath)
            val parentDir = mp3File.parentFile
            val baseName = mp3File.nameWithoutExtension
            val vttFile = parentDir?.listFiles { f ->
                f.isFile && f.name.startsWith(baseName) && f.extension.equals("vtt", ignoreCase = true)
            }?.firstOrNull()

            if (vttFile != null) {
                val convertedLrc = convertVttToLrc(vttFile.readText())
                if (convertedLrc.isNotBlank()) {
                    cacheFile.writeText(convertedLrc)
                    val parsed = parseLrc(convertedLrc)
                    if (parsed.isNotEmpty()) {
                        return@withContext LyricsResult(parsed, isSynced = true, source = "YouTube 字幕")
                    }
                }
            }

            null
        }

    private fun fetchFromLrcLib(track: AudioTrack): Pair<String, Boolean>? {
        val prefersChinese = containsChinese(track.title) || containsChinese(track.artist)
        val cleanTitle = extractCoreTitle(track.title, prefersChinese)
        val cleanArtist = extractCoreArtist(track.artist, prefersChinese)
        val durationSec = (track.durationMs / 1000L).coerceAtLeast(0L)

        // 1. Try /api/get first if duration > 0
        if (durationSec > 0 && cleanArtist.isNotBlank()) {
            val url = "https://lrclib.net/api/get?track_name=${encode(cleanTitle)}" +
                "&artist_name=${encode(cleanArtist)}&duration=$durationSec"
            httpGet(url)?.let { body ->
                runCatching {
                    val obj = JSONObject(body)
                    val synced = obj.optString("syncedLyrics")
                    if (synced.isNotBlank() && (!prefersChinese || containsChinese(synced))) {
                        return synced to true
                    }
                    val plain = obj.optString("plainLyrics")
                    if (plain.isNotBlank() && (!prefersChinese || containsChinese(plain))) {
                        return plain to false
                    }
                }
            }
        }

        // 2. Fallback to /api/search with language preference
        val queries = buildList {
            if (cleanArtist.isNotBlank() && !cleanArtist.equals("YouTube", ignoreCase = true)) {
                add("$cleanTitle $cleanArtist")
            }
            add(cleanTitle)
        }.distinct()

        for (query in queries) {
            val searchUrl = "https://lrclib.net/api/search?q=${encode(query)}"
            httpGet(searchUrl)?.let { body ->
                runCatching {
                    val arr = JSONArray(body)
                    val items = (0 until arr.length()).map { arr.getJSONObject(it) }

                    // Prefer synced lyrics in matching language first
                    if (prefersChinese) {
                        items.firstOrNull {
                            val s = it.optString("syncedLyrics")
                            s.isNotBlank() && containsChinese(s)
                        }?.let { return it.optString("syncedLyrics") to true }

                        items.firstOrNull {
                            val p = it.optString("plainLyrics")
                            p.isNotBlank() && containsChinese(p)
                        }?.let { return it.optString("plainLyrics") to false }
                    }

                    items.firstOrNull { it.optString("syncedLyrics").isNotBlank() }
                        ?.let { return it.optString("syncedLyrics") to true }

                    items.firstOrNull { it.optString("plainLyrics").isNotBlank() }
                        ?.let { return it.optString("plainLyrics") to false }
                }
            }
        }
        return null
    }

    private fun containsChinese(text: String): Boolean =
        text.any { it in '\u4E00'..'\u9FFF' }

    private fun extractCoreTitle(raw: String, prefersChinese: Boolean): String {
        val bracketed = Regex("""《([^》]+)》""").find(raw)?.groupValues?.getOrNull(1)
        val base = (bracketed ?: raw)
            .replace(Regex("""【[^】]*】|\[[^\]]*\]|\([^)]*\)"""), " ")
            .replace(Regex("""\b(Official|Music|Video|MV|Lyrics|Audio|HD|4K)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""[-–—|｜].*$"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (prefersChinese) {
            val cjkOnly = base.replace(Regex("""[A-Za-z0-9']+"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cjkOnly.length >= 2) return cjkOnly
        }
        return base.ifBlank { cleanQueryText(raw) }
    }

    private fun extractCoreArtist(raw: String, prefersChinese: Boolean): String {
        val cleaned = cleanQueryText(raw)
        if (prefersChinese) {
            val cjkOnly = cleaned.replace(Regex("""[A-Za-z0-9']+"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cjkOnly.length >= 2) return cjkOnly
        }
        return cleaned
    }

    private fun httpGet(urlString: String): String? {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "MujiMp3Player/1.0")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanQueryText(raw: String): String {
        return raw
            .replace(Regex("""【[^】]*】|\[[^\]]*\]|\([^)]*Official[^)]*\)|\([^)]*MV[^)]*\)""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""《|》|「|」"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    companion object {
        private val LRC_LINE_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\](.*)""")
        private val VTT_TIME_REGEX = Regex("""(?:(\d{2}):)?(\d{2}):(\d{2})\.(\d{3})\s*-->""")

        fun parseLrc(lrcText: String): List<LyricLine> {
            val result = mutableListOf<LyricLine>()
            lrcText.lines().forEach { line ->
                val match = LRC_LINE_REGEX.find(line.trim()) ?: return@forEach
                val min = match.groupValues[1].toLongOrNull() ?: return@forEach
                val sec = match.groupValues[2].toLongOrNull() ?: return@forEach
                val fracRaw = match.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    result.add(LyricLine(timeMs = (min * 60 + sec) * 1000L + ms, text = text))
                }
            }
            return result.sortedBy { it.timeMs }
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
