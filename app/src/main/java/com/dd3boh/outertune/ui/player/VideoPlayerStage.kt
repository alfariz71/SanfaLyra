/*
 * Copyright (C) 2026 SanfaLyra (based on InterTune & OuterTune)
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.player

import android.content.Context
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import coil3.compose.AsyncImage
import com.dd3boh.outertune.R
import com.dd3boh.outertune.constants.PlayerVideoQualityKey
import com.dd3boh.outertune.constants.VideoQuality
import com.dd3boh.outertune.models.MediaMetadata
import com.dd3boh.outertune.playback.PlayerConnection
import com.dd3boh.outertune.ui.component.floatingGlass
import com.dd3boh.outertune.ui.theme.SanfaCoolGray
import com.dd3boh.outertune.ui.theme.SanfaDarkSlate
import com.dd3boh.outertune.ui.theme.SanfaObsidian
import com.dd3boh.outertune.ui.theme.SanfaPureWhite
import com.dd3boh.outertune.ui.theme.SanfaSilverFrost
import com.dd3boh.outertune.ui.utils.GlassSpec
import com.dd3boh.outertune.ui.utils.LocalGlassStill
import com.dd3boh.outertune.utils.StreamFamily
import com.dd3boh.outertune.utils.YTPlayerUtils
import com.dd3boh.outertune.utils.makeTimeString
import com.dd3boh.outertune.utils.rememberEnumPreference
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.zionhuang.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Top bar matching SS3: collapse chevron on the left, Liquid Glass Audio/Video segmented pill in
 * the center, and options menu on the right. Uses crisp Material Vector icons only.
 */
@Composable
fun PlayerTopHeaderBar(
    onCollapse: () -> Unit,
    onMenu: () -> Unit,
    videoMode: Boolean,
    videoAvailable: Boolean,
    onVideoModeChange: (Boolean) -> Unit,
    contentColor: Color,
    backdrop: LayerBackdrop?,
    glassIntensity: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        IconButton(
            onClick = onCollapse,
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(28.dp)
            )
        }

        VideoAudioSegmentedPill(
            videoMode = videoMode,
            videoAvailable = videoAvailable,
            onVideoModeChange = onVideoModeChange,
            backdrop = backdrop,
            glassIntensity = glassIntensity,
            modifier = Modifier.align(Alignment.Center)
        )

        IconButton(
            onClick = onMenu,
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.options),
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Segmented Audio (Headphones) | Video (OndemandVideo) pill styled in SanfaLyra Liquid Glass.
 */
@Composable
fun VideoAudioSegmentedPill(
    videoMode: Boolean,
    videoAvailable: Boolean,
    onVideoModeChange: (Boolean) -> Unit,
    backdrop: LayerBackdrop?,
    glassIntensity: Float,
    modifier: Modifier = Modifier,
) {
    val glassStill = LocalGlassStill.current
    val glassSpec = remember(backdrop, glassIntensity, glassStill) {
        backdrop?.let { GlassSpec(backdrop = it, intensity = glassIntensity, still = glassStill) }
    }
    val pillShape = CircleShape
    val containerModifier = if (glassSpec != null) {
        Modifier
            .clip(pillShape)
            .floatingGlass(glass = glassSpec, shape = pillShape, tint = SanfaDarkSlate.copy(alpha = 0.62f))
            .border(1.dp, SanfaCoolGray.copy(alpha = 0.35f), pillShape)
    } else {
        Modifier
            .clip(pillShape)
            .background(SanfaDarkSlate.copy(alpha = 0.90f), pillShape)
            .border(1.dp, SanfaCoolGray.copy(alpha = 0.35f), pillShape)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .then(containerModifier)
            .padding(3.dp)
    ) {
        val activeBg = SanfaCoolGray.copy(alpha = 0.35f)

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(pillShape)
                .background(if (!videoMode) activeBg else Color.Transparent, pillShape)
                .clickable { if (videoMode) onVideoModeChange(false) }
                .padding(horizontal = 16.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Headphones,
                contentDescription = "Audio",
                tint = if (!videoMode) SanfaPureWhite else SanfaCoolGray,
                modifier = Modifier.size(19.dp)
            )
        }

        Spacer(Modifier.width(2.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(pillShape)
                .background(if (videoMode && videoAvailable) activeBg else Color.Transparent, pillShape)
                .alpha(if (videoAvailable) 1f else 0.4f)
                .clickable(enabled = videoAvailable) {
                    if (!videoMode) onVideoModeChange(true)
                }
                .padding(horizontal = 16.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.OndemandVideo,
                contentDescription = "Video",
                tint = if (videoMode && videoAvailable) SanfaPureWhite else SanfaCoolGray,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

/**
 * Shared HTTP client & disk cache for in-player video streams so toggling Audio/Video,
 * seeking, or switching quality reuses pooled connections and cached video segments.
 */
@OptIn(UnstableApi::class)
internal object VideoStreamCache {
    private const val MAX_CACHE_BYTES = 128L * 1024L * 1024L
    private const val MAX_RESOLVED_ENTRIES = 12

    @Volatile
    private var cache: SimpleCache? = null

    @Volatile
    private var streamCallFactory: okhttp3.Call.Factory? = null

    private val resolvedStreams = object : LinkedHashMap<String, YTPlayerUtils.VideoStreamInfo>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, YTPlayerUtils.VideoStreamInfo>?): Boolean {
            return size > MAX_RESOLVED_ENTRIES
        }
    }

    private val failedAudioOnlyIds = HashSet<String>()

    fun getResolved(videoId: String): YTPlayerUtils.VideoStreamInfo? = synchronized(resolvedStreams) {
        resolvedStreams[videoId]
    }

    fun putResolved(videoId: String, info: YTPlayerUtils.VideoStreamInfo) = synchronized(resolvedStreams) {
        failedAudioOnlyIds.remove(videoId)
        resolvedStreams[videoId] = info
    }

    fun isKnownAudioOnly(videoId: String): Boolean = synchronized(resolvedStreams) {
        failedAudioOnlyIds.contains(videoId)
    }

    fun markAudioOnly(videoId: String) = synchronized(resolvedStreams) {
        failedAudioOnlyIds.add(videoId)
    }

    suspend fun prefetch(mediaMetadata: MediaMetadata, maxHeight: Int = 480) {
        if (getResolved(mediaMetadata.id) != null || isKnownAudioOnly(mediaMetadata.id)) return
        val artistName = mediaMetadata.artists.firstOrNull()?.name.orEmpty()
        withContext(Dispatchers.IO) {
            YTPlayerUtils.resolveVideoStream(
                videoId = mediaMetadata.id,
                title = mediaMetadata.title,
                artist = artistName,
                durationSeconds = mediaMetadata.duration.takeIf { it > 0 },
                maxHeight = maxHeight,
            ).onSuccess { info ->
                putResolved(mediaMetadata.id, info)
            }.onFailure { err ->
                if (err is YTPlayerUtils.AudioOnlyTrackException) {
                    markAudioOnly(mediaMetadata.id)
                }
            }
        }
    }

    fun callFactory(): okhttp3.Call.Factory {
        val current = streamCallFactory
        if (current != null) return current
        return synchronized(this) {
            streamCallFactory ?: StreamFamily.Calls(StreamFamily.streamClient(YouTube.proxy))
                .also { streamCallFactory = it }
        }
    }

    fun dataSourceFactory(context: Context, userAgent: String): DataSource.Factory {
        val upstream = OkHttpDataSource.Factory(callFactory()).setUserAgent(userAgent)
        val appContext = context.applicationContext
        val simpleCache = cache ?: synchronized(this) {
            cache ?: runCatching {
                val dir = appContext.cacheDir.resolve("video_cache")
                SimpleCache(
                    dir,
                    LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                    StandaloneDatabaseProvider(appContext),
                )
            }.getOrNull().also { cache = it }
        }
        return if (simpleCache != null) {
            CacheDataSource.Factory()
                .setCache(simpleCache)
                .setUpstreamDataSourceFactory(upstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else {
            upstream
        }
    }
}

/**
 * In-player YouTube video stage synchronized with [PlayerConnection].
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerStage(
    mediaMetadata: MediaMetadata,
    playerConnection: PlayerConnection,
    isSheetExpanded: Boolean,
    onSwitchToAudio: () -> Unit,
    showLyrics: Boolean = false,
    onToggleLyrics: (() -> Unit)? = null,
    showSubtitleInStage: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    val (videoQuality, onVideoQualityChange) = rememberEnumPreference(
        key = PlayerVideoQualityKey,
        defaultValue = VideoQuality.Q_480P,
    )

    val audioIsPlaying by playerConnection.isPlaying.collectAsState()
    var streamInfo by remember { mutableStateOf(VideoStreamCache.getResolved(mediaMetadata.id)) }
    var resolvedForTrackId by remember { mutableStateOf(if (streamInfo != null) mediaMetadata.id else null) }
    var isLoading by remember { mutableStateOf(streamInfo == null) }
    var isBuffering by remember { mutableStateOf(true) }
    var firstFrameRendered by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isAudioOnlyTrack by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showOverlay by remember { mutableStateOf(false) }

    // Fetch video stream URL + available resolutions once per track (reusing cached metadata when possible)
    LaunchedEffect(mediaMetadata.id) {
        firstFrameRendered = false
        errorMessage = null
        isAudioOnlyTrack = false
        val cached = VideoStreamCache.getResolved(mediaMetadata.id)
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
            streamInfo = if (target != null && target.streamUrl != cached.streamUrl) {
                cached.copy(
                    streamUrl = target.streamUrl,
                    qualityLabel = target.qualityLabel,
                    currentHeight = target.height,
                )
            } else {
                cached
            }
            resolvedForTrackId = mediaMetadata.id
            isLoading = false
            isBuffering = true
            return@LaunchedEffect
        }

        isLoading = true
        isBuffering = true
        streamInfo = null
        resolvedForTrackId = null
        val artistName = mediaMetadata.artists.firstOrNull()?.name.orEmpty()
        val result = withContext(Dispatchers.IO) {
            YTPlayerUtils.resolveVideoStream(
                videoId = mediaMetadata.id,
                title = mediaMetadata.title,
                artist = artistName,
                durationSeconds = mediaMetadata.duration.takeIf { it > 0 },
                maxHeight = videoQuality.maxHeight,
            )
        }
        result.onSuccess { info ->
            VideoStreamCache.putResolved(mediaMetadata.id, info)
            streamInfo = info
            resolvedForTrackId = mediaMetadata.id
            isLoading = false
        }.onFailure { err ->
            isAudioOnlyTrack = err is YTPlayerUtils.AudioOnlyTrackException
            if (isAudioOnlyTrack) {
                VideoStreamCache.markAudioOnly(mediaMetadata.id)
            }
            errorMessage = err.message ?: "Video unavailable"
            isFullscreen = false
            isLoading = false
            isBuffering = false
        }
    }

    // Apply quality changes from Settings seamlessly using cached variants
    LaunchedEffect(videoQuality) {
        val current = streamInfo ?: return@LaunchedEffect
        val variants = current.variants
        if (variants.isEmpty()) return@LaunchedEffect
        val target = if (videoQuality == VideoQuality.LOWEST) {
            variants.first()
        } else {
            variants.lastOrNull { it.height <= videoQuality.maxHeight } ?: variants.first()
        }
        if (target.streamUrl != current.streamUrl) {
            isBuffering = true
            val updated = current.copy(
                streamUrl = target.streamUrl,
                qualityLabel = target.qualityLabel,
                currentHeight = target.height,
            )
            VideoStreamCache.putResolved(mediaMetadata.id, updated)
            streamInfo = updated
        }
    }

    // Build ONE persistent ExoPlayer with fast startup buffer + pooled StreamFamily disk cache
    val videoPlayer = remember {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                6_000,  // minBufferMs — keep runway for network dips
                45_000, // maxBufferMs — buffer ahead smoothly
                250,    // bufferForPlaybackMs — start video immediately without 1s stall
                1_000,  // bufferForPlaybackAfterRebufferMs — quick resume after stall
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
    }

    // Keep track of which track ID is currently loaded so quality changes preserve position & avoid black flash
    var loadedTrackId by remember { mutableStateOf<String?>(null) }

    // Swap media inside the SAME ExoPlayer instance whenever stream URL changes
    LaunchedEffect(videoPlayer, streamInfo?.streamUrl, mediaMetadata.id, resolvedForTrackId) {
        val info = streamInfo
        if (info == null || resolvedForTrackId != mediaMetadata.id) {
            videoPlayer.stop()
            videoPlayer.clearMediaItems()
            loadedTrackId = null
            return@LaunchedEffect
        }

        val isSameTrack = loadedTrackId == mediaMetadata.id
        val startPos = if (isSameTrack) {
            videoPlayer.currentPosition.coerceAtLeast(0L)
        } else {
            playerConnection.player.currentPosition.coerceAtLeast(0L)
        }

        if (!isSameTrack) {
            firstFrameRendered = false
        }
        isBuffering = true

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
            val shouldPlay = playerConnection.player.playWhenReady
            playerConnection.player.pause()
            videoPlayer.setMediaSource(finalSource, startPos)
            videoPlayer.playWhenReady = shouldPlay
        } else {
            videoPlayer.setMediaSource(finalSource, startPos)
            videoPlayer.playWhenReady = playerConnection.player.isPlaying
        }
        videoPlayer.prepare()
        loadedTrackId = mediaMetadata.id
    }

    // Track ExoPlayer readiness & first rendered video frame to eliminate black screen delay
    DisposableEffect(videoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
                isBuffering = false
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    firstFrameRendered = true
                }
            }
        }
        videoPlayer.addListener(listener)
        onDispose {
            videoPlayer.removeListener(listener)
            videoPlayer.release()
        }
    }

    // Track foreground lifecycle for background audio handoff
    DisposableEffect(lifecycleOwner, videoPlayer, streamInfo) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isForeground = true
                Lifecycle.Event.ON_STOP -> {
                    isForeground = false
                    val info = streamInfo
                    if (info != null && info.hasOwnAudio && !info.syncedWithMainAudio) {
                        val pos = videoPlayer.currentPosition.coerceAtLeast(0L)
                        val wasPlaying = videoPlayer.isPlaying
                        videoPlayer.pause()
                        if (wasPlaying) {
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

    // Hand audio back cleanly when leaving video mode on a non-synced video track
    DisposableEffect(streamInfo?.streamUrl) {
        val info = streamInfo
        onDispose {
            if (info != null && info.hasOwnAudio && !info.syncedWithMainAudio && videoPlayer.isPlaying) {
                val pos = videoPlayer.currentPosition.coerceAtLeast(0L)
                playerConnection.player.seekTo(pos)
                playerConnection.player.play()
            }
        }
    }

    // Tightly lock synced video to MusicService without keyframe stutter or multi-second lipsync lag
    LaunchedEffect(videoPlayer, streamInfo?.streamUrl, audioIsPlaying, isSheetExpanded, isForeground) {
        val info = streamInfo ?: return@LaunchedEffect
        if (!isSheetExpanded || !isForeground) {
            videoPlayer.pause()
            return@LaunchedEffect
        }
        if (info.syncedWithMainAudio) {
            var didInitialSnap = false
            var lastHardSeekMs = 0L
            while (true) {
                val mainPlayer = playerConnection.player
                val shouldPlay = mainPlayer.isPlaying
                if (videoPlayer.playWhenReady != shouldPlay) {
                    videoPlayer.playWhenReady = shouldPlay
                }

                val baseSpeed = mainPlayer.playbackParameters.speed.coerceAtLeast(0.25f)
                val mainPos = mainPlayer.currentPosition
                val vpReady = videoPlayer.playbackState == Player.STATE_READY

                if (mainPos >= 0 && vpReady) {
                    val drift = mainPos - videoPlayer.currentPosition // + means video is behind audio
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (!didInitialSnap) {
                        didInitialSnap = true
                        // Main audio kept advancing while video prepared: snap once so lipsync starts tight
                        if (abs(drift) > 220L) {
                            videoPlayer.setPlaybackSpeed(baseSpeed)
                            videoPlayer.seekTo((mainPos + 80L).coerceAtLeast(0L))
                            lastHardSeekMs = now
                            delay(200L)
                            continue
                        }
                    }
                    when {
                        abs(drift) > 1_200L && now - lastHardSeekMs > 1_800L -> {
                            videoPlayer.setPlaybackSpeed(baseSpeed)
                            videoPlayer.seekTo((mainPos + 60L).coerceAtLeast(0L))
                            lastHardSeekMs = now
                        }
                        shouldPlay && abs(drift) in 120L..1_200L -> {
                            val factor = if (drift > 0L) 1.08f else 0.92f
                            val targetSpeed = (baseSpeed * factor).coerceIn(0.5f, 2.0f)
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

                delay(200L)
            }
        }
    }

    // Auto-hide tap overlay (reset countdown whenever user taps resolution pill)
    LaunchedEffect(showOverlay, streamInfo?.streamUrl) {
        if (showOverlay) {
            delay(2_800L)
            showOverlay = false
        }
    }

    val stageShape = RoundedCornerShape(16.dp)
    val videoAlpha by animateFloatAsState(
        targetValue = if (streamInfo != null && firstFrameRendered) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "videoFirstFrameFade",
    )

    // Delay the center spinner during mid-playback buffering so tiny dips feel effortless
    var showDelayedSpinner by remember { mutableStateOf(false) }
    LaunchedEffect(isLoading, isBuffering, firstFrameRendered, errorMessage) {
        if (errorMessage != null) {
            showDelayedSpinner = false
        } else if (isLoading || !firstFrameRendered) {
            showDelayedSpinner = true
        } else if (isBuffering) {
            delay(650L)
            showDelayedSpinner = true
        } else {
            showDelayedSpinner = false
        }
    }

    // Double-tap ±10s seek feedback state
    var seekFeedback by remember { mutableStateOf<Int?>(null) } // -10 or +10
    var seekFeedbackKey by remember { mutableStateOf(0) }
    LaunchedEffect(seekFeedbackKey) {
        if (seekFeedback != null) {
            delay(650L)
            seekFeedback = null
        }
    }

    var fullscreenFill by remember { mutableStateOf(false) }
    val overlayShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.85f),
            offset = Offset(0f, 1.5f),
            blurRadius = 8f,
        )
    }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clipToBounds()
    ) {
        val aspect = (streamInfo?.aspectRatio ?: (16f / 9f)).coerceIn(0.5f, 2.4f)
        val (cardWidth, cardHeight) = computeFittedStageSize(
            maxWidth = maxWidth,
            maxHeight = if (constraints.hasBoundedHeight) maxHeight else Dp.Infinity,
            aspect = aspect,
        )

        // Ambient Glow behind video card (subtle YouTube Ambient Mode effect)
        if (errorMessage == null && !mediaMetadata.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = mediaMetadata.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = cardWidth, height = cardHeight)
                    .graphicsLayer {
                        scaleX = 1.05f
                        scaleY = 1.08f
                    }
                    .blur(26.dp)
                    .alpha(0.30f)
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = cardWidth, height = cardHeight)
                .clip(stageShape)
                .background(SanfaObsidian)
                .border(1.dp, SanfaCoolGray.copy(alpha = 0.3f), stageShape)
                .pointerInput(streamInfo?.syncedWithMainAudio, videoPlayer) {
                    detectTapGestures(
                        onTap = { showOverlay = !showOverlay },
                        onDoubleTap = { offset ->
                            val deltaMs = if (offset.x < size.width / 2f) -10_000L else 10_000L
                            val isSynced = streamInfo?.syncedWithMainAudio != false
                            val targetPlayer = if (isSynced) playerConnection.player else videoPlayer
                            val newPos = (targetPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
                            val dur = targetPlayer.duration
                            val clampedPos = if (dur > 0L) newPos.coerceAtMost(dur) else newPos
                            targetPlayer.seekTo(clampedPos)
                            if (isSynced) {
                                videoPlayer.seekTo(clampedPos)
                            }
                            seekFeedback = if (deltaMs < 0) -10 else 10
                            seekFeedbackKey++
                        },
                    )
                }
        ) {
            // Keep cover artwork visible cleanly until the first video frame renders (eliminates black delay)
            if (errorMessage == null && !firstFrameRendered) {
                AsyncImage(
                    model = mediaMetadata.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.45f)
                )
            }

            if (!isFullscreen) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            videoPlayer.setVideoTextureView(this)
                        }
                    },
                    update = { tv ->
                        videoPlayer.setVideoTextureView(tv)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(videoAlpha)
                )
            }

            if (showDelayedSpinner) {
                CircularProgressIndicator(
                    color = SanfaPureWhite,
                    trackColor = SanfaDarkSlate.copy(alpha = 0.7f),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(34.dp)
                )
            } else if (errorMessage != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OndemandVideo,
                        contentDescription = null,
                        tint = SanfaCoolGray,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isAudioOnlyTrack) {
                            stringResource(R.string.video_no_video_available)
                        } else {
                            "Video stream unavailable for this track"
                        },
                        color = SanfaSilverFrost,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(SanfaDarkSlate)
                            .border(1.dp, SanfaCoolGray.copy(alpha = 0.4f), CircleShape)
                            .clickable { onSwitchToAudio() }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.video_switch_to_audio),
                            color = SanfaPureWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Sleek bottom buffering bar for micro-stalls (clean Netflix / YT Music feel)
            AnimatedVisibility(
                visible = errorMessage == null && firstFrameRendered && isBuffering,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(220)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                LinearProgressIndicator(
                    color = SanfaPureWhite.copy(alpha = 0.9f),
                    trackColor = SanfaPureWhite.copy(alpha = 0.18f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                )
            }

            // Compact / landscape live synced subtitle overlay when split pane doesn't fit
            if (showSubtitleInStage && showLyrics && errorMessage == null && firstFrameRendered) {
                val inlineLyrics = rememberLiveLyricsState(
                    playerConnection = playerConnection,
                    mediaMetadata = mediaMetadata,
                    active = isSheetExpanded && !isFullscreen,
                )
                VideoLyricSubtitleOverlay(
                    lyrics = inlineLyrics,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (showOverlay) 36.dp else 10.dp)
                )
            }

            // Double-tap ±10s seek indicator (transparent with crisp drop shadow)
            AnimatedVisibility(
                visible = seekFeedback != null,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(220)),
                modifier = Modifier
                    .align(if (seekFeedback == -10) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    if (seekFeedback == -10) {
                        ShadowedVideoIcon(
                            imageVector = Icons.Rounded.FastRewind,
                            contentDescription = null,
                            size = 20.dp,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "-10s",
                            color = SanfaPureWhite,
                            style = TextStyle(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                shadow = overlayShadow,
                            ),
                        )
                    } else {
                        Text(
                            text = "+10s",
                            color = SanfaPureWhite,
                            style = TextStyle(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                shadow = overlayShadow,
                            ),
                        )
                        Spacer(Modifier.width(4.dp))
                        ShadowedVideoIcon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            size = 20.dp,
                        )
                    }
                }
            }

            // Minimal tap-to-reveal overlay: permanent No Background + Drop Shadow
            AnimatedVisibility(
                visible = showOverlay && streamInfo != null && !isLoading,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.08f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.36f),
                                )
                            )
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    if (streamInfo?.hasOwnAudio == true && streamInfo?.syncedWithMainAudio == false) {
                        var vpPlaying by remember { mutableStateOf(videoPlayer.isPlaying) }
                        LaunchedEffect(videoPlayer, showOverlay) {
                            vpPlaying = videoPlayer.isPlaying
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(48.dp)
                                .clickable {
                                    if (videoPlayer.isPlaying) videoPlayer.pause() else videoPlayer.play()
                                    vpPlaying = videoPlayer.isPlaying
                                }
                        ) {
                            ShadowedVideoIcon(
                                imageVector = if (vpPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                size = 34.dp,
                            )
                        }
                    }

                    // Tap-to-cycle resolution label (transparent + drop shadow)
                    QualityCycleLabel(
                        info = streamInfo,
                        fallbackLabel = videoQuality.shortLabel,
                        textShadow = overlayShadow,
                        fontSize = 12.sp,
                        onCycle = { updated, chosenQuality ->
                            isBuffering = true
                            VideoStreamCache.putResolved(mediaMetadata.id, updated)
                            streamInfo = updated
                            onVideoQualityChange(chosenQuality)
                        },
                        modifier = Modifier.align(Alignment.BottomStart),
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(36.dp)
                            .clickable {
                                showOverlay = false
                                isFullscreen = true
                            }
                    ) {
                        ShadowedVideoIcon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "Fullscreen",
                            size = 24.dp,
                        )
                    }
                }
            }
        }
    }

    if (isFullscreen && streamInfo != null) {
        val canSkipPrev by playerConnection.canSkipPrevious.collectAsState()
        val canSkipNext by playerConnection.canSkipNext.collectAsState()
        val isSynced = streamInfo?.syncedWithMainAudio != false

        var showFsOverlay by remember { mutableStateOf(true) }
        var fsInteractionTick by remember { mutableStateOf(0) }
        var vpPlaying by remember { mutableStateOf(videoPlayer.isPlaying) }
        var fsPosition by remember(mediaMetadata.id, isFullscreen) {
            mutableLongStateOf(if (isSynced) playerConnection.player.currentPosition.coerceAtLeast(0L) else videoPlayer.currentPosition.coerceAtLeast(0L))
        }
        var fsDuration by remember(mediaMetadata.id, isFullscreen) {
            mutableLongStateOf((if (isSynced) playerConnection.player.duration else videoPlayer.duration).coerceAtLeast(0L))
        }
        var scrubPosition by remember(mediaMetadata.id, isFullscreen) { mutableStateOf<Long?>(null) }
        var fsSeekFeedback by remember { mutableStateOf<Int?>(null) }
        var fsSeekFeedbackTick by remember { mutableStateOf(0) }

        LaunchedEffect(isFullscreen, mediaMetadata.id, isSynced) {
            while (isFullscreen) {
                val target = if (isSynced) playerConnection.player else videoPlayer
                fsPosition = target.currentPosition.coerceAtLeast(0L)
                val dur = target.duration
                if (dur > 0L) fsDuration = dur
                vpPlaying = videoPlayer.isPlaying
                delay(250L)
            }
        }
        LaunchedEffect(showFsOverlay, fsInteractionTick, isFullscreen, audioIsPlaying, vpPlaying, scrubPosition) {
            val playingNow = if (isSynced) audioIsPlaying else vpPlaying
            if (isFullscreen && showFsOverlay && playingNow && scrubPosition == null) {
                delay(3_500L)
                showFsOverlay = false
            }
        }
        LaunchedEffect(fsSeekFeedbackTick) {
            if (fsSeekFeedback != null) {
                delay(650L)
                fsSeekFeedback = null
            }
        }

        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(isSynced, videoPlayer) {
                        detectTapGestures(
                            onTap = {
                                showFsOverlay = !showFsOverlay
                                if (showFsOverlay) fsInteractionTick++
                            },
                            onDoubleTap = { offset ->
                                val deltaMs = if (offset.x < size.width / 2f) -10_000L else 10_000L
                                val targetPlayer = if (isSynced) playerConnection.player else videoPlayer
                                val newPos = (targetPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
                                val dur = targetPlayer.duration
                                val clampedPos = if (dur > 0L) newPos.coerceAtMost(dur) else newPos
                                targetPlayer.seekTo(clampedPos)
                                if (isSynced) {
                                    videoPlayer.seekTo(clampedPos)
                                }
                                fsPosition = clampedPos
                                fsSeekFeedback = if (deltaMs < 0) -10 else 10
                                fsSeekFeedbackTick++
                                fsInteractionTick++
                            },
                        )
                    }
            ) {
                val fsAspect = (streamInfo?.aspectRatio ?: (16f / 9f)).coerceIn(0.5f, 2.4f)
                val (fitWidth, fitHeight) = computeFittedStageSize(
                    maxWidth = maxWidth,
                    maxHeight = maxHeight,
                    aspect = fsAspect,
                )

                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            videoPlayer.setVideoTextureView(this)
                        }
                    },
                    update = { tv ->
                        videoPlayer.setVideoTextureView(tv)
                    },
                    modifier = if (fullscreenFill) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.size(width = fitWidth, height = fitHeight)
                    }
                )

                if (showDelayedSpinner) {
                    CircularProgressIndicator(
                        color = SanfaPureWhite,
                        trackColor = SanfaDarkSlate.copy(alpha = 0.7f),
                        strokeWidth = 2.8.dp,
                        modifier = Modifier.size(40.dp)
                    )
                }

                // Double-tap ±10s seek indicator in fullscreen (No background + drop shadow)
                AnimatedVisibility(
                    visible = fsSeekFeedback != null,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(220)),
                    modifier = Modifier
                        .align(if (fsSeekFeedback == -10) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 36.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (fsSeekFeedback == -10) {
                            ShadowedVideoIcon(Icons.Rounded.FastRewind, contentDescription = null, size = 24.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "-10s",
                                color = SanfaPureWhite,
                                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, shadow = overlayShadow),
                            )
                        } else {
                            Text(
                                text = "+10s",
                                color = SanfaPureWhite,
                                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, shadow = overlayShadow),
                            )
                            Spacer(Modifier.width(6.dp))
                            ShadowedVideoIcon(Icons.Rounded.FastForward, contentDescription = null, size = 24.dp)
                        }
                    }
                }

                // Live synced lyric subtitle in Fullscreen (No background + drop shadow)
                if (showLyrics && errorMessage == null) {
                    val fsLyrics = rememberLiveLyricsState(
                        playerConnection = playerConnection,
                        mediaMetadata = mediaMetadata,
                        active = isFullscreen && showLyrics,
                        overridePositionMs = fsPosition,
                    )
                    VideoLyricSubtitleOverlay(
                        lyrics = fsLyrics,
                        fontSize = 18.sp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.systemBars)
                            .padding(bottom = if (showFsOverlay) 98.dp else 24.dp)
                    )
                }

                // Fullscreen controls overlay (all transparent + drop shadow, auto-hiding)
                AnimatedVisibility(
                    visible = showFsOverlay,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(220)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.50f),
                                        Color.Black.copy(alpha = 0.14f),
                                        Color.Black.copy(alpha = 0.62f),
                                    )
                                )
                            )
                            .windowInsetsPadding(WindowInsets.systemBars)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        // Top bar: Full-width Title & Artist in fullscreen video (no Audio/Video pill)
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                        ) {
                            Text(
                                text = mediaMetadata.title,
                                color = SanfaPureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    shadow = overlayShadow,
                                ),
                            )
                            val artistText = mediaMetadata.artists.joinToString(", ") { it.name }
                            if (artistText.isNotBlank()) {
                                Text(
                                    text = artistText,
                                    color = SanfaSilverFrost,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        fontSize = 12.sp,
                                        shadow = overlayShadow,
                                    ),
                                )
                            }
                        }

                        // Center transport row: Previous | Play/Pause | Next (No background + drop shadow)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(36.dp),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .alpha(if (canSkipPrev) 1f else 0.4f)
                                    .clickable(enabled = canSkipPrev) {
                                        playerConnection.loadQueueIfEmpty().seekToPrevious()
                                        fsInteractionTick++
                                    }
                            ) {
                                ShadowedVideoIcon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.widget_previous),
                                    size = 38.dp,
                                )
                            }

                            val playingNow = if (isSynced) audioIsPlaying else vpPlaying
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clickable {
                                        if (isSynced) {
                                            playerConnection.togglePlayPause()
                                        } else {
                                            if (videoPlayer.isPlaying) videoPlayer.pause() else videoPlayer.play()
                                            vpPlaying = videoPlayer.isPlaying
                                        }
                                        fsInteractionTick++
                                    }
                            ) {
                                ShadowedVideoIcon(
                                    imageVector = if (playingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    size = 52.dp,
                                )
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .alpha(if (canSkipNext) 1f else 0.4f)
                                    .clickable(enabled = canSkipNext) {
                                        playerConnection.skipToNext()
                                        fsInteractionTick++
                                    }
                            ) {
                                ShadowedVideoIcon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.widget_next),
                                    size = 38.dp,
                                )
                            }
                        }

                        // Bottom bar: SeekBar + timestamps + Quality + Fit/Fill + Exit Fullscreen (all No background)
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                        ) {
                            val activePos = scrubPosition ?: fsPosition
                            val sliderMax = fsDuration.coerceAtLeast(1L).toFloat()
                            Slider(
                                value = activePos.coerceIn(0L, fsDuration.coerceAtLeast(1L)).toFloat(),
                                valueRange = 0f..sliderMax,
                                onValueChange = { value ->
                                    scrubPosition = value.toLong()
                                    fsInteractionTick++
                                },
                                onValueChangeFinished = {
                                    scrubPosition?.let { targetMs ->
                                        val targetPlayer = if (isSynced) playerConnection.player else videoPlayer
                                        targetPlayer.seekTo(targetMs)
                                        if (isSynced) {
                                            videoPlayer.seekTo(targetMs)
                                        }
                                        fsPosition = targetMs
                                    }
                                    scrubPosition = null
                                    fsInteractionTick++
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = SanfaPureWhite,
                                    activeTrackColor = SanfaPureWhite,
                                    inactiveTrackColor = SanfaPureWhite.copy(alpha = 0.28f),
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${makeTimeString(activePos)} / ${makeTimeString(fsDuration)}",
                                        color = SanfaPureWhite,
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            shadow = overlayShadow,
                                        ),
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    QualityCycleLabel(
                                        info = streamInfo,
                                        fallbackLabel = videoQuality.shortLabel,
                                        textShadow = overlayShadow,
                                        fontSize = 13.sp,
                                        onCycle = { updated, chosenQuality ->
                                            isBuffering = true
                                            VideoStreamCache.putResolved(mediaMetadata.id, updated)
                                            streamInfo = updated
                                            onVideoQualityChange(chosenQuality)
                                            fsInteractionTick++
                                        },
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (onToggleLyrics != null) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clickable {
                                                    onToggleLyrics()
                                                    fsInteractionTick++
                                                }
                                        ) {
                                            ShadowedVideoIcon(
                                                imageVector = Icons.Rounded.Lyrics,
                                                contentDescription = stringResource(R.string.toggle_lyrics),
                                                size = 22.dp,
                                                tint = if (showLyrics) SanfaPureWhite else SanfaPureWhite.copy(alpha = 0.50f),
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = if (fullscreenFill) "Fit" else "Fill",
                                        color = SanfaPureWhite,
                                        style = TextStyle(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            shadow = overlayShadow,
                                        ),
                                        modifier = Modifier
                                            .clickable {
                                                fullscreenFill = !fullscreenFill
                                                fsInteractionTick++
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clickable { isFullscreen = false }
                                    ) {
                                        ShadowedVideoIcon(
                                            imageVector = Icons.Rounded.FullscreenExit,
                                            contentDescription = "Exit Fullscreen",
                                            size = 26.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun computeFittedStageSize(
    maxWidth: Dp,
    maxHeight: Dp,
    aspect: Float,
): Pair<Dp, Dp> {
    val safeW = maxWidth.coerceAtLeast(120.dp)
    if (maxHeight == Dp.Infinity || maxHeight <= 0.dp) {
        return safeW to (safeW / aspect).coerceAtLeast(72.dp)
    }
    val widthFromHeight = maxHeight * aspect
    return if (widthFromHeight < safeW) {
        widthFromHeight.coerceAtLeast(120.dp) to maxHeight
    } else {
        safeW to (safeW / aspect).coerceAtLeast(72.dp)
    }
}

@Composable
private fun ShadowedVideoIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    tint: Color = SanfaPureWhite,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = null,
            tint = Color.Black.copy(alpha = 0.65f),
            modifier = Modifier
                .size(size)
                .offset(x = 0.dp, y = 1.5.dp)
        )
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

@Composable
private fun QualityCycleLabel(
    info: YTPlayerUtils.VideoStreamInfo?,
    fallbackLabel: String,
    textShadow: Shadow,
    fontSize: TextUnit,
    onCycle: (YTPlayerUtils.VideoStreamInfo, VideoQuality) -> Unit,
    modifier: Modifier = Modifier,
) {
    val variants = info?.variants.orEmpty()
    val badgeLabel = info?.qualityLabel ?: fallbackLabel
    Text(
        text = badgeLabel,
        color = SanfaPureWhite,
        style = TextStyle(
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            shadow = textShadow,
        ),
        modifier = modifier
            .clickable(enabled = variants.size > 1) {
                if (info != null && variants.size > 1) {
                    val idx = variants.indexOfFirst { it.height == info.currentHeight || it.streamUrl == info.streamUrl }
                    val next = variants[(idx + 1) % variants.size]
                    val updated = info.copy(
                        streamUrl = next.streamUrl,
                        qualityLabel = next.qualityLabel,
                        currentHeight = next.height,
                    )
                    onCycle(updated, VideoQuality.forHeight(next.height))
                }
            }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    )
}
