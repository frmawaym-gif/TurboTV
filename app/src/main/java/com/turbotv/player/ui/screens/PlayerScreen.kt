package com.turbotv.player.ui.screens

import android.content.res.Configuration
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.turbotv.player.data.db.ChannelEntity
import com.turbotv.player.data.db.EpgProgramEntity
import com.turbotv.player.data.db.SeriesEpisodeEntity
import com.turbotv.player.data.model.MediaKind
import com.turbotv.player.data.model.TrackOption
import com.turbotv.player.data.model.VideoScaleMode
import com.turbotv.player.data.prefs.PlayerSettings
import com.turbotv.player.player.PlayerUiState
import com.turbotv.player.ui.components.ActiveOptionChip
import com.turbotv.player.ui.components.ChannelLogo
import com.turbotv.player.ui.components.TvFocusableCard
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    exoPlayer: ExoPlayer,
    playerState: PlayerUiState,
    settings: PlayerSettings,
    liveTranslationCaption: String,
    channelList: List<ChannelEntity>,
    epgMap: Map<String, List<EpgProgramEntity>>,
    isInPipMode: Boolean,
    isTvDevice: Boolean,
    numericOsd: String,
    nextEpisode: SeriesEpisodeEntity?,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevChannel: () -> Unit,
    onNextChannel: () -> Unit,
    onSelectChannel: (ChannelEntity) -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleScaleMode: () -> Unit,
    onSelectTrack: (Int, TrackOption) -> Unit,
    onToggleCaptions: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onEnterPip: () -> Unit,
    onPlayNextEpisode: () -> Unit,
    onDismissNextEpisode: () -> Unit
) {
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE || isTvDevice

    var showControls by remember { mutableStateOf(false) }
    var showChannelDrawer by remember { mutableStateOf(false) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    // Auto-hide controls after 4.5s in landscape/TV
    LaunchedEffect(showControls, isLandscape) {
        if (showControls && isLandscape && !showChannelDrawer) {
            delay(4_500L)
            showControls = false
        }
    }

    // Next episode auto-play countdown
    var countdownSec by remember { mutableIntStateOf(6) }
    LaunchedEffect(playerState.seriesEndedTrigger) {
        if (playerState.seriesEndedTrigger && nextEpisode != null) {
            countdownSec = 6
            while (countdownSec > 0) {
                delay(1_000L)
                countdownSec--
            }
            onPlayNextEpisode()
        }
    }

    // PiP mode: render VIDEO ONLY — zero controls, zero lists, zero overlays!
    if (isInPipMode) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            VideoSurface(
                exoPlayer = exoPlayer,
                scaleMode = VideoScaleMode.FIT,
                isLandscape = true,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val activeCaptionText = when {
        playerState.embeddedCaption.isNotBlank() -> playerState.embeddedCaption
        settings.liveTranslationEnabled && liveTranslationCaption.isNotBlank() -> liveTranslationCaption
        else -> ""
    }

    val palette = LocalTurboPalette.current
    val req = playerState.currentRequest
    val epgKey = req?.epgChannelId?.ifBlank { req.streamId }.orEmpty()
    val nowNext = epgMap[epgKey].orEmpty()

    if (isLandscape) {
        // Landscape / Android TV: Fullscreen video automatically + overlay drawer on button click
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { showControls = !showControls }
        ) {
            VideoSurface(
                exoPlayer = exoPlayer,
                scaleMode = settings.videoScaleMode,
                isLandscape = true,
                modifier = Modifier.fillMaxSize()
            )

            // Compact transparent caption bar at bottom — does not block the picture
            if (activeCaptionText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp, vertical = if (showControls) 84.dp else 14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.34f))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = activeCaptionText,
                        color = Color.White,
                        fontSize = settings.captionFontSizeSp.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }
            }

            // Tiny corner reconnecting pill (silent, non-blocking)
            if (playerState.isReconnecting) {
                ReconnectingPill(
                    attempt = playerState.reconnectAttempt,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                )
            } else if (playerState.isBuffering) {
                CircularProgressIndicator(
                    color = TurboColors.ActiveBlueLight,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(40.dp)
                )
            }

            // Remote numeric channel OSD (e.g. "125")
            if (numericOsd.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(22.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(numericOsd, color = TurboColors.ActiveBlueLight, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Controls overlay
            AnimatedVisibility(visible = showControls, enter = fadeIn(), exit = fadeOut()) {
                PlayerOverlayControls(
                    title = req?.title.orEmpty(),
                    epgNow = nowNext.firstOrNull()?.title,
                    epgNext = nowNext.getOrNull(1)?.title,
                    isLive = req?.kind == MediaKind.LIVE,
                    isPlaying = playerState.isPlaying,
                    currentMs = playerState.currentPositionMs,
                    durationMs = playerState.durationMs,
                    scaleMode = settings.videoScaleMode,
                    sleepSeconds = playerState.sleepRemainingSeconds,
                    captionsEnabled = settings.liveTranslationEnabled,
                    onBack = onBack,
                    onTogglePlayPause = onTogglePlayPause,
                    onPrev = onPrevChannel,
                    onNext = onNextChannel,
                    onSeekTo = onSeekTo,
                    onToggleList = { showChannelDrawer = !showChannelDrawer },
                    onCycleScale = onCycleScaleMode,
                    onOpenTracks = { showTracksDialog = true },
                    onToggleCaptions = onToggleCaptions,
                    onOpenSleep = { showSleepDialog = true },
                    onEnterPip = onEnterPip
                )
            }

            // Overlay channel list drawer on landscape/TV
            if (showChannelDrawer && channelList.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(310.dp)
                        .align(Alignment.CenterStart)
                        .background(palette.surface.copy(alpha = 0.94f))
                        .padding(10.dp)
                ) {
                    CenteredChannelList(
                        channels = channelList,
                        currentStreamId = req?.streamId.orEmpty(),
                        epgMap = epgMap,
                        onSelect = {
                            onSelectChannel(it)
                            showChannelDrawer = false
                        }
                    )
                }
            }

            // Next episode countdown card for Series
            if (playerState.seriesEndedTrigger && nextEpisode != null) {
                NextEpisodeBanner(
                    episode = nextEpisode,
                    secondsLeft = countdownSec,
                    onPlayNow = onPlayNextEpisode,
                    onCancel = onDismissNextEpisode,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(20.dp)
                )
            }
        }
    } else {
        // Portrait Mode (Phone): Video on top + Channel list directly below AUTO-CENTERED on the active channel
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showControls = !showControls }
            ) {
                VideoSurface(
                    exoPlayer = exoPlayer,
                    scaleMode = settings.videoScaleMode,
                    isLandscape = false,
                    modifier = Modifier.fillMaxSize()
                )

                if (activeCaptionText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.34f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = activeCaptionText,
                            color = Color.White,
                            fontSize = (settings.captionFontSizeSp - 2f).coerceAtLeast(11f).sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }

                if (playerState.isReconnecting) {
                    ReconnectingPill(
                        attempt = playerState.reconnectAttempt,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    )
                } else if (playerState.isBuffering) {
                    CircularProgressIndicator(
                        color = TurboColors.ActiveBlueLight,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(32.dp)
                    )
                }

                if (showControls) {
                    PlayerOverlayControls(
                        title = req?.title.orEmpty(),
                        epgNow = null,
                        epgNext = null,
                        isLive = req?.kind == MediaKind.LIVE,
                        isPlaying = playerState.isPlaying,
                        currentMs = playerState.currentPositionMs,
                        durationMs = playerState.durationMs,
                        scaleMode = settings.videoScaleMode,
                        sleepSeconds = playerState.sleepRemainingSeconds,
                        captionsEnabled = settings.liveTranslationEnabled,
                        onBack = onBack,
                        onTogglePlayPause = onTogglePlayPause,
                        onPrev = onPrevChannel,
                        onNext = onNextChannel,
                        onSeekTo = onSeekTo,
                        onToggleList = null,
                        onCycleScale = onCycleScaleMode,
                        onOpenTracks = { showTracksDialog = true },
                        onToggleCaptions = onToggleCaptions,
                        onOpenSleep = { showSleepDialog = true },
                        onEnterPip = onEnterPip
                    )
                }
            }

            // Compact bar with Prev / Next / Scale / Tracks / PiP / EPG
            Surface(color = palette.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                req?.title.orEmpty(),
                                color = TurboColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            nowNext.firstOrNull()?.title?.let { now ->
                                Text("الآن: $now", color = palette.accent, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row {
                            IconButton(onClick = onPrevChannel) {
                                Icon(Icons.Rounded.SkipPrevious, "السابقة", tint = TurboColors.TextPrimary)
                            }
                            IconButton(onClick = onNextChannel) {
                                Icon(Icons.Rounded.SkipNext, "التالية", tint = TurboColors.TextPrimary)
                            }
                            IconButton(onClick = { showTracksDialog = true }) {
                                Icon(Icons.Rounded.Tune, "الجودة والصوت", tint = TurboColors.TextPrimary)
                            }
                            IconButton(onClick = onEnterPip) {
                                Icon(Icons.Rounded.PictureInPictureAlt, "صورة داخل صورة", tint = palette.accent)
                            }
                        }
                    }
                }
            }

            // Channel list directly below the video, AUTO-CENTERED on currently playing channel
            if (channelList.isNotEmpty()) {
                CenteredChannelList(
                    channels = channelList,
                    currentStreamId = req?.streamId.orEmpty(),
                    epgMap = epgMap,
                    onSelect = onSelectChannel,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("قائمة القنوات غير متاحة لهذا العنصر", color = TurboColors.TextSecondary, fontSize = 13.sp)
                }
            }
        }
    }

    if (showTracksDialog) {
        TracksPickerDialog(
            videoTracks = playerState.videoTracks,
            audioTracks = playerState.audioTracks,
            subtitleTracks = playerState.subtitleTracks,
            onSelectVideo = { onSelectTrack(C.TRACK_TYPE_VIDEO, it) },
            onSelectAudio = { onSelectTrack(C.TRACK_TYPE_AUDIO, it) },
            onSelectSub = { onSelectTrack(C.TRACK_TYPE_TEXT, it) },
            onDismiss = { showTracksDialog = false }
        )
    }

    if (showSleepDialog) {
        Dialog(onDismissRequest = { showSleepDialog = false }) {
            Surface(shape = RoundedCornerShape(16.dp), color = palette.surface, border = BorderStroke(1.dp, TurboColors.BorderSubtle)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مؤقت النوم التلقائي", color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    listOf(0 to "إيقاف المؤقت", 15 to "15 دقيقة", 30 to "30 دقيقة", 60 to "ساعة", 90 to "ساعة ونصف").forEach { (m, label) ->
                        ActiveOptionChip(
                            label = label,
                            selected = settings.sleepTimerMinutes == m,
                            onClick = {
                                onSetSleepTimer(m)
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoSurface(
    exoPlayer: ExoPlayer,
    scaleMode: VideoScaleMode,
    isLandscape: Boolean,
    modifier: Modifier = Modifier
) {
    val resizeMode = when (scaleMode) {
        VideoScaleMode.FILL_LANDSCAPE -> if (isLandscape) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoScaleMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoScaleMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                player = exoPlayer
                this.resizeMode = resizeMode
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { view ->
            view.player = exoPlayer
            view.resizeMode = resizeMode
        },
        modifier = modifier
    )
}

@Composable
private fun CenteredChannelList(
    channels: List<ChannelEntity>,
    currentStreamId: String,
    epgMap: Map<String, List<EpgProgramEntity>>,
    onSelect: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val activeIdx = remember(channels, currentStreamId) {
        channels.indexOfFirst { it.streamId == currentStreamId }
    }

    // Auto-scroll so currently playing channel sits centered in the viewport
    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0) {
            val offset = (activeIdx - 2).coerceAtLeast(0)
            listState.scrollToItem(offset)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 14.dp)
    ) {
        itemsIndexed(channels, key = { _, ch -> ch.id }) { _, ch ->
            val selected = ch.streamId == currentStreamId
            val epgKey = ch.epgChannelId.ifBlank { ch.streamId }
            val nowTitle = epgMap[epgKey]?.firstOrNull()?.title
            TvFocusableCard(
                onClick = { onSelect(ch) },
                selected = selected,
                cornerRadius = 10.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${ch.streamNumber}",
                        color = if (selected) TurboColors.ActiveBlueLight else TurboColors.TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.width(34.dp)
                    )
                    ChannelLogo(ch.logoUrl, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            ch.name,
                            color = TurboColors.TextPrimary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!nowTitle.isNullOrBlank()) {
                            Text(nowTitle, color = TurboColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerOverlayControls(
    title: String,
    epgNow: String?,
    epgNext: String?,
    isLive: Boolean,
    isPlaying: Boolean,
    currentMs: Long,
    durationMs: Long,
    scaleMode: VideoScaleMode,
    sleepSeconds: Int,
    captionsEnabled: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleList: (() -> Unit)?,
    onCycleScale: () -> Unit,
    onOpenTracks: () -> Unit,
    onToggleCaptions: () -> Unit,
    onOpenSleep: () -> Unit,
    onEnterPip: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent, Color.Black.copy(alpha = 0.78f))
                )
            )
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!epgNow.isNullOrBlank()) {
                    Text(
                        "الآن: $epgNow" + if (!epgNext.isNullOrBlank()) "  |  القادم: $epgNext" else "",
                        color = TurboColors.ActiveBlueLight,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onToggleList != null) {
                IconButton(onClick = onToggleList) {
                    Icon(Icons.AutoMirrored.Rounded.List, "قائمة القنوات", tint = Color.White)
                }
            }
            IconButton(onClick = onToggleCaptions) {
                Icon(
                    Icons.Rounded.ClosedCaption,
                    "الترجمة الفورية",
                    tint = if (captionsEnabled) TurboColors.ActiveBlueLight else Color.White.copy(alpha = 0.7f)
                )
            }
            IconButton(onClick = onCycleScale) {
                Icon(Icons.Rounded.AspectRatio, scaleMode.labelAr, tint = Color.White)
            }
            IconButton(onClick = onOpenTracks) {
                Icon(Icons.Rounded.Tune, "الجودة والصوت", tint = Color.White)
            }
            IconButton(onClick = onOpenSleep) {
                Icon(
                    Icons.Rounded.Bedtime,
                    "مؤقت النوم",
                    tint = if (sleepSeconds > 0) TurboColors.WarningAmber else Color.White
                )
            }
            IconButton(onClick = onEnterPip) {
                Icon(Icons.Rounded.PictureInPictureAlt, "PiP", tint = Color.White)
            }
        }

        // Center Prev / Play / Next
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPrev,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
            ) {
                Icon(Icons.Rounded.SkipPrevious, "القناة السابقة", tint = Color.White, modifier = Modifier.size(28.dp))
            }
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(TurboColors.ActiveBlue)
            ) {
                Icon(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    "تشغيل / إيقاف",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
            ) {
                Icon(Icons.Rounded.SkipNext, "القناة التالية", tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }

        // Bottom seek bar for Movies & Series
        if (!isLive && durationMs > 0L) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(formatMs(currentMs), color = Color.White, fontSize = 11.sp)
                Slider(
                    value = (currentMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { frac -> onSeekTo((frac * durationMs).toLong()) },
                    colors = SliderDefaults.colors(
                        thumbColor = TurboColors.ActiveBlue,
                        activeTrackColor = TurboColors.ActiveBlue
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
                Text(formatMs(durationMs), color = Color.White, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ReconnectingPill(attempt: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(color = TurboColors.WarningAmber, strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(6.dp))
        Text("إعادة اتصال تلقائية (#$attempt)", color = TurboColors.WarningAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NextEpisodeBanner(
    episode: SeriesEpisodeEntity,
    secondsLeft: Int,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.width(260.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xE6101828),
        border = BorderStroke(1.dp, TurboColors.ActiveBlue)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("الحلقة التالية بعد $secondsLeft ث", color = TurboColors.ActiveBlueLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("م${episode.seasonNumber} ح${episode.episodeNumber} • ${episode.title}", color = Color.White, fontSize = 13.sp, maxLines = 1)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPlayNow, colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue), modifier = Modifier.weight(1f)) {
                    Text("شغّل الآن", fontSize = 12.sp)
                }
                TextButton(onClick = onCancel) {
                    Text("إلغاء", color = TurboColors.TextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun TracksPickerDialog(
    videoTracks: List<TrackOption>,
    audioTracks: List<TrackOption>,
    subtitleTracks: List<TrackOption>,
    onSelectVideo: (TrackOption) -> Unit,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSub: (TrackOption) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = LocalTurboPalette.current.surface,
            border = BorderStroke(1.dp, TurboColors.BorderSubtle)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item { Text("الجودة", color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold) }
                itemsIndexed(videoTracks) { _, t ->
                    ActiveOptionChip(
                        label = if (t.subLabel.isNotBlank()) "${t.label} • ${t.subLabel}" else t.label,
                        selected = t.isSelected,
                        onClick = { onSelectVideo(t) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("مسار الصوت", color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold)
                }
                itemsIndexed(audioTracks) { _, t ->
                    ActiveOptionChip(
                        label = if (t.subLabel.isNotBlank()) "${t.label} • ${t.subLabel}" else t.label,
                        selected = t.isSelected,
                        onClick = { onSelectAudio(t) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("الترجمة المدمجة في البث", color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold)
                }
                itemsIndexed(subtitleTracks) { _, t ->
                    ActiveOptionChip(
                        label = t.label,
                        selected = t.isSelected,
                        onClick = { onSelectSub(t) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                        Text("إغلاق", color = TurboColors.ActiveBlueLight, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
