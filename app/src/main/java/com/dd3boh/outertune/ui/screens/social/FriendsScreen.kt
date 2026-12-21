/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.screens.social

import android.content.ClipData
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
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
import com.dd3boh.outertune.constants.SocialShareListeningKey
import com.dd3boh.outertune.playback.queues.YouTubeQueue
import com.dd3boh.outertune.social.FriendEntry
import com.dd3boh.outertune.social.SocialProfile
import com.dd3boh.outertune.social.SocialRepository
import com.dd3boh.outertune.social.SupabaseClient
import com.dd3boh.outertune.social.SupabaseConfig
import com.dd3boh.outertune.together.RoomCode
import com.dd3boh.outertune.ui.component.FloatingTopBar
import com.dd3boh.outertune.ui.component.TopBarActions
import com.dd3boh.outertune.ui.dialog.TogetherInviteDialog
import com.dd3boh.outertune.ui.utils.backToMain
import com.dd3boh.outertune.utils.AddressBook
import com.dd3boh.outertune.utils.Toaster
import com.dd3boh.outertune.utils.rememberPreference
import com.dd3boh.outertune.utils.shareSheet
import com.zionhuang.innertube.models.WatchEndpoint
import kotlinx.coroutines.launch

@Composable
fun FriendsScreen(
    navController: NavController,
    addUsername: String? = null,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current

    val myProfile by SocialRepository.myProfile.collectAsState()
    val friends by SocialRepository.friends.collectAsState()
    val pendingIncoming by SocialRepository.pendingIncoming.collectAsState()
    val pendingOutgoing by SocialRepository.pendingOutgoing.collectAsState()
    var shareListening by rememberPreference(SocialShareListeningKey, defaultValue = true)

    var refreshing by remember { mutableStateOf(false) }
    var editingProfile by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SocialProfile>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var joinRoomCode by remember { mutableStateOf<RoomCode?>(null) }
    var pendingRemove by remember { mutableStateOf<FriendEntry?>(null) }
    var deepLinkTarget by remember { mutableStateOf<SocialProfile?>(null) }

    LaunchedEffect(Unit) {
        refreshing = true
        SocialRepository.refreshAll()
        refreshing = false
    }

    LaunchedEffect(addUsername) {
        val clean = addUsername?.let(SupabaseConfig::normalizeUsername).orEmpty()
        if (clean.isNotBlank() && myProfile?.username != clean) {
            deepLinkTarget = SocialRepository.findByUsername(clean).getOrNull()
        }
    }

    joinRoomCode?.let { code ->
        TogetherInviteDialog(code = code, playerConnection = playerConnection, onDone = { joinRoomCode = null })
    }

    deepLinkTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deepLinkTarget = null },
            title = { Text(stringResource(R.string.social_add_prompt_title, target.username)) },
            text = { Text("${target.displayName} (@${target.username})") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        SocialRepository.sendFriendRequest(target.id)
                            .onSuccess { Toaster.show(context, R.string.social_request_sent, Toast.LENGTH_SHORT) }
                        deepLinkTarget = null
                    }
                }) { Text(stringResource(R.string.social_send_request)) }
            },
            dismissButton = {
                TextButton(onClick = { deepLinkTarget = null }) { Text(stringResource(R.string.social_cancel)) }
            },
        )
    }

    pendingRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text(stringResource(R.string.social_remove_friend)) },
            text = { Text(stringResource(R.string.social_remove_confirm, target.profile.displayName)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        SocialRepository.removeOrDeclineFriendship(target.friendship.id)
                        pendingRemove = null
                    }
                }) { Text(stringResource(R.string.social_remove_friend), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) { Text(stringResource(R.string.social_cancel)) }
            },
        )
    }

    fun performSearch() {
        val clean = SupabaseConfig.normalizeUsername(searchQuery)
        if (clean.isEmpty()) {
            searchResults = null
            return
        }
        scope.launch {
            searching = true
            searchResults = SocialRepository.searchUsers(clean).getOrNull() ?: emptyList()
            searching = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                .asPaddingValues()
                .let {
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = it.calculateBottomPadding() + 24.dp,
                    )
                },
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)),
        ) {
            if (myProfile == null || editingProfile) {
                item(key = "profile_setup") {
                    ProfileSetupCard(
                        existing = myProfile,
                        onSaved = { editingProfile = false },
                        onCancel = if (myProfile != null) ({ editingProfile = false }) else null,
                    )
                }
            }

            myProfile?.let { profile ->
                if (!editingProfile) {
                    item(key = "my_card") {
                        MyProfileCard(
                            profile = profile,
                            shareListening = shareListening,
                            onShareListeningChange = { enabled ->
                                shareListening = enabled
                                val svc = playerConnection?.service
                                SocialRepository.onPlaybackStateChanged(
                                    song = playerConnection?.mediaMetadata?.value ?: svc?.currentMediaMetadata?.value,
                                    isPlaying = svc?.exoPlayer?.isPlaying == true,
                                    roomCode = svc?.together?.value?.code?.pretty,
                                )
                            },
                            onCopyLink = {
                                val link = AddressBook.profileLink(profile.username)
                                clipboard.nativeClipboard.setPrimaryClip(ClipData.newPlainText(profile.username, link))
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                    Toaster.show(context, R.string.social_copied_link, Toast.LENGTH_SHORT)
                                }
                            },
                            onShareLink = {
                                val text = context.getString(
                                    R.string.social_profile_invite_text,
                                    profile.username,
                                    AddressBook.profileLink(profile.username),
                                )
                                context.startActivity(
                                    context.shareSheet(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))
                                )
                            },
                            onEdit = { editingProfile = true },
                        )
                    }
                }

                item(key = "search_bar") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.social_add_friend),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    if (it.isBlank()) searchResults = null
                                },
                                placeholder = { Text(stringResource(R.string.social_search_hint)) },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = ""; searchResults = null }) {
                                            Icon(Icons.Rounded.Close, contentDescription = null)
                                        }
                                    }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { performSearch() }),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = ::performSearch,
                                enabled = searchQuery.isNotBlank() && !searching,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(52.dp),
                            ) {
                                if (searching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Text(stringResource(R.string.social_search_action))
                            }
                        }
                    }
                }

                val results = searchResults
                if (results != null) {
                    if (results.isEmpty()) {
                        item(key = "search_empty") {
                            Text(
                                text = stringResource(R.string.social_search_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    } else {
                        items(results, key = { "search_${it.id}" }) { found ->
                            val alreadyFriend = friends.any { it.profile.id == found.id }
                            val alreadyPending = pendingIncoming.any { it.profile.id == found.id } ||
                                pendingOutgoing.any { it.profile.id == found.id }
                            SearchUserRow(
                                profile = found,
                                alreadyFriend = alreadyFriend,
                                alreadyPending = alreadyPending,
                                onAdd = {
                                    scope.launch {
                                        SocialRepository.sendFriendRequest(found.id)
                                            .onSuccess { Toaster.show(context, R.string.social_request_sent, Toast.LENGTH_SHORT) }
                                    }
                                },
                            )
                        }
                    }
                }

                if (pendingIncoming.isNotEmpty()) {
                    item(key = "incoming_header") {
                        Text(
                            text = stringResource(R.string.social_pending_requests),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(pendingIncoming, key = { "in_${it.friendship.id}" }) { entry ->
                        PendingRequestCard(
                            entry = entry,
                            incoming = true,
                            onAccept = {
                                scope.launch { SocialRepository.acceptRequest(entry.friendship.id) }
                            },
                            onDecline = {
                                scope.launch { SocialRepository.removeOrDeclineFriendship(entry.friendship.id) }
                            },
                        )
                    }
                }

                if (pendingOutgoing.isNotEmpty()) {
                    item(key = "outgoing_header") {
                        Text(
                            text = stringResource(R.string.social_sent_requests),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(pendingOutgoing, key = { "out_${it.friendship.id}" }) { entry ->
                        PendingRequestCard(
                            entry = entry,
                            incoming = false,
                            onAccept = {},
                            onDecline = {
                                scope.launch { SocialRepository.removeOrDeclineFriendship(entry.friendship.id) }
                            },
                        )
                    }
                }

                if (friends.isEmpty() && pendingIncoming.isEmpty()) {
                    item(key = "empty_friends") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp),
                                )
                                Text(
                                    text = stringResource(R.string.social_no_friends),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.social_no_friends_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(friends, key = { "friend_${it.profile.id}" }) { entry ->
                        FriendStatusCard(
                            entry = entry,
                            onChat = { navController.navigate("chat/${entry.profile.id}") },
                            onPlaySong = { songId ->
                                playerConnection?.playQueue(
                                    YouTubeQueue(WatchEndpoint(videoId = songId))
                                )
                            },
                            onJoinRoom = { rawCode ->
                                RoomCode.parse(rawCode)?.let { joinRoomCode = it }
                            },
                            onRemove = { pendingRemove = entry },
                        )
                    }
                }
            }
        }

        FloatingTopBar(
            title = stringResource(R.string.social_friends_title),
            navController = navController,
            onBack = { navController.navigateUp() },
            onLongBack = { navController.backToMain() },
            actions = {
                TopBarActions {
                    IconButton(
                        enabled = !refreshing,
                        onClick = {
                            scope.launch {
                                refreshing = true
                                SocialRepository.refreshAll()
                                refreshing = false
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                    }
                }
            },
        )
    }
}

@Composable
private fun ProfileSetupCard(
    existing: SocialProfile?,
    onSaved: () -> Unit,
    onCancel: (() -> Unit)?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaults = remember { SocialRepository.suggestedDefaults() }

    var username by rememberSaveable { mutableStateOf(existing?.username ?: defaults.first) }
    var displayName by rememberSaveable { mutableStateOf(existing?.displayName ?: defaults.second) }
    var saving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val cleanUsername = SupabaseConfig.normalizeUsername(username)
    val validUsername = SupabaseConfig.isValidUsername(cleanUsername)

    ElevatedCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(20.dp),
        ) {
            Text(
                text = stringResource(R.string.social_setup_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.social_setup_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(50) },
                label = { Text(stringResource(R.string.social_display_name_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it.replace(" ", "").take(25)
                    errorMsg = null
                },
                label = { Text(stringResource(R.string.social_username_label)) },
                placeholder = { Text(stringResource(R.string.social_username_hint)) },
                prefix = { Text("@") },
                supportingText = {
                    Text(errorMsg ?: stringResource(R.string.social_username_rule))
                },
                isError = errorMsg != null || (username.isNotBlank() && !validUsername),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (onCancel != null) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.social_cancel))
                    }
                }
                Button(
                    enabled = validUsername && !saving,
                    onClick = {
                        scope.launch {
                            saving = true
                            val result = SocialRepository.saveProfile(
                                cleanUsername,
                                displayName.ifBlank { cleanUsername },
                            )
                            saving = false
                            result.onSuccess {
                                Toaster.show(context, R.string.social_profile_saved, Toast.LENGTH_SHORT)
                                onSaved()
                            }.onFailure { err ->
                                val msg = if (err is SupabaseClient.ApiException && (err.statusCode == 409 || err.pgCode == "23505")) {
                                    context.getString(R.string.social_username_taken)
                                } else {
                                    err.message ?: "Error"
                                }
                                errorMsg = msg
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.social_setup_save))
                }
            }
        }
    }
}

@Composable
private fun MyProfileCard(
    profile: SocialProfile,
    shareListening: Boolean,
    onShareListeningChange: (Boolean) -> Unit,
    onCopyLink: () -> Unit,
    onShareLink: () -> Unit,
    onEdit: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AvatarCircle(name = profile.displayName, status = if (profile.isPlaying) "listening" else "online")
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "@${profile.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.social_share_listening),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(checked = shareListening, onCheckedChange = onShareListeningChange)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onCopyLink, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.together_copy), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(onClick = onShareLink, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.social_share_profile), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun SearchUserRow(
    profile: SocialProfile,
    alreadyFriend: Boolean,
    alreadyPending: Boolean,
    onAdd: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            AvatarCircle(name = profile.displayName, status = profile.status)
            Column(modifier = Modifier.weight(1f)) {
                Text(profile.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text("@${profile.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                alreadyFriend -> Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                alreadyPending -> Text(
                    stringResource(R.string.social_sent_requests),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> FilledTonalButton(onClick = onAdd) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PendingRequestCard(
    entry: FriendEntry,
    incoming: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            AvatarCircle(name = entry.profile.displayName, status = entry.profile.status)
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.profile.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text("@${entry.profile.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (incoming) {
                FilledTonalButton(onClick = onAccept) {
                    Text(stringResource(R.string.social_accept))
                }
            }
            IconButton(onClick = onDecline) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.social_decline))
            }
        }
    }
}

@Composable
private fun FriendStatusCard(
    entry: FriendEntry,
    onChat: () -> Unit,
    onPlaySong: (String) -> Unit,
    onJoinRoom: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val profile = entry.profile
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onChat),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AvatarCircle(name = profile.displayName, status = profile.status)
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (entry.unreadCount > 0) {
                            Badge { Text(entry.unreadCount.toString()) }
                        }
                    }
                    val statusLine = when {
                        profile.status == "listening" && !profile.currentSongTitle.isNullOrBlank() ->
                            stringResource(R.string.social_status_listening, profile.currentSongTitle)
                        profile.status == "online" -> stringResource(R.string.social_status_online)
                        else -> stringResource(R.string.social_status_offline)
                    }
                    Text(
                        text = "@${profile.username} • $statusLine",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (profile.status == "listening") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = null)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.social_remove_friend)) },
                            onClick = { menuOpen = false; onRemove() },
                        )
                    }
                }
            }

            if (!profile.currentSongId.isNullOrBlank() && !profile.currentSongTitle.isNullOrBlank() && profile.status != "offline") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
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
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surface),
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(20.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.currentSongTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!profile.currentSongArtist.isNullOrBlank()) {
                                Text(
                                    text = profile.currentSongArtist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { onPlaySong(profile.currentSongId) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.social_play_song))
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = onChat, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.social_open_chat))
                }
                if (!profile.currentRoomCode.isNullOrBlank()) {
                    Button(
                        onClick = { onJoinRoom(profile.currentRoomCode) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.social_join_room), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AvatarCircle(name: String, status: String, sizeDp: Int = 44) {
    val dotColor = when (status) {
        "listening" -> Color(0xFF34D399)
        "online" -> Color(0xFF60A5FA)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Box(modifier = Modifier.size(sizeDp.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Box(
            modifier = Modifier
                .size(12.dp)
                .align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(2.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
    }
}
