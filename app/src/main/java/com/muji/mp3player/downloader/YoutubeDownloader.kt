package com.muji.mp3player.downloader

import com.muji.mp3player.model.VideoPreview
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class PlaylistEntry(
    val id: String,
    val title: String,
    val url: String
)

data class PlaylistPreview(
    val title: String,
    val entries: List<PlaylistEntry>
)

class YoutubeDownloader {

    private fun applyYoutubeClientArgs(request: YoutubeDLRequest) {
        request.addOption("--force-ipv4")
        request.addOption("--extractor-args", "youtube:player_client=android,android_vr")
    }

    suspend fun fetchVideoInfo(url: String): VideoPreview = withContext(Dispatchers.IO) {
        val request = YoutubeDLRequest(url.trim()).apply {
            requestNoPlaylist(this)
            applyYoutubeClientArgs(this)
        }
        val info = YoutubeDL.getInstance().getInfo(request)
        VideoPreview(
            id = info.id ?: "",
            title = info.title ?: "未命名音訊",
            uploader = info.uploader ?: "YouTube",
            durationSeconds = info.duration.toLong(),
            thumbnailUrl = info.thumbnail ?: ""
        )
    }

    suspend fun fetchPlaylistInfo(url: String): PlaylistPreview = withContext(Dispatchers.IO) {
        val request = YoutubeDLRequest(url.trim()).apply {
            addOption("--flat-playlist")
            addOption("--dump-single-json")
            addOption("--no-warnings")
            applyYoutubeClientArgs(this)
        }
        val response = YoutubeDL.getInstance().execute(request, null, null)
        val root = JSONObject(response.out)
        val title = root.optString("title").ifBlank { "YouTube 播放清單" }
        val entriesArr = root.optJSONArray("entries")
        val entries = mutableListOf<PlaylistEntry>()
        if (entriesArr != null) {
            for (i in 0 until entriesArr.length()) {
                val obj = entriesArr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val entryTitle = obj.optString("title").ifBlank { "Track ${i + 1}" }
                val rawUrl = obj.optString("url").ifBlank { obj.optString("webpage_url") }
                val finalUrl = when {
                    rawUrl.startsWith("http") -> rawUrl
                    id.isNotBlank() -> "https://www.youtube.com/watch?v=$id"
                    else -> ""
                }
                if (finalUrl.isNotBlank() && !entryTitle.equals("[Private video]", true) &&
                    !entryTitle.equals("[Deleted video]", true)
                ) {
                    entries.add(PlaylistEntry(id = id, title = entryTitle, url = finalUrl))
                }
            }
        }
        PlaylistPreview(title = title, entries = entries)
    }

    suspend fun downloadMp3(
        url: String,
        qualityKbps: String,
        outputDir: File,
        onProgress: (Float, String) -> Unit
    ): Unit = withContext(Dispatchers.IO) {
        val attempts = listOf(
            DownloadStrategy(clientArgs = "youtube:player_client=android,android_vr", withSubs = true, withThumb = true),
            DownloadStrategy(clientArgs = "youtube:player_client=android_sdkless,tv,mweb", withSubs = false, withThumb = true),
            DownloadStrategy(clientArgs = null, withSubs = false, withThumb = false)
        )

        var lastError: Exception? = null
        for ((idx, strategy) in attempts.withIndex()) {
            if (idx > 0) {
                outputDir.listFiles()?.forEach { it.delete() }
                onProgress(5f, "切換備援通道重試 (${idx + 1}/${attempts.size})…")
            }
            try {
                executeDownload(url, qualityKbps, outputDir, strategy, onProgress)
                val hasMp3 = outputDir.listFiles()?.any {
                    it.isFile && it.extension.equals("mp3", ignoreCase = true)
                } == true
                if (hasMp3) return@withContext
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("所有下載通道皆失敗")
    }

    private data class DownloadStrategy(
        val clientArgs: String?,
        val withSubs: Boolean,
        val withThumb: Boolean
    )

    private fun executeDownload(
        url: String,
        qualityKbps: String,
        outputDir: File,
        strategy: DownloadStrategy,
        onProgress: (Float, String) -> Unit
    ) {
        val request = YoutubeDLRequest(url.trim()).apply {
            requestNoPlaylist(this)
            addOption("--force-ipv4")
            addOption("--no-abort-on-error")
            if (strategy.clientArgs != null) {
                addOption("--extractor-args", strategy.clientArgs)
            }
            addOption("-f", "bestaudio/best")
            addOption("-x")
            addOption("--audio-format", "mp3")
            addOption("--audio-quality", "${qualityKbps}K")
            addOption("--embed-metadata")
            if (strategy.withThumb) {
                addOption("--embed-thumbnail")
                addOption("--convert-thumbnails", "jpg")
            }
            if (strategy.withSubs) {
                addOption("--write-subs")
                addOption("--write-auto-subs")
                addOption("--sub-langs", "zh-Hant,zh-TW,zh-Hans,en,ja")
                addOption("--sub-format", "vtt")
            }
            addOption("-o", "${outputDir.absolutePath}/%(title).100s.%(ext)s")
        }

        YoutubeDL.getInstance().execute(request, null) { progress, _, line ->
            val pct = progress.coerceIn(0f, 100f)
            val status = when {
                line.contains("ExtractAudio", ignoreCase = true) ||
                    line.contains("ffmpeg", ignoreCase = true) -> "正在轉檔為 MP3…"
                pct > 0f -> "正在下載音訊…"
                else -> "準備擷取音訊…"
            }
            onProgress(pct, status)
        }
    }

    suspend fun updateEngine(context: android.content.Context): String = withContext(Dispatchers.IO) {
        val status = YoutubeDL.getInstance().updateYoutubeDL(context)
        status?.name ?: "DONE"
    }

    private fun requestNoPlaylist(request: YoutubeDLRequest) {
        request.addOption("--no-playlist")
    }
}
