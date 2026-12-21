/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.dd3boh.outertune.LocalPlayerAwareWindowInsets
import com.dd3boh.outertune.LocalPlayerConnection
import com.dd3boh.outertune.R
import com.dd3boh.outertune.playback.queues.YouTubeQueue
import com.dd3boh.outertune.social.DirectMessage
import com.dd3boh.outertune.social.SocialRepository
import com.dd3boh.outertune.together.RoomCode
import com.dd3boh.outertune.ui.component.FloatingTopBar
import com.dd3boh.outertune.ui.component.TopBarActions
import com.dd3boh.outertune.ui.dialog.TogetherInviteDialog
import com.dd3boh.outertune.ui.utils.backToMain
import com.zionhuang.innertube.models.WatchEndpoint
import kotlinx.coroutines.launch

@Composable
fun DirectChatScreen(
    navController: NavController,
    friendId: String,
) {
    val scope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current
    val myProfile by SocialRepository.myProfile.collectAsState()
    val friends by SocialRepository.friends.collectAsState()
    val messages by SocialRepository.activeChatMessages.collectAsState()

    val friendProfile = remember(friends, friendId) {
        friends.firstOrNull { it.profile.id == friendId }?.profile
    }
    val currentSong = playerConnection?.mediaMetadata?.collectAsState()?.value
    val activeRoom = playerConnection?.service?.together?.collectAsState()?.value

    var draft by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var joinRoomCode by remember { mutableStateOf<RoomCode?>(null) }
    val listState = rememberLazyListState()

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
                verticalArrangement = Arrangement.spacedBy(8.dp),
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
                                RoomCode.parse(codeStr)?.let { joinRoomCode = it }
                            },
                        )
                    }
                }
            }

            if (currentSong != null || activeRoom != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    if (currentSong != null) {
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    SocialRepository.sendDirectMessage(
                                        friendId = friendId,
                                        body = currentSong.title,
                                        song = currentSong,
                                    )
                                }
                            },
                            leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = {
                                Text(
                                    text = stringResource(R.string.social_chat_share_song),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                    if (activeRoom != null) {
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    SocialRepository.sendDirectMessage(
                                        friendId = friendId,
                                        body = contextStringInvite(activeRoom.code.pretty),
                                        roomCode = activeRoom.code.pretty,
                                    )
                                }
                            },
                            leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text(stringResource(R.string.social_chat_invite_room)) },
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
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
                    modifier = Modifier.size(48.dp),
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
                val roomCode = friendProfile?.currentRoomCode
                if (!roomCode.isNullOrBlank()) {
                    TopBarActions {
                        FilledTonalButton(
                            onClick = { RoomCode.parse(roomCode)?.let { joinRoomCode = it } },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.social_join_room), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            },
        )
    }
}

private fun contextStringInvite(prettyCode: String): String = "Listen Together ($prettyCode)"

@Composable
private fun ChatBubble(
    message: DirectMessage,
    mine: Boolean,
    onPlaySong: (String) -> Unit,
    onJoinRoom: (String) -> Unit,
) {
    val container = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    val contentColor = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Box(
        contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            color = container,
            contentColor = contentColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (mine) 18.dp else 4.dp,
                bottomEnd = if (mine) 4.dp else 18.dp,
            ),
            modifier = Modifier.widthIn(max = 290.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(12.dp),
            ) {
                if (!message.songId.isNullOrBlank() && !message.songTitle.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPlaySong(message.songId) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(8.dp),
                        ) {
                            if (!message.songArtwork.isNullOrBlank()) {
                                AsyncImage(
                                    model = message.songArtwork,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)),
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                ) {
                                    Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = message.songTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!message.songArtist.isNullOrBlank()) {
                                    Text(
                                        text = message.songArtist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                if (!message.roomCode.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = stringResource(R.string.social_chat_room_invite_card),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FilledTonalButton(
                                onClick = { onJoinRoom(message.roomCode) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.social_join_room))
                            }
                        }
                    }
                }

                if (message.body.isNotBlank() && message.songId == null && message.roomCode == null) {
                    Text(text = message.body, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
