package com.muji.mp3player.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Environment
import com.muji.mp3player.model.AudioTrack
import com.muji.mp3player.model.Playlist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private data class TrackOverride(
    val title: String? = null,
    val artist: String? = null,
    val isFavorite: Boolean = false
)

class AudioRepository(private val context: Context) {

    private val metaFile = File(context.filesDir, "library_meta.json")
    private val coverDir = File(context.filesDir, "covers").apply { if (!exists()) mkdirs() }

    fun getMusicDirectory(): File {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val dir = File(baseDir, "MujiAudio")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    suspend fun loadLibrary(): Pair<List<AudioTrack>, List<Playlist>> = withContext(Dispatchers.IO) {
        val (overrides, playlists) = readMetaFile()
        val dir = getMusicDirectory()
        val files = dir.listFiles { file ->
            file.isFile && file.extension.equals("mp3", ignoreCase = true)
        }?.sortedByDescending { it.lastModified() } ?: emptyList()

        val tracks = files.map { file ->
            val (embeddedTitle, embeddedArtist, duration, coverPath) = readMetadataAndCacheCover(file)
            val override = overrides[file.absolutePath]
            AudioTrack(
                id = file.absolutePath,
                title = override?.title?.takeIf { it.isNotBlank() }
                    ?: embeddedTitle
                    ?: file.nameWithoutExtension,
                artist = override?.artist?.takeIf { it.isNotBlank() }
                    ?: embeddedArtist
                    ?: "YouTube Audio",
                durationMs = duration,
                filePath = file.absolutePath,
                coverPath = coverPath,
                sizeBytes = file.length(),
                addedAt = file.lastModified(),
                isFavorite = override?.isFavorite ?: false
            )
        }
        tracks to playlists
    }

    suspend fun updateTrackMeta(trackId: String, title: String, artist: String) = withContext(Dispatchers.IO) {
        val (overrides, playlists) = readMetaFile()
        val current = overrides[trackId] ?: TrackOverride()
        overrides[trackId] = current.copy(title = title.trim(), artist = artist.trim())
        writeMetaFile(overrides, playlists)
    }

    suspend fun toggleFavorite(trackId: String) = withContext(Dispatchers.IO) {
        val (overrides, playlists) = readMetaFile()
        val current = overrides[trackId] ?: TrackOverride()
        overrides[trackId] = current.copy(isFavorite = !current.isFavorite)
        writeMetaFile(overrides, playlists)
    }

    suspend fun createPlaylist(name: String): Playlist = withContext(Dispatchers.IO) {
        val (overrides, playlists) = readMetaFile()
        val created = Playlist(id = UUID.randomUUID().toString(), name = name.trim())
        val updated = playlists + created
        writeMetaFile(overrides, updated)
        created
    }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        val (overrides, playlists) = readMetaFile()
        writeMetaFile(overrides, playlists.filterNot { it.id == playlistId })
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String) = withContext(Dispatchers.IO) {
        val (overrides, playlists) = readMetaFile()
        val updated = playlists.map { pl ->
            if (pl.id == playlistId && !pl.trackIds.contains(trackId)) {
                pl.copy(trackIds = pl.trackIds + trackId)
            } else pl
        }
        writeMetaFile(overrides, updated)
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) = withContext(Dispatchers.IO) {
        val (overrides, playlists) = readMetaFile()
        val updated = playlists.map { pl ->
            if (pl.id == playlistId) {
                pl.copy(trackIds = pl.trackIds.filterNot { it == trackId })
            } else pl
        }
        writeMetaFile(overrides, updated)
    }

    suspend fun deleteTrack(track: AudioTrack): Boolean = withContext(Dispatchers.IO) {
        val file = File(track.filePath)
        val deleted = if (file.exists()) file.delete() else false
        val (overrides, playlists) = readMetaFile()
        overrides.remove(track.id)
        val updatedPlaylists = playlists.map { pl ->
            pl.copy(trackIds = pl.trackIds.filterNot { it == track.id })
        }
        writeMetaFile(overrides, updatedPlaylists)
        track.coverPath?.let { path ->
            runCatching { File(path).delete() }
        }
        deleted
    }

    private data class EmbeddedMeta(
        val title: String?,
        val artist: String?,
        val durationMs: Long,
        val coverPath: String?
    )

    private fun readMetadataAndCacheCover(file: File): EmbeddedMeta {
        val coverFile = File(coverDir, "${file.nameWithoutExtension.hashCode()}.jpg")
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L

            if (!coverFile.exists()) {
                retriever.embeddedPicture?.let { bytes ->
                    coverFile.writeBytes(bytes)
                }
            }
            val resolvedCover = if (coverFile.exists() && coverFile.length() > 0) {
                coverFile.absolutePath
            } else null

            EmbeddedMeta(title, artist, duration, resolvedCover)
        } catch (_: Exception) {
            EmbeddedMeta(null, null, 0L, if (coverFile.exists()) coverFile.absolutePath else null)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readMetaFile(): Pair<MutableMap<String, TrackOverride>, List<Playlist>> {
        if (!metaFile.exists()) return mutableMapOf<String, TrackOverride>() to emptyList()
        return try {
            val root = JSONObject(metaFile.readText())
            val overridesMap = mutableMapOf<String, TrackOverride>()
            val tracksObj = root.optJSONObject("tracks") ?: JSONObject()
            tracksObj.keys().forEach { key ->
                val item = tracksObj.optJSONObject(key) ?: return@forEach
                overridesMap[key] = TrackOverride(
                    title = item.optString("title").takeIf { it.isNotBlank() },
                    artist = item.optString("artist").takeIf { it.isNotBlank() },
                    isFavorite = item.optBoolean("isFavorite", false)
                )
            }

            val playlistsList = mutableListOf<Playlist>()
            val plArr = root.optJSONArray("playlists") ?: JSONArray()
            for (i in 0 until plArr.length()) {
                val obj = plArr.optJSONObject(i) ?: continue
                val ids = mutableListOf<String>()
                val idArr = obj.optJSONArray("trackIds") ?: JSONArray()
                for (j in 0 until idArr.length()) {
                    ids.add(idArr.optString(j))
                }
                playlistsList.add(
                    Playlist(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        trackIds = ids
                    )
                )
            }
            overridesMap to playlistsList
        } catch (_: Exception) {
            mutableMapOf<String, TrackOverride>() to emptyList()
        }
    }

    private fun writeMetaFile(overrides: Map<String, TrackOverride>, playlists: List<Playlist>) {
        val root = JSONObject()
        val tracksObj = JSONObject()
        overrides.forEach { (id, ov) ->
            tracksObj.put(
                id,
                JSONObject().apply {
                    put("title", ov.title ?: "")
                    put("artist", ov.artist ?: "")
                    put("isFavorite", ov.isFavorite)
                }
            )
        }
        root.put("tracks", tracksObj)

        val plArr = JSONArray()
        playlists.forEach { pl ->
            plArr.put(
                JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("trackIds", JSONArray(pl.trackIds))
                }
            )
        }
        root.put("playlists", plArr)
        metaFile.writeText(root.toString())
    }
}
