package com.muji.mp3player.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.muji.mp3player.audio.AmbientType
import com.muji.mp3player.data.StorageConfig
import com.muji.mp3player.data.StorageMode
import com.muji.mp3player.data.WeeklyFootprintSummary
import com.muji.mp3player.lyrics.LyricsRepository
import com.muji.mp3player.lyrics.LyricsResult
import com.muji.mp3player.model.AudioTrack
import com.muji.mp3player.model.Playlist
import com.muji.mp3player.ui.theme.MujiColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showFullPlayer by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(true) }
    var showAmbientDialog by remember { mutableStateOf(false) }
    var showFootprintsDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MujiColors.PaperBg,
        bottomBar = {
            state.currentTrack?.let { track ->
                MiniPlayerBar(
                    track = track,
                    isPlaying = state.isPlaying,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    onTogglePlay = { viewModel.togglePlayPause() },
                    onNext = { viewModel.skipNext() },
                    onClick = { showFullPlayer = true }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            MujiHeader(
                ambientType = state.ambientType,
                onOpenFootprints = { showFootprintsDialog = true },
                onOpenAmbient = { showAmbientDialog = true },
                onUpdateEngine = { viewModel.updateEngine() }
            )
            Spacer(modifier = Modifier.height(10.dp))

            MujiTabSwitcher(
                selectedTab = state.selectedTab,
                trackCount = state.tracks.size,
                onSelect = viewModel::selectTab
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (state.selectedTab == 0) {
                LibraryTab(
                    state = state,
                    onSelectFilter = viewModel::setFilter,
                    onCreatePlaylist = viewModel::createPlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onPlay = { track ->
                        viewModel.playTrack(track)
                        showFullPlayer = true
                    },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onEditMeta = viewModel::editTrackMeta,
                    onAddToPlaylist = viewModel::addTrackToPlaylist,
                    onRemoveFromPlaylist = viewModel::removeTrackFromPlaylist,
                    onMoveTrack = viewModel::moveTrack,
                    onDelete = viewModel::deleteTrack
                )
            } else {
                DownloadTab(
                    state = state,
                    onUrlChange = viewModel::updateUrl,
                    onTogglePlaylistMode = viewModel::setDownloadWholePlaylist,
                    onFetchInfo = viewModel::fetchPreview,
                    onSelectQuality = viewModel::selectQuality,
                    onDownload = viewModel::downloadMp3,
                    onSelectStorageMode = viewModel::setStorageMode,
                    onToggleAutoAppFolder = viewModel::setAutoCreateAppFolder,
                    onPickCustomFolder = viewModel::setCustomTreeUri
                )
            }
        }
    }

    AnimatedVisibility(
        visible = showFullPlayer && state.currentTrack != null,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it })
    ) {
        state.currentTrack?.let { current ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MujiColors.PaperBg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                FullPlayerSheet(
                    track = current,
                    isPlaying = state.isPlaying,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    shuffleEnabled = state.shuffleEnabled,
                    repeatMode = state.repeatMode,
                    playbackSpeed = state.playbackSpeed,
                    sleepTimerRemainingSec = state.sleepTimerRemainingSec,
                    sleepAfterCurrentTrack = state.sleepAfterCurrentTrack,
                    lyricsResult = state.lyricsResult,
                    isLoadingLyrics = state.isLoadingLyrics,
                    onSeek = viewModel::seekTo,
                    onSkipBy = viewModel::skipBy,
                    onTogglePlay = viewModel::togglePlayPause,
                    onPrev = viewModel::skipPrevious,
                    onNext = viewModel::skipNext,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onToggleFavorite = { viewModel.toggleFavorite(current) },
                    onSelectSpeed = viewModel::setPlaybackSpeed,
                    onSetSleepMinutes = viewModel::setSleepTimerMinutes,
                    onSetSleepAfterTrack = viewModel::setSleepAfterCurrentTrack,
                    onRefreshLyrics = { viewModel.loadLyricsForTrack(current, forceRefresh = true) },
                    onSwitchLyricsCandidate = viewModel::switchNextLyricsCandidate,
                    onAdjustLyricsOffset = viewModel::adjustLyricsOffset,
                    onManualSearchLyrics = viewModel::searchLyricsManually,
                    onAlignLyricsLine = viewModel::alignLyricsLineToNow,
                    onShareLrc = {
                        viewModel.buildShareableLrcFile()?.let { file ->
                            FootprintsShareHelper.shareLrcFile(context, file, current.title)
                        }
                    },
                    onImportLrcText = viewModel::importLyricsText,
                    onImportLrcUri = viewModel::importLyricsFromUri,
                    onClose = { showFullPlayer = false }
                )
            }
        }
    }

    AnimatedVisibility(
        visible = showSplash,
        exit = fadeOut(animationSpec = tween(420))
    ) {
        HiroiSplashOverlay(onFinished = { showSplash = false })
    }

    if (showAmbientDialog) {
        AmbientMixerDialog(
            currentType = state.ambientType,
            volume = state.ambientVolume,
            onSelectType = viewModel::setAmbientType,
            onVolumeChange = viewModel::setAmbientVolume,
            onDismiss = { showAmbientDialog = false }
        )
    }

    if (showFootprintsDialog) {
        val summary = remember(showFootprintsDialog) { viewModel.getWeeklyFootprints() }
        FootprintsDialog(
            summary = summary,
            onShareCard = { FootprintsShareHelper.shareFootprintsCard(context, summary) },
            onDismiss = { showFootprintsDialog = false }
        )
    }
}

@Composable
private fun HiroiSplashOverlay(onFinished: () -> Unit) {
    val borderProgress = remember { Animatable(0f) }
    val playScale = remember { Animatable(0.75f) }
    val playAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        borderProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
        launch {
            playAlpha.animateTo(1f, animationSpec = tween(320))
        }
        launch {
            playScale.animateTo(1f, animationSpec = tween(360, easing = FastOutSlowInEasing))
        }
        delay(160)
        textAlpha.animateTo(1f, animationSpec = tween(380))
        delay(650)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MujiColors.PaperBg),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(76.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val p = borderProgress.value
                    val w = size.width
                    val h = size.height
                    val strokeWidth = 2.5.dp.toPx()
                    val r = 12.dp.toPx()
                    val color = MujiColors.MujiRed

                    if (p >= 0.98f) {
                        drawRoundRect(
                            color = color,
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = strokeWidth, join = StrokeJoin.Round)
                        )
                    } else {
                        val s1 = (p * 4f).coerceIn(0f, 1f)
                        val s2 = ((p * 4f) - 1f).coerceIn(0f, 1f)
                        val s3 = ((p * 4f) - 2f).coerceIn(0f, 1f)
                        val s4 = ((p * 4f) - 3f).coerceIn(0f, 1f)
                        if (s1 > 0f) {
                            drawLine(color, Offset(r, 0f), Offset(r + (w - 2 * r) * s1, 0f), strokeWidth, StrokeCap.Round)
                        }
                        if (s2 > 0f) {
                            drawLine(color, Offset(w, r), Offset(w, r + (h - 2 * r) * s2), strokeWidth, StrokeCap.Round)
                        }
                        if (s3 > 0f) {
                            drawLine(color, Offset(w - r, h), Offset(w - r - (w - 2 * r) * s3, h), strokeWidth, StrokeCap.Round)
                        }
                        if (s4 > 0f) {
                            drawLine(color, Offset(0f, h - r), Offset(0f, h - r - (h - 2 * r) * s4), strokeWidth, StrokeCap.Round)
                        }
                    }
                }

                Canvas(
                    modifier = Modifier
                        .size(26.dp)
                        .scale(playScale.value)
                        .alpha(playAlpha.value)
                ) {
                    val path = Path().apply {
                        moveTo(size.width * 0.24f, size.height * 0.1f)
                        lineTo(size.width * 0.24f, size.height * 0.9f)
                        lineTo(size.width * 0.92f, size.height * 0.5f)
                        close()
                    }
                    drawPath(path = path, color = MujiColors.MujiRed, style = Fill)
                    drawPath(
                        path = path,
                        color = MujiColors.MujiRed,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.alpha(textAlpha.value)
            ) {
                Text(
                    text = "拾音",
                    color = MujiColors.InkPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 4.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "HIROI  ·  拾起喜歡的聲音",
                    color = MujiColors.InkMuted,
                    fontSize = 11.sp,
                    letterSpacing = 1.6.sp
                )
            }
        }
    }
}

@Composable
private fun HiroiLogoMark(sizeDp: Int = 26) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .border(1.5.dp, MujiColors.MujiRed, RoundedCornerShape(6.dp))
            .background(MujiColors.PaperBg, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size((sizeDp * 0.44f).dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.24f, size.height * 0.1f)
                lineTo(size.width * 0.24f, size.height * 0.9f)
                lineTo(size.width * 0.92f, size.height * 0.5f)
                close()
            }
            drawPath(path = path, color = MujiColors.MujiRed, style = Fill)
            drawPath(
                path = path,
                color = MujiColors.MujiRed,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun MujiHeader(
    ambientType: AmbientType,
    onOpenFootprints: () -> Unit,
    onOpenAmbient: () -> Unit,
    onUpdateEngine: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HiroiLogoMark(sizeDp = 26)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "拾音",
                color = MujiColors.InkPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "HIROI",
                color = MujiColors.InkMuted,
                fontSize = 10.sp,
                letterSpacing = 1.5.sp
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = onOpenFootprints,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "足跡",
                    color = MujiColors.InkSecondary,
                    fontSize = 12.sp
                )
            }
            TextButton(
                onClick = onOpenAmbient,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
            ) {
                val active = ambientType != AmbientType.NONE
                Text(
                    text = if (active) "環境音·${ambientType.label}" else "環境音",
                    color = if (active) MujiColors.MujiRed else MujiColors.InkSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                )
            }
            TextButton(
                onClick = onUpdateEngine,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "更新引擎",
                    color = MujiColors.InkSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun MujiTabSwitcher(
    selectedTab: Int,
    trackCount: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
            .background(MujiColors.CardBg, RoundedCornerShape(2.dp))
    ) {
        TabCell(
            label = "音樂庫 ($trackCount)",
            selected = selectedTab == 0,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(0) }
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(42.dp)
                .background(MujiColors.Hairline)
        )
        TabCell(
            label = "下載 MP3",
            selected = selectedTab == 1,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(1) }
        )
    }
}

@Composable
private fun TabCell(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .background(if (selected) MujiColors.CardBg else MujiColors.PaperBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) MujiColors.MujiRed else MujiColors.InkSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            letterSpacing = 0.6.sp
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(MujiColors.MujiRed)
            )
        }
    }
}

@Composable
private fun DownloadTab(
    state: MainUiState,
    onUrlChange: (String) -> Unit,
    onTogglePlaylistMode: (Boolean) -> Unit,
    onFetchInfo: () -> Unit,
    onSelectQuality: (String) -> Unit,
    onDownload: () -> Unit,
    onSelectStorageMode: (StorageMode) -> Unit,
    onToggleAutoAppFolder: (Boolean) -> Unit,
    onPickCustomFolder: (Uri) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showStorageDialog by remember { mutableStateOf(false) }
    var detectedClipUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val clip = clipboard.getText()?.text?.trim()
        if (!clip.isNullOrBlank() &&
            (clip.contains("youtube.com", true) || clip.contains("youtu.be", true)) &&
            clip != state.urlInput
        ) {
            detectedClipUrl = clip
        }
    }

    LaunchedEffect(state.urlInput) {
        val trimmed = state.urlInput.trim()
        if ((trimmed.contains("youtube.com/", true) || trimmed.contains("youtu.be/", true)) &&
            !state.isFetchingInfo &&
            !state.isDownloading
        ) {
            delay(550)
            onFetchInfo()
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onPickCustomFolder(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        detectedClipUrl?.let { clipUrl ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .background(MujiColors.MujiRedSoft, RoundedCornerShape(4.dp))
                    .border(1.dp, MujiColors.MujiRed.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                    .clickable {
                        onUrlChange(clipUrl)
                        detectedClipUrl = null
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "偵測到剪貼簿中的 YouTube 連結",
                        color = MujiColors.MujiRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = clipUrl,
                        color = MujiColors.InkSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "立即讀取",
                    color = MujiColors.MujiRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Surface(
            color = MujiColors.CardBg,
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, MujiColors.Hairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "影片連結",
                    color = MujiColors.InkSecondary,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = state.urlInput,
                    onValueChange = onUrlChange,
                    placeholder = {
                        Text(
                            text = "https://www.youtube.com/watch?v=...",
                            color = MujiColors.InkMuted,
                            fontSize = 13.sp
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(2.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MujiColors.InkPrimary,
                        unfocusedBorderColor = MujiColors.StrongBorder,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.isFetchingInfo) "正在自動解析資訊…" else "貼上連結後將自動讀取資訊",
                        color = MujiColors.InkMuted,
                        fontSize = 11.sp
                    )
                    Row {
                        TextButton(onClick = {
                            clipboard.getText()?.text?.let {
                                onUrlChange(it.trim())
                                detectedClipUrl = null
                            }
                        }) {
                            Text("貼上", color = MujiColors.InkSecondary, fontSize = 12.sp)
                        }
                        if (state.urlInput.isNotBlank()) {
                            TextButton(onClick = { onUrlChange("") }) {
                                Text("清除", color = MujiColors.InkSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (state.isPlaylistUrl) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                    ) {
                        listOf(true to "下載整個播放清單", false to "僅下載目前影片").forEachIndexed { idx, (whole, label) ->
                            val active = state.downloadWholePlaylist == whole
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (active) Color.White else MujiColors.PaperBg)
                                    .clickable(enabled = !state.isDownloading) { onTogglePlaylistMode(whole) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) MujiColors.MujiRed else MujiColors.InkSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                                )
                            }
                            if (idx == 0) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(34.dp)
                                        .background(MujiColors.Hairline)
                                )
                            }
                        }
                    }
                }

                state.errorMessage?.let { err ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MujiColors.MujiRedSoft)
                            .border(1.dp, MujiColors.MujiRed.copy(alpha = 0.35f))
                            .padding(12.dp)
                    ) {
                        Text(text = err, color = MujiColors.MujiRed, fontSize = 12.sp)
                    }
                }

                state.infoMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MujiColors.PaperBg)
                            .border(1.dp, MujiColors.Hairline)
                            .padding(12.dp)
                    ) {
                        Text(text = msg, color = MujiColors.InkPrimary, fontSize = 12.sp)
                    }
                }

                if (state.isFetchingInfo) {
                    Spacer(modifier = Modifier.height(14.dp))
                    PreviewSkeletonCard()
                } else state.preview?.let { preview ->
                    Spacer(modifier = Modifier.height(14.dp))
                    val (prevTag, prevCleanTitle) = remember(preview.title) { splitTitleAndTag(preview.title) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MujiColors.PaperBg, RoundedCornerShape(2.dp))
                            .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = preview.thumbnailUrl,
                            contentDescription = prevCleanTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 92.dp, height = 52.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MujiColors.Hairline)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (prevTag != null) {
                                Text(
                                    text = prevTag,
                                    color = MujiColors.MujiRed,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = prevCleanTitle,
                                color = MujiColors.InkPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "${preview.uploader} · ${formatSeconds(preview.durationSeconds)}",
                                color = MujiColors.InkSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "音質選擇",
                    color = MujiColors.InkSecondary,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("128" to "輕巧", "192" to "標準", "320" to "高音質").forEach { (q, sub) ->
                        val active = state.selectedQuality == q
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) MujiColors.MujiRed else MujiColors.Hairline,
                                    shape = RoundedCornerShape(3.dp)
                                )
                                .background(
                                    color = if (active) Color.White else MujiColors.PaperBg,
                                    shape = RoundedCornerShape(3.dp)
                                )
                                .clickable(enabled = !state.isDownloading) { onSelectQuality(q) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$q kbps",
                                    color = if (active) MujiColors.MujiRed else MujiColors.InkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                )
                                Text(
                                    text = sub,
                                    color = MujiColors.InkMuted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MujiColors.PaperBg, RoundedCornerShape(2.dp))
                        .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                        .clickable(enabled = !state.isDownloading) { showStorageDialog = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "儲存位置",
                            color = MujiColors.InkSecondary,
                            fontSize = 11.sp
                        )
                        Text(
                            text = state.storageConfig.displayPath,
                            color = MujiColors.InkPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "設定",
                        color = MujiColors.MujiRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onDownload,
                    enabled = !state.isDownloading,
                    shape = RoundedCornerShape(2.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MujiColors.MujiRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = if (state.isDownloading) "下載轉檔中…" else "下載 MP3 到手機",
                        fontSize = 14.sp,
                        letterSpacing = 1.sp
                    )
                }

                if (state.isDownloading || state.downloadProgress > 0f) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = state.downloadStatusText,
                            color = MujiColors.InkSecondary,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "${state.downloadProgress.toInt()}%",
                            color = MujiColors.InkSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (state.downloadProgress / 100f).coerceIn(0f, 1f) },
                        color = MujiColors.MujiRed,
                        trackColor = MujiColors.Hairline,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showStorageDialog) {
        StorageLocationDialog(
            config = state.storageConfig,
            onDismiss = { showStorageDialog = false },
            onSelectMode = { mode ->
                onSelectStorageMode(mode)
                if (mode != StorageMode.CUSTOM_TREE) {
                    showStorageDialog = false
                }
            },
            onToggleAutoFolder = onToggleAutoAppFolder,
            onPickCustomFolder = {
                showStorageDialog = false
                folderPicker.launch(null)
            }
        )
    }
}

@Composable
private fun LibraryTab(
    state: MainUiState,
    onSelectFilter: (LibraryFilter, String?) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onPlay: (AudioTrack) -> Unit,
    onToggleFavorite: (AudioTrack) -> Unit,
    onEditMeta: (AudioTrack, String, String) -> Unit,
    onAddToPlaylist: (String, String) -> Unit,
    onRemoveFromPlaylist: (String, String) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onDelete: (AudioTrack) -> Unit
) {
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var editingTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var playlistTargetTrack by remember { mutableStateOf<AudioTrack?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChipBox(
                label = "全部 (${state.tracks.size})",
                selected = state.activeFilter == LibraryFilter.ALL,
                onClick = { onSelectFilter(LibraryFilter.ALL, null) }
            )
            FilterChipBox(
                label = "我的最愛 (${state.tracks.count { it.isFavorite }})",
                selected = state.activeFilter == LibraryFilter.FAVORITES,
                onClick = { onSelectFilter(LibraryFilter.FAVORITES, null) }
            )
            state.playlists.forEach { playlist ->
                FilterChipBox(
                    label = "${playlist.name} (${playlist.trackIds.size})",
                    selected = state.activeFilter == LibraryFilter.PLAYLIST &&
                        state.activePlaylistId == playlist.id,
                    onClick = { onSelectFilter(LibraryFilter.PLAYLIST, playlist.id) }
                )
            }
            FilterChipBox(
                label = "+ 新增歌單",
                selected = false,
                onClick = { showCreatePlaylistDialog = true }
            )
        }

        if (state.activeFilter == LibraryFilter.PLAYLIST && state.activePlaylistId != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { onDeletePlaylist(state.activePlaylistId) }) {
                    Text("刪除此歌單", color = MujiColors.InkMuted, fontSize = 11.sp)
                }
            }
        } else {
            Spacer(modifier = Modifier.height(12.dp))
        }

        val displayed = state.filteredTracks
        if (displayed.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = MujiColors.InkMuted,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (state.tracks.isEmpty()) "音樂庫目前沒有檔案" else "此分類尚無歌曲",
                        color = MujiColors.InkSecondary,
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (state.tracks.isEmpty()) {
                            "請先至「下載 MP3」分頁保存音樂"
                        } else {
                            "可在歌曲右側選單加入歌單或標記最愛"
                        },
                        color = MujiColors.InkMuted,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            var draggedId by remember { mutableStateOf<String?>(null) }
            var dragOffsetY by remember { mutableFloatStateOf(0f) }
            val itemHeightPx = with(LocalDensity.current) { 74.dp.toPx() }
            val latestDisplayed by rememberUpdatedState(displayed)

            LazyColumn(
                contentPadding = PaddingValues(bottom = 96.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .background(MujiColors.CardBg, RoundedCornerShape(4.dp))
                    .border(1.dp, MujiColors.Hairline, RoundedCornerShape(4.dp))
            ) {
                itemsIndexed(displayed, key = { _, t -> t.id }) { index, track ->
                    val isCurrent = state.currentTrack?.id == track.id
                    val isDragging = draggedId == track.id
                    var menuExpanded by remember { mutableStateOf(false) }
                    val (titleTag, cleanTitle) = remember(track.title) { splitTitleAndTag(track.title) }

                    Surface(
                        color = when {
                            isDragging -> MujiColors.CardBg
                            isCurrent -> MujiColors.PaperBg
                            else -> MujiColors.CardBg
                        },
                        shadowElevation = if (isDragging) 6.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 2f else 0f)
                            .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) }
                            .clickable { onPlay(track) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 4.dp, top = 11.dp, bottom = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(40.dp)
                                    .background(if (isCurrent) MujiColors.MujiRed else Color.Transparent)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            TrackCoverThumb(
                                coverPath = track.coverPath,
                                isCurrent = isCurrent,
                                isPlaying = state.isPlaying,
                                sizeDp = 44
                            )
                            Spacer(modifier = Modifier.width(11.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                if (titleTag != null) {
                                    Text(
                                        text = titleTag,
                                        color = MujiColors.MujiRed,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .padding(bottom = 2.dp)
                                            .background(MujiColors.MujiRedSoft, RoundedCornerShape(2.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = cleanTitle,
                                        color = if (isCurrent) MujiColors.MujiRed else MujiColors.InkPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isCurrent && state.isPlaying) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        MiniPlayingBars()
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${track.artist} · ${formatMillis(track.durationMs)}",
                                    color = MujiColors.InkMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onToggleFavorite(track) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (track.isFavorite) {
                                        Icons.Outlined.Favorite
                                    } else {
                                        Icons.Outlined.FavoriteBorder
                                    },
                                    contentDescription = "我的最愛",
                                    tint = if (track.isFavorite) MujiColors.MujiRed else MujiColors.InkMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = "更多",
                                        tint = MujiColors.InkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    containerColor = MujiColors.CardBg
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("加入歌單", fontSize = 13.sp, color = MujiColors.InkPrimary) },
                                        onClick = {
                                            menuExpanded = false
                                            playlistTargetTrack = track
                                        }
                                    )
                                    if (state.activeFilter == LibraryFilter.PLAYLIST &&
                                        state.activePlaylistId != null
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("從此歌單移除", fontSize = 13.sp, color = MujiColors.InkPrimary) },
                                            onClick = {
                                                menuExpanded = false
                                                onRemoveFromPlaylist(state.activePlaylistId, track.id)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("編輯歌名 / 歌手", fontSize = 13.sp, color = MujiColors.InkPrimary) },
                                        onClick = {
                                            menuExpanded = false
                                            editingTrack = track
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("刪除檔案", fontSize = 13.sp, color = MujiColors.MujiRed) },
                                        onClick = {
                                            menuExpanded = false
                                            onDelete(track)
                                        }
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .pointerInput(track.id) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggedId = track.id
                                                dragOffsetY = 0f
                                            },
                                            onDragEnd = {
                                                draggedId = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggedId = null
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val curIdx = latestDisplayed.indexOfFirst { it.id == track.id }
                                                if (curIdx >= 0) {
                                                    if (dragOffsetY > itemHeightPx * 0.65f && curIdx < latestDisplayed.lastIndex) {
                                                        onMoveTrack(curIdx, curIdx + 1)
                                                        dragOffsetY -= itemHeightPx
                                                    } else if (dragOffsetY < -itemHeightPx * 0.65f && curIdx > 0) {
                                                        onMoveTrack(curIdx, curIdx - 1)
                                                        dragOffsetY += itemHeightPx
                                                    }
                                                }
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DragHandle,
                                    contentDescription = "拖曳排序",
                                    tint = if (isDragging) MujiColors.MujiRed else MujiColors.InkMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MujiColors.Hairline, thickness = 1.dp)
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { name ->
                onCreatePlaylist(name)
                showCreatePlaylistDialog = false
            }
        )
    }

    editingTrack?.let { track ->
        EditTrackDialog(
            track = track,
            onDismiss = { editingTrack = null },
            onSave = { title, artist ->
                onEditMeta(track, title, artist)
                editingTrack = null
            }
        )
    }

    playlistTargetTrack?.let { track ->
        AddToPlaylistDialog(
            playlists = state.playlists,
            onDismiss = { playlistTargetTrack = null },
            onSelectPlaylist = { playlistId ->
                onAddToPlaylist(playlistId, track.id)
                playlistTargetTrack = null
            },
            onCreateNew = {
                playlistTargetTrack = null
                showCreatePlaylistDialog = true
            }
        )
    }
}

@Composable
private fun FilterChipBox(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .border(
                1.dp,
                if (selected) MujiColors.MujiRed else MujiColors.Hairline,
                RoundedCornerShape(2.dp)
            )
            .background(
                if (selected) MujiColors.CardBg else MujiColors.PaperBg,
                RoundedCornerShape(2.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) MujiColors.MujiRed else MujiColors.InkSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}

@Composable
private fun TrackCoverThumb(
    coverPath: String?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    sizeDp: Int
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(MujiColors.PaperBg)
            .border(
                1.dp,
                if (isCurrent) MujiColors.MujiRed else MujiColors.Hairline,
                RoundedCornerShape(2.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (coverPath != null) {
            AsyncImage(
                model = File(coverPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = if (isCurrent && isPlaying) {
                    Icons.Outlined.Pause
                } else {
                    Icons.Outlined.MusicNote
                },
                contentDescription = null,
                tint = if (isCurrent) MujiColors.MujiRed else MujiColors.InkMuted,
                modifier = Modifier.size((sizeDp / 2).dp)
            )
        }
    }
}

@Composable
private fun MiniPlayingBars() {
    val transition = rememberInfiniteTransition(label = "mini_bars")
    val p1 by transition.animateFloat(
        initialValue = 0.3f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "b1"
    )
    val p2 by transition.animateFloat(
        initialValue = 1f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(360), RepeatMode.Reverse), label = "b2"
    )
    val p3 by transition.animateFloat(
        initialValue = 0.4f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "b3"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(12.dp)
    ) {
        listOf(p1, p2, p3).forEach { h ->
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height((12f * h).dp)
                    .background(MujiColors.MujiRed, RoundedCornerShape(1.dp))
            )
        }
    }
}

@Composable
private fun MiniPlayerBar(
    track: AudioTrack,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onClick: () -> Unit
) {
    val (_, cleanTitle) = remember(track.title) { splitTitleAndTag(track.title) }
    Surface(
        color = MujiColors.CardBg,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MujiColors.Hairline),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(onClick = onClick)
    ) {
        Column {
            val progress = if (durationMs > 0) {
                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            LinearProgressIndicator(
                progress = { progress },
                color = MujiColors.MujiRed,
                trackColor = MujiColors.Hairline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackCoverThumb(
                    coverPath = track.coverPath,
                    isCurrent = true,
                    isPlaying = isPlaying,
                    sizeDp = 38
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cleanTitle,
                        color = MujiColors.InkPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} · ${formatMillis(positionMs)} / ${formatMillis(durationMs)}",
                        color = MujiColors.InkMuted,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = "播放/暫停",
                        tint = MujiColors.MujiRed
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = "下一首",
                        tint = MujiColors.InkPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun FullPlayerSheet(
    track: AudioTrack,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    playbackSpeed: Float,
    sleepTimerRemainingSec: Int?,
    sleepAfterCurrentTrack: Boolean,
    lyricsResult: LyricsResult?,
    isLoadingLyrics: Boolean,
    onSeek: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSetSleepMinutes: (Int?) -> Unit,
    onSetSleepAfterTrack: () -> Unit,
    onRefreshLyrics: () -> Unit,
    onSwitchLyricsCandidate: () -> Unit,
    onAdjustLyricsOffset: (Long) -> Unit,
    onManualSearchLyrics: (String) -> Unit,
    onAlignLyricsLine: (Long) -> Unit,
    onShareLrc: () -> Unit,
    onImportLrcText: (String, (Boolean) -> Unit) -> Unit,
    onImportLrcUri: (Uri, (Boolean) -> Unit) -> Unit,
    onClose: () -> Unit
) {
    var showSleepDialog by remember { mutableStateOf(false) }
    var showLyricsView by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                    .background(MujiColors.PaperBg, RoundedCornerShape(2.dp))
            ) {
                listOf(false to "封面", true to "歌詞").forEach { (isLyrics, label) ->
                    val active = showLyricsView == isLyrics
                    Box(
                        modifier = Modifier
                            .background(if (active) MujiColors.CardBg else MujiColors.PaperBg)
                            .clickable { showLyricsView = isLyrics }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (active) MujiColors.MujiRed else MujiColors.InkSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showSleepDialog = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Bedtime,
                        contentDescription = "睡眠定時",
                        tint = if (sleepTimerRemainingSec != null || sleepAfterCurrentTrack) {
                            MujiColors.MujiRed
                        } else {
                            MujiColors.InkSecondary
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val timerText = when {
                        sleepAfterCurrentTrack -> "播完本首"
                        sleepTimerRemainingSec != null -> formatSeconds(sleepTimerRemainingSec.toLong())
                        else -> "定時"
                    }
                    Text(
                        text = timerText,
                        color = if (sleepTimerRemainingSec != null || sleepAfterCurrentTrack) {
                            MujiColors.MujiRed
                        } else {
                            MujiColors.InkSecondary
                        },
                        fontSize = 12.sp
                    )
                }
                TextButton(onClick = onClose) {
                    Text("收合", color = MujiColors.InkSecondary, fontSize = 13.sp)
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (showLyricsView) {
                val (_, defaultQuery) = remember(track.title) { splitTitleAndTag(track.title) }
                SyncedLyricsPanel(
                    defaultSearchQuery = defaultQuery,
                    lyricsResult = lyricsResult,
                    isLoading = isLoadingLyrics,
                    positionMs = positionMs,
                    onSeek = onSeek,
                    onRefresh = onRefreshLyrics,
                    onSwitchCandidate = onSwitchLyricsCandidate,
                    onAdjustOffset = onAdjustLyricsOffset,
                    onManualSearch = onManualSearchLyrics,
                    onAlignLine = onAlignLyricsLine,
                    onShareLrc = onShareLrc,
                    onImportLrcText = onImportLrcText,
                    onImportLrcUri = onImportLrcUri
                )
            } else {
                TrackCoverThumb(
                    coverPath = track.coverPath,
                    isCurrent = true,
                    isPlaying = isPlaying,
                    sizeDp = 210
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        val (displayTag, cleanTrackTitle) = remember(track.title) { splitTitleAndTag(track.title) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (displayTag != null) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .background(MujiColors.MujiRedSoft, RoundedCornerShape(3.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = displayTag,
                            color = MujiColors.MujiRed,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = cleanTrackTitle,
                    color = MujiColors.InkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = track.artist,
                    color = MujiColors.InkSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (track.isFavorite) {
                        Icons.Outlined.Favorite
                    } else {
                        Icons.Outlined.FavoriteBorder
                    },
                    contentDescription = "我的最愛",
                    tint = if (track.isFavorite) MujiColors.MujiRed else MujiColors.InkMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        SeekableWaveformBar(
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            onSeek = onSeek
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatMillis(positionMs), color = MujiColors.InkMuted, fontSize = 11.sp)
            Text(formatMillis(durationMs), color = MujiColors.InkMuted, fontSize = 11.sp)
        }

        Spacer(modifier = Modifier.height(14.dp))
        // Row 1: Primary transport controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrev) {
                Icon(
                    imageVector = Icons.Outlined.SkipPrevious,
                    contentDescription = "上一首",
                    tint = MujiColors.InkPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }
            IconButton(onClick = { onSkipBy(-10_000L) }) {
                Icon(
                    imageVector = Icons.Outlined.Replay10,
                    contentDescription = "倒轉 10 秒",
                    tint = MujiColors.InkSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .background(MujiColors.MujiRed, RoundedCornerShape(10.dp))
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = "播放/暫停",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
            IconButton(onClick = { onSkipBy(10_000L) }) {
                Icon(
                    imageVector = Icons.Outlined.Forward10,
                    contentDescription = "快轉 10 秒",
                    tint = MujiColors.InkSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Outlined.SkipNext,
                    contentDescription = "下一首",
                    tint = MujiColors.InkPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        // Row 2: Shuffle, Collapsed Speed Pill, Repeat
        var showSpeedMenu by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shuffle,
                    contentDescription = "隨機播放",
                    tint = if (shuffleEnabled) MujiColors.MujiRed else MujiColors.InkMuted
                )
            }
            Box {
                Box(
                    modifier = Modifier
                        .border(
                            1.dp,
                            if (playbackSpeed != 1.0f) MujiColors.MujiRed else MujiColors.Hairline,
                            RoundedCornerShape(16.dp)
                        )
                        .background(MujiColors.CardBg, RoundedCornerShape(16.dp))
                        .clickable { showSpeedMenu = true }
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${playbackSpeed}x",
                        color = if (playbackSpeed != 1.0f) MujiColors.MujiRed else MujiColors.InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                DropdownMenu(
                    expanded = showSpeedMenu,
                    onDismissRequest = { showSpeedMenu = false },
                    containerColor = MujiColors.CardBg
                ) {
                    listOf(0.8f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${speed}x" + if (speed == 1.0f) "（原速）" else "",
                                    color = if (playbackSpeed == speed) MujiColors.MujiRed else MujiColors.InkPrimary,
                                    fontWeight = if (playbackSpeed == speed) FontWeight.Medium else FontWeight.Normal,
                                    fontSize = 13.sp
                                )
                            },
                            onClick = {
                                onSelectSpeed(speed)
                                showSpeedMenu = false
                            }
                        )
                    }
                }
            }
            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) {
                        Icons.Outlined.RepeatOne
                    } else {
                        Icons.Outlined.Repeat
                    },
                    contentDescription = "循環模式",
                    tint = if (repeatMode == Player.REPEAT_MODE_OFF) {
                        MujiColors.InkMuted
                    } else {
                        MujiColors.MujiRed
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            onDismiss = { showSleepDialog = false },
            onSelectMinutes = { mins ->
                onSetSleepMinutes(mins)
                showSleepDialog = false
            },
            onSelectAfterTrack = {
                onSetSleepAfterTrack()
                showSleepDialog = false
            }
        )
    }
}

@Composable
private fun SleepTimerDialog(
    onDismiss: () -> Unit,
    onSelectMinutes: (Int?) -> Unit,
    onSelectAfterTrack: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MujiColors.CardBg,
        title = { Text("睡眠定時器", color = MujiColors.InkPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15 to "15 分鐘後停止", 30 to "30 分鐘後停止", 60 to "60 分鐘後停止").forEach { (m, label) ->
                    OutlinedButton(
                        onClick = { onSelectMinutes(m) },
                        shape = RoundedCornerShape(2.dp),
                        border = BorderStroke(1.dp, MujiColors.Hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(label, color = MujiColors.InkPrimary, fontSize = 13.sp)
                    }
                }
                OutlinedButton(
                    onClick = onSelectAfterTrack,
                    shape = RoundedCornerShape(2.dp),
                    border = BorderStroke(1.dp, MujiColors.Hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("播放完本首後停止", color = MujiColors.InkPrimary, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelectMinutes(null) }) {
                Text("關閉定時", color = MujiColors.MujiRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = MujiColors.InkSecondary)
            }
        }
    )
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MujiColors.CardBg,
        title = { Text("新增歌單", color = MujiColors.InkPrimary, fontSize = 16.sp) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("例如：睡前放鬆、工作專注", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onCreate(name) }) {
                Text("建立", color = MujiColors.MujiRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = MujiColors.InkSecondary)
            }
        }
    )
}

@Composable
private fun EditTrackDialog(
    track: AudioTrack,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember { mutableStateOf(track.title) }
    var artist by remember { mutableStateOf(track.artist) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MujiColors.CardBg,
        title = { Text("編輯歌曲資訊", color = MujiColors.InkPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("歌名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("歌手 / 頻道") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (title.isNotBlank()) onSave(title, artist) }) {
                Text("儲存", color = MujiColors.MujiRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = MujiColors.InkSecondary)
            }
        }
    )
}

@Composable
private fun AddToPlaylistDialog(
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onCreateNew: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MujiColors.CardBg,
        title = { Text("加入歌單", color = MujiColors.InkPrimary, fontSize = 16.sp) },
        text = {
            if (playlists.isEmpty()) {
                Text("尚未建立任何歌單，請先新增歌單。", color = MujiColors.InkSecondary, fontSize = 13.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    playlists.forEach { pl ->
                        OutlinedButton(
                            onClick = { onSelectPlaylist(pl.id) },
                            shape = RoundedCornerShape(2.dp),
                            border = BorderStroke(1.dp, MujiColors.Hairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(pl.name, color = MujiColors.InkPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCreateNew) {
                Text("+ 新增歌單", color = MujiColors.MujiRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("關閉", color = MujiColors.InkSecondary)
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SyncedLyricsPanel(
    defaultSearchQuery: String,
    lyricsResult: LyricsResult?,
    isLoading: Boolean,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    onRefresh: () -> Unit,
    onSwitchCandidate: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onManualSearch: (String) -> Unit,
    onAlignLine: (Long) -> Unit,
    onShareLrc: () -> Unit,
    onImportLrcText: (String, (Boolean) -> Unit) -> Unit,
    onImportLrcUri: (Uri, (Boolean) -> Unit) -> Unit
) {
    val listState = rememberLazyListState()
    val lines = lyricsResult?.lines.orEmpty()
    val activeIndex = if (lyricsResult?.isSynced == true && lines.isNotEmpty()) {
        LyricsRepository.findActiveLineIndex(lines, positionMs)
    } else -1

    var showSearchDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var alignedFeedback by remember { mutableStateOf<String?>(null) }
    var pauseAutoScrollUntilMs by remember { mutableStateOf(0L) }

    LaunchedEffect(alignedFeedback) {
        if (alignedFeedback != null) {
            delay(2000)
            alignedFeedback = null
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            pauseAutoScrollUntilMs = System.currentTimeMillis() + 4000L
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && System.currentTimeMillis() >= pauseAutoScrollUntilMs) {
            listState.animateScrollToItem(max(0, activeIndex - 2))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoading -> {
                    Text("正在搜尋並評分最佳歌詞…", color = MujiColors.InkMuted, fontSize = 13.sp)
                }
                lines.isEmpty() -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("找不到對應歌詞", color = MujiColors.InkSecondary, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showSearchDialog = true },
                                shape = RoundedCornerShape(3.dp),
                                border = BorderStroke(1.dp, MujiColors.MujiRed)
                            ) {
                                Text("輸入歌名搜尋", color = MujiColors.MujiRed, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { showImportDialog = true },
                                shape = RoundedCornerShape(3.dp),
                                border = BorderStroke(1.dp, MujiColors.Hairline)
                            ) {
                                Text("匯入 .lrc", color = MujiColors.InkSecondary, fontSize = 12.sp)
                            }
                            TextButton(onClick = onRefresh) {
                                Text("重新比對", color = MujiColors.InkSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 48.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.16f to Color.Black,
                                        0.84f to Color.Black,
                                        1f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            },
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(lines) { index, line ->
                            val isActive = index == activeIndex
                            Text(
                                text = line.text,
                                color = if (isActive) {
                                    MujiColors.MujiRed
                                } else {
                                    MujiColors.InkPrimary.copy(alpha = 0.42f)
                                },
                                fontSize = if (isActive) 19.sp else 14.sp,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                lineHeight = if (isActive) 26.sp else 20.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        enabled = lyricsResult?.isSynced == true,
                                        onClick = {
                                            pauseAutoScrollUntilMs = 0L
                                            onSeek(line.timeMs)
                                        },
                                        onLongClick = {
                                            pauseAutoScrollUntilMs = 0L
                                            onAlignLine(line.timeMs)
                                            alignedFeedback = "已將此句對齊目前播放時間"
                                        }
                                    )
                                    .padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        if (lyricsResult != null && !isLoading) {
            if (alignedFeedback != null) {
                Text(
                    text = alignedFeedback!!,
                    color = MujiColors.MujiRed,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                )
            } else if (lyricsResult.isSynced) {
                Text(
                    text = "點擊歌詞跳轉 · 長按歌詞一鍵對齊現在時間",
                    color = MujiColors.InkMuted,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val totalCand = lyricsResult.candidates.size
                    val candLabel = if (totalCand > 1) {
                        "換一版 (${lyricsResult.activeCandidateIndex + 1}/$totalCand)"
                    } else {
                        "重搜"
                    }
                    Text(
                        text = candLabel,
                        color = MujiColors.InkSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                            .clickable { onSwitchCandidate() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "搜歌詞",
                        color = MujiColors.MujiRed,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .border(1.dp, MujiColors.MujiRed.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                            .clickable { showSearchDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "分享",
                        color = MujiColors.InkSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                            .clickable { onShareLrc() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "匯入",
                        color = MujiColors.InkSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                            .clickable { showImportDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (lyricsResult.isSynced) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "-0.5s",
                            color = MujiColors.InkSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                                .clickable { onAdjustOffset(-500L) }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                        val offSec = lyricsResult.offsetMs / 1000.0
                        Text(
                            text = "%+.1fs".format(offSec),
                            color = if (lyricsResult.offsetMs == 0L) MujiColors.InkMuted else MujiColors.MujiRed,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "+0.5s",
                            color = MujiColors.InkSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                                .clickable { onAdjustOffset(500L) }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    if (showSearchDialog) {
        SearchLyricsDialog(
            initialQuery = defaultSearchQuery,
            onDismiss = { showSearchDialog = false },
            onSearch = { query ->
                showSearchDialog = false
                onManualSearch(query)
            }
        )
    }

    if (showImportDialog) {
        ImportLyricsDialog(
            onDismiss = { showImportDialog = false },
            onImportText = { raw ->
                onImportLrcText(raw) { ok ->
                    showImportDialog = false
                    alignedFeedback = if (ok) "已匯入並套用歌詞" else "歌詞格式無效或為空"
                }
            },
            onImportUri = { uri ->
                onImportLrcUri(uri) { ok ->
                    showImportDialog = false
                    alignedFeedback = if (ok) "已從檔案匯入並套用歌詞" else "無法讀取該歌詞檔案"
                }
            }
        )
    }
}

@Composable
private fun ImportLyricsDialog(
    onDismiss: () -> Unit,
    onImportText: (String) -> Unit,
    onImportUri: (Uri) -> Unit
) {
    var lrcText by remember { mutableStateOf("") }
    val clipboardManager = LocalClipboardManager.current
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportUri(uri)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MujiColors.CardBg,
        title = { Text("匯入 .lrc 歌詞", color = MujiColors.InkPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
                    shape = RoundedCornerShape(3.dp),
                    border = BorderStroke(1.dp, MujiColors.MujiRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("選擇手機裡的 .lrc / .txt 檔案", color = MujiColors.MujiRed, fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("或直接貼上 LRC 內容", color = MujiColors.InkSecondary, fontSize = 12.sp)
                    TextButton(
                        onClick = {
                            clipboardManager.getText()?.text?.let { lrcText = it }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("貼上", color = MujiColors.MujiRed, fontSize = 12.sp)
                    }
                }
                OutlinedTextField(
                    value = lrcText,
                    onValueChange = { lrcText = it },
                    placeholder = { Text("[00:12.34]第一句歌詞...", fontSize = 12.sp) },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (lrcText.isNotBlank()) onImportText(lrcText) }) {
                Text("套用貼上內容", color = MujiColors.MujiRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = MujiColors.InkSecondary)
            }
        }
    )
}

@Composable
private fun FootprintsDialog(
    summary: WeeklyFootprintSummary,
    onShareCard: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MujiColors.PaperBg,
        title = null,
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MujiColors.CardBg, RoundedCornerShape(4.dp))
                    .border(1.dp, MujiColors.Hairline, RoundedCornerShape(4.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HiroiLogoMark(sizeDp = 28)
                    Column {
                        Text(
                            text = "拾音足跡",
                            color = MujiColors.InkPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "HIROI · ${summary.weekLabel}",
                            color = MujiColors.InkMuted,
                            fontSize = 11.sp
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MujiColors.Hairline))

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("本週累計聆聽", color = MujiColors.InkSecondary, fontSize = 11.sp)
                    Text(
                        text = FootprintsShareHelper.formatDurationZh(summary.totalListeningMs),
                        color = MujiColors.MujiRed,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MujiColors.Hairline))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("本週最常聽的歌", color = MujiColors.InkSecondary, fontSize = 11.sp)
                    if (summary.topTracks.isEmpty()) {
                        Text("尚無播放紀錄，先去聽一首歌吧。", color = MujiColors.InkMuted, fontSize = 12.sp)
                    } else {
                        summary.topTracks.forEachIndexed { idx, stat ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "0${idx + 1}",
                                    color = MujiColors.MujiRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stat.title,
                                        color = MujiColors.InkPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${FootprintsShareHelper.formatDurationZh(stat.playMs)} · ${stat.artist.ifBlank { "拾音音樂庫" }}",
                                        color = MujiColors.InkMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MujiColors.Hairline))

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("本週最愛環境白噪音", color = MujiColors.InkSecondary, fontSize = 11.sp)
                    val ambText = if (summary.favoriteAmbient != null && summary.favoriteAmbientMs > 0L) {
                        "${summary.favoriteAmbient.label} · ${FootprintsShareHelper.formatDurationZh(summary.favoriteAmbientMs)}"
                    } else {
                        "尚未開啟環境音混音"
                    }
                    Text(
                        text = ambText,
                        color = MujiColors.InkPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Text(
                    text = "資料僅存於本機，不上傳伺服器",
                    color = MujiColors.InkMuted,
                    fontSize = 10.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onShareCard) {
                Text("分享小卡圖片", color = MujiColors.MujiRed, fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("關閉", color = MujiColors.InkSecondary)
            }
        }
    )
}

@Composable
private fun SearchLyricsDialog(
    initialQuery: String,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit
) {
    var query by remember { mutableStateOf(initialQuery) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MujiColors.CardBg,
        title = { Text("手動搜尋歌詞", color = MujiColors.InkPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "輸入「歌名」或「歌名 歌手」精準比對時間軸歌詞",
                    color = MujiColors.InkSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("例如：出借 覃云", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (query.isNotBlank()) onSearch(query) }) {
                Text("搜尋", color = MujiColors.MujiRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = MujiColors.InkSecondary)
            }
        }
    )
}

@Composable
private fun StorageLocationDialog(
    config: StorageConfig,
    onDismiss: () -> Unit,
    onSelectMode: (StorageMode) -> Unit,
    onToggleAutoFolder: (Boolean) -> Unit,
    onPickCustomFolder: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MujiColors.CardBg,
        title = { Text("設定 MP3 下載位置", color = MujiColors.InkPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StorageOptionRow(
                    title = "App 專屬資料夾（推薦）",
                    subtitle = "Android/data/.../MujiMp3App，不干擾手機其他資料夾",
                    selected = config.mode == StorageMode.APP_PRIVATE,
                    onClick = { onSelectMode(StorageMode.APP_PRIVATE) }
                )
                StorageOptionRow(
                    title = "手機音樂資料夾（自動建同名資料夾）",
                    subtitle = "建立並存於 Music/MujiMp3App，其他播放器也能掃描",
                    selected = config.mode == StorageMode.PUBLIC_MUSIC,
                    onClick = { onSelectMode(StorageMode.PUBLIC_MUSIC) }
                )
                StorageOptionRow(
                    title = "自訂手機資料夾",
                    subtitle = if (config.customTreeUri != null) config.displayPath else "點擊下方按鈕選擇資料夾",
                    selected = config.mode == StorageMode.CUSTOM_TREE,
                    onClick = onPickCustomFolder
                )

                HorizontalDivider(color = MujiColors.Hairline, thickness = 1.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "自建「MujiMp3App」子資料夾",
                            color = MujiColors.InkPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "在自訂路徑內自動建立同名資料夾，避免檔案散落",
                            color = MujiColors.InkMuted,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = config.autoCreateAppFolder,
                        onCheckedChange = onToggleAutoFolder,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MujiColors.MujiRed
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onPickCustomFolder) {
                Text("選擇資料夾…", color = MujiColors.MujiRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("關閉", color = MujiColors.InkSecondary)
            }
        }
    )
}

@Composable
private fun StorageOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (selected) MujiColors.MujiRed else MujiColors.Hairline,
                RoundedCornerShape(2.dp)
            )
            .background(if (selected) MujiColors.PaperBg else MujiColors.CardBg, RoundedCornerShape(2.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = MujiColors.MujiRed)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MujiColors.InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = MujiColors.InkMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SeekableWaveformBar(
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val barCount = 40
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val latestDuration by rememberUpdatedState(durationMs)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (latestDuration > 0L && size.width > 0) {
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek((frac * latestDuration).toLong())
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (latestDuration > 0L && size.width > 0) {
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek((frac * latestDuration).toLong())
                    }
                }
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until barCount) {
            val barFrac = i.toFloat() / (barCount - 1).toFloat()
            val played = barFrac <= progress
            val baseProfile = 0.28f + 0.52f * kotlin.math.abs(sin(i * 0.72f + 0.4f))
            val ripple = if (isPlaying) {
                0.82f + 0.28f * sin(phase + i * 0.45f)
            } else {
                1f
            }
            val heightFactor = (baseProfile * ripple).coerceIn(0.18f, 1f)
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((30f * heightFactor).dp)
                    .background(
                        color = if (played) MujiColors.MujiRed else MujiColors.StrongBorder.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(1.5.dp)
                    )
            )
        }
    }
}

private fun splitTitleAndTag(raw: String): Pair<String?, String> {
    val allGuillemets = Regex("""《([^》]+)》""").findAll(raw)
        .map { it.groupValues[1].replace("#", "").trim() }
        .filter { it.isNotBlank() }
        .toList()

    val squareTag = Regex("""【([^】]+)】""").find(raw)?.groupValues?.getOrNull(1)
        ?.replace("#", "")?.trim()

    if (allGuillemets.size >= 2) {
        return allGuillemets.first() to allGuillemets.last()
    }
    if (allGuillemets.size == 1) {
        val song = allGuillemets.first()
        val tag = squareTag ?: raw.substringBefore("《")
            .replace(Regex("""#\S+"""), "")
            .trim()
            .takeIf { it.length in 2..18 }
        return tag to song
    }
    if (squareTag != null) {
        val cleaned = raw.replace(Regex("""【[^】]+】"""), "")
            .replace(Regex("""#\S+"""), "")
            .trim()
            .ifBlank { raw }
        return squareTag to cleaned
    }
    return null to raw
}

@Composable
private fun AmbientMixerDialog(
    currentType: AmbientType,
    volume: Float,
    onSelectType: (AmbientType) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MujiColors.CardBg,
        title = { Text("無印環境白噪音混音", color = MujiColors.InkPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "可單獨開啟，或與 MP3 歌曲同時混播。",
                    color = MujiColors.InkSecondary,
                    fontSize = 12.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                ) {
                    AmbientType.entries.forEachIndexed { idx, type ->
                        val active = currentType == type
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (active) MujiColors.CardBg else MujiColors.PaperBg)
                                .clickable { onSelectType(type) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = type.label,
                                color = if (active) MujiColors.MujiRed else MujiColors.InkSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                            )
                        }
                        if (idx < AmbientType.entries.size - 1) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(38.dp)
                                    .background(MujiColors.Hairline)
                            )
                        }
                    }
                }
                if (currentType != AmbientType.NONE) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "環境音音量：${(volume * 100).toInt()}%",
                        color = MujiColors.InkSecondary,
                        fontSize = 12.sp
                    )
                    Slider(
                        value = volume,
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = MujiColors.MujiRed,
                            activeTrackColor = MujiColors.MujiRed,
                            inactiveTrackColor = MujiColors.Hairline
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = MujiColors.MujiRed)
            }
        }
    )
}

@Composable
private fun PreviewSkeletonCard() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "sk_alpha"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MujiColors.PaperBg, RoundedCornerShape(2.dp))
            .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 92.dp, height = 52.dp)
                .background(MujiColors.Hairline.copy(alpha = alpha), RoundedCornerShape(2.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(14.dp)
                    .background(MujiColors.Hairline.copy(alpha = alpha), RoundedCornerShape(2.dp))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(11.dp)
                    .background(MujiColors.Hairline.copy(alpha = alpha), RoundedCornerShape(2.dp))
            )
        }
    }
}

private fun formatSeconds(seconds: Long): String {
    if (seconds <= 0) return "00:00"
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) {
        "%d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

private fun formatMillis(ms: Long): String = formatSeconds(ms / 1000L)

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return "%.1f MB".format(mb)
}
