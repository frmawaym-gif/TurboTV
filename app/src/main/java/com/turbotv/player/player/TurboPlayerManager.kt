package com.turbotv.player.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.turbotv.player.data.model.BufferProfile
import com.turbotv.player.data.model.MediaKind
import com.turbotv.player.data.model.PlaybackRequest
import com.turbotv.player.data.model.TrackOption
import com.turbotv.player.data.prefs.PlayerSettings
import com.turbotv.player.translation.LiveAudioCaptureProcessor
import com.turbotv.player.translation.LocalLiveTranslationEngine
import com.turbotv.player.translation.SpeechModelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class PlayerUiState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isReconnecting: Boolean = false,
    val reconnectAttempt: Int = 0,
    val errorBrief: String? = null,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val embeddedCaption: String = "",
    val hasEmbeddedSubtitleSelected: Boolean = false,
    val videoTracks: List<TrackOption> = emptyList(),
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val sleepRemainingSeconds: Int = 0,
    val seriesEndedTrigger: Boolean = false,
    val currentRequest: PlaybackRequest? = null
)

@OptIn(UnstableApi::class)
class TurboPlayerManager(
    private val context: Context,
    modelManager: SpeechModelManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val audioTap = LiveAudioCaptureProcessor()
    val translationEngine = LocalLiveTranslationEngine(audioTap, modelManager)

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    private val trackSelector = DefaultTrackSelector(context)
    private var activeSettings: PlayerSettings = PlayerSettings()

    private var _exoPlayer: ExoPlayer? = null
    val exoPlayer: ExoPlayer
        get() = _exoPlayer ?: buildPlayer(activeSettings).also { _exoPlayer = it }

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var reconnectJob: Job? = null
    private var watchdogJob: Job? = null
    private var progressJob: Job? = null
    private var sleepJob: Job? = null

    private var userPaused = false
    private var currentRequest: PlaybackRequest? = null
    private var lastObservedPosition = -1L
    private var lastObservedFrames = -1
    private var stallSeconds = 0
    private var networkCallbackRegistered = false
    private var onProgressTick: ((PlaybackRequest, Long, Long) -> Unit)? = null

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scope.launch {
                val req = currentRequest ?: return@launch
                if (!userPaused && activeSettings.autoReconnect &&
                    (_state.value.isReconnecting || _state.value.isBuffering || !exoPlayer.isPlaying)
                ) {
                    // Network returned — reconnect immediately!
                    performReconnect(req, immediate = true)
                }
            }
        }
    }

    private fun buildPlayer(settings: PlayerSettings): ExoPlayer {
        val profile = if (settings.lowNetMode) BufferProfile.LOW_NET else settings.bufferProfile
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                profile.minBufferMs,
                profile.maxBufferMs,
                profile.bufferForPlaybackMs,
                profile.bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(audioTap))
                    .build()
            }
        }.apply {
            setExtensionRendererMode(
                if (settings.hwDecoder) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            )
            setEnableDecoderFallback(true)
        }

        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("TurboTV/1.0 (Android IPTV)")

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        applyLowNetConstraints(settings.lowNetMode)

        return ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                addListener(playerListener)
                playWhenReady = true
            }
    }

    private fun applyLowNetConstraints(lowNet: Boolean) {
        val builder = trackSelector.buildUponParameters()
        if (lowNet) {
            // Cap gently at 720p / ~1.8 Mbps for rock-solid playback on slow mobile data
            builder
                .setMaxVideoSize(1280, 720)
                .setMaxVideoBitrate(1_800_000)
                .setForceLowestBitrate(false)
        } else {
            builder
                .clearVideoSizeConstraints()
                .setMaxVideoBitrate(Int.MAX_VALUE)
        }
        trackSelector.parameters = builder.build()
    }

    fun applySettings(settings: PlayerSettings) {
        val needsRebuild =
            settings.bufferProfile != activeSettings.bufferProfile ||
                settings.hwDecoder != activeSettings.hwDecoder

        activeSettings = settings
        applyLowNetConstraints(settings.lowNetMode)

        translationEngine.updateConfig(
            enabled = settings.liveTranslationEnabled,
            mode = settings.subtitleMode,
            dialect = settings.arabicDialect,
            modelId = settings.selectedSpeechModelId,
            hasActiveEmbeddedSubtitle = _state.value.hasEmbeddedSubtitleSelected
        )

        if (needsRebuild && _exoPlayer != null) {
            val req = currentRequest
            val pos = _exoPlayer?.currentPosition ?: 0L
            releasePlayerOnly()
            _exoPlayer = buildPlayer(settings)
            if (req != null) {
                play(req.copy(resumePositionMs = if (req.kind == MediaKind.LIVE) 0L else pos))
            }
        }
    }

    fun setProgressCallback(callback: (PlaybackRequest, Long, Long) -> Unit) {
        onProgressTick = callback
    }

    fun play(request: PlaybackRequest) {
        registerNetworkCallbackOnce()
        currentRequest = request
        userPaused = false
        stallSeconds = 0
        lastObservedPosition = -1L
        lastObservedFrames = -1
        reconnectJob?.cancel()

        _state.value = _state.value.copy(
            currentRequest = request,
            isBuffering = true,
            isReconnecting = false,
            reconnectAttempt = 0,
            errorBrief = null,
            seriesEndedTrigger = false,
            embeddedCaption = ""
        )

        val player = exoPlayer
        player.stop()
        val mediaItem = MediaItem.Builder()
            .setUri(request.streamUrl)
            .setMediaId(request.streamId)
            .build()
        player.setMediaItem(mediaItem)
        player.prepare()
        if (request.kind != MediaKind.LIVE && request.resumePositionMs > 5_000L) {
            player.seekTo(request.resumePositionMs)
        }
        player.playWhenReady = true

        startWatchdog()
        startProgressTicker()
        updateTranslationConfig()
    }

    fun togglePlayPause() {
        val p = exoPlayer
        if (p.isPlaying) {
            userPaused = true
            p.pause()
        } else {
            userPaused = false
            p.play()
        }
    }

    fun seekTo(ms: Long) {
        exoPlayer.seekTo(ms.coerceAtLeast(0L))
    }

    fun seekBy(deltaMs: Long) {
        val p = exoPlayer
        val target = (p.currentPosition + deltaMs).coerceIn(0L, p.duration.coerceAtLeast(0L))
        p.seekTo(target)
    }

    fun stop() {
        userPaused = true
        reconnectJob?.cancel()
        watchdogJob?.cancel()
        progressJob?.cancel()
        translationEngine.stop()
        _exoPlayer?.stop()
        _state.value = _state.value.copy(
            isPlaying = false,
            isBuffering = false,
            isReconnecting = false,
            reconnectAttempt = 0
        )
    }

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _state.value = _state.value.copy(sleepRemainingSeconds = 0)
            return
        }
        var remaining = minutes * 60
        _state.value = _state.value.copy(sleepRemainingSeconds = remaining)
        sleepJob = scope.launch {
            while (isActive && remaining > 0) {
                delay(1_000L)
                remaining--
                _state.value = _state.value.copy(sleepRemainingSeconds = remaining)
            }
            if (remaining <= 0) {
                stop()
            }
        }
    }

    fun selectTrack(trackType: Int, option: TrackOption) {
        val player = exoPlayer
        val builder = trackSelector.buildUponParameters()
        if (option.isAuto) {
            builder.clearOverridesOfType(trackType)
            if (trackType == C.TRACK_TYPE_TEXT) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            }
        } else {
            val groups = player.currentTracks.groups
            val group = groups.getOrNull(option.groupIndex) ?: return
            builder.setTrackTypeDisabled(trackType, false)
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        trackSelector.parameters = builder.build()
        refreshTracks(player.currentTracks)
    }

    fun consumeSeriesEnded() {
        _state.value = _state.value.copy(seriesEndedTrigger = false)
    }

    private fun performReconnect(req: PlaybackRequest, immediate: Boolean = false) {
        if (!activeSettings.autoReconnect || userPaused) return
        if (reconnectJob?.isActive == true && !immediate) return
        reconnectJob?.cancel()

        reconnectJob = scope.launch {
            var attempt = _state.value.reconnectAttempt
            while (isActive && !userPaused && currentRequest?.streamUrl == req.streamUrl) {
                attempt++
                val delayMs = if (immediate && attempt == 1) {
                    200L
                } else {
                    when {
                        attempt <= 2 -> 800L
                        attempt <= 5 -> 1_600L
                        else -> 3_000L
                    }
                }
                _state.value = _state.value.copy(
                    isReconnecting = true,
                    reconnectAttempt = attempt,
                    errorBrief = null
                )
                delay(delayMs)
                if (userPaused || currentRequest?.streamUrl != req.streamUrl) break

                try {
                    val p = exoPlayer
                    val resumeMs = if (req.kind == MediaKind.LIVE) 0L else p.currentPosition
                    val item = MediaItem.Builder()
                        .setUri(req.streamUrl)
                        .setMediaId(req.streamId)
                        .build()
                    p.setMediaItem(item)
                    p.prepare()
                    if (resumeMs > 3_000L) p.seekTo(resumeMs)
                    p.playWhenReady = true

                    // Wait to see if playback recovered
                    delay(6_000L)
                    if (p.isPlaying && p.playbackState == Player.STATE_READY) {
                        _state.value = _state.value.copy(isReconnecting = false, reconnectAttempt = 0)
                        break
                    }
                } catch (_: Exception) {
                    // Keep retrying endlessly until channel comes back
                }
            }
        }
    }

    /**
     * Frame-freeze & stall watchdog:
     * Detects frozen live video (position/frames stop advancing for >6s) and triggers instant auto-reconnect.
     */
    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (isActive) {
                delay(1_500L)
                val req = currentRequest ?: continue
                val p = _exoPlayer ?: continue
                if (userPaused || !activeSettings.autoReconnect) {
                    stallSeconds = 0
                    continue
                }

                val pos = p.currentPosition
                val renderedFrames = p.videoDecoderCounters?.renderedOutputBufferCount ?: -1
                val stuckPosition = pos == lastObservedPosition && renderedFrames == lastObservedFrames
                val expectingPlayback = p.playWhenReady && (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING)

                if (expectingPlayback && stuckPosition && (req.kind == MediaKind.LIVE || p.playbackState == Player.STATE_BUFFERING)) {
                    stallSeconds += 1
                    val threshold = if (activeSettings.lowNetMode) 8 else 5
                    if (stallSeconds >= threshold) {
                        stallSeconds = 0
                        performReconnect(req)
                    }
                } else {
                    stallSeconds = 0
                }
                lastObservedPosition = pos
                lastObservedFrames = renderedFrames
            }
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                val p = _exoPlayer ?: continue
                val pos = p.currentPosition.coerceAtLeast(0L)
                val dur = p.duration.coerceAtLeast(0L)
                _state.value = _state.value.copy(
                    currentPositionMs = pos,
                    durationMs = dur,
                    isPlaying = p.isPlaying
                )
                val req = currentRequest
                if (req != null && p.isPlaying && pos > 5_000L && (pos / 1_000L) % 5L == 0L) {
                    onProgressTick?.invoke(req, pos, dur)
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val req = currentRequest ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _state.value = _state.value.copy(isBuffering = true)
                }
                Player.STATE_READY -> {
                    stallSeconds = 0
                    reconnectJob?.cancel()
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        isReconnecting = false,
                        reconnectAttempt = 0,
                        errorBrief = null
                    )
                }
                Player.STATE_ENDED -> {
                    if (req.kind == MediaKind.LIVE) {
                        // Live broadcast ended unexpectedly -> keep trying to bring channel back!
                        performReconnect(req)
                    } else if (req.kind == MediaKind.SERIES && activeSettings.autoPlayNextEpisode) {
                        _state.value = _state.value.copy(seriesEndedTrigger = true, isPlaying = false)
                    } else {
                        _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
                    }
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying)
            if (isPlaying) {
                _state.value = _state.value.copy(isReconnecting = false, reconnectAttempt = 0)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val req = currentRequest ?: return
            if (activeSettings.autoReconnect && !userPaused) {
                performReconnect(req)
            } else {
                _state.value = _state.value.copy(
                    isBuffering = false,
                    errorBrief = "تعذر تشغيل القناة — تحقق من الاتصال أو السيرفر"
                )
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshTracks(tracks)
        }

        override fun onCues(cueGroup: CueGroup) {
            val text = cueGroup.cues.mapNotNull { it.text?.toString()?.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
            _state.value = _state.value.copy(embeddedCaption = text)
        }
    }

    private fun refreshTracks(tracks: Tracks) {
        val videoList = mutableListOf(
            TrackOption(id = "v_auto", groupIndex = -1, trackIndex = -1, label = "تلقائي (الأفضل)", isAuto = true)
        )
        val audioList = mutableListOf(
            TrackOption(id = "a_auto", groupIndex = -1, trackIndex = -1, label = "تلقائي", isAuto = true)
        )
        val subList = mutableListOf(
            TrackOption(id = "s_off", groupIndex = -1, trackIndex = -1, label = "إيقاف الترجمة المدمجة", isAuto = true)
        )

        var anyVideoSelected = false
        var anyAudioSelected = false
        var anySubSelected = false

        tracks.groups.forEachIndexed { gIdx, group ->
            val type = group.type
            for (tIdx in 0 until group.length) {
                if (!group.isTrackSupported(tIdx)) continue
                val fmt = group.getTrackFormat(tIdx)
                val selected = group.isTrackSelected(tIdx)
                when (type) {
                    C.TRACK_TYPE_VIDEO -> {
                        if (selected) anyVideoSelected = true
                        val h = fmt.height
                        val br = if (fmt.bitrate > 0) "${fmt.bitrate / 1000} kbps" else ""
                        val label = if (h > 0) "${h}p" else "جودة ${tIdx + 1}"
                        videoList.add(TrackOption("v_${gIdx}_$tIdx", gIdx, tIdx, label, br, selected))
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        if (selected) anyAudioSelected = true
                        val lang = fmt.language?.uppercase() ?: "مسار"
                        val ch = if (fmt.channelCount > 0) "${fmt.channelCount}ch" else ""
                        audioList.add(TrackOption("a_${gIdx}_$tIdx", gIdx, tIdx, fmt.label ?: lang, ch, selected))
                    }
                    C.TRACK_TYPE_TEXT -> {
                        if (selected) anySubSelected = true
                        val lang = fmt.language?.uppercase() ?: "ترجمة"
                        subList.add(TrackOption("s_${gIdx}_$tIdx", gIdx, tIdx, fmt.label ?: lang, "", selected))
                    }
                }
            }
        }

        if (!anyVideoSelected) videoList[0] = videoList[0].copy(isSelected = true)
        if (!anyAudioSelected) audioList[0] = audioList[0].copy(isSelected = true)
        if (!anySubSelected) subList[0] = subList[0].copy(isSelected = true)

        _state.value = _state.value.copy(
            videoTracks = videoList,
            audioTracks = audioList,
            subtitleTracks = subList,
            hasEmbeddedSubtitleSelected = anySubSelected
        )
        updateTranslationConfig()
    }

    private fun updateTranslationConfig() {
        translationEngine.updateConfig(
            enabled = activeSettings.liveTranslationEnabled,
            mode = activeSettings.subtitleMode,
            dialect = activeSettings.arabicDialect,
            modelId = activeSettings.selectedSpeechModelId,
            hasActiveEmbeddedSubtitle = _state.value.hasEmbeddedSubtitleSelected
        )
    }

    private fun registerNetworkCallbackOnce() {
        if (networkCallbackRegistered) return
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(req, networkCallback)
            networkCallbackRegistered = true
        }
    }

    private fun releasePlayerOnly() {
        _exoPlayer?.removeListener(playerListener)
        _exoPlayer?.release()
        _exoPlayer = null
    }

    fun release() {
        reconnectJob?.cancel()
        watchdogJob?.cancel()
        progressJob?.cancel()
        sleepJob?.cancel()
        if (networkCallbackRegistered) {
            runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
        translationEngine.release()
        releasePlayerOnly()
    }
}
