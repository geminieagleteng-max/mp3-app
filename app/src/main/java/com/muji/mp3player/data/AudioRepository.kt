package com.muji.mp3player.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.muji.mp3player.lyrics.LyricsRepository
import com.muji.mp3player.model.AudioTrack
import com.muji.mp3player.model.Playlist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class StorageMode {
    APP_PRIVATE,
    PUBLIC_MUSIC,
    CUSTOM_TREE
}

data class StorageConfig(
    val mode: StorageMode = StorageMode.APP_PRIVATE,
    val customTreeUri: String? = null,
    val autoCreateAppFolder: Boolean = true
) {
    val displayPath: String
        get() = when (mode) {
            StorageMode.APP_PRIVATE -> "App 專屬空間 / MujiMp3App"
            StorageMode.PUBLIC_MUSIC -> "手機音樂資料夾 / Music / MujiMp3App"
            StorageMode.CUSTOM_TREE -> {
                val base = customTreeUri?.let {
                    Uri.decode(it).substringAfterLast(':').ifBlank { "自訂資料夾" }
                } ?: "未選擇資料夾"
                if (autoCreateAppFolder) "$base / MujiMp3App" else base
            }
        }
}

private data class TrackOverride(
    val title: String? = null,
    val artist: String? = null,
    val isFavorite: Boolean = false
)

class AudioRepository(private val context: Context) {

    companion object {
        const val APP_FOLDER_NAME = "MujiMp3App"
        private const val PREFS_NAME = "muji_storage_prefs"
        private const val KEY_MODE = "storage_mode"
        private const val KEY_TREE_URI = "custom_tree_uri"
        private const val KEY_AUTO_FOLDER = "auto_create_app_folder"
        private const val KEY_TRACK_ORDER = "track_order_json"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val metaFile = File(context.filesDir, "library_meta.json")
    private val coverDir = File(context.filesDir, "covers").apply { if (!exists()) mkdirs() }
    private val lyricsDir = File(context.filesDir, "lyrics").apply { if (!exists()) mkdirs() }

    fun getStorageConfig(): StorageConfig {
        val modeName = prefs.getString(KEY_MODE, StorageMode.APP_PRIVATE.name)
        val mode = runCatching { StorageMode.valueOf(modeName ?: "") }
            .getOrDefault(StorageMode.APP_PRIVATE)
        val treeUri = prefs.getString(KEY_TREE_URI, null)
        val autoFolder = prefs.getBoolean(KEY_AUTO_FOLDER, true)
        return StorageConfig(mode = mode, customTreeUri = treeUri, autoCreateAppFolder = autoFolder)
    }

    fun setStorageMode(mode: StorageMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun setAutoCreateAppFolder(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_FOLDER, enabled).apply()
    }

    fun setCustomTreeUri(uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        prefs.edit()
            .putString(KEY_MODE, StorageMode.CUSTOM_TREE.name)
            .putString(KEY_TREE_URI, uri.toString())
            .apply()
    }

    fun getStagingDirectory(): File {
        val dir = File(context.cacheDir, "dl_staging")
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.delete() }
        } else {
            dir.mkdirs()
        }
        return dir
    }

    fun getAppPrivateMusicDirectory(): File {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val dir = File(baseDir, APP_FOLDER_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun commitStagedDownloads(stagingDir: File): List<String> = withContext(Dispatchers.IO) {
        val config = getStorageConfig()
        val mp3Files = stagingDir.listFiles { f ->
            f.isFile && f.extension.equals("mp3", ignoreCase = true)
        } ?: emptyArray()

        val vttFiles = stagingDir.listFiles { f ->
            f.isFile && f.extension.equals("vtt", ignoreCase = true)
        } ?: emptyArray()

        val savedIds = mutableListOf<String>()

        mp3Files.forEach { mp3 ->
            // Convert any matching VTT subtitle to cached LRC before moving MP3
            val matchingVtt = vttFiles.firstOrNull {
                it.nameWithoutExtension.startsWith(mp3.nameWithoutExtension)
            }
            if (matchingVtt != null) {
                val lrcText = LyricsRepository.convertVttToLrc(matchingVtt.readText())
                if (lrcText.isNotBlank()) {
                    val lrcCache = File(lyricsDir, "${mp3.nameWithoutExtension.hashCode()}.lrc")
                    lrcCache.writeText(lrcText)
                }
            }

            val savedId = when (config.mode) {
                StorageMode.APP_PRIVATE -> {
                    val dest = uniqueFile(getAppPrivateMusicDirectory(), mp3.name)
                    mp3.copyTo(dest, overwrite = true)
                    dest.absolutePath
                }
                StorageMode.PUBLIC_MUSIC -> saveToPublicMusic(mp3)
                StorageMode.CUSTOM_TREE -> saveToCustomTree(mp3, config)
            }
            if (savedId != null) {
                savedIds.add(savedId)
            }
        }

        stagingDir.listFiles()?.forEach { it.delete() }
        savedIds
    }

    private fun saveToPublicMusic(mp3: File): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, mp3.name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$APP_FOLDER_NAME")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: return saveToAppPrivateFallback(mp3)
            return try {
                resolver.openOutputStream(uri)?.use { out ->
                    mp3.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri.toString()
            } catch (_: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                saveToAppPrivateFallback(mp3)
            }
        } else {
            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                APP_FOLDER_NAME
            )
            if (!publicDir.exists()) publicDir.mkdirs()
            val dest = uniqueFile(publicDir, mp3.name)
            return try {
                mp3.copyTo(dest, overwrite = true)
                dest.absolutePath
            } catch (_: Exception) {
                saveToAppPrivateFallback(mp3)
            }
        }
    }

    private fun saveToCustomTree(mp3: File, config: StorageConfig): String? {
        val treeUriStr = config.customTreeUri ?: return saveToAppPrivateFallback(mp3)
        val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(treeUriStr))
            ?: return saveToAppPrivateFallback(mp3)

        val targetDir = if (config.autoCreateAppFolder) {
            rootDoc.findFile(APP_FOLDER_NAME)?.takeIf { it.isDirectory }
                ?: rootDoc.createDirectory(APP_FOLDER_NAME)
                ?: rootDoc
        } else {
            rootDoc
        }

        val docFile = targetDir.createFile("audio/mpeg", mp3.nameWithoutExtension)
            ?: return saveToAppPrivateFallback(mp3)

        return try {
            context.contentResolver.openOutputStream(docFile.uri)?.use { out ->
                mp3.inputStream().use { input -> input.copyTo(out) }
            }
            docFile.uri.toString()
        } catch (_: Exception) {
            runCatching { docFile.delete() }
            saveToAppPrivateFallback(mp3)
        }
    }

    private fun saveToAppPrivateFallback(mp3: File): String {
        val dest = uniqueFile(getAppPrivateMusicDirectory(), mp3.name)
        mp3.copyTo(dest, overwrite = true)
        return dest.absolutePath
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = candidate.nameWithoutExtension
        val ext = candidate.extension
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($idx).$ext")
            idx++
        }
        return candidate
    }

    suspend fun loadLibrary(): Pair<List<AudioTrack>, List<Playlist>> = withContext(Dispatchers.IO) {
        migrateLegacyMujiAudioIfNeeded()
        val (overrides, playlists) = readMetaFile()
        val config = getStorageConfig()
        val rawTracks = when (config.mode) {
            StorageMode.APP_PRIVATE -> loadFromDirectory(getAppPrivateMusicDirectory(), overrides)
            StorageMode.PUBLIC_MUSIC -> loadFromPublicMusic(overrides)
            StorageMode.CUSTOM_TREE -> loadFromCustomTree(config, overrides)
        }
        val orderMap = readTrackOrder().withIndex().associate { (idx, id) -> id to idx }
        val sortedTracks = rawTracks.sortedWith(
            compareBy<AudioTrack> { orderMap[it.id] ?: Int.MAX_VALUE }
                .thenByDescending { it.addedAt }
        )
        sortedTracks to playlists
    }

    fun saveTrackOrder(orderedIds: List<String>) {
        val arr = JSONArray(orderedIds)
        prefs.edit().putString(KEY_TRACK_ORDER, arr.toString()).apply()
    }

    suspend fun savePlaylistOrder(playlistId: String, orderedIds: List<String>) = withContext(Dispatchers.IO) {
        val (overrides, playlists) = readMetaFile()
        val updated = playlists.map { pl ->
            if (pl.id == playlistId) pl.copy(trackIds = orderedIds) else pl
        }
        writeMetaFile(overrides, updated)
    }

    private fun readTrackOrder(): List<String> {
        val raw = prefs.getString(KEY_TRACK_ORDER, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun migrateLegacyMujiAudioIfNeeded() {
        val baseExternal = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
        val candidateLegacyDirs = listOfNotNull(
            baseExternal?.let { File(it, "MujiAudio") },
            File(context.filesDir, "MujiAudio")
        )
        val targetDir = getAppPrivateMusicDirectory()
        val pathRemap = mutableMapOf<String, String>()

        candidateLegacyDirs.forEach { legacyDir ->
            if (!legacyDir.exists() || !legacyDir.isDirectory) return@forEach
            val files = legacyDir.listFiles { f -> f.isFile } ?: return@forEach
            files.forEach { file ->
                val dest = uniqueFile(targetDir, file.name)
                val moved = runCatching {
                    if (!file.renameTo(dest)) {
                        file.copyTo(dest, overwrite = true)
                        file.delete()
                    }
                    true
                }.getOrDefault(false)
                if (moved) {
                    pathRemap[file.absolutePath] = dest.absolutePath
                }
            }
            if (legacyDir.listFiles()?.isEmpty() == true) {
                runCatching { legacyDir.delete() }
            }
        }

        if (pathRemap.isNotEmpty()) {
            val (overrides, playlists) = readMetaFile()
            val updatedOverrides = mutableMapOf<String, TrackOverride>()
            overrides.forEach { (oldId, ov) ->
                updatedOverrides[pathRemap[oldId] ?: oldId] = ov
            }
            val updatedPlaylists = playlists.map { pl ->
                pl.copy(trackIds = pl.trackIds.map { oldId -> pathRemap[oldId] ?: oldId })
            }
            writeMetaFile(updatedOverrides, updatedPlaylists)
        }
    }

    private fun loadFromDirectory(dir: File, overrides: Map<String, TrackOverride>): List<AudioTrack> {
        val files = dir.listFiles { file ->
            file.isFile && file.extension.equals("mp3", ignoreCase = true)
        }?.sortedByDescending { it.lastModified() } ?: emptyList()

        return files.map { file ->
            val meta = readMetadataAndCacheCover(file.absolutePath, file.nameWithoutExtension, null)
            val override = overrides[file.absolutePath]
            AudioTrack(
                id = file.absolutePath,
                title = override?.title?.takeIf { it.isNotBlank() } ?: meta.title ?: file.nameWithoutExtension,
                artist = override?.artist?.takeIf { it.isNotBlank() } ?: meta.artist ?: "YouTube Audio",
                durationMs = meta.durationMs,
                filePath = file.absolutePath,
                coverPath = meta.coverPath,
                sizeBytes = file.length(),
                addedAt = file.lastModified(),
                isFavorite = override?.isFavorite ?: false
            )
        }
    }

    private fun loadFromPublicMusic(overrides: Map<String, TrackOverride>): List<AudioTrack> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                APP_FOLDER_NAME
            )
            return if (publicDir.exists()) loadFromDirectory(publicDir, overrides) else emptyList()
        }

        val result = mutableListOf<AudioTrack>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED
        )
        val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%$APP_FOLDER_NAME%")
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )
                    val uriStr = contentUri.toString()
                    val displayName = cursor.getString(nameCol) ?: "audio.mp3"
                    val baseName = displayName.substringBeforeLast('.')
                    val override = overrides[uriStr]
                    val meta = readMetadataAndCacheCover(uriStr, baseName, contentUri)
                    result.add(
                        AudioTrack(
                            id = uriStr,
                            title = override?.title?.takeIf { it.isNotBlank() }
                                ?: meta.title
                                ?: cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                                ?: baseName,
                            artist = override?.artist?.takeIf { it.isNotBlank() }
                                ?: meta.artist
                                ?: cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                                ?: "YouTube Audio",
                            durationMs = meta.durationMs.takeIf { it > 0 } ?: cursor.getLong(durCol),
                            filePath = uriStr,
                            coverPath = meta.coverPath,
                            sizeBytes = cursor.getLong(sizeCol),
                            addedAt = cursor.getLong(dateCol) * 1000L,
                            isFavorite = override?.isFavorite ?: false
                        )
                    )
                }
            }
        }
        return result
    }

    private fun loadFromCustomTree(
        config: StorageConfig,
        overrides: Map<String, TrackOverride>
    ): List<AudioTrack> {
        val treeUriStr = config.customTreeUri ?: return emptyList()
        val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(treeUriStr)) ?: return emptyList()
        val targetDir = if (config.autoCreateAppFolder) {
            rootDoc.findFile(APP_FOLDER_NAME)?.takeIf { it.isDirectory } ?: return emptyList()
        } else {
            rootDoc
        }

        return targetDir.listFiles()
            .filter { it.isFile && (it.name?.endsWith(".mp3", ignoreCase = true) == true) }
            .sortedByDescending { it.lastModified() }
            .map { doc ->
                val uriStr = doc.uri.toString()
                val baseName = (doc.name ?: "audio.mp3").substringBeforeLast('.')
                val meta = readMetadataAndCacheCover(uriStr, baseName, doc.uri)
                val override = overrides[uriStr]
                AudioTrack(
                    id = uriStr,
                    title = override?.title?.takeIf { it.isNotBlank() } ?: meta.title ?: baseName,
                    artist = override?.artist?.takeIf { it.isNotBlank() } ?: meta.artist ?: "YouTube Audio",
                    durationMs = meta.durationMs,
                    filePath = uriStr,
                    coverPath = meta.coverPath,
                    sizeBytes = doc.length(),
                    addedAt = doc.lastModified(),
                    isFavorite = override?.isFavorite ?: false
                )
            }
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
        val deleted = if (track.filePath.startsWith("content://")) {
            val uri = Uri.parse(track.filePath)
            val docDeleted = runCatching {
                DocumentFile.fromSingleUri(context, uri)?.delete() == true
            }.getOrDefault(false)
            docDeleted || runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
        } else {
            val file = File(track.filePath)
            if (file.exists()) file.delete() else false
        }

        val (overrides, playlists) = readMetaFile()
        overrides.remove(track.id)
        val updatedPlaylists = playlists.map { pl ->
            pl.copy(trackIds = pl.trackIds.filterNot { it == track.id })
        }
        writeMetaFile(overrides, updatedPlaylists)
        track.coverPath?.let { path -> runCatching { File(path).delete() } }
        deleted
    }

    private data class EmbeddedMeta(
        val title: String?,
        val artist: String?,
        val durationMs: Long,
        val coverPath: String?
    )

    private fun readMetadataAndCacheCover(
        keyStr: String,
        baseName: String,
        contentUri: Uri?
    ): EmbeddedMeta {
        val coverFile = File(coverDir, "${keyStr.hashCode()}_${baseName.hashCode()}.jpg")
        val retriever = MediaMetadataRetriever()
        return try {
            if (contentUri != null) {
                retriever.setDataSource(context, contentUri)
            } else {
                retriever.setDataSource(keyStr)
            }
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
