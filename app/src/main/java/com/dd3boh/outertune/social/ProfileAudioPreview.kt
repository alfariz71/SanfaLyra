/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.social

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media.AudioAttributesCompat
import androidx.media.AudioFocusRequestCompat
import androidx.media.AudioManagerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.dd3boh.outertune.constants.ShareAudioFocusKey
import com.dd3boh.outertune.playback.MusicService
import com.dd3boh.outertune.playback.seekableMp3Extractors
import com.dd3boh.outertune.recap.RecapHeat
import com.dd3boh.outertune.utils.Throttle
import com.dd3boh.outertune.utils.dataStore
import com.dd3boh.outertune.utils.get
import com.zionhuang.innertube.YouTube
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Plays a profile's #1 anthem song on an isolated ExoPlayer while pausing and cleanly restoring
 * the listener's main queue playback on close, modeled after RecapPlayer.
 */
@OptIn(UnstableApi::class)
class ProfileAudioPreview(
    context: Context,
    private val service: MusicService,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = appContext.getSystemService(AudioManager::class.java)

    private var player: ExoPlayer? = null
    private var focusRequest: AudioFocusRequestCompat? = null
    private var loadJob: Job? = null
    private var fadeJob: Job? = null
    private var pausedMainPlayer = false
    private var released = false
    private var targetGain = 1f
    private var ducked = false
    private var focusLost = false

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _hasError = MutableStateFlow(false)
    val hasError: StateFlow<Boolean> = _hasError.asStateFlow()

    fun start(songId: String) {
        if (released || songId.isBlank()) return
        loadJob?.cancel()
        fadeJob?.cancel()
        _hasError.value = false
        _isBuffering.value = true

        val mainPlayer = service.player
        val mainWasPlaying = mainPlayer.currentMediaItem != null &&
            mainPlayer.playWhenReady &&
            mainPlayer.playbackState != Player.STATE_IDLE &&
            mainPlayer.playbackState != Player.STATE_ENDED
        if (mainWasPlaying) {
            pausedMainPlayer = true
            mainPlayer.pause()
        }

        val p = player ?: createPlayer().also { player = it }
        takeFocus()

        loadJob = scope.launch {
            val markers = withContext(Dispatchers.IO) {
                withTimeoutOrNull(HEAT_WAIT_MS) {
                    if (Throttle.isBlocked) null
                    else YouTube.heatMap(songId).getOrNull()?.let(RecapHeat::markers)
                }
            }
            if (released) return@launch

            val startMs = markers?.let { RecapHeat.peakMs(it, keepMs = PREVIEW_TAIL_MS) }
                ?: FALLBACK_START_MS
            targetGain = runCatching { service.volumeFor(songId, isLocal = false) }.getOrDefault(1f)
            if (released) return@launch

            p.volume = 0f
            p.setMediaItem(
                MediaItem.Builder()
                    .setMediaId(songId)
                    .setUri(songId)
                    .setCustomCacheKey(songId)
                    .build(),
                startMs,
            )
            p.repeatMode = Player.REPEAT_MODE_ONE
            p.prepare()
            p.playWhenReady = !focusLost
        }
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        applyVolume()
    }

    fun togglePlayPause() {
        val p = player ?: return
        if (_hasError.value) return
        val next = !p.playWhenReady
        if (next && focusLost) takeFocus()
        p.playWhenReady = next
        _isPlaying.value = next && p.playbackState == Player.STATE_READY
        applyVolume()
    }

    fun stopAndRestore(resumeMain: Boolean) {
        if (released) return
        released = true
        loadJob?.cancel()
        fadeJob?.cancel()
        player?.release()
        player = null
        focusRequest?.let { AudioManagerCompat.abandonAudioFocusRequest(audioManager, it) }
        focusRequest = null
        _isPlaying.value = false
        _isBuffering.value = false
        if (resumeMain && pausedMainPlayer) {
            runCatching { service.player.play() }
        }
        pausedMainPlayer = false
    }

    private fun createPlayer(): ExoPlayer {
        val source = service.recapSource()
        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source, seekableMp3Extractors()))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            )
            .setHandleAudioBecomingNoisy(true)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(12_000, 24_000, 450, 900)
                    .build()
            )
            .build()
            .also { p ->
                p.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (released) return
                        _isBuffering.value = state == Player.STATE_BUFFERING
                        val readyPlaying = state == Player.STATE_READY && p.playWhenReady
                        _isPlaying.value = readyPlaying
                        if (readyPlaying && p.volume < currentDesiredVolume() * 0.5f) {
                            startFadeIn(p)
                        }
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        if (released) return
                        _isPlaying.value = playWhenReady && p.playbackState == Player.STATE_READY
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.w(TAG, "Profile preview error: ${error.errorCodeName}")
                        _isBuffering.value = false
                        _isPlaying.value = false
                        _hasError.value = true
                    }
                })
            }
    }

    private fun startFadeIn(p: ExoPlayer) {
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val steps = (FADE_IN_MS / RAMP_STEP_MS).coerceAtLeast(1)
            for (i in 1..steps) {
                if (released) return@launch
                p.volume = currentDesiredVolume() * (i.toFloat() / steps.toFloat())
                delay(RAMP_STEP_MS)
            }
            p.volume = currentDesiredVolume()
        }
    }

    private fun currentDesiredVolume(): Float = targetGain * when {
        _isMuted.value -> 0f
        ducked -> DUCKED_GAIN
        else -> 1f
    }

    private fun applyVolume() {
        val p = player ?: return
        if (fadeJob?.isActive != true) {
            p.volume = currentDesiredVolume()
        }
    }

    private fun takeFocus() {
        if (appContext.dataStore.get(ShareAudioFocusKey, false)) return
        val req = focusRequest ?: AudioFocusRequestCompat.Builder(AudioManagerCompat.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributesCompat.Builder()
                    .setUsage(AudioAttributesCompat.USAGE_MEDIA)
                    .setContentType(AudioAttributesCompat.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener({ change ->
                if (released) return@setOnAudioFocusChangeListener
                when (change) {
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        focusLost = false
                        ducked = false
                    }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> ducked = true
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> focusLost = true
                    AudioManager.AUDIOFOCUS_LOSS -> {
                        focusLost = true
                        player?.playWhenReady = false
                    }
                }
                applyVolume()
            }, Handler(Looper.getMainLooper()))
            .build()
        focusRequest = req
        focusLost = AudioManagerCompat.requestAudioFocus(audioManager, req) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private companion object {
        const val TAG = "ProfileAudioPreview"
        const val HEAT_WAIT_MS = 1_200L
        const val PREVIEW_TAIL_MS = 12_000L
        const val FALLBACK_START_MS = 32_000L
        const val FADE_IN_MS = 350L
        const val RAMP_STEP_MS = 16L
        const val DUCKED_GAIN = 0.25f
    }
}
