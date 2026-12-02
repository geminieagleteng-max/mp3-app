package com.muji.mp3player.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.muji.mp3player.MujiApp
import com.muji.mp3player.audio.AmbientNoiseEngine
import com.muji.mp3player.audio.AmbientType
import com.muji.mp3player.data.AudioRepository
import com.muji.mp3player.data.ListeningStatsRepository
import com.muji.mp3player.data.StorageConfig
import com.muji.mp3player.data.StorageMode
import com.muji.mp3player.data.WeeklyFootprintSummary
import com.muji.mp3player.downloader.YoutubeDownloader
import com.muji.mp3player.lyrics.LyricsRepository
import com.muji.mp3player.lyrics.LyricsResult
import com.muji.mp3player.model.AudioTrack
import com.muji.mp3player.model.Playlist
import com.muji.mp3player.model.VideoPreview
import com.muji.mp3player.player.PlaybackService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class LibraryFilter {
    ALL, FAVORITES, PLAYLIST
}

data class MainUiState(
    val urlInput: String = "",
    val isPlaylistUrl: Boolean = false,
    val downloadWholePlaylist: Boolean = true,
    val selectedQuality: String = "192",
    val isFetchingInfo: Boolean = false,
    val preview: VideoPreview? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadStatusText: String = "",
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val tracks: List<AudioTrack> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val activeFilter: LibraryFilter = LibraryFilter.ALL,
    val activePlaylistId: String? = null,
    val currentTrack: AudioTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int? = null,
    val sleepAfterCurrentTrack: Boolean = false,
    val lyricsResult: LyricsResult? = null,
    val isLoadingLyrics: Boolean = false,
    val storageConfig: StorageConfig = StorageConfig(),
    val selectedTab: Int = 0,
    val ambientType: AmbientType = AmbientType.NONE,
    val ambientVolume: Float = 0.35f
) {
    val filteredTracks: List<AudioTrack>
        get() = when (activeFilter) {
            LibraryFilter.ALL -> tracks
            LibraryFilter.FAVORITES -> tracks.filter { it.isFavorite }
            LibraryFilter.PLAYLIST -> {
                val ids = playlists.find { it.id == activePlaylistId }?.trackIds ?: emptyList()
                val byId = tracks.associateBy { it.id }
                ids.mapNotNull { byId[it] }
            }
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AudioRepository(application)
    private val lyricsRepository = LyricsRepository(application)
    private val statsRepository = ListeningStatsRepository(application)
    private val downloader = YoutubeDownloader()
    private val ambientEngine = AmbientNoiseEngine()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var sleepTimerJob: Job? = null
    private var lyricsJob: Job? = null
    private var pendingTrackDeltaMs: Long = 0L
    private var pendingAmbientDeltaMs: Long = 0L
    private var lastStatTrack: AudioTrack? = null
    private var lastStatAmbient: AmbientType = AmbientType.NONE

    init {
        refreshLibrary()
        connectPlayer()
        startProgressTicker()
    }

    private fun connectPlayer() {
        val context = getApplication<Application>()
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val controller = future.get()
                mediaController = controller
                controller.repeatMode = _uiState.value.repeatMode
                controller.shuffleModeEnabled = _uiState.value.shuffleEnabled
                controller.setPlaybackSpeed(_uiState.value.playbackSpeed)
                controller.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _uiState.update { it.copy(isPlaying = isPlaying) }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (_uiState.value.sleepAfterCurrentTrack &&
                            reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                        ) {
                            controller.pause()
                            _uiState.update {
                                it.copy(sleepAfterCurrentTrack = false, isPlaying = false)
                            }
                        }
                        val id = mediaItem?.mediaId
                        val matched = _uiState.value.tracks.find { it.id == id }
                        flushListeningStats()
                        matched?.let {
                            statsRepository.recordTrackPlayStart(it.id, it.title, it.artist)
                        }
                        _uiState.update {
                            it.copy(
                                currentTrack = matched,
                                durationMs = controller.duration.coerceAtLeast(0L)
                            )
                        }
                        matched?.let { loadLyricsForTrack(it) }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            _uiState.update {
                                it.copy(durationMs = controller.duration.coerceAtLeast(0L))
                            }
                        } else if (playbackState == Player.STATE_ENDED &&
                            _uiState.value.sleepAfterCurrentTrack
                        ) {
                            _uiState.update {
                                it.copy(sleepAfterCurrentTrack = false, isPlaying = false)
                            }
                        }
                    }
                })
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun flushListeningStats() {
        val track = lastStatTrack ?: _uiState.value.currentTrack
        val ambient = lastStatAmbient
        if (pendingTrackDeltaMs > 0L || pendingAmbientDeltaMs > 0L) {
            statsRepository.recordPlaybackDelta(
                trackId = track?.id,
                trackTitle = track?.title,
                trackArtist = track?.artist,
                trackDeltaMs = pendingTrackDeltaMs,
                ambientType = ambient,
                ambientDeltaMs = pendingAmbientDeltaMs
            )
            pendingTrackDeltaMs = 0L
            pendingAmbientDeltaMs = 0L
        }
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            var lastTick = SystemClock.elapsedRealtime()
            var flushAccumulator = 0L
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val delta = (now - lastTick).coerceIn(0L, 1000L)
                lastTick = now

                val player = mediaController
                val isPlayingNow = player?.isPlaying == true
                val curTrack = _uiState.value.currentTrack
                val curAmbient = _uiState.value.ambientType

                if (isPlayingNow && curTrack != null) {
                    lastStatTrack = curTrack
                    pendingTrackDeltaMs += delta
                    _uiState.update {
                        it.copy(
                            positionMs = player!!.currentPosition.coerceAtLeast(0L),
                            durationMs = player.duration.coerceAtLeast(0L)
                        )
                    }
                }
                if (curAmbient != AmbientType.NONE) {
                    lastStatAmbient = curAmbient
                    pendingAmbientDeltaMs += delta
                }
                flushAccumulator += delta
                if (flushAccumulator >= 5000L) {
                    flushAccumulator = 0L
                    flushListeningStats()
                }
                delay(250)
            }
        }
    }

    fun updateUrl(url: String) {
        val hasPlaylist = url.contains("list=", ignoreCase = true)
        _uiState.update {
            it.copy(
                urlInput = url,
                isPlaylistUrl = hasPlaylist,
                errorMessage = null,
                infoMessage = null
            )
        }
    }

    fun setDownloadWholePlaylist(whole: Boolean) {
        _uiState.update { it.copy(downloadWholePlaylist = whole) }
    }

    fun selectQuality(quality: String) {
        _uiState.update { it.copy(selectedQuality = quality) }
    }

    fun setFilter(filter: LibraryFilter, playlistId: String? = null) {
        _uiState.update { it.copy(activeFilter = filter, activePlaylistId = playlistId) }
    }

    fun setStorageMode(mode: StorageMode) {
        repository.setStorageMode(mode)
        _uiState.update { it.copy(storageConfig = repository.getStorageConfig()) }
        refreshLibrary()
    }

    fun setAutoCreateAppFolder(enabled: Boolean) {
        repository.setAutoCreateAppFolder(enabled)
        _uiState.update { it.copy(storageConfig = repository.getStorageConfig()) }
        refreshLibrary()
    }

    fun setCustomTreeUri(uri: Uri) {
        repository.setCustomTreeUri(uri)
        _uiState.update { it.copy(storageConfig = repository.getStorageConfig()) }
        refreshLibrary()
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            val (tracks, playlists) = repository.loadLibrary()
            val config = repository.getStorageConfig()
            _uiState.update { state ->
                val updatedCurrent = state.currentTrack?.let { cur ->
                    tracks.find { it.id == cur.id }
                }
                state.copy(
                    tracks = tracks,
                    playlists = playlists,
                    currentTrack = updatedCurrent,
                    storageConfig = config
                )
            }
        }
    }

    fun fetchPreview() {
        val url = _uiState.value.urlInput.trim()
        if (url.isBlank()) {
            _uiState.update { it.copy(errorMessage = "請先貼上 YouTube 影片連結") }
            return
        }
        val app = getApplication<MujiApp>()
        if (!app.isDownloaderReady) {
            _uiState.update { it.copy(errorMessage = "音訊引擎仍在初始化，請稍候再試") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingInfo = true, errorMessage = null, infoMessage = null) }
            try {
                if (_uiState.value.isPlaylistUrl && _uiState.value.downloadWholePlaylist) {
                    val pl = downloader.fetchPlaylistInfo(url)
                    _uiState.update {
                        it.copy(
                            isFetchingInfo = false,
                            preview = VideoPreview(
                                id = "",
                                title = "播放清單：${pl.title}",
                                uploader = "共 ${pl.entries.size} 首曲目",
                                durationSeconds = 0L,
                                thumbnailUrl = ""
                            )
                        )
                    }
                } else {
                    val info = downloader.fetchVideoInfo(url)
                    _uiState.update { it.copy(isFetchingInfo = false, preview = info) }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isFetchingInfo = false,
                        preview = null,
                        errorMessage = "無法讀取影片資訊：${e.localizedMessage ?: "請確認連結"}"
                    )
                }
            }
        }
    }

    fun downloadMp3() {
        val url = _uiState.value.urlInput.trim()
        if (url.isBlank()) {
            _uiState.update { it.copy(errorMessage = "請先貼上 YouTube 影片連結") }
            return
        }
        val app = getApplication<MujiApp>()
        if (!app.isDownloaderReady) {
            _uiState.update { it.copy(errorMessage = "音訊引擎仍在初始化，請稍候再試") }
            return
        }
        if (_uiState.value.isDownloading) return

        val shouldDownloadPlaylist = _uiState.value.isPlaylistUrl && _uiState.value.downloadWholePlaylist
        if (shouldDownloadPlaylist) {
            downloadPlaylistBatch(url)
        } else {
            downloadSingleTrack(url)
        }
    }

    private fun downloadSingleTrack(url: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 0f,
                    downloadStatusText = "準備擷取音訊…",
                    errorMessage = null,
                    infoMessage = null
                )
            }
            try {
                if (_uiState.value.preview == null) {
                    runCatching { downloader.fetchVideoInfo(url) }
                        .onSuccess { info -> _uiState.update { it.copy(preview = info) } }
                }

                val stagingDir = repository.getStagingDirectory()
                downloader.downloadMp3(
                    url = url,
                    qualityKbps = _uiState.value.selectedQuality,
                    outputDir = stagingDir
                ) { pct, status ->
                    _uiState.update {
                        it.copy(downloadProgress = pct, downloadStatusText = status)
                    }
                }
                repository.commitStagedDownloads(stagingDir)

                refreshLibrary()
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = 100f,
                        downloadStatusText = "已完成下載並加入音樂庫",
                        infoMessage = "已保存 MP3 至：${it.storageConfig.displayPath}"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        errorMessage = "下載失敗：${e.localizedMessage ?: "未知錯誤"}"
                    )
                }
            }
        }
    }

    private fun downloadPlaylistBatch(url: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 0f,
                    downloadStatusText = "正在解析播放清單…",
                    errorMessage = null,
                    infoMessage = null
                )
            }
            try {
                val playlistInfo = downloader.fetchPlaylistInfo(url)
                if (playlistInfo.entries.isEmpty()) {
                    throw IllegalStateException("播放清單內找不到可下載的影片")
                }

                val createdPlaylist = repository.createPlaylist(playlistInfo.title)
                val allSavedIds = mutableListOf<String>()

                var successCount = 0
                val failedTitles = mutableListOf<String>()
                val total = playlistInfo.entries.size

                playlistInfo.entries.forEachIndexed { idx, entry ->
                    _uiState.update {
                        it.copy(
                            downloadStatusText = "正在下載第 ${idx + 1} / $total 首：${entry.title}"
                        )
                    }
                    runCatching {
                        val stagingDir = repository.getStagingDirectory()
                        downloader.downloadMp3(
                            url = entry.url,
                            qualityKbps = _uiState.value.selectedQuality,
                            outputDir = stagingDir
                        ) { pct, _ ->
                            val overall = ((idx + pct / 100f) / total.toFloat()) * 100f
                            _uiState.update {
                                it.copy(downloadProgress = overall.coerceIn(0f, 99f))
                            }
                        }
                        allSavedIds.addAll(repository.commitStagedDownloads(stagingDir))
                        successCount++
                    }.onFailure {
                        failedTitles.add(entry.title)
                    }
                    if (idx < total - 1) delay(600)
                }

                allSavedIds.forEach { newId ->
                    repository.addTrackToPlaylist(createdPlaylist.id, newId)
                }
                refreshLibrary()

                val failNote = if (failedTitles.isNotEmpty()) {
                    "\n未成功（可能受限或無音訊）：${failedTitles.joinToString("、")}"
                } else ""

                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = 100f,
                        downloadStatusText = "播放清單下載完成（成功 $successCount / $total 首）",
                        infoMessage = "已自動建立歌單「${playlistInfo.title}」並加入音樂庫$failNote"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        errorMessage = "播放清單下載失敗：${e.localizedMessage ?: "未知錯誤"}"
                    )
                }
            }
        }
    }

    fun updateEngine() {
        viewModelScope.launch {
            _uiState.update { it.copy(infoMessage = "正在檢查 yt-dlp 更新…", errorMessage = null) }
            try {
                downloader.updateEngine(getApplication())
                _uiState.update { it.copy(infoMessage = "下載引擎已更新至最新版本") }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "引擎更新失敗：${e.localizedMessage}") }
            }
        }
    }

    fun playTrack(track: AudioTrack) {
        val player = mediaController ?: return
        val queue = _uiState.value.filteredTracks.ifEmpty { _uiState.value.tracks }
        val index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        val mediaItems = queue.map { item ->
            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(item.title)
                .setArtist(item.artist)
            item.coverPath?.let { cover ->
                metadataBuilder.setArtworkUri(Uri.fromFile(File(cover)))
            }
            val trackUri = if (item.filePath.startsWith("content://")) {
                Uri.parse(item.filePath)
            } else {
                Uri.fromFile(File(item.filePath))
            }
            MediaItem.Builder()
                .setMediaId(item.id)
                .setUri(trackUri)
                .setMediaMetadata(metadataBuilder.build())
                .build()
        }

        player.setMediaItems(mediaItems, index, 0L)
        player.setPlaybackSpeed(_uiState.value.playbackSpeed)
        player.prepare()
        player.play()
        flushListeningStats()
        statsRepository.recordTrackPlayStart(track.id, track.title, track.artist)
        _uiState.update {
            it.copy(
                currentTrack = track,
                durationMs = track.durationMs,
                positionMs = 0L
            )
        }
        loadLyricsForTrack(track)
    }

    fun loadLyricsForTrack(track: AudioTrack, forceRefresh: Boolean = false) {
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLyrics = true, lyricsResult = null) }
            val result = lyricsRepository.getLyrics(track, forceRefresh = forceRefresh)
            _uiState.update { it.copy(isLoadingLyrics = false, lyricsResult = result) }
        }
    }

    fun switchNextLyricsCandidate() {
        val track = _uiState.value.currentTrack ?: return
        val current = _uiState.value.lyricsResult ?: return
        if (current.candidates.size <= 1) {
            loadLyricsForTrack(track, forceRefresh = true)
            return
        }
        val nextIdx = (current.activeCandidateIndex + 1) % current.candidates.size
        viewModelScope.launch {
            val switched = lyricsRepository.switchCandidate(track, current, nextIdx)
            if (switched != null) {
                _uiState.update { it.copy(lyricsResult = switched) }
            }
        }
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        val track = _uiState.value.currentTrack ?: return
        val current = _uiState.value.lyricsResult ?: return
        val newOffset = current.offsetMs + deltaMs
        viewModelScope.launch {
            val updated = lyricsRepository.updateOffset(track, current, newOffset)
            _uiState.update { it.copy(lyricsResult = updated) }
        }
    }

    fun alignLyricsLineToNow(lineTimeMs: Long) {
        val track = _uiState.value.currentTrack ?: return
        val current = _uiState.value.lyricsResult ?: return
        val currentPlayPos = mediaController?.currentPosition ?: _uiState.value.positionMs
        val delta = currentPlayPos - lineTimeMs
        val newOffset = current.offsetMs + delta
        viewModelScope.launch {
            val updated = lyricsRepository.updateOffset(track, current, newOffset)
            _uiState.update { it.copy(lyricsResult = updated) }
        }
    }

    fun searchLyricsManually(query: String) {
        val track = _uiState.value.currentTrack ?: return
        if (query.isBlank()) return
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLyrics = true, lyricsResult = null) }
            val result = lyricsRepository.searchByCustomQuery(track, query)
            _uiState.update { it.copy(isLoadingLyrics = false, lyricsResult = result) }
        }
    }

    fun buildShareableLrcFile(): File? {
        val track = _uiState.value.currentTrack ?: return null
        val current = _uiState.value.lyricsResult ?: return null
        if (current.lines.isEmpty()) return null
        val lrcContent = lyricsRepository.exportNormalizedLrc(track, current)
        val shareDir = File(getApplication<Application>().cacheDir, "share").apply {
            if (!exists()) mkdirs()
        }
        val safeName = track.title
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .trim()
            .ifBlank { "hiroi_lyrics" }
            .take(48)
        val outFile = File(shareDir, "$safeName.lrc")
        outFile.writeText(lrcContent)
        return outFile
    }

    fun importLyricsText(rawText: String, onDone: (Boolean) -> Unit = {}) {
        val track = _uiState.value.currentTrack ?: run {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val imported = lyricsRepository.importLrc(track, rawText)
            if (imported != null) {
                _uiState.update { it.copy(lyricsResult = imported) }
                onDone(true)
            } else {
                onDone(false)
            }
        }
    }

    fun importLyricsFromUri(uri: Uri, onDone: (Boolean) -> Unit = {}) {
        val track = _uiState.value.currentTrack ?: run {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val text = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                onDone(false)
                return@launch
            }
            val imported = lyricsRepository.importLrc(track, text)
            if (imported != null) {
                _uiState.update { it.copy(lyricsResult = imported) }
                onDone(true)
            } else {
                onDone(false)
            }
        }
    }

    fun getWeeklyFootprints(): WeeklyFootprintSummary {
        flushListeningStats()
        return statsRepository.getWeeklySummary()
    }

    fun togglePlayPause() {
        val player = mediaController ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs)
        _uiState.update { it.copy(positionMs = positionMs) }
    }

    fun skipBy(deltaMs: Long) {
        val player = mediaController ?: return
        val target = (player.currentPosition + deltaMs).coerceIn(0L, player.duration.coerceAtLeast(0L))
        seekTo(target)
    }

    fun skipNext() {
        mediaController?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        mediaController?.seekToPreviousMediaItem()
    }

    fun toggleShuffle() {
        val next = !_uiState.value.shuffleEnabled
        mediaController?.shuffleModeEnabled = next
        _uiState.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
        mediaController?.repeatMode = next
        _uiState.update { it.copy(repeatMode = next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        mediaController?.setPlaybackSpeed(speed)
        _uiState.update { it.copy(playbackSpeed = speed) }
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null) {
            _uiState.update {
                it.copy(sleepTimerRemainingSec = null, sleepAfterCurrentTrack = false)
            }
            return
        }
        val totalSec = minutes * 60
        _uiState.update {
            it.copy(sleepTimerRemainingSec = totalSec, sleepAfterCurrentTrack = false)
        }
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000)
                remaining -= 1
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            mediaController?.pause()
            _uiState.update { it.copy(sleepTimerRemainingSec = null, isPlaying = false) }
        }
    }

    fun setSleepAfterCurrentTrack() {
        sleepTimerJob?.cancel()
        _uiState.update {
            it.copy(sleepTimerRemainingSec = null, sleepAfterCurrentTrack = true)
        }
    }

    fun toggleFavorite(track: AudioTrack) {
        viewModelScope.launch {
            repository.toggleFavorite(track.id)
            refreshLibrary()
        }
    }

    fun editTrackMeta(track: AudioTrack, newTitle: String, newArtist: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            repository.updateTrackMeta(track.id, newTitle, newArtist.ifBlank { "YouTube Audio" })
            refreshLibrary()
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name)
            refreshLibrary()
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            if (_uiState.value.activePlaylistId == playlistId) {
                _uiState.update { it.copy(activeFilter = LibraryFilter.ALL, activePlaylistId = null) }
            }
            refreshLibrary()
        }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, trackId)
            refreshLibrary()
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            refreshLibrary()
        }
    }

    fun moveTrack(fromFilteredIndex: Int, toFilteredIndex: Int) {
        val state = _uiState.value
        val currentFiltered = state.filteredTracks.toMutableList()
        if (fromFilteredIndex !in currentFiltered.indices || toFilteredIndex !in currentFiltered.indices) return
        if (fromFilteredIndex == toFilteredIndex) return

        val movedItem = currentFiltered.removeAt(fromFilteredIndex)
        currentFiltered.add(toFilteredIndex, movedItem)

        if (state.activeFilter == LibraryFilter.PLAYLIST && state.activePlaylistId != null) {
            val newIds = currentFiltered.map { it.id }
            val updatedPlaylists = state.playlists.map { pl ->
                if (pl.id == state.activePlaylistId) pl.copy(trackIds = newIds) else pl
            }
            _uiState.update { it.copy(playlists = updatedPlaylists) }
            viewModelScope.launch {
                repository.savePlaylistOrder(state.activePlaylistId, newIds)
            }
        } else {
            val allMutable = state.tracks.toMutableList()
            val fromAll = allMutable.indexOfFirst { it.id == movedItem.id }
            val neighborId = if (toFilteredIndex > 0) {
                currentFiltered[toFilteredIndex - 1].id
            } else {
                currentFiltered.getOrNull(1)?.id
            }
            if (fromAll >= 0) {
                val item = allMutable.removeAt(fromAll)
                val targetAll = if (toFilteredIndex == 0) {
                    val firstVisibleIdx = neighborId?.let { nid -> allMutable.indexOfFirst { it.id == nid } } ?: 0
                    firstVisibleIdx.coerceAtLeast(0)
                } else {
                    val afterIdx = neighborId?.let { nid -> allMutable.indexOfFirst { it.id == nid } } ?: allMutable.lastIndex
                    (afterIdx + 1).coerceIn(0, allMutable.size)
                }
                allMutable.add(targetAll, item)
                _uiState.update { it.copy(tracks = allMutable) }
                repository.saveTrackOrder(allMutable.map { it.id })
            }
        }
    }

    fun deleteTrack(track: AudioTrack) {
        viewModelScope.launch {
            if (_uiState.value.currentTrack?.id == track.id) {
                mediaController?.stop()
                _uiState.update { it.copy(currentTrack = null, isPlaying = false) }
            }
            repository.deleteTrack(track)
            refreshLibrary()
        }
    }

    fun selectTab(tab: Int) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun handleSharedText(sharedText: String) {
        val urlMatch = Regex("""https?://[^\s]+""").find(sharedText)?.value ?: return
        val hasPlaylist = urlMatch.contains("list=", ignoreCase = true)
        _uiState.update {
            it.copy(
                selectedTab = 1,
                urlInput = urlMatch,
                isPlaylistUrl = hasPlaylist,
                errorMessage = null,
                infoMessage = "已從分享帶入連結，可點擊下載 MP3"
            )
        }
        fetchPreview()
    }

    fun setAmbientType(type: AmbientType) {
        _uiState.update { it.copy(ambientType = type) }
        ambientEngine.setVolume(_uiState.value.ambientVolume)
        ambientEngine.start(type)
    }

    fun setAmbientVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _uiState.update { it.copy(ambientVolume = clamped) }
        ambientEngine.setVolume(clamped)
    }

    override fun onCleared() {
        flushListeningStats()
        sleepTimerJob?.cancel()
        lyricsJob?.cancel()
        ambientEngine.stop()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
