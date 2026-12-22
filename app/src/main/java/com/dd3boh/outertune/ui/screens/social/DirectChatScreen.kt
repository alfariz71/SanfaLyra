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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.dd3boh.outertune.LocalDatabase
import com.dd3boh.outertune.LocalPlayerAwareWindowInsets
import com.dd3boh.outertune.LocalPlayerConnection
import com.dd3boh.outertune.R
import com.dd3boh.outertune.playback.queues.YouTubeQueue
import com.dd3boh.outertune.social.CloudinaryUploader
import com.dd3boh.outertune.social.DirectMessage
import com.dd3boh.outertune.social.SocialRepository
import com.dd3boh.outertune.together.RoomCode
import com.dd3boh.outertune.ui.component.FloatingTopBar
import com.dd3boh.outertune.ui.component.TopBarActions
import com.dd3boh.outertune.ui.dialog.TogetherInviteDialog
import com.dd3boh.outertune.ui.utils.backToMain
import com.dd3boh.outertune.utils.Toaster
import com.zionhuang.innertube.models.WatchEndpoint
import kotlinx.coroutines.launch

@Composable
fun DirectChatScreen(
    navController: NavController,
    friendId: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val myProfile by SocialRepository.myProfile.collectAsState()
    val friends by SocialRepository.friends.collectAsState()
    val messages by SocialRepository.activeChatMessages.collectAsState()
    val outgoingRoomRequests by SocialRepository.outgoingRoomRequests.collectAsState()

    val friendProfile = remember(friends, friendId) {
        friends.firstOrNull { it.profile.id == friendId }?.profile
    }
    val activeRoom = playerConnection?.service?.together?.collectAsState()?.value

    var draft by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var uploadingPhoto by remember { mutableStateOf(false) }
    var showMusicPicker by rememberSaveable { mutableStateOf(false) }
    var showFriendProfile by rememberSaveable { mutableStateOf(false) }
    var joinRoomCode by remember { mutableStateOf<RoomCode?>(null) }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null || uploadingPhoto) return@rememberLauncherForActivityResult
        scope.launch {
            uploadingPhoto = true
            val url = CloudinaryUploader.uploadImage(context, uri, maxDimension = 1280, quality = 84).getOrNull()
            if (url != null) {
                SocialRepository.sendDirectMessage(
                    friendId = friendId,
                    body = "",
                    imageUrl = url,
                )
            } else {
                Toaster.show(context, R.string.social_upload_failed, Toast.LENGTH_SHORT)
            }
            uploadingPhoto = false
        }
    }

    DisposableEffect(friendId) {
        val job = scope.launch { SocialRepository.openDirectChat(friendId) }
        onDispose {
            job.cancel()
            SocialRepository.closeDirectChat(friendId)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    joinRoomCode?.let { code ->
        TogetherInviteDialog(code = code, playerConnection = playerConnection, onDone = { joinRoomCode = null })
    }

    if (showFriendProfile && friendProfile != null) {
        SocialProfileDetailSheet(
            profile = friendProfile,
            myProfile = myProfile,
            isMe = false,
            roomKnockStatus = outgoingRoomRequests[friendId]?.status,
            onDismiss = { showFriendProfile = false },
            onPlaySong = { songId ->
                playerConnection?.playQueue(
                    YouTubeQueue(WatchEndpoint(videoId = songId))
                )
            },
            onRequestRoomJoin = {
                scope.launch {
                    SocialRepository.requestToJoinRoom(friendId)
                        .onSuccess { Toaster.show(context, R.string.social_room_request_sent, Toast.LENGTH_SHORT) }
                }
            },
        )
    }

    previewImageUrl?.let { imgUrl ->
        Dialog(
            onDismissRequest = { previewImageUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { previewImageUrl = null },
            ) {
                AsyncImage(
                    model = imgUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                )
                IconButton(
                    onClick = { previewImageUrl = null },
                    modifier = Modifier.align(Alignment.TopEnd).padding(20.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White)
                }
            }
        }
    }

    if (showMusicPicker) {
        MusicPickerBottomSheet(
            playerConnection = playerConnection,
            database = database,
            onPickSong = { picked ->
                showMusicPicker = false
                scope.launch {
                    SocialRepository.sendDirectMessage(
                        friendId = friendId,
                        body = picked.title,
                        song = picked,
                    )
                }
            },
            onDismiss = { showMusicPicker = false },
        )
    }

    fun sendText() {
        val text = draft.trim()
        if (text.isEmpty() || sending) return
        draft = ""
        scope.launch {
            sending = true
            SocialRepository.sendDirectMessage(friendId = friendId, body = text)
            sending = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                        .union(WindowInsets.ime)
                ),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                if (messages.isEmpty()) {
                    item(key = "chat_empty") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillParentMaxSize().padding(24.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.social_chat_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        val mine = msg.senderId == myProfile?.id || msg.senderId != friendId
                        ChatBubble(
                            message = msg,
                            mine = mine,
                            onPlaySong = { songId ->
                                playerConnection?.playQueue(
                                    YouTubeQueue(WatchEndpoint(videoId = songId))
                                )
                            },
                            onJoinRoom = { codeStr ->
                                // Host-sent invite inside chat joins directly without Knock-to-Join.
                                RoomCode.parse(codeStr)?.let { joinRoomCode = it }
                            },
                            onOpenImage = { previewImageUrl = it },
                        )
                    }
                }
            }

            if (activeRoom != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                ) {
                    AssistChip(
                        onClick = {
                            scope.launch {
                                SocialRepository.sendDirectMessage(
                                    friendId = friendId,
                                    body = "Listen Together (${activeRoom.code.pretty})",
                                    roomCode = activeRoom.code.pretty,
                                )
                            }
                        },
                        leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text(stringResource(R.string.social_chat_invite_room)) },
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                FilledTonalIconButton(
                    onClick = { showMusicPicker = true },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        Icons.Rounded.LibraryMusic,
                        contentDescription = stringResource(R.string.social_share_any_song),
                    )
                }
                FilledTonalIconButton(
                    enabled = !uploadingPhoto,
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    if (uploadingPhoto) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Rounded.Image,
                            contentDescription = stringResource(R.string.social_send_photo),
                        )
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(stringResource(R.string.social_chat_hint)) },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendText() }),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.weight(1f),
                )
                FilledIconButton(
                    enabled = draft.isNotBlank() && !sending,
                    onClick = ::sendText,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null)
                }
            }
        }

        FloatingTopBar(
            title = friendProfile?.displayName ?: stringResource(R.string.social_chat_title),
            titleIsName = friendProfile != null,
            navController = navController,
            onBack = { navController.navigateUp() },
            onLongBack = { navController.backToMain() },
            actions = {
                val waiting = outgoingRoomRequests[friendId]?.status == "pending"
                if (friendProfile != null) {
                    TopBarActions {
                        if (friendProfile.inRoom) {
                            FilledTonalButton(
                                enabled = !waiting,
                                onClick = {
                                    scope.launch {
                                        SocialRepository.requestToJoinRoom(friendId)
                                            .onSuccess { Toaster.show(context, R.string.social_room_request_sent, Toast.LENGTH_SHORT) }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(
                                        if (waiting) R.string.social_request_join_waiting else R.string.social_request_join_room
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        IconButton(onClick = { showFriendProfile = true }) {
                            AvatarCircle(
                                name = friendProfile.displayName,
                                status = if (friendProfile.inRoom) "listening" else friendProfile.status,
                                avatarUrl = friendProfile.avatarUrl,
                                sizeDp = 30,
                            )
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun ChatBubble(
    message: DirectMessage,
    mine: Boolean,
    onPlaySong: (String) -> Unit,
    onJoinRoom: (String) -> Unit,
    onOpenImage: (String) -> Unit,
) {
    val hasImage = !message.imageUrl.isNullOrBlank()
    val hasSongCard = !message.songId.isNullOrBlank() && !message.songTitle.isNullOrBlank()
    val hasRoomCard = !message.roomCode.isNullOrBlank()

    Box(
        contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart,
        modifier = Modifier.fillMaxWidth(),
    ) {
        when {
            hasImage -> {
                Surface(
                    color = Color(0xFF15171C),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onOpenImage(message.imageUrl!!) },
                ) {
                    AsyncImage(
                        model = message.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 260.dp),
                    )
                }
            }
            hasSongCard -> {
                RichMusicBubbleCard(
                    songId = message.songId!!,
                    title = message.songTitle!!,
                    artist = message.songArtist,
                    artwork = message.songArtwork,
                    onPlay = { onPlaySong(message.songId) },
                )
            }
            hasRoomCard -> {
                Surface(
                    color = Color(0xFF15171C),
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.widthIn(max = 285.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = stringResource(R.string.social_chat_room_invite_card),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        FilledTonalButton(
                            onClick = { onJoinRoom(message.roomCode!!) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.social_join_room))
                        }
                    }
                }
            }
            else -> {
                val container = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                val contentColor = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                Surface(
                    color = container,
                    contentColor = contentColor,
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (mine) 18.dp else 4.dp,
                        bottomEnd = if (mine) 4.dp else 18.dp,
                    ),
                    modifier = Modifier.widthIn(max = 285.dp),
                ) {
                    Text(
                        text = message.body,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RichMusicBubbleCard(
    songId: String,
    title: String,
    artist: String?,
    artwork: String?,
    onPlay: () -> Unit,
) {
    val gradient = Brush.linearGradient(
        listOf(
            Color(0xFF1D2028),
            Color(0xFF111318),
        )
    )
    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier
            .widthIn(min = 240.dp, max = 300.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
            .clickable(onClick = onPlay),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            if (!artwork.isNullOrBlank()) {
                AsyncImage(
                    model = artwork,
                    contentDescription = songId,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White)
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(R.string.social_track_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!artist.isNullOrBlank()) {
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.social_play_song),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
