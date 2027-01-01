/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.screens.social

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.dd3boh.outertune.LocalDatabase
import com.dd3boh.outertune.LocalPlayerConnection
import com.dd3boh.outertune.R
import com.dd3boh.outertune.social.CloudinaryUploader
import com.dd3boh.outertune.social.ProfileAudioPreview
import com.dd3boh.outertune.social.ProfileFavoriteSong
import com.dd3boh.outertune.social.SocialProfile
import com.dd3boh.outertune.social.SocialRepository
import com.dd3boh.outertune.ui.component.SANFA_SMOOTH_LEAD_PATH
import com.dd3boh.outertune.ui.screens.recap.RecapMotion
import com.dd3boh.outertune.utils.Toaster
import com.google.material.color.score.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val SheetDarkBg = Color(0xFF0C0C0E)
private val NeutralSurfaceFallback = Color(0xFF1B1B1F)
private val DefaultAccentSilver = Color(0xFFE4E4EA)

// Exact silhouette path from res/drawable/launcher_monochrome.xml (108x108 viewport)
private const val SANFA_LOGO_PATH =
    "M84.25,54.00 L83.96,55.57 L83.59,57.11 L82.64,58.54 L81.63,59.87 L80.32,61.05 " +
        "L78.73,62.03 L77.11,62.87 L75.47,63.56 L73.82,64.10 L72.40,64.62 L70.98,65.03 " +
        "L69.98,65.61 L68.77,65.96 L67.56,66.21 L66.73,66.73 L65.71,67.01 L65.01,67.60 " +
        "L63.99,67.75 L63.26,68.26 L62.38,68.51 L61.60,68.92 L60.91,69.53 L60.18,70.10 " +
        "L59.33,70.41 L58.53,70.90 L57.74,71.61 L56.89,72.27 L55.99,72.90 L55.05,73.97 " +
        "L54.00,74.75 L52.85,75.97 L51.57,77.12 L50.21,77.95 L48.59,79.43 L46.82,80.80 " +
        "L44.96,81.82 L42.98,82.71 L41.09,83.01 L39.13,83.18 L37.38,82.80 L35.75,82.10 " +
        "L34.31,81.10 L32.76,80.23 L30.41,80.20 L28.19,79.81 L26.50,78.76 L25.25,77.28 " +
        "L24.27,75.60 L23.81,73.61 L23.47,71.62 L23.71,69.44 L24.31,67.22 L25.06,65.11 " +
        "L25.47,63.27 L25.99,61.51 L26.61,59.82 L27.09,58.26 L27.15,56.82 L27.29,55.40 " +
        "L27.50,54.00 L27.29,52.60 L27.15,51.18 L27.09,49.74 L26.86,48.23 L26.23,46.56 " +
        "L25.71,44.81 L25.29,42.98 L24.54,40.88 L23.71,38.56 L23.47,36.38 L23.39,34.12 " +
        "L24.07,32.25 L24.86,30.40 L26.13,28.91 L28.01,28.01 L29.91,27.25 L32.29,27.19 " +
        "L34.16,26.70 L35.48,25.49 L37.12,24.77 L38.79,24.15 L40.88,24.54 L42.80,24.83 " +
        "L44.73,25.47 L46.62,26.47 L48.49,28.08 L50.09,29.31 L51.52,30.38 L52.82,31.53 " +
        "L54.00,32.75 L55.07,33.53 L56.04,34.61 L56.97,35.23 L57.85,35.90 L58.66,36.61 " +
        "L59.56,36.88 L60.36,37.43 L61.12,38.01 L61.83,38.63 L62.62,39.06 L63.40,39.53 " +
        "L64.29,39.84 L65.17,40.21 L66.21,40.44 L67.08,40.92 L68.12,41.29 L69.15,41.73 " +
        "L70.18,42.24 L71.61,42.56 L73.05,43.00 L74.27,43.67 L76.15,44.14 L77.57,44.95 " +
        "L78.97,45.89 L80.56,46.88 L82.12,48.02 L82.89,49.42 L83.84,50.86 L84.21,52.42 Z"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialProfileDetailSheet(
    profile: SocialProfile,
    myProfile: SocialProfile?,
    isMe: Boolean,
    roomKnockStatus: String? = null,
    hasPinnedOverride: Boolean = false,
    onDismiss: () -> Unit,
    onPlaySong: (String) -> Unit,
    onOpenChat: (() -> Unit)? = null,
    onRequestRoomJoin: (() -> Unit)? = null,
    onRemoveFriend: (() -> Unit)? = null,
    onPinSongClick: (() -> Unit)? = null,
    onResetAutoPin: (() -> Unit)? = null,
    onEditProfile: (() -> Unit)? = null,
    onShareProfile: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = LocalDatabase.current
    val service = LocalPlayerConnection.current?.service

    LaunchedEffect(isMe, profile.id) {
        if (isMe) {
            SocialRepository.syncHighlightsFromDatabase(database)
        }
    }

    var zoomAvatar by remember { mutableStateOf(false) }
    var uploadingAvatar by remember { mutableStateOf(false) }
    var pendingAvatarUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var playedQueueSong by remember { mutableStateOf(false) }
    var replayTrigger by remember(profile.id) { mutableIntStateOf(0) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(profile.id) {
        while (isActive) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null || uploadingAvatar) return@rememberLauncherForActivityResult
        pendingAvatarUri = uri
    }

    pendingAvatarUri?.let { cropUri ->
        AvatarCropDialog(
            uri = cropUri,
            onDismiss = { pendingAvatarUri = null },
            onConfirm = { croppedBytes ->
                pendingAvatarUri = null
                scope.launch {
                    uploadingAvatar = true
                    val url = CloudinaryUploader.uploadImageBytes(croppedBytes).getOrNull()
                    if (url != null) {
                        SocialRepository.saveProfile(profile.username, profile.displayName, url)
                            .onSuccess { Toaster.show(context, R.string.social_profile_saved, Toast.LENGTH_SHORT) }
                    } else {
                        Toaster.show(context, R.string.social_upload_failed, Toast.LENGTH_SHORT)
                    }
                    uploadingAvatar = false
                }
            },
        )
    }

    val topSong = profile.favoriteSongs.firstOrNull() ?: profile.currentSongId
        ?.takeIf { it.isNotBlank() && !profile.currentSongTitle.isNullOrBlank() }
        ?.let {
            ProfileFavoriteSong(
                id = it,
                title = profile.currentSongTitle.orEmpty(),
                artist = profile.currentSongArtist.orEmpty(),
                artwork = profile.currentSongArtwork,
            )
        }

    // Isolated anthem preview that cleanly pauses & restores main playback on dismiss.
    val preview = remember(service, profile.id) {
        service?.let { ProfileAudioPreview(context, it) }
    }
    DisposableEffect(preview, topSong?.id) {
        val songId = topSong?.id
        if (preview != null && !songId.isNullOrBlank()) {
            preview.start(songId)
        }
        onDispose {
            preview?.stopAndRestore(resumeMain = !playedQueueSong)
        }
    }

    val previewPlaying by (preview?.isPlaying ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsState()
    val previewBuffering by (preview?.isBuffering ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsState()
    val previewMuted by (preview?.isMuted ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsState()

    val backdropUrl = topSong?.artwork
        ?: profile.currentSongArtwork
        ?: profile.avatarUrl
    val adaptiveAccent by rememberArtworkAccent(context = context, artworkUrl = backdropUrl)
    val matchPercent = remember(myProfile, profile) {
        if (isMe) null else SocialRepository.computeMusicMatchPercent(myProfile, profile)
    }

    // Choreographed Recap entrance stages (re-triggered by replay button)
    var stageHeader by remember(profile.id, replayTrigger) { mutableStateOf(false) }
    var stageActions by remember(profile.id, replayTrigger) { mutableStateOf(false) }
    var stageSongs by remember(profile.id, replayTrigger) { mutableStateOf(false) }
    var stageDisc by remember(profile.id, replayTrigger) { mutableStateOf(false) }
    var stageRecap by remember(profile.id, replayTrigger) { mutableStateOf(false) }

    LaunchedEffect(profile.id, replayTrigger) {
        stageHeader = false
        stageActions = false
        stageSongs = false
        stageDisc = false
        stageRecap = false
        delay(50)
        stageHeader = true
        delay(220)
        stageActions = true
        delay(80)
        stageSongs = true
        delay(120)
        stageDisc = true
        delay(200)
        stageRecap = true
    }

    fun launchFullSong(songId: String) {
        playedQueueSong = true
        preview?.stopAndRestore(resumeMain = false)
        onPlaySong(songId)
    }

    if (zoomAvatar) {
        WhatsAppAvatarZoomDialog(
            profile = profile,
            onDismiss = { zoomAvatar = false },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetDarkBg,
        dragHandle = null,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(SheetDarkBg),
        ) {
            // Top blurred artwork / photo silhouette fading smoothly into #0C0C0E
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(350.dp)
                    .clipToBounds(),
            ) {
                if (!backdropUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = backdropUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.25f
                                scaleY = 1.25f
                            }
                            .alpha(0.45f)
                            .blur(34.dp),
                    )
                }
                // Adaptive soft ambient bloom keyed to #1 song palette
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(adaptiveAccent.copy(alpha = 0.20f), Color.Transparent),
                                center = Offset(320f, 180f),
                                radius = 780f,
                            )
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to SheetDarkBg.copy(alpha = 0.18f),
                                0.62f to SheetDarkBg.copy(alpha = 0.70f),
                                1.0f to SheetDarkBg,
                            )
                        ),
                )
            }

            // Thin translucent SanfaLyra logo vector watermark drifting slowly in top-right
            SanfaLogoWatermark(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 26.dp, y = (-16).dp)
                    .size(188.dp),
            )

            // Foreground scrolling sheet content
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 18.dp, bottom = 28.dp),
            ) {
                // Header Row: Left 74dp Avatar (DROP) + Bold Name / Handle / Bio (WORD_RISE) + Close Icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AvatarDropContainer(visible = stageHeader) {
                        ProfileAvatarCircle(
                            profile = profile,
                            isMe = isMe,
                            uploadingAvatar = uploadingAvatar,
                            onClick = {
                                if (isMe) {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                } else {
                                    zoomAvatar = true
                                }
                            },
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        RecapWordReveal(visible = stageHeader, delayMs = 60) {
                            Text(
                                text = profile.displayName,
                                fontSize = 22.sp,
                                lineHeight = 26.sp,
                                letterSpacing = (-0.3).sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        RecapWordReveal(visible = stageHeader, delayMs = 120) {
                            Text(
                                text = "@${profile.username}",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (profile.bio.isNotBlank()) {
                            RecapWordReveal(visible = stageHeader, delayMs = 170) {
                                Text(
                                    text = profile.bio,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.80f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 1.dp),
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.Top)
                            .size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Clean Action Pill Row (Spotify-style pills + Equalizer toggle + Replay button)
                AnimatedVisibility(
                    visible = stageActions,
                    enter = fadeIn(tween(340, easing = RecapMotion.Ease)) +
                        slideInVertically(
                            animationSpec = tween(420, easing = RecapMotion.Spring),
                            initialOffsetY = { it / 3 },
                        ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!isMe && onOpenChat != null) {
                                CleanBorderedPill(
                                    text = stringResource(R.string.social_open_chat),
                                    onClick = {
                                        onDismiss()
                                        onOpenChat()
                                    },
                                )
                            }
                            if (!isMe && profile.effectiveInRoom(nowMs) && onRequestRoomJoin != null) {
                                val waiting = roomKnockStatus == "pending"
                                CleanTintedPill(
                                    text = stringResource(
                                        if (waiting) R.string.social_request_join_waiting else R.string.social_request_join_room
                                    ),
                                    enabled = !waiting,
                                    onClick = onRequestRoomJoin,
                                )
                            }
                            if (isMe && onEditProfile != null) {
                                CleanBorderedPill(
                                    text = stringResource(R.string.social_edit_profile),
                                    icon = Icons.Rounded.Edit,
                                    onClick = onEditProfile,
                                )
                            }
                            if (isMe && onShareProfile != null) {
                                CleanTintedPill(
                                    text = stringResource(R.string.social_share_profile),
                                    icon = Icons.Rounded.Share,
                                    onClick = onShareProfile,
                                )
                            }
                            if (preview != null && topSong != null) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.11f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .height(32.dp)
                                        .clip(CircleShape)
                                        .clickable { preview.toggleMute() },
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                    ) {
                                        if (previewBuffering) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(13.dp),
                                                strokeWidth = 1.6.dp,
                                                color = Color.White,
                                            )
                                        } else {
                                            AnimatedWaveBars(
                                                active = previewPlaying && !previewMuted,
                                                color = Color.White.copy(alpha = if (previewPlaying && !previewMuted) 0.95f else 0.45f),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (!isMe && onRemoveFriend != null) {
                                IconButton(onClick = onRemoveFriend, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonRemove,
                                        contentDescription = stringResource(R.string.social_remove_friend),
                                        tint = Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = { replayTrigger += 1 },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }

                // Subtle live-track bar only if currently listening to a different song than #1
                val showLiveOtherTrack = !isMe &&
                    profile.effectiveShowTrack(nowMs) &&
                    profile.currentSongId != topSong?.id
                if (showLiveOtherTrack && stageSongs) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { launchFullSong(profile.currentSongId!!) }
                            .padding(vertical = 4.dp),
                    ) {
                        AnimatedWaveBars(active = true, color = adaptiveAccent)
                        Text(
                            text = listOfNotNull(
                                profile.currentSongTitle,
                                profile.currentSongArtist?.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.social_play_song),
                            tint = Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Section 1: Favorite Songs (Vinyl #1 Spotlight + Borderless Clean Cover Rows)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RecapWordReveal(visible = stageSongs) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.social_profile_favorites),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.2).sp,
                                color = Color.White,
                            )
                            if (isMe && onPinSongClick != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.social_profile_pin_song),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = adaptiveAccent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(onClick = onPinSongClick)
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                    if (hasPinnedOverride && onResetAutoPin != null) {
                                        Text(
                                            text = stringResource(R.string.social_profile_auto_short),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White.copy(alpha = 0.58f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable(onClick = onResetAutoPin)
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (topSong != null) {
                        VinylSpotlightRow(
                            visible = stageSongs,
                            discOut = stageDisc,
                            song = topSong,
                            accentColor = adaptiveAccent,
                            isSpinning = (previewPlaying && !previewMuted) || ((if (isMe) profile.isPlaying else profile.effectiveIsPlaying(nowMs)) && !previewMuted),
                            isPreviewPlaying = previewPlaying && !previewMuted,
                            hasPreview = preview != null,
                            onTogglePreview = { preview?.togglePlayPause() },
                            onPlayFull = { launchFullSong(topSong.id) },
                        )

                        profile.favoriteSongs.drop(1).forEachIndexed { idx, song ->
                            BorderlessFavoriteRow(
                                song = song,
                                visible = stageSongs,
                                delayMs = 110 + idx * 80,
                                onPlay = { launchFullSong(song.id) },
                            )
                        }
                    } else if (stageSongs) {
                        Text(
                            text = stringResource(R.string.social_profile_empty_favorites),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    }
                }

                // Section 2: Listening Recap (Minutes Listened & Streams in Adaptive Accent + 2-Column Top Lists)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(
                        thickness = 0.8.dp,
                        color = Color.White.copy(alpha = 0.10f),
                    )

                    RecapWordReveal(visible = stageRecap) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.social_profile_recap),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.2).sp,
                                color = Color.White,
                            )
                            if (matchPercent != null) {
                                Text(
                                    text = stringResource(R.string.social_profile_match_pct, matchPercent),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveAccent,
                                )
                            }
                        }
                    }

                    val stats = profile.statsSummary
                    val targetMinutes = stats?.let {
                        if (it.totalMinutes > 0) it.totalMinutes else it.totalHours * 60
                    } ?: 0
                    val targetStreams = stats?.totalPlays ?: 0

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        RecapBigCounterColumn(
                            label = stringResource(R.string.social_profile_minutes_listened),
                            target = targetMinutes,
                            active = stageRecap,
                            durationMs = 740,
                            accentColor = adaptiveAccent,
                            modifier = Modifier.weight(1f),
                        )
                        RecapBigCounterColumn(
                            label = stringResource(R.string.social_profile_streams),
                            target = targetStreams,
                            active = stageRecap,
                            durationMs = 820,
                            accentColor = adaptiveAccent,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        RecapRankedColumn(
                            title = stringResource(R.string.social_profile_top_artists),
                            items = profile.topArtists.take(3).map { it.name },
                            visible = stageRecap,
                            baseDelayMs = 100,
                            modifier = Modifier.weight(1f),
                        )
                        RecapRankedColumn(
                            title = stringResource(R.string.social_profile_top_songs),
                            items = profile.favoriteSongs.take(3).map { it.title },
                            visible = stageRecap,
                            baseDelayMs = 170,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** Extracts a vibrant, dark-background-friendly accent from the #1 song or cover art. */
@Composable
private fun rememberArtworkAccent(
    context: Context,
    artworkUrl: String?,
): androidx.compose.runtime.State<Color> {
    var extracted by remember(artworkUrl) { mutableStateOf(DefaultAccentSilver) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            extracted = DefaultAccentSilver
            return@LaunchedEffect
        }
        val color = withContext(Dispatchers.IO) {
            runCatching {
                val res = context.imageLoader.execute(
                    ImageRequest.Builder(context)
                        .data(artworkUrl)
                        .size(128)
                        .allowHardware(false)
                        .build()
                )
                val bmp = res.image?.toBitmap() ?: return@runCatching DefaultAccentSilver
                val palette = Palette.from(bmp)
                    .maximumColorCount(12)
                    .clearFilters()
                    .generate()
                val swatches = palette.swatches.associate { it.rgb to it.population }
                val scoredRgb = if (swatches.isNotEmpty()) {
                    Score.score(swatches, 1, 0xFF94A3B8.toInt(), true).firstOrNull()
                } else null
                val rawRgb = palette.vibrantSwatch?.rgb
                    ?: palette.lightVibrantSwatch?.rgb
                    ?: scoredRgb
                    ?: palette.dominantSwatch?.rgb
                    ?: return@runCatching DefaultAccentSilver

                val hsl = FloatArray(3)
                ColorUtils.colorToHSL(rawRgb, hsl)
                if (hsl[1] < 0.14f) {
                    DefaultAccentSilver
                } else {
                    hsl[1] = hsl[1].coerceIn(0.52f, 0.92f)
                    hsl[2] = hsl[2].coerceIn(0.60f, 0.76f)
                    Color(ColorUtils.HSLToColor(hsl))
                }
            }.getOrDefault(DefaultAccentSilver)
        }
        extracted = color
    }

    return animateColorAsState(
        targetValue = extracted,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "adaptiveProfileAccent",
    )
}

@Composable
private fun SanfaLogoWatermark(modifier: Modifier = Modifier) {
    val logoPath: Path = remember {
        PathParser().parsePathString(SANFA_SMOOTH_LEAD_PATH).toPath()
    }
    val drift = rememberInfiniteTransition(label = "sanfaLogoDrift")
    val phase by drift.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(15000, easing = LinearEasing), RepeatMode.Restart),
        label = "driftPhase",
    )

    Canvas(modifier = modifier) {
        val sx = size.width / 100f
        val sy = size.height / 100f
        val rot = -9f + 3f * sin(phase)
        val dx = 6f * sin(phase * 0.7f)
        val dy = -8f * sin(phase)

        withTransform({
            translate(left = dx, top = dy)
            rotate(degrees = rot, pivot = Offset(size.width / 2f, size.height / 2f))
            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
        }) {
            drawPath(
                path = logoPath,
                color = Color.White.copy(alpha = 0.085f),
                style = Stroke(width = 1.15f),
            )
        }
        withTransform({
            translate(left = dx - 7f * sx, top = dy + 2f * sy)
            rotate(degrees = rot, pivot = Offset(size.width / 2f, size.height / 2f))
            scale(scaleX = sx * 0.90f, scaleY = sy * 0.90f, pivot = Offset.Zero)
        }) {
            drawPath(
                path = logoPath,
                color = Color.White.copy(alpha = 0.030f),
            )
        }
    }
}

@Composable
private fun AvatarDropContainer(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.86f,
        animationSpec = tween(580, easing = RecapMotion.Bouncy),
        label = "avatarScale",
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else -44f,
        animationSpec = tween(580, easing = RecapMotion.Bouncy),
        label = "avatarY",
    )
    val rotation by animateFloatAsState(
        targetValue = if (visible) 0f else 8f,
        animationSpec = tween(580, easing = RecapMotion.Settle),
        label = "avatarRot",
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(320, easing = RecapMotion.Ease),
        label = "avatarAlpha",
    )
    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha
            scaleX = scale
            scaleY = scale
            translationY = offsetY
            rotationZ = rotation
        }
    ) {
        content()
    }
}

@Composable
private fun RecapWordReveal(
    visible: Boolean,
    delayMs: Int = 0,
    content: @Composable () -> Unit,
) {
    var shown by remember(visible) { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) {
            shown = false
        } else {
            if (delayMs > 0) delay(delayMs.toLong())
            shown = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(500, easing = RecapMotion.Spring),
        label = "wordRise",
    )
    Box(modifier = Modifier.clipToBounds()) {
        Box(
            modifier = Modifier.graphicsLayer {
                alpha = progress.coerceIn(0f, 1f)
                translationY = (1f - progress) * 44f
            }
        ) {
            content()
        }
    }
}

@Composable
private fun ProfileAvatarCircle(
    profile: SocialProfile,
    isMe: Boolean,
    uploadingAvatar: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(76.dp)
            .clickable(enabled = !uploadingAvatar, onClick = onClick),
    ) {
        if (!profile.avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = profile.avatarUrl,
                contentDescription = profile.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .background(NeutralSurfaceFallback)
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .background(NeutralSurfaceFallback)
                    .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = profile.displayName,
                    tint = Color.White.copy(alpha = 0.62f),
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        if (uploadingAvatar) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.60f)),
            ) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
            }
        } else if (isMe) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(NeutralSurfaceFallback)
                    .border(1.2.dp, Color.White.copy(alpha = 0.30f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoCamera,
                    contentDescription = stringResource(R.string.social_change_avatar),
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun CleanBorderedPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    Surface(
        color = Color.Transparent,
        shape = CircleShape,
        modifier = Modifier
            .height(32.dp)
            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 14.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CleanTintedPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        color = Color.White.copy(alpha = if (enabled) 0.12f else 0.06f),
        shape = CircleShape,
        modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 13.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (enabled) 0.90f else 0.45f),
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = if (enabled) 0.92f else 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VinylSpotlightRow(
    visible: Boolean,
    discOut: Boolean,
    song: ProfileFavoriteSong,
    accentColor: Color,
    isSpinning: Boolean,
    isPreviewPlaying: Boolean,
    hasPreview: Boolean,
    onTogglePreview: () -> Unit,
    onPlayFull: () -> Unit,
) {
    var angleDeg by remember(song.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(isSpinning, song.id) {
        if (!isSpinning) return@LaunchedEffect
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val dtSec = (nowNs - lastNs) / 1_000_000_000f
                    angleDeg = (angleDeg + dtSec * 56f) % 360f
                }
                lastNs = nowNs
            }
        }
    }

    val rowScale by animateFloatAsState(
        targetValue = if (visible) 1f else 1.12f,
        animationSpec = tween(480, easing = RecapMotion.SlapEasing),
        label = "spotlightSlapScale",
    )
    val rowAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(320, easing = RecapMotion.Ease),
        label = "spotlightAlpha",
    )
    val discSlideX by animateFloatAsState(
        targetValue = if (discOut) 24f else 0f,
        animationSpec = tween(700, easing = RecapMotion.Spring),
        label = "discSlideX",
    )
    val discIntroRot by animateFloatAsState(
        targetValue = if (discOut) 0f else -80f,
        animationSpec = tween(700, easing = RecapMotion.Spring),
        label = "discIntroRot",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = rowAlpha
                scaleX = rowScale
                scaleY = rowScale
            }
            .clip(RoundedCornerShape(10.dp))
            .clickable { if (hasPreview) onTogglePreview() else onPlayFull() }
            .padding(vertical = 2.dp),
    ) {
        // Cover Sleeve + Peeking Spinning Vinyl (clean silhouette, no cartoon tonearm)
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .width(78.dp)
                .height(54.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(x = discSlideX.dp)
                    .size(50.dp)
                    .graphicsLayer { rotationZ = angleDeg + discIntroRot },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color(0xFF141418),
                                Color(0xFF282A34),
                                Color(0xFF0E0E12),
                                Color(0xFF242630),
                                Color(0xFF141418),
                            )
                        ),
                        radius = r,
                    )
                    drawCircle(color = Color.White.copy(alpha = 0.14f), radius = r * 0.86f, style = Stroke(1.0f))
                    drawCircle(color = Color.White.copy(alpha = 0.09f), radius = r * 0.68f, style = Stroke(0.9f))
                    drawCircle(color = Color.White.copy(alpha = 0.09f), radius = r * 0.50f, style = Stroke(0.9f))
                    drawCircle(color = accentColor.copy(alpha = 0.85f), radius = r * 0.28f)
                    drawCircle(color = SheetDarkBg, radius = r * 0.09f)
                }
                if (!song.artwork.isNullOrBlank()) {
                    AsyncImage(
                        model = song.artwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape),
                    )
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(SheetDarkBg),
                    )
                }
            }

            // Album Sleeve in front
            if (!song.artwork.isNullOrBlank()) {
                AsyncImage(
                    model = song.artwork,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(NeutralSurfaceFallback)
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(NeutralSurfaceFallback)
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (song.artist.isNotBlank()) {
                Text(
                    text = song.artist,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.60f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        IconButton(
            onClick = if (hasPreview) onTogglePreview else onPlayFull,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                imageVector = if (hasPreview && isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.social_play_song),
                tint = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun BorderlessFavoriteRow(
    song: ProfileFavoriteSong,
    visible: Boolean,
    delayMs: Int,
    onPlay: () -> Unit,
) {
    var shown by remember(visible, song.id) { mutableStateOf(false) }
    LaunchedEffect(visible, song.id) {
        if (!visible) {
            shown = false
        } else {
            delay(delayMs.toLong())
            shown = true
        }
    }

    val slideX by animateFloatAsState(
        targetValue = if (shown) 0f else -28f,
        animationSpec = tween(440, easing = RecapMotion.Spring),
        label = "favSlideX",
    )
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(300, easing = RecapMotion.Ease),
        label = "favAlpha",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = alpha
                translationX = slideX
            }
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onPlay)
            .padding(vertical = 2.dp),
    ) {
        if (!song.artwork.isNullOrBlank()) {
            AsyncImage(
                model = song.artwork,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeutralSurfaceFallback)
                    .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(8.dp)),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeutralSurfaceFallback)
                    .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(8.dp)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.60f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (song.artist.isNotBlank()) {
                Text(
                    text = song.artist,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = stringResource(R.string.social_play_song),
            tint = Color.White.copy(alpha = 0.42f),
            modifier = Modifier
                .padding(end = 4.dp)
                .size(16.dp),
        )
    }
}

@Composable
private fun RecapBigCounterColumn(
    label: String,
    target: Int,
    active: Boolean,
    durationMs: Int,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    var displayed by remember(target, active) { mutableIntStateOf(0) }
    val landScale = remember(target, active) { Animatable(1f) }

    LaunchedEffect(target, active) {
        if (!active) {
            displayed = 0
            landScale.snapTo(1f)
            return@LaunchedEffect
        }
        if (target <= 0) {
            displayed = 0
            return@LaunchedEffect
        }
        val anim = Animatable(0f)
        anim.animateTo(
            targetValue = target.toFloat(),
            animationSpec = tween(durationMillis = durationMs, easing = RecapMotion.CountInEasing),
        ) {
            displayed = value.roundToInt()
        }
        landScale.animateTo(1.08f, tween(180, easing = RecapMotion.LandEasing))
        landScale.animateTo(1.0f, tween(240, easing = RecapMotion.Ease))
    }

    val formatted = remember(displayed) {
        NumberFormat.getIntegerInstance().format(displayed)
    }

    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.80f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatted,
            fontSize = 28.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp,
            color = accentColor,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
            modifier = Modifier
                .padding(top = 2.dp)
                .graphicsLayer {
                    scaleX = landScale.value
                    scaleY = landScale.value
                },
        )
    }
}

@Composable
private fun RecapRankedColumn(
    title: String,
    items: List<String>,
    visible: Boolean,
    baseDelayMs: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier,
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.90f),
        )
        if (items.isEmpty()) {
            Text(
                text = "—",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.50f),
            )
        } else {
            items.forEachIndexed { idx, label ->
                var rowShown by remember(visible, label, idx) { mutableStateOf(false) }
                LaunchedEffect(visible, label, idx) {
                    if (!visible) {
                        rowShown = false
                    } else {
                        delay((baseDelayMs + idx * 70).toLong())
                        rowShown = true
                    }
                }
                val alpha by animateFloatAsState(
                    targetValue = if (rowShown) 1f else 0f,
                    animationSpec = tween(260, easing = RecapMotion.Ease),
                    label = "rankedAlpha",
                )
                val slideX by animateFloatAsState(
                    targetValue = if (rowShown) 0f else -18f,
                    animationSpec = tween(360, easing = RecapMotion.Spring),
                    label = "rankedSlide",
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.graphicsLayer {
                        this.alpha = alpha
                        translationX = slideX
                    },
                ) {
                    Text(
                        text = "${idx + 1}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.76f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedWaveBars(
    active: Boolean,
    color: Color,
) {
    val transition = rememberInfiniteTransition(label = "waveBars")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.98f,
        animationSpec = infiniteRepeatable(tween(370, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b3",
    )
    val bars = if (active) listOf(bar1, bar2, bar3) else listOf(0.4f, 0.4f, 0.4f)
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.height(12.dp),
    ) {
        bars.forEach { h ->
            Box(
                modifier = Modifier
                    .width(2.2.dp)
                    .height((12f * h).dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
private fun WhatsAppAvatarZoomDialog(
    profile: SocialProfile,
    onDismiss: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.80f,
        animationSpec = tween(360, easing = RecapMotion.Bouncy),
        label = "waZoomScale",
    )
    val bgAlpha by animateFloatAsState(
        targetValue = if (shown) 0.94f else 0f,
        animationSpec = tween(260),
        label = "waZoomAlpha",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = bgAlpha))
                .clickable(onClick = onDismiss),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            ) {
                if (!profile.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = profile.avatarUrl,
                        contentDescription = profile.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(240.dp)
                            .clip(CircleShape)
                            .background(NeutralSurfaceFallback)
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(220.dp)
                            .clip(CircleShape)
                            .background(NeutralSurfaceFallback)
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = profile.displayName,
                            tint = Color.White.copy(alpha = 0.62f),
                            modifier = Modifier.size(96.dp),
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 44.dp),
            ) {
                Text(
                    text = profile.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = "@${profile.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(20.dp),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White)
            }
        }
    }
}
