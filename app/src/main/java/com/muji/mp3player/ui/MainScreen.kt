package com.muji.mp3player.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.muji.mp3player.model.AudioTrack
import com.muji.mp3player.ui.theme.MujiColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showFullPlayer by remember { mutableStateOf(false) }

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
            Spacer(modifier = Modifier.height(16.dp))
            MujiHeader(onUpdateEngine = { viewModel.updateEngine() })
            Spacer(modifier = Modifier.height(18.dp))

            MujiTabSwitcher(
                selectedTab = selectedTab,
                trackCount = state.tracks.size,
                onSelect = { selectedTab = it }
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (selectedTab == 0) {
                DownloadTab(
                    state = state,
                    onUrlChange = viewModel::updateUrl,
                    onFetchInfo = viewModel::fetchPreview,
                    onSelectQuality = viewModel::selectQuality,
                    onDownload = viewModel::downloadMp3
                )
            } else {
                LibraryTab(
                    tracks = state.tracks,
                    currentTrack = state.currentTrack,
                    isPlaying = state.isPlaying,
                    onPlay = viewModel::playTrack,
                    onDelete = viewModel::deleteTrack
                )
            }
        }
    }

    if (showFullPlayer && state.currentTrack != null) {
        ModalBottomSheet(
            onDismissRequest = { showFullPlayer = false },
            containerColor = MujiColors.PaperBg,
            dragHandle = null
        ) {
            FullPlayerSheet(
                track = state.currentTrack!!,
                isPlaying = state.isPlaying,
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode,
                onSeek = viewModel::seekTo,
                onTogglePlay = viewModel::togglePlayPause,
                onPrev = viewModel::skipPrevious,
                onNext = viewModel::skipNext,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeatMode,
                onClose = { showFullPlayer = false }
            )
        }
    }
}

@Composable
private fun MujiHeader(onUpdateEngine: () -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(MujiColors.MujiRed, RoundedCornerShape(2.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "音訊工具",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "NO. 02 / MOBILE",
                    color = MujiColors.InkMuted,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp
                )
            }
            TextButton(onClick = onUpdateEngine) {
                Text(
                    text = "更新引擎",
                    color = MujiColors.InkSecondary,
                    fontSize = 12.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "無印音訊播放器",
            color = MujiColors.InkPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.8.sp
        )
        Text(
            text = "手機直接擷取音訊，隨時離線聆聽。",
            color = MujiColors.InkSecondary,
            fontSize = 13.sp
        )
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
            label = "下載 MP3",
            selected = selectedTab == 0,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(0) }
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(44.dp)
                .background(MujiColors.Hairline)
        )
        TabCell(
            label = "音樂庫 ($trackCount)",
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
    onFetchInfo: () -> Unit,
    onSelectQuality: (String) -> Unit,
    onDownload: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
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

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row {
                        TextButton(onClick = {
                            clipboard.getText()?.text?.let {
                                onUrlChange(it.trim())
                                onFetchInfo()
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

                    OutlinedButton(
                        onClick = onFetchInfo,
                        enabled = !state.isFetchingInfo && !state.isDownloading,
                        shape = RoundedCornerShape(2.dp),
                        border = BorderStroke(1.dp, MujiColors.StrongBorder)
                    ) {
                        Text(
                            text = if (state.isFetchingInfo) "讀取中…" else "讀取資訊",
                            color = MujiColors.InkPrimary,
                            fontSize = 12.sp
                        )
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

                state.preview?.let { preview ->
                    Spacer(modifier = Modifier.height(16.dp))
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
                            contentDescription = preview.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 92.dp, height = 52.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MujiColors.Hairline)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preview.title,
                                color = MujiColors.InkPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MujiColors.Hairline, RoundedCornerShape(2.dp))
                ) {
                    listOf("128" to "輕巧", "192" to "標準", "320" to "高音質").forEachIndexed { idx, (q, sub) ->
                        val active = state.selectedQuality == q
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (active) Color.White else MujiColors.PaperBg)
                                .clickable(enabled = !state.isDownloading) { onSelectQuality(q) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$q kbps",
                                    color = if (active) MujiColors.MujiRed else MujiColors.InkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = sub,
                                    color = MujiColors.InkMuted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        if (idx < 2) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(48.dp)
                                    .background(MujiColors.Hairline)
                            )
                        }
                    }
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
}

@Composable
private fun LibraryTab(
    tracks: List<AudioTrack>,
    currentTrack: AudioTrack?,
    isPlaying: Boolean,
    onPlay: (AudioTrack) -> Unit,
    onDelete: (AudioTrack) -> Unit
) {
    if (tracks.isEmpty()) {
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
                    text = "音樂庫目前沒有檔案",
                    color = MujiColors.InkSecondary,
                    fontSize = 14.sp
                )
                Text(
                    text = "請先至「下載 MP3」分頁保存音樂",
                    color = MujiColors.InkMuted,
                    fontSize = 12.sp
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MujiColors.CardBg, RoundedCornerShape(4.dp))
            .border(1.dp, MujiColors.Hairline, RoundedCornerShape(4.dp))
    ) {
        items(tracks, key = { it.id }) { track ->
            val isCurrent = currentTrack?.id == track.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isCurrent) MujiColors.PaperBg else MujiColors.CardBg)
                    .clickable { onPlay(track) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .border(
                            1.dp,
                            if (isCurrent) MujiColors.MujiRed else MujiColors.Hairline,
                            RoundedCornerShape(2.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCurrent && isPlaying) {
                            Icons.Outlined.Pause
                        } else {
                            Icons.Outlined.PlayArrow
                        },
                        contentDescription = null,
                        tint = if (isCurrent) MujiColors.MujiRed else MujiColors.InkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = if (isCurrent) MujiColors.MujiRed else MujiColors.InkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${track.artist} · ${formatMillis(track.durationMs)} · ${formatMb(track.sizeBytes)}",
                        color = MujiColors.InkMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onDelete(track) }) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "刪除",
                        tint = MujiColors.InkMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(color = MujiColors.Hairline, thickness = 1.dp)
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
    Surface(
        color = MujiColors.CardBg,
        border = BorderStroke(1.dp, MujiColors.Hairline),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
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
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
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
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "NOW PLAYING",
                color = MujiColors.InkMuted,
                fontSize = 11.sp,
                letterSpacing = 1.5.sp
            )
            TextButton(onClick = onClose) {
                Text("收合", color = MujiColors.InkSecondary, fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .size(180.dp)
                .background(MujiColors.CardBg, RoundedCornerShape(4.dp))
                .border(1.dp, MujiColors.Hairline, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.MusicNote,
                contentDescription = null,
                tint = MujiColors.MujiRed,
                modifier = Modifier.size(56.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = track.title,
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
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(24.dp))
        val maxVal = durationMs.coerceAtLeast(1L).toFloat()
        Slider(
            value = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L)).toFloat(),
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..maxVal,
            colors = SliderDefaults.colors(
                thumbColor = MujiColors.MujiRed,
                activeTrackColor = MujiColors.MujiRed,
                inactiveTrackColor = MujiColors.Hairline
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatMillis(positionMs), color = MujiColors.InkMuted, fontSize = 11.sp)
            Text(formatMillis(durationMs), color = MujiColors.InkMuted, fontSize = 11.sp)
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Outlined.Shuffle,
                    contentDescription = "隨機播放",
                    tint = if (shuffleEnabled) MujiColors.MujiRed else MujiColors.InkMuted
                )
            }
            IconButton(onClick = onPrev) {
                Icon(
                    imageVector = Icons.Outlined.SkipPrevious,
                    contentDescription = "上一首",
                    tint = MujiColors.InkPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(MujiColors.MujiRed, RoundedCornerShape(4.dp))
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = "播放/暫停",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Outlined.SkipNext,
                    contentDescription = "下一首",
                    tint = MujiColors.InkPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }
            IconButton(onClick = onCycleRepeat) {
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
        Spacer(modifier = Modifier.height(12.dp))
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
