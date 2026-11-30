package com.muji.mp3player.downloader

import com.muji.mp3player.model.VideoPreview
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class YoutubeDownloader {

    private fun applyYoutubeClientArgs(request: YoutubeDLRequest) {
        request.addOption("--no-playlist")
        request.addOption("--force-ipv4")
        request.addOption("--extractor-args", "youtube:player_client=android,android_vr")
    }

    suspend fun fetchVideoInfo(url: String): VideoPreview = withContext(Dispatchers.IO) {
        val request = YoutubeDLRequest(url.trim()).apply {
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

    suspend fun downloadMp3(
        url: String,
        qualityKbps: String,
        outputDir: File,
        onProgress: (Float, String) -> Unit
    ): Unit = withContext(Dispatchers.IO) {
        val request = YoutubeDLRequest(url.trim()).apply {
            applyYoutubeClientArgs(this)
            addOption("-f", "bestaudio/best")
            addOption("-x")
            addOption("--audio-format", "mp3")
            addOption("--audio-quality", "${qualityKbps}K")
            addOption("--embed-metadata")
            addOption("--embed-thumbnail")
            addOption("--convert-thumbnails", "jpg")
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
}
