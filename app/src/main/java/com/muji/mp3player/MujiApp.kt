package com.muji.mp3player

import android.app.Application
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MujiApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var isDownloaderReady: Boolean = false
        private set

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            try {
                YoutubeDL.getInstance().init(this@MujiApp)
                FFmpeg.getInstance().init(this@MujiApp)
                runCatching { YoutubeDL.getInstance().updateYoutubeDL(this@MujiApp) }
                isDownloaderReady = true
            } catch (e: Exception) {
                Log.e("MujiApp", "Failed to initialize YoutubeDL/FFmpeg", e)
            }
        }
    }
}
