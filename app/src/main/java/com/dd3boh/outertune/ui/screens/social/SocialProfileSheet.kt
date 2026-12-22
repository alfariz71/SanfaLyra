/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.screens.social

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.dd3boh.outertune.LocalPlayerConnection
import com.dd3boh.outertune.R
import com.dd3boh.outertune.social.CloudinaryUploader
import com.dd3boh.outertune.social.ProfileAudioPreview
import com.dd3boh.outertune.social.ProfileFavoriteSong
import com.dd3boh.outertune.social.SocialProfile
import com.dd3boh.outertune.social.SocialRepository
import com.dd3boh.outertune.ui.screens.recap.RecapMotion
import com.dd3boh.outertune.utils.Toaster
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
    val service = LocalPlayerConnection.current?.service

    var zoomAvatar by remember { mutableStateOf(false) }
    var uploadingAvatar by remember { mutableStateOf(false) }
    var playedQueueSong by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null || uploadingAvatar) return@rememberLauncherForActivityResult
        scope.launch {
            uploadingAvatar = true
            val url = CloudinaryUploader.uploadImage(context, uri, maxDimension = 512, quality = 85).getOrNull()
            if (url != null) {
                SocialRepository.saveProfile(profile.username, profile.displayName, url)
                    .onSuccess { Toaster.show(context, R.string.social_profile_saved, Toast.LENGTH_SHORT) }
            } else {
                Toaster.show(context, R.string.social_upload_failed, Toast.LENGTH_SHORT)
            }
            uploadingAvatar = false
        }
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

    // Dedicated ExoPlayer preview of user's #1 anthem song; pauses & restores main player cleanly.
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

    // Recap-inspired choreographed entrance timed after the sheet rises into view
    var stage1 by remember(profile.id) { mutableStateOf(false) }
    var stage2 by remember(profile.id) { mutableStateOf(false) }
    var stage3 by remember(profile.id) { mutableStateOf(false) }
    var stage4 by remember(profile.id) { mutableStateOf(false) }

    LaunchedEffect(profile.id) {
        delay(150)
        stage1 = true
        delay(180)
        stage2 = true
        delay(190)
        stage3 = true
        delay(140)
        stage4 = true
    }

    val backdropUrl = profile.currentSongArtwork
        ?: topSong?.artwork
        ?: profile.avatarUrl
    val matchPercent = remember(myProfile, profile) {
        if (isMe) null else SocialRepository.computeMusicMatchPercent(myProfile, profile)
    }

    val auroraTransition = rememberInfiniteTransition(label = "profileAurora")
    val auroraPhase by auroraTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "auroraPhase",
    )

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
        containerColor = Color(0xFF0E1016),
        dragHandle = null,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Color(0xFF0E1016)),
        ) {
            if (!backdropUrl.isNullOrBlank()) {
                AsyncImage(
                    model = backdropUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.36f)
                        .blur(48.dp),
                )
            }

            // Soft breathing aurora blobs behind translucent glass
            Canvas(modifier = Modifier.matchParentSize()) {
                val c1 = Offset(
                    x = size.width * (0.28f + 0.14f * cos(auroraPhase)),
                    y = size.height * (0.18f + 0.06f * sin(auroraPhase)),
                )
                val c2 = Offset(
                    x = size.width * (0.76f - 0.12f * sin(auroraPhase)),
                    y = size.height * (0.45f + 0.08f * cos(auroraPhase)),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF7C3AED).copy(alpha = 0.24f), Color.Transparent),
                        center = c1,
                        radius = size.width * 0.65f,
                    ),
                    radius = size.width * 0.65f,
                    center = c1,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF0EA5E9).copy(alpha = 0.18f), Color.Transparent),
                        center = c2,
                        radius = size.width * 0.55f,
                    ),
                    radius = size.width * 0.55f,
                    center = c2,
                )
            }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF141724).copy(alpha = 0.45f),
                                Color(0xFF0B0D13).copy(alpha = 0.92f),
                            )
                        )
                    ),
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .padding(bottom = 22.dp),
            ) {
                // Top audio + quick action controls bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (preview != null && topSong != null) {
                        Surface(
                            color = Color.White.copy(alpha = 0.10f),
                            shape = CircleShape,
                            modifier = Modifier
                                .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .clip(CircleShape)
                                .clickable { preview.toggleMute() },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                if (previewBuffering) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 1.8.dp,
                                        color = Color.White,
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (previewMuted || !previewPlaying) {
                                            Icons.AutoMirrored.Rounded.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        },
                                        contentDescription = null,
                                        tint = if (previewPlaying && !previewMuted) Color(0xFF34D399) else Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        when {
                                            previewBuffering -> R.string.social_preview_loading
                                            previewPlaying && !previewMuted -> R.string.social_preview_playing
                                            else -> R.string.social_preview_paused
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isMe && onShareProfile != null) {
                            IconButton(onClick = onShareProfile, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (isMe && onEditProfile != null) {
                            IconButton(onClick = onEditProfile, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.social_edit_profile), tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
                        }
                    }
                }

                // Stage 1: Bouncy Avatar + Settle Identity
                AnimatedVisibility(
                    visible = stage1,
                    enter = fadeIn(tween(380, easing = RecapMotion.Ease)) +
                        scaleIn(
                            initialScale = 0.82f,
                            animationSpec = tween(520, easing = RecapMotion.Bouncy),
                        ) +
                        slideInVertically(
                            animationSpec = tween(520, easing = RecapMotion.Settle),
                            initialOffsetY = { -it / 4 },
                        ),
                ) {
                    ProfileHeaderBlock(
                        profile = profile,
                        isMe = isMe,
                        uploadingAvatar = uploadingAvatar,
                        onTapAvatar = {
                            if (isMe) {
                                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            } else {
                                zoomAvatar = true
                            }
                        },
                    )
                }

                // Stage 2: Slap-in Spinning Vinyl Turntable + Live Bar
                AnimatedVisibility(
                    visible = stage2,
                    enter = fadeIn(tween(360, easing = RecapMotion.Ease)) +
                        scaleIn(
                            initialScale = 0.90f,
                            animationSpec = tween(500, easing = RecapMotion.SlapEasing),
                        ) +
                        slideInVertically(
                            animationSpec = tween(520, easing = RecapMotion.Settle),
                            initialOffsetY = { it / 3 },
                        ),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val showLive = profile.status != "offline" &&
                            !profile.currentSongId.isNullOrBlank() &&
                            !profile.currentSongTitle.isNullOrBlank()
                        if (showLive) {
                            LiveListeningGlassBar(
                                profile = profile,
                                onPlaySong = { launchFullSong(profile.currentSongId!!) },
                            )
                        }

                        if (topSong != null) {
                            VinylTurntableHeroCard(
                                song = topSong,
                                isSpinning = previewPlaying || profile.isPlaying,
                                isTonearmEngaged = previewPlaying && !previewMuted,
                                hasPreview = preview != null,
                                onTogglePreview = { preview?.togglePlayPause() },
                                onPlayFull = { launchFullSong(topSong.id) },
                            )
                        } else {
                            Surface(
                                color = Color.White.copy(alpha = 0.06f),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp)),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(16.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Album,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.social_profile_empty_favorites),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.72f),
                                    )
                                }
                            }
                        }

                        if (isMe && onPinSongClick != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = onPinSongClick,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.social_profile_pin_song))
                                }
                                if (hasPinnedOverride && onResetAutoPin != null) {
                                    TextButton(onClick = onResetAutoPin) {
                                        Text(stringResource(R.string.social_profile_pin_auto))
                                    }
                                }
                            }
                        }
                    }
                }

                // Stage 3: Count-up Stats Pills
                AnimatedVisibility(
                    visible = stage3,
                    enter = fadeIn(tween(340, easing = RecapMotion.Ease)) +
                        slideInVertically(
                            animationSpec = tween(520, easing = RecapMotion.Settle),
                            initialOffsetY = { it / 3 },
                        ),
                ) {
                    StatsGlassPillsRow(
                        profile = profile,
                        matchPercent = matchPercent,
                        animateCounts = stage3,
                    )
                }

                // Stage 4: Staggered Favorite Songs + Action Buttons
                AnimatedVisibility(
                    visible = stage4,
                    enter = fadeIn(tween(360, easing = RecapMotion.Ease)) +
                        slideInVertically(
                            animationSpec = tween(540, easing = RecapMotion.Settle),
                            initialOffsetY = { it / 4 },
                        ),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val restFavorites = profile.favoriteSongs.drop(1)
                        if (restFavorites.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.social_profile_favorites),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.78f),
                                )
                                restFavorites.forEachIndexed { idx, song ->
                                    StaggeredFavoriteSongRow(
                                        rank = idx + 2,
                                        delayMs = idx * 75,
                                        song = song,
                                        onPlay = { launchFullSong(song.id) },
                                    )
                                }
                            }
                        }

                        if (!isMe) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            ) {
                                if (onOpenChat != null) {
                                    Button(
                                        onClick = {
                                            onDismiss()
                                            onOpenChat()
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Chat,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.social_open_chat))
                                    }
                                }
                                if (profile.inRoom && onRequestRoomJoin != null) {
                                    val waiting = roomKnockStatus == "pending"
                                    FilledTonalButton(
                                        enabled = !waiting,
                                        onClick = onRequestRoomJoin,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            if (waiting) Icons.Rounded.HourglassTop else Icons.Rounded.Group,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(
                                                if (waiting) R.string.social_request_join_waiting else R.string.social_request_join_room
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (onRemoveFriend != null) {
                                    FilledTonalIconButton(onClick = onRemoveFriend) {
                                        Icon(
                                            Icons.Rounded.PersonRemove,
                                            contentDescription = stringResource(R.string.social_remove_friend),
                                            tint = MaterialTheme.colorScheme.error,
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
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                            .clip(RoundedCornerShape(24.dp)),
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(220.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Text(
                            text = profile.displayName.firstOrNull()?.uppercase() ?: "?",
                            style = MaterialTheme.typography.displayLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 40.dp),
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

@Composable
private fun ProfileHeaderBlock(
    profile: SocialProfile,
    isMe: Boolean,
    uploadingAvatar: Boolean,
    onTapAvatar: () -> Unit,
) {
    val ringColor = when {
        profile.inRoom || profile.status == "listening" || profile.isPlaying -> Color(0xFF34D399)
        profile.status == "online" -> Color(0xFF60A5FA)
        else -> Color.White.copy(alpha = 0.24f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(96.dp)
                .clickable(enabled = !uploadingAvatar, onClick = onTapAvatar),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .border(2.5.dp, ringColor, CircleShape)
                    .padding(4.dp),
            ) {
                AvatarCircle(
                    name = profile.displayName,
                    status = if (profile.inRoom) "listening" else profile.status,
                    avatarUrl = profile.avatarUrl,
                    sizeDp = 82,
                )
            }
            if (uploadingAvatar) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp, color = Color.White)
                }
            } else if (isMe) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .border(2.dp, Color(0xFF0E1016), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = stringResource(R.string.social_change_avatar),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = profile.displayName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "@${profile.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.68f),
                )
                val statusLabel = when {
                    profile.inRoom -> stringResource(R.string.social_in_listen_together)
                    profile.status == "online" || profile.status == "listening" || profile.isPlaying ->
                        stringResource(R.string.social_status_online)
                    else -> stringResource(R.string.social_status_offline)
                }
                Surface(
                    color = ringColor.copy(alpha = 0.16f),
                    shape = CircleShape,
                    modifier = Modifier.border(0.8.dp, ringColor.copy(alpha = 0.45f), CircleShape),
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = ringColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }

        if (profile.bio.isNotBlank()) {
            Text(
                text = profile.bio,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LiveListeningGlassBar(
    profile: SocialProfile,
    onPlaySong: () -> Unit,
) {
    Surface(
        color = Color(0xFF34D399).copy(alpha = 0.13f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(0.8.dp, Color(0xFF34D399).copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(10.dp),
        ) {
            if (!profile.currentSongArtwork.isNullOrBlank()) {
                AsyncImage(
                    model = profile.currentSongArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.1f)),
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color(0xFF34D399))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AnimatedWaveBars(active = true, color = Color(0xFF34D399))
                    Text(
                        text = profile.currentSongTitle.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val artist = profile.currentSongArtist.orEmpty()
                if (artist.isNotBlank()) {
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FilledTonalIconButton(onClick = onPlaySong, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.social_play_song))
            }
        }
    }
}

@Composable
private fun VinylTurntableHeroCard(
    song: ProfileFavoriteSong,
    isSpinning: Boolean,
    isTonearmEngaged: Boolean,
    hasPreview: Boolean,
    onTogglePreview: () -> Unit,
    onPlayFull: () -> Unit,
) {
    // Keep angle seamless across play/pause without snapping back to 0
    var angleDeg by remember(song.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(isSpinning, song.id) {
        if (!isSpinning) return@LaunchedEffect
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val dtSec = (nowNs - lastNs) / 1_000_000_000f
                    angleDeg = (angleDeg + dtSec * 52f) % 360f
                }
                lastNs = nowNs
            }
        }
    }

    val tonearmDeg by animateFloatAsState(
        targetValue = if (isTonearmEngaged) 4f else -28f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
        label = "tonearm",
    )

    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 0.9.dp,
                brush = Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.07f))
                ),
                shape = RoundedCornerShape(24.dp),
            )
            .clickable { if (hasPreview) onTogglePreview() else onPlayFull() },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            // Cover + Spinning Vinyl + Animated Tonearm
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .width(126.dp)
                    .height(88.dp),
            ) {
                // Vinyl disc
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset(x = 38.dp)
                        .size(82.dp)
                        .graphicsLayer { rotationZ = angleDeg },
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val r = size.minDimension / 2f
                        drawCircle(
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color(0xFF121318),
                                    Color(0xFF343846),
                                    Color(0xFF101116),
                                    Color(0xFF2D313E),
                                    Color(0xFF121318),
                                )
                            ),
                            radius = r,
                        )
                        drawCircle(color = Color.White.copy(alpha = 0.16f), radius = r * 0.86f, style = Stroke(1.3f))
                        drawCircle(color = Color.White.copy(alpha = 0.11f), radius = r * 0.70f, style = Stroke(1.0f))
                        drawCircle(color = Color.White.copy(alpha = 0.10f), radius = r * 0.54f, style = Stroke(1.0f))
                        drawCircle(color = Color(0xFF7C3AED), radius = r * 0.28f)
                        drawCircle(color = Color(0xFF0D0F14), radius = r * 0.08f)
                    }
                }

                // Album Sleeve
                if (!song.artwork.isNullOrBlank()) {
                    AsyncImage(
                        model = song.artwork,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(82.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(0.9.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp)),
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(82.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1E2230)),
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White)
                    }
                }

                // Pivoting Turntable Tonearm
                Canvas(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(width = 34.dp, height = 56.dp)
                        .graphicsLayer {
                            rotationZ = tonearmDeg
                            transformOrigin = TransformOrigin(0.75f, 0.12f)
                        },
                ) {
                    val pivot = Offset(size.width * 0.75f, size.height * 0.12f)
                    val elbow = Offset(size.width * 0.65f, size.height * 0.66f)
                    val head = Offset(size.width * 0.30f, size.height * 0.88f)
                    drawLine(
                        color = Color(0xFFE2E8F0),
                        start = pivot,
                        end = elbow,
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color(0xFFE2E8F0),
                        start = elbow,
                        end = head,
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(color = Color(0xFF94A3B8), radius = 6f, center = pivot)
                    drawCircle(color = Color(0xFF34D399), radius = 3.5f, center = head)
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.social_profile_anthem),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (isSpinning) {
                        AnimatedWaveBars(active = true, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (hasPreview) {
                    IconButton(onClick = onTogglePreview, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (isTonearmEngaged) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                FilledTonalIconButton(onClick = onPlayFull, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.social_play_song))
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
                    .width(2.5.dp)
                    .height((12f * h).dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
private fun rememberCountUpInt(target: Int, active: Boolean): Int {
    var shown by remember(target) { mutableIntStateOf(if (active) target else 0) }
    LaunchedEffect(target, active) {
        if (!active || target <= 0) {
            shown = 0
            return@LaunchedEffect
        }
        val anim = Animatable(0f)
        anim.animateTo(
            targetValue = target.toFloat(),
            animationSpec = tween(durationMillis = 680, easing = RecapMotion.CountInEasing),
        ) {
            shown = value.roundToInt()
        }
    }
    return shown
}

@Composable
private fun StatsGlassPillsRow(
    profile: SocialProfile,
    matchPercent: Int?,
    animateCounts: Boolean,
) {
    val topArtist = profile.topArtists.firstOrNull()?.name
    val stats = profile.statsSummary
    val animHours = rememberCountUpInt(stats?.totalHours ?: 0, animateCounts)
    val animPlays = rememberCountUpInt(stats?.totalPlays ?: 0, animateCounts)
    val animMatch = rememberCountUpInt(matchPercent ?: 0, animateCounts && matchPercent != null)

    val listeningValue = when {
        stats == null || (stats.totalHours <= 0 && stats.totalPlays <= 0) -> "—"
        stats.totalHours > 0 -> stringResource(R.string.social_profile_plays_hours, animHours, animPlays)
        else -> stringResource(R.string.social_profile_plays_only, animPlays)
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        StatGlassPill(
            icon = Icons.Rounded.Headphones,
            label = stringResource(R.string.social_profile_top_artist),
            value = topArtist ?: "—",
            modifier = Modifier.weight(1f),
        )
        StatGlassPill(
            icon = Icons.Rounded.GraphicEq,
            label = stringResource(R.string.social_profile_listening),
            value = listeningValue,
            modifier = Modifier.weight(1f),
        )
        if (matchPercent != null) {
            StatGlassPill(
                icon = Icons.Rounded.AutoAwesome,
                label = stringResource(R.string.social_profile_match),
                value = stringResource(R.string.social_profile_match_pct, animMatch),
                accent = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatGlassPill(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bg = if (accent) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f)
    val border = if (accent) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f)
    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.border(0.8.dp, border, RoundedCornerShape(16.dp)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (accent) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StaggeredFavoriteSongRow(
    rank: Int,
    delayMs: Int,
    song: ProfileFavoriteSong,
    onPlay: () -> Unit,
) {
    var shown by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id) {
        delay(delayMs.toLong())
        shown = true
    }

    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(320, easing = RecapMotion.Ease)) +
            slideInVertically(
                animationSpec = tween(420, easing = RecapMotion.Settle),
                initialOffsetY = { it / 2 },
            ),
    ) {
        Surface(
            color = Color.White.copy(alpha = 0.06f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                .clickable(onClick = onPlay),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(24.dp),
                )
                if (!song.artwork.isNullOrBlank()) {
                    AsyncImage(
                        model = song.artwork,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.social_play_song),
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
