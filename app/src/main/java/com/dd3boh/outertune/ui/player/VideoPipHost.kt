/*
 * Copyright (C) 2026 SanfaLyra
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.player

import android.os.SystemClock
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import coil3.compose.AsyncImage
import com.dd3boh.outertune.constants.MiniPlayerHeight
import com.dd3boh.outertune.constants.NavigationBarHeight
import com.dd3boh.outertune.constants.PlayerVideoQualityKey
import com.dd3boh.outertune.constants.VideoQuality
import com.dd3boh.outertune.models.MediaMetadata
import com.dd3boh.outertune.playback.PlayerConnection
import com.dd3boh.outertune.utils.YTPlayerUtils
import com.dd3boh.outertune.ui.theme.SanfaCoolGray
import com.dd3boh.outertune.ui.theme.SanfaDarkSlate
import com.dd3boh.outertune.ui.theme.SanfaObsidian
import com.dd3boh.outertune.ui.theme.SanfaPureWhite
import com.dd3boh.outertune.utils.rememberEnumPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared coordinator for the single persistent video [ExoPlayer] across Full Player,
 * In-App Floating PiP, and Android System PiP. When [videoMode] is false (default for
 * audio music), no ExoPlayer, TextureView, or PiP overlay is created at all.
 */
@Stable
class VideoSessionController {
    var videoMode by mutableStateOf(false)
    var pipDismissed by mutableStateOf(false)
    var inSystemPip by mutableStateOf(false)
    var isSheetExpanded by mutableStateOf(false)

    var activeMediaMetadata by mutableStateOf<MediaMetadata?>(null)
    var streamInfo by mutableStateOf<YTPlayerUtils.VideoStreamInfo?>(null)
    var resolvedForTrackId by mutableStateOf<String?>(null)
    var isLoading by mutableStateOf(false)
    var isBuffering by mutableStateOf(true)
    var firstFrameRendered by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var isAudioOnlyTrack by mutableStateOf(false)
    var isFullscreen by mutableStateOf(false)
    var standalonePlaying by mutableStateOf(false)
    var playbackSpeed by mutableStateOf(1.0f)
    var exoPlayer by mutableStateOf<ExoPlayer?>(null)

    val isStandaloneActive: Boolean
        get() = videoMode && streamInfo?.hasOwnAudio == true && streamInfo?.syncedWithMainAudio == false

    fun cyclePlaybackSpeed(playerConnection: PlayerConnection) {
        val next = when {
            playbackSpeed < 1.15f -> 1.25f
            playbackSpeed < 1.4f -> 1.5f
            playbackSpeed < 1.8f -> 2.0f
            else -> 1.0f
        }
        playbackSpeed = next
        runCatching { playerConnection.player.setPlaybackSpeed(next) }
        runCatching { exoPlayer?.setPlaybackSpeed(next) }
    }

    fun resetPlaybackSpeedIfChanged(playerConnection: PlayerConnection) {
        if (playbackSpeed != 1.0f) {
            playbackSpeed = 1.0f
            runCatching { playerConnection.player.setPlaybackSpeed(1.0f) }
        }
    }

    val isYouTubeOnly: Boolean
        get() = activeMediaMetadata?.isYouTubeVideo == true

    val videoAvailable: Boolean
        get() = activeMediaMetadata?.isLocal == false

    /** Single source of truth for whether the ExoPlayer engine should stay alive. */
    val isEngineActive: Boolean
        get() = videoMode && videoAvailable && activeMediaMetadata != null && (!pipDismissed || isSheetExpanded || inSystemPip)

    /** Show in-app corner floating PiP when minimized with Video Mode active. */
    val showInAppPip: Boolean
        get() = isEngineActive && !isSheetExpanded && !inSystemPip && !pipDismissed

    fun isPlayingNow(mainIsPlaying: Boolean): Boolean =
        if (streamInfo?.hasOwnAudio == true && streamInfo?.syncedWithMainAudio == false) {
            standalonePlaying
        } else {
            mainIsPlaying
        }

    fun canAutoEnterSystemPip(mainIsPlaying: Boolean): Boolean =
        videoMode &&
            videoAvailable &&
            activeMediaMetadata != null &&
            !isAudioOnlyTrack &&
            errorMessage == null &&
            isPlayingNow(mainIsPlaying)

    fun togglePlayback(playerConnection: PlayerConnection) {
        val vp = exoPlayer
        val info = streamInfo
        if (vp != null && info != null && info.hasOwnAudio && !info.syncedWithMainAudio) {
            if (vp.isPlaying) {
                vp.pause()
            } else {
                vp.play()
            }
            standalonePlaying = vp.isPlaying
        } else {
            playerConnection.togglePlayPause()
        }
    }

    fun skipToNext(playerConnection: PlayerConnection) {
        val resumeStandalone = isStandaloneActive
        playerConnection.skipToNext()
        if (resumeStandalone) {
            runCatching { playerConnection.player.play() }
        }
    }

    fun skipToPrevious(playerConnection: PlayerConnection) {
        val resumeStandalone = isStandaloneActive
        playerConnection.loadQueueIfEmpty().seekToPrevious()
        if (resumeStandalone) {
            runCatching { playerConnection.player.play() }
        }
    }

    fun dismissInAppPip(playerConnection: PlayerConnection) {
        if (isYouTubeOnly) {
            exoPlayer?.pause()
            playerConnection.player.pause()
            standalonePlaying = false
            pipDismissed = true
        } else {
            // Normal Music / MV / Podcast: stop video decoder cleanly while keeping music playing.
            videoMode = false
        }
    }
}

val LocalVideoSession = staticCompositionLocalOf<VideoSessionController?> { null }

/**
 * Tracks playback mode switches (`isYouTubeVideo` auto-enables Video mode without Audio-Only pill)
 * and hosts the single [VideoExoEngineHost] only while Video mode + PiP is active.
 */
@Composable
fun VideoPlaybackEngine(
    session: VideoSessionController,
    playerConnection: PlayerConnection,
) {
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val externalPlayEpoch by playerConnection.externalPlayEpoch.collectAsState()
    var lastSeenPlayEpoch by remember { mutableLongStateOf(externalPlayEpoch) }
    var lastTrackId by remember { mutableStateOf(mediaMetadata?.id) }
    var lastWasYouTube by remember { mutableStateOf(mediaMetadata?.isYouTubeVideo == true) }

    session.activeMediaMetadata = mediaMetadata

    LaunchedEffect(externalPlayEpoch, mediaMetadata?.id, mediaMetadata?.isYouTubeVideo) {
        val nowYt = mediaMetadata?.isYouTubeVideo == true
        if (externalPlayEpoch != lastSeenPlayEpoch) {
            lastSeenPlayEpoch = externalPlayEpoch
            session.pipDismissed = false
            session.isFullscreen = false
            session.resetPlaybackSpeedIfChanged(playerConnection)
            session.videoMode = nowYt
        } else if (mediaMetadata?.id != lastTrackId) {
            session.pipDismissed = false
            session.isFullscreen = false
            session.resetPlaybackSpeedIfChanged(playerConnection)
            if (nowYt) {
                session.videoMode = true
            } else if (lastWasYouTube) {
                session.videoMode = false
            }
        }
        lastTrackId = mediaMetadata?.id
        lastWasYouTube = nowYt
    }

    LaunchedEffect(session.isSheetExpanded) {
        if (session.isSheetExpanded) {
            session.pipDismissed = false
        }
    }

    val (videoQuality, _) = rememberEnumPreference(
        key = PlayerVideoQualityKey,
        defaultValue = VideoQuality.Q_480P,
    )

    // Lightweight metadata prefetch while audio-only expanded player is open (skips local files)
    LaunchedEffect(mediaMetadata?.id, session.isSheetExpanded, session.videoAvailable, videoQuality, session.videoMode) {
        val current = mediaMetadata ?: return@LaunchedEffect
        if (session.isSheetExpanded && session.videoAvailable && !session.videoMode) {
            VideoStreamCache.prefetch(current, maxHeight = videoQuality.maxHeight)
        }
    }

    val activeMeta = mediaMetadata
    if (session.isEngineActive && activeMeta != null) {
        VideoExoEngineHost(
            session = session,
            mediaMetadata = activeMeta,
            playerConnection = playerConnection,
        )
    } else {
        LaunchedEffect(Unit) {
            session.exoPlayer = null
            session.streamInfo = null
            session.resolvedForTrackId = null
            session.firstFrameRendered = false
            session.isLoading = false
            session.isBuffering = false
            session.errorMessage = null
            session.isAudioOnlyTrack = false
            session.isFullscreen = false
            session.standalonePlaying = false
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoExoEngineHost(
    session: VideoSessionController,
    mediaMetadata: MediaMetadata,
    playerConnection: PlayerConnection,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    val (videoQuality, _) = rememberEnumPreference(
        key = PlayerVideoQualityKey,
        defaultValue = VideoQuality.Q_480P,
    )
    val audioIsPlaying by playerConnection.isPlaying.collectAsState()
    var retryNonce by remember(mediaMetadata.id) { mutableStateOf(0) }
    val failedClients = remember(mediaMetadata.id) { LinkedHashSet<String>() }

    LaunchedEffect(mediaMetadata.id, retryNonce) {
        session.firstFrameRendered = false
        session.errorMessage = null
        session.isAudioOnlyTrack = false
        val cached = if (retryNonce == 0) VideoStreamCache.getResolved(mediaMetadata.id) else null
        if (cached != null) {
            val target = if (cached.variants.isNotEmpty()) {
                if (videoQuality == VideoQuality.LOWEST) {
                    cached.variants.first()
                } else {
                    cached.variants.lastOrNull { it.height <= videoQuality.maxHeight } ?: cached.variants.first()
                }
            } else {
                null
            }
            session.streamInfo = if (target != null && target.streamUrl != cached.streamUrl) {
                cached.copy(
                    streamUrl = target.streamUrl,
                    qualityLabel = target.qualityLabel,
                    currentHeight = target.height,
                )
            } else {
                cached
            }
            session.resolvedForTrackId = mediaMetadata.id
            session.isLoading = false
            session.isBuffering = true
            return@LaunchedEffect
        }

        session.isLoading = true
        session.isBuffering = true
        session.streamInfo = null
        session.resolvedForTrackId = null
        val artistName = mediaMetadata.artists.firstOrNull()?.name.orEmpty()
        val result = withContext(Dispatchers.IO) {
            YTPlayerUtils.resolveVideoStream(
                videoId = mediaMetadata.id,
                title = mediaMetadata.title,
                artist = artistName,
                durationSeconds = mediaMetadata.duration.takeIf { it > 0 },
                maxHeight = videoQuality.maxHeight,
                skipClients = failedClients.toSet(),
            )
        }
        result.onSuccess { info ->
            VideoStreamCache.putResolved(mediaMetadata.id, info)
            session.streamInfo = info
            session.resolvedForTrackId = mediaMetadata.id
            session.isLoading = false
        }.onFailure { err ->
            session.isAudioOnlyTrack = err is YTPlayerUtils.AudioOnlyTrackException
            if (session.isAudioOnlyTrack) {
                VideoStreamCache.markAudioOnly(mediaMetadata.id)
            }
            session.errorMessage = err.message ?: "Video unavailable"
            session.isFullscreen = false
            session.isLoading = false
            session.isBuffering = false
        }
    }

    LaunchedEffect(videoQuality) {
        val current = session.streamInfo ?: return@LaunchedEffect
        val variants = current.variants
        if (variants.isEmpty()) return@LaunchedEffect
        val target = if (videoQuality == VideoQuality.LOWEST) {
            variants.first()
        } else {
            variants.lastOrNull { it.height <= videoQuality.maxHeight } ?: variants.first()
        }
        if (target.streamUrl != current.streamUrl) {
            session.isBuffering = true
            val updated = current.copy(
                streamUrl = target.streamUrl,
                qualityLabel = target.qualityLabel,
                currentHeight = target.height,
            )
            VideoStreamCache.putResolved(mediaMetadata.id, updated)
            session.streamInfo = updated
        }
    }

    val videoPlayer = remember {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                6_000,
                45_000,
                250,
                1_000,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build().also { session.exoPlayer = it }
    }

    var loadedTrackId by remember { mutableStateOf<String?>(null) }
    var preserveStandalonePlay by remember { mutableStateOf(false) }

    LaunchedEffect(mediaMetadata.id) {
        if (loadedTrackId != null && loadedTrackId != mediaMetadata.id) {
            preserveStandalonePlay = session.standalonePlaying || playerConnection.player.playWhenReady
        }
    }

    LaunchedEffect(videoPlayer, session.streamInfo?.streamUrl, mediaMetadata.id, session.resolvedForTrackId) {
        val info = session.streamInfo
        if (info == null || session.resolvedForTrackId != mediaMetadata.id) {
            videoPlayer.stop()
            videoPlayer.clearMediaItems()
            loadedTrackId = null
            return@LaunchedEffect
        }

        val isSameTrack = loadedTrackId == mediaMetadata.id
        val mainSameTrack = playerConnection.player.currentMediaItem?.mediaId == mediaMetadata.id
        val startPos = when {
            isSameTrack -> videoPlayer.currentPosition.coerceAtLeast(0L)
            mainSameTrack -> playerConnection.player.currentPosition.takeIf { it > 3_500L } ?: 0L
            else -> 0L
        }

        if (!isSameTrack) {
            session.firstFrameRendered = false
        }
        session.isBuffering = true

        val userAgent = info.userAgent
        val mediaSourceFactory = DefaultMediaSourceFactory(VideoStreamCache.dataSourceFactory(context, userAgent))
        val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(info.streamUrl))
        val finalSource = if (!info.syncedWithMainAudio && !info.audioStreamUrl.isNullOrBlank()) {
            val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(info.audioStreamUrl))
            MergingMediaSource(videoSource, audioSource)
        } else {
            videoSource
        }

        videoPlayer.volume = if (info.hasOwnAudio && !info.syncedWithMainAudio) 1f else 0f
        if (info.hasOwnAudio && !info.syncedWithMainAudio) {
            val shouldPlay = playerConnection.player.playWhenReady || preserveStandalonePlay || session.standalonePlaying
            preserveStandalonePlay = false
            playerConnection.player.pause()
            videoPlayer.setMediaSource(finalSource, startPos)
            videoPlayer.setPlaybackSpeed(session.playbackSpeed)
            videoPlayer.playWhenReady = shouldPlay
            session.standalonePlaying = shouldPlay
        } else {
            val mainActive = playerConnection.player.playWhenReady &&
                playerConnection.player.playbackState != Player.STATE_ENDED &&
                playerConnection.player.playbackState != Player.STATE_IDLE
            videoPlayer.setMediaSource(finalSource, startPos)
            videoPlayer.setPlaybackSpeed(session.playbackSpeed)
            videoPlayer.playWhenReady = mainActive
        }
        videoPlayer.prepare()
        loadedTrackId = mediaMetadata.id
    }

    DisposableEffect(videoPlayer, playerConnection, mediaMetadata.id) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                session.firstFrameRendered = true
                session.isBuffering = false
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val info = session.streamInfo
                if (info?.hasOwnAudio == true && !info.syncedWithMainAudio) {
                    session.standalonePlaying = isPlaying
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                session.isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    session.firstFrameRendered = true
                }
                if (playbackState == Player.STATE_ENDED) {
                    val info = session.streamInfo
                    if (info?.hasOwnAudio == true && !info.syncedWithMainAudio) {
                        session.standalonePlaying = false
                        if (playerConnection.canSkipNext.value) {
                            playerConnection.loadQueueIfEmpty().apply {
                                seekToNext()
                                play()
                            }
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                VideoStreamCache.removeResolved(mediaMetadata.id)
                val failedClient = session.streamInfo?.clientName
                if (!failedClient.isNullOrBlank()) {
                    failedClients.add(failedClient)
                }
                if (retryNonce < 2) {
                    retryNonce++
                } else {
                    session.isBuffering = false
                    session.isLoading = false
                    session.errorMessage = error.message ?: "Video stream error"
                }
            }
        }
        videoPlayer.addListener(listener)
        onDispose {
            videoPlayer.removeListener(listener)
            if (session.exoPlayer === videoPlayer) {
                session.exoPlayer = null
            }
            videoPlayer.release()
        }
    }

    // Foreground & OS PiP lifecycle tracking
    DisposableEffect(lifecycleOwner, videoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isForeground = true
                Lifecycle.Event.ON_STOP -> {
                    isForeground = false
                    val info = session.streamInfo
                    if (info != null && info.hasOwnAudio && !info.syncedWithMainAudio) {
                        val pos = videoPlayer.currentPosition.coerceAtLeast(0L)
                        val wasPlaying = videoPlayer.isPlaying
                        videoPlayer.pause()
                        session.standalonePlaying = false
                        if (session.isYouTubeOnly) {
                            playerConnection.player.pause()
                        } else if (wasPlaying) {
                            playerConnection.player.seekTo(pos)
                            playerConnection.player.play()
                        }
                    } else {
                        videoPlayer.pause()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val surfaceVisible = isForeground && (session.isSheetExpanded || session.showInAppPip || session.inSystemPip)
    var didInitialSnap by remember(mediaMetadata.id, session.streamInfo?.streamUrl) { mutableStateOf(false) }
    var lastHardSeekMs by remember(mediaMetadata.id, session.streamInfo?.streamUrl) { mutableLongStateOf(0L) }

    val mainWantsPlayback = audioIsPlaying ||
        (playerConnection.player.playWhenReady && playerConnection.player.playbackState == Player.STATE_BUFFERING)

    // Watchdog: if video stream stalls in buffering without a first frame or hangs mid-stream on Next/Auto-next,
    // automatically evict cached URL and rotate to the next client instead of spinning forever.
    LaunchedEffect(
        mediaMetadata.id,
        session.resolvedForTrackId,
        session.streamInfo?.streamUrl,
        session.isBuffering,
        session.firstFrameRendered,
        session.errorMessage,
        surfaceVisible,
        mainWantsPlayback,
        retryNonce,
    ) {
        val info = session.streamInfo ?: return@LaunchedEffect
        if (session.resolvedForTrackId != mediaMetadata.id) return@LaunchedEffect
        if (session.errorMessage != null || !surfaceVisible || !mainWantsPlayback) return@LaunchedEffect
        if (!session.isBuffering && session.firstFrameRendered) return@LaunchedEffect

        delay(9_000L)
        VideoStreamCache.removeResolved(mediaMetadata.id)
        info.clientName?.takeIf { it.isNotBlank() }?.let { failedClients.add(it) }
        if (retryNonce < 2) {
            retryNonce++
        } else {
            session.isBuffering = false
            session.isLoading = false
            session.errorMessage = "Video stream timed out"
        }
    }

    LaunchedEffect(
        videoPlayer,
        mediaMetadata.id,
        session.streamInfo?.streamUrl,
        surfaceVisible,
        session.playbackSpeed,
    ) {
        val info = session.streamInfo ?: return@LaunchedEffect
        if (!surfaceVisible) {
            videoPlayer.pause()
            return@LaunchedEffect
        }
        if (info.syncedWithMainAudio) {
            while (true) {
                val mainPlayer = playerConnection.player
                val vpReady = videoPlayer.playbackState == Player.STATE_READY
                // Let video decode & render its first frame immediately if main audio is still preparing,
                // then strictly follow mainPlayer.isPlaying once ready.
                val shouldPlay = when {
                    !mainPlayer.playWhenReady || mainPlayer.playbackState == Player.STATE_ENDED || mainPlayer.playbackState == Player.STATE_IDLE -> false
                    !vpReady || !session.firstFrameRendered -> true
                    else -> mainPlayer.isPlaying
                }
                if (videoPlayer.playWhenReady != shouldPlay) {
                    videoPlayer.playWhenReady = shouldPlay
                }

                val baseSpeed = session.playbackSpeed.coerceAtLeast(0.25f)
                val mainPos = mainPlayer.currentPosition

                if (vpReady && videoPlayer.videoSize.width > 0 && !session.firstFrameRendered) {
                    session.firstFrameRendered = true
                    session.isBuffering = false
                }

                // Never discard downloaded buffer with hard seek while decoder is still buffering.
                if (mainPlayer.currentMediaItem?.mediaId == mediaMetadata.id && mainPos >= 0 && vpReady && mainPlayer.isPlaying) {
                    val drift = mainPos - videoPlayer.currentPosition // + video behind audio
                    val now = SystemClock.elapsedRealtime()
                    if (!didInitialSnap) {
                        didInitialSnap = true
                        if (abs(drift) > 1_200L) {
                            videoPlayer.setPlaybackSpeed(baseSpeed)
                            videoPlayer.seekTo((mainPos + 200L).coerceAtLeast(0L))
                            lastHardSeekMs = now
                            delay(250L)
                            continue
                        }
                    }
                    when {
                        abs(drift) > 3_200L && now - lastHardSeekMs > 6_000L -> {
                            videoPlayer.setPlaybackSpeed(baseSpeed)
                            videoPlayer.seekTo((mainPos + 250L).coerceAtLeast(0L))
                            lastHardSeekMs = now
                        }
                        abs(drift) in 120L..3_200L -> {
                            val factor = if (drift > 0L) 1.12f else 0.90f
                            val targetSpeed = (baseSpeed * factor).coerceIn(0.5f, 2.5f)
                            if (abs(videoPlayer.playbackParameters.speed - targetSpeed) > 0.01f) {
                                videoPlayer.setPlaybackSpeed(targetSpeed)
                            }
                        }
                        else -> {
                            if (abs(videoPlayer.playbackParameters.speed - baseSpeed) > 0.01f) {
                                videoPlayer.setPlaybackSpeed(baseSpeed)
                            }
                        }
                    }
                } else if (abs(videoPlayer.playbackParameters.speed - baseSpeed) > 0.01f) {
                    videoPlayer.setPlaybackSpeed(baseSpeed)
                }

                delay(250L)
            }
        }
    }
}

/**
 * Draggable in-app Picture-in-Picture corner window (SanfaLyra Desktop style) shown when
 * the player is minimized while Video Mode is active.
 */
@Composable
fun InAppVideoPipOverlay(
    session: VideoSessionController,
    playerConnection: PlayerConnection,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val meta = session.activeMediaMetadata ?: return
    val exo = session.exoPlayer
    val mainIsPlaying by playerConnection.isPlaying.collectAsState()
    val playingNow = session.isPlayingNow(mainIsPlaying)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var showControls by remember(meta.id, session.showInAppPip) { mutableStateOf(true) }
    LaunchedEffect(showControls, meta.id) {
        if (showControls) {
            delay(3_000L)
            showControls = false
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val sysPadding = WindowInsets.systemBars.asPaddingValues()
        val marginPx = with(density) { 12.dp.toPx() }
        val topMinPx = with(density) { (sysPadding.calculateTopPadding() + 8.dp).toPx() }
        val bottomPadPx = with(density) {
            (sysPadding.calculateBottomPadding() + NavigationBarHeight + MiniPlayerHeight + 12.dp).toPx()
        }

        val aspect = (session.streamInfo?.aspectRatio ?: (16f / 9f)).coerceIn(0.85f, 2.1f)
        val pipWidthDp = minOf(218.dp, maxWidth * 0.56f)
        val pipHeightDp = (pipWidthDp / aspect).coerceIn(104.dp, 220.dp)
        val pipWidthPx = with(density) { pipWidthDp.toPx() }
        val pipHeightPx = with(density) { pipHeightDp.toPx() }
        val maxX = (with(density) { maxWidth.toPx() } - pipWidthPx - marginPx).coerceAtLeast(marginPx)
        val maxY = (with(density) { maxHeight.toPx() } - pipHeightPx - bottomPadPx).coerceAtLeast(topMinPx)

        val offsetX = remember { Animatable(maxX) }
        val offsetY = remember { Animatable(maxY) }

        LaunchedEffect(maxX, maxY) {
            offsetX.snapTo(offsetX.value.coerceIn(marginPx, maxX))
            offsetY.snapTo(offsetY.value.coerceIn(topMinPx, maxY))
        }

        val pipShape = RoundedCornerShape(14.dp)
        val videoAlpha by animateFloatAsState(
            targetValue = if (session.streamInfo != null && session.firstFrameRendered) 1f else 0f,
            animationSpec = tween(200),
            label = "pipFade",
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                .size(width = pipWidthDp, height = pipHeightDp)
                .shadow(14.dp, pipShape)
                .clip(pipShape)
                .background(SanfaObsidian)
                .border(1.dp, SanfaCoolGray.copy(alpha = 0.42f), pipShape)
                .pointerInput(maxX, maxY, topMinPx, marginPx) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(marginPx, maxX))
                                offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(topMinPx, maxY))
                            }
                        },
                        onDragEnd = {
                            val targetX = if (offsetX.value + pipWidthPx / 2f < (marginPx + maxX + pipWidthPx) / 2f) {
                                marginPx
                            } else {
                                maxX
                            }
                            scope.launch {
                                offsetX.animateTo(targetX, tween(220))
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = { onExpand() },
                    )
                }
        ) {
            if (!session.firstFrameRendered && !meta.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = meta.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.65f)
                )
            }

            if (exo != null && !session.isFullscreen && !session.inSystemPip) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            VideoStreamCache.bindTextureViewOnce(this, exo)
                        }
                    },
                    update = { tv ->
                        VideoStreamCache.bindTextureViewOnce(tv, exo)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(videoAlpha)
                )
            }

            if (session.isLoading || !session.firstFrameRendered || session.isBuffering) {
                CircularProgressIndicator(
                    color = SanfaPureWhite,
                    trackColor = SanfaDarkSlate.copy(alpha = 0.7f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp)
                )
            }

            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.36f))
                        .padding(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable { onExpand() }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInFull,
                                contentDescription = "Expand",
                                tint = SanfaPureWhite,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable { session.dismissInAppPip(playerConnection) }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = SanfaPureWhite,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                            .clickable {
                                session.togglePlayback(playerConnection)
                                showControls = true
                            }
                    ) {
                        Icon(
                            imageVector = if (playingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = SanfaPureWhite,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean 16:9 viewport shown inside Android OS Picture-in-Picture mode with all app chrome hidden.
 */
@Composable
fun SystemPipVideoOverlay(
    session: VideoSessionController,
    modifier: Modifier = Modifier,
) {
    val exo = session.exoPlayer
    val meta = session.activeMediaMetadata
    val aspect = (session.streamInfo?.aspectRatio ?: (16f / 9f)).coerceIn(0.6f, 2.35f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!session.firstFrameRendered && !meta?.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = meta?.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .aspectRatio(aspect)
                    .alpha(0.6f)
            )
        }
        if (exo != null && session.inSystemPip) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        VideoStreamCache.bindTextureViewOnce(this, exo)
                    }
                },
                update = { tv ->
                    VideoStreamCache.bindTextureViewOnce(tv, exo)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .aspectRatio(aspect)
            )
        }
    }
}
