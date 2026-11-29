package com.muji.mp3player.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Environment
import com.muji.mp3player.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AudioRepository(private val context: Context) {

    fun getMusicDirectory(): File {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val dir = File(baseDir, "MujiAudio")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    suspend fun loadLocalTracks(): List<AudioTrack> = withContext(Dispatchers.IO) {
        val dir = getMusicDirectory()
        val files = dir.listFiles { file ->
            file.isFile && file.extension.equals("mp3", ignoreCase = true)
        }?.sortedByDescending { it.lastModified() } ?: emptyList()

        files.map { file ->
            val metadata = readMetadata(file)
            AudioTrack(
                id = file.absolutePath,
                title = metadata.first ?: file.nameWithoutExtension,
                artist = metadata.second ?: "YouTube Audio",
                durationMs = metadata.third,
                filePath = file.absolutePath,
                sizeBytes = file.length(),
                addedAt = file.lastModified()
            )
        }
    }

    suspend fun deleteTrack(track: AudioTrack): Boolean = withContext(Dispatchers.IO) {
        val file = File(track.filePath)
        if (file.exists()) file.delete() else false
    }

    private fun readMetadata(file: File): Triple<String?, String?, Long> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            Triple(title, artist, duration)
        } catch (_: Exception) {
            Triple(null, null, 0L)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }
}
