package com.muji.mp3player.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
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
import com.muji.mp3player.data.AudioRepository
import com.muji.mp3player.downloader.YoutubeDownloader
import com.muji.mp3player.model.AudioTrack
import com.muji.mp3player.model.VideoPreview
import com.muji.mp3player.player.PlaybackService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class MainUiState(
    val urlInput: String = "",
    val selectedQuality: String = "192",
    val isFetchingInfo: Boolean = false,
    val preview: VideoPreview? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadStatusText: String = "",
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val tracks: List<AudioTrack> = emptyList(),
    val currentTrack: AudioTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_ALL
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AudioRepository(application)
    private val downloader = YoutubeDownloader()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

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
                controller.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _uiState.update { it.copy(isPlaying = isPlaying) }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val id = mediaItem?.mediaId
                        val matched = _uiState.value.tracks.find { it.id == id }
                        _uiState.update {
                            it.copy(
                                currentTrack = matched,
                                durationMs = controller.duration.coerceAtLeast(0L)
                            )
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            _uiState.update {
                                it.copy(durationMs = controller.duration.coerceAtLeast(0L))
                            }
                        }
                    }
                })
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (true) {
                mediaController?.let { player ->
                    if (player.isPlaying) {
                        _uiState.update {
                            it.copy(
                                positionMs = player.currentPosition.coerceAtLeast(0L),
                                durationMs = player.duration.coerceAtLeast(0L)
                            )
                        }
                    }
                }
                delay(400)
            }
        }
    }

    fun updateUrl(url: String) {
        _uiState.update { it.copy(urlInput = url, errorMessage = null, infoMessage = null) }
    }

    fun selectQuality(quality: String) {
        _uiState.update { it.copy(selectedQuality = quality) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            val tracks = repository.loadLocalTracks()
            _uiState.update { it.copy(tracks = tracks) }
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
                val info = downloader.fetchVideoInfo(url)
                _uiState.update { it.copy(isFetchingInfo = false, preview = info) }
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

                downloader.downloadMp3(
                    url = url,
                    qualityKbps = _uiState.value.selectedQuality,
                    outputDir = repository.getMusicDirectory()
                ) { pct, status ->
                    _uiState.update {
                        it.copy(downloadProgress = pct, downloadStatusText = status)
                    }
                }

                refreshLibrary()
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = 100f,
                        downloadStatusText = "已完成下載並加入音樂庫",
                        infoMessage = "已保存 MP3 至「音樂庫」分頁"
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
        val allTracks = _uiState.value.tracks
        val index = allTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        val mediaItems = allTracks.map { item ->
            MediaItem.Builder()
                .setMediaId(item.id)
                .setUri(Uri.fromFile(File(item.filePath)))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(item.title)
                        .setArtist(item.artist)
                        .build()
                )
                .build()
        }

        player.setMediaItems(mediaItems, index, 0L)
        player.prepare()
        player.play()
        _uiState.update {
            it.copy(
                currentTrack = track,
                durationMs = track.durationMs,
                positionMs = 0L
            )
        }
    }

    fun togglePlayPause() {
        val player = mediaController ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs)
        _uiState.update { it.copy(positionMs = positionMs) }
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

    override fun onCleared() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
