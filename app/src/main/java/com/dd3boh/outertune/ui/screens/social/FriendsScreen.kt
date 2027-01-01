/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.screens.social

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.dd3boh.outertune.LocalDatabase
import com.dd3boh.outertune.LocalPlayerAwareWindowInsets
import com.dd3boh.outertune.LocalPlayerConnection
import com.dd3boh.outertune.R
import com.dd3boh.outertune.constants.SocialPinnedSongIdKey
import com.dd3boh.outertune.constants.SocialShareListeningKey
import com.dd3boh.outertune.playback.queues.YouTubeQueue
import com.dd3boh.outertune.social.CloudinaryUploader
import com.dd3boh.outertune.social.DeviceRecoveryCandidate
import com.dd3boh.outertune.social.FriendEntry
import com.dd3boh.outertune.social.ProfileFavoriteSong
import com.dd3boh.outertune.social.RoomJoinRequestRow
import com.dd3boh.outertune.social.SocialProfile
import com.dd3boh.outertune.social.SocialRepository
import com.dd3boh.outertune.social.SupabaseClient
import com.dd3boh.outertune.social.SupabaseConfig
import com.dd3boh.outertune.ui.component.FloatingTopBar
import com.dd3boh.outertune.ui.component.TopBarActions
import com.dd3boh.outertune.ui.screens.recap.RecapMotion
import com.dd3boh.outertune.ui.utils.backToMain
import com.dd3boh.outertune.utils.AddressBook
import com.dd3boh.outertune.utils.Toaster
import com.dd3boh.outertune.utils.rememberPreference
import com.dd3boh.outertune.utils.shareSheet
import androidx.core.content.ContextCompat
import com.zionhuang.innertube.models.WatchEndpoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(
    navController: NavController,
    addUsername: String? = null,
    initialTab: String? = null,
    isRootTab: Boolean = false,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current

    val myProfile by SocialRepository.myProfile.collectAsState()
    val hasRecoveryPin by SocialRepository.hasRecoveryPin.collectAsState()
    val friends by SocialRepository.friends.collectAsState()
    val pendingIncoming by SocialRepository.pendingIncoming.collectAsState()
    val pendingOutgoing by SocialRepository.pendingOutgoing.collectAsState()
    val incomingRoomRequests by SocialRepository.incomingRoomRequests.collectAsState()
    val outgoingRoomRequests by SocialRepository.outgoingRoomRequests.collectAsState()
    var shareListening by rememberPreference(SocialShareListeningKey, defaultValue = true)
    val pinnedSongId by rememberPreference(SocialPinnedSongIdKey, defaultValue = "")

    var refreshing by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableIntStateOf(if (initialTab == "requests") 1 else 0) }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var showProfileSheet by rememberSaveable { mutableStateOf(false) }
    var editingProfile by rememberSaveable { mutableStateOf(false) }
    var previewOwnProfile by rememberSaveable { mutableStateOf(false) }
    var showPinSongPicker by rememberSaveable { mutableStateOf(false) }
    var inspectedFriend by remember { mutableStateOf<FriendEntry?>(null) }
    var pendingRemove by remember { mutableStateOf<FriendEntry?>(null) }
    var deepLinkTarget by remember { mutableStateOf<SocialProfile?>(null) }
    var handledDeepLinkForUser by rememberSaveable { mutableStateOf<String?>(null) }
    var deviceCandidate by remember { mutableStateOf<DeviceRecoveryCandidate?>(null) }
    var devicePopupDismissed by rememberSaveable { mutableStateOf(false) }
    var devicePin by rememberSaveable { mutableStateOf("") }
    var deviceRecovering by remember { mutableStateOf(false) }
    var deviceRecoverError by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var notificationAsked by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    LaunchedEffect(Unit) {
        refreshing = true
        SocialRepository.refreshAll()
        nowMs = System.currentTimeMillis()
        refreshing = false
        if (SocialRepository.myProfile.value == null && !devicePopupDismissed) {
            deviceCandidate = SocialRepository.lookupDeviceRecovery()
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(myProfile?.id) {
        if (myProfile != null) {
            deviceCandidate = null
            SocialRepository.syncHighlightsFromDatabase(database)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !notificationAsked &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationAsked = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(initialTab) {
        if (initialTab == "requests") selectedTab = 1
    }

    // Account-first gating for profile invite links: only resolve target once user has created a profile.
    LaunchedEffect(addUsername, myProfile?.id) {
        val clean = addUsername?.let(SupabaseConfig::normalizeUsername).orEmpty()
        val mine = myProfile ?: return@LaunchedEffect
        if (clean.isNotBlank() && mine.username != clean && handledDeepLinkForUser != clean) {
            handledDeepLinkForUser = clean
            deepLinkTarget = SocialRepository.findByUsername(clean).getOrNull()
        }
    }

    deviceCandidate?.takeIf { myProfile == null && !devicePopupDismissed }?.let { cand ->
        AlertDialog(
            onDismissRequest = {
                devicePopupDismissed = true
                deviceCandidate = null
            },
            title = { Text(stringResource(R.string.social_recover_prompt_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AvatarCircle(
                            name = cand.displayName,
                            status = "online",
                            avatarUrl = cand.avatarUrl,
                            sizeDp = 44,
                        )
                        Text(
                            text = stringResource(R.string.social_recover_device_body, cand.username, cand.displayName),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    OutlinedTextField(
                        value = devicePin,
                        onValueChange = { ch ->
                            devicePin = ch.filter { it.isDigit() }.take(8)
                            deviceRecoverError = null
                        },
                        label = { Text(stringResource(R.string.social_pin_label)) },
                        placeholder = { Text(stringResource(R.string.social_pin_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done,
                        ),
                        supportingText = deviceRecoverError?.let { msg -> { Text(msg) } },
                        isError = deviceRecoverError != null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = devicePin.length in 4..8 && !deviceRecovering,
                    onClick = {
                        scope.launch {
                            deviceRecovering = true
                            val res = SocialRepository.recoverWithPin(cand.username, devicePin)
                            deviceRecovering = false
                            res.onSuccess { restored ->
                                Toaster.show(
                                    context,
                                    context.getString(R.string.social_recover_success, restored.username),
                                    Toast.LENGTH_SHORT,
                                )
                                deviceCandidate = null
                                SocialRepository.syncHighlightsFromDatabase(database)
                            }.onFailure { err ->
                                deviceRecoverError = recoveryErrorMessage(context, err, cand.username)
                            }
                        }
                    },
                ) {
                    if (deviceRecovering) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.social_recover_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        devicePopupDismissed = true
                        deviceCandidate = null
                    }
                ) {
                    Text(stringResource(R.string.social_recover_forgot_new))
                }
            },
        )
    }

    inspectedFriend?.let { entry ->
        val liveEntry = friends.firstOrNull { it.profile.id == entry.profile.id } ?: entry
        SocialProfileDetailSheet(
            profile = liveEntry.profile,
            myProfile = myProfile,
            isMe = false,
            roomKnockStatus = outgoingRoomRequests[liveEntry.profile.id]?.status,
            onDismiss = { inspectedFriend = null },
            onPlaySong = { songId ->
                playerConnection?.playQueue(
                    YouTubeQueue(WatchEndpoint(videoId = songId))
                )
            },
            onOpenChat = { navController.navigate("chat/${liveEntry.profile.id}") },
            onRequestRoomJoin = {
                scope.launch {
                    SocialRepository.requestToJoinRoom(liveEntry.profile.id)
                        .onSuccess { Toaster.show(context, R.string.social_room_request_sent, Toast.LENGTH_SHORT) }
                }
            },
            onRemoveFriend = {
                inspectedFriend = null
                pendingRemove = liveEntry
            },
        )
    }

    if (previewOwnProfile && myProfile != null) {
        SocialProfileDetailSheet(
            profile = myProfile!!,
            myProfile = myProfile,
            isMe = true,
            hasPinnedOverride = pinnedSongId.isNotBlank(),
            onDismiss = { previewOwnProfile = false },
            onPlaySong = { songId ->
                playerConnection?.playQueue(
                    YouTubeQueue(WatchEndpoint(videoId = songId))
                )
            },
            onPinSongClick = { showPinSongPicker = true },
            onResetAutoPin = {
                scope.launch {
                    SocialRepository.clearPinnedSongAndSync(database)
                    Toaster.show(context, R.string.social_profile_saved, Toast.LENGTH_SHORT)
                }
            },
            onEditProfile = {
                previewOwnProfile = false
                editingProfile = false
                showProfileSheet = true
            },
            onShareProfile = {
                val text = context.getString(
                    R.string.social_profile_invite_text,
                    myProfile!!.username,
                    AddressBook.profileLink(myProfile!!.username),
                )
                context.startActivity(
                    context.shareSheet(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))
                )
            },
        )
    }

    if (showPinSongPicker) {
        MusicPickerBottomSheet(
            playerConnection = playerConnection,
            database = database,
            onPickSong = { meta ->
                showPinSongPicker = false
                scope.launch {
                    val pinned = ProfileFavoriteSong(
                        id = meta.id,
                        title = meta.title.take(120),
                        artist = meta.artists.joinToString { it.name }.ifBlank { "SanfaLyra" }.take(100),
                        artwork = meta.thumbnailUrl?.takeIf { it.startsWith("https://") },
                    )
                    SocialRepository.syncHighlightsFromDatabase(database, pinnedSongOverride = pinned, force = true)
                    Toaster.show(context, R.string.social_profile_saved, Toast.LENGTH_SHORT)
                }
            },
            onDismiss = { showPinSongPicker = false },
        )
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

    if (showAddSheet && myProfile != null) {
        AddFriendBottomSheet(
            myProfile = myProfile!!,
            friends = friends,
            pendingIncoming = pendingIncoming,
            pendingOutgoing = pendingOutgoing,
            onCopyLink = {
                val link = AddressBook.profileLink(myProfile!!.username)
                clipboard.nativeClipboard.setPrimaryClip(ClipData.newPlainText(myProfile!!.username, link))
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toaster.show(context, R.string.social_copied_link, Toast.LENGTH_SHORT)
                }
            },
            onShareLink = {
                val text = context.getString(
                    R.string.social_profile_invite_text,
                    myProfile!!.username,
                    AddressBook.profileLink(myProfile!!.username),
                )
                context.startActivity(
                    context.shareSheet(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))
                )
            },
            onDismiss = { showAddSheet = false },
        )
    }

    if (showProfileSheet && myProfile != null) {
        ModalBottomSheet(
            onDismissRequest = { showProfileSheet = false; editingProfile = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            contentWindowInsets = { WindowInsets(0) },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    text = stringResource(R.string.social_profile_settings),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (editingProfile) {
                    ProfileSetupCard(
                        existing = myProfile,
                        pendingAddUsername = null,
                        hasPinSet = hasRecoveryPin,
                        compactSheet = true,
                        onSaved = { editingProfile = false },
                        onCancel = { editingProfile = false },
                    )
                } else {
                    MyProfileSheetContent(
                        profile = myProfile!!,
                        hasPinSet = hasRecoveryPin,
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
                            val link = AddressBook.profileLink(myProfile!!.username)
                            clipboard.nativeClipboard.setPrimaryClip(ClipData.newPlainText(myProfile!!.username, link))
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                Toaster.show(context, R.string.social_copied_link, Toast.LENGTH_SHORT)
                            }
                        },
                        onShareLink = {
                            val text = context.getString(
                                R.string.social_profile_invite_text,
                                myProfile!!.username,
                                AddressBook.profileLink(myProfile!!.username),
                            )
                            context.startActivity(
                                context.shareSheet(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))
                            )
                        },
                        onPreviewCard = {
                            showProfileSheet = false
                            previewOwnProfile = true
                        },
                        onEdit = { editingProfile = true },
                    )
                }
            }
        }
    }

    val requestsBadgeCount = pendingIncoming.size + incomingRoomRequests.size
    val totalRequestsCount = requestsBadgeCount + pendingOutgoing.size

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                .union(WindowInsets.ime)
                .asPaddingValues()
                .let {
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = it.calculateBottomPadding() + 24.dp,
                    )
                },
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)),
        ) {
            if (myProfile == null) {
                item(key = "profile_setup") {
                    ProfileSetupCard(
                        existing = null,
                        pendingAddUsername = addUsername?.let(SupabaseConfig::normalizeUsername)?.takeIf { it.isNotBlank() },
                        hasPinSet = false,
                        onSaved = { },
                        onCancel = null,
                    )
                }
            } else {
                item(key = "tabs_row") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                    ) {
                        FilterChip(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            label = { Text("${stringResource(R.string.social_tab_friends)} (${friends.size})") },
                        )
                        FilterChip(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("${stringResource(R.string.social_tab_requests)} ($totalRequestsCount)")
                                    if (requestsBadgeCount > 0) {
                                        Badge { Text(requestsBadgeCount.toString()) }
                                    }
                                }
                            },
                        )
                    }
                }

                if (selectedTab == 0) {
                    if (friends.isEmpty()) {
                        item(key = "empty_friends") {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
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
                                    FilledTonalButton(onClick = { showAddSheet = true }) {
                                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.social_add_friend))
                                    }
                                }
                            }
                        }
                    } else {
                        items(friends, key = { "friend_${it.profile.id}" }) { entry ->
                            CompactFriendRow(
                                entry = entry,
                                nowMs = nowMs,
                                roomKnockStatus = outgoingRoomRequests[entry.profile.id]?.status,
                                onViewProfile = { inspectedFriend = entry },
                                onChat = { navController.navigate("chat/${entry.profile.id}") },
                                onPlaySong = { songId ->
                                    playerConnection?.playQueue(
                                        YouTubeQueue(WatchEndpoint(videoId = songId))
                                    )
                                },
                                onRequestRoomJoin = { hostId ->
                                    scope.launch {
                                        SocialRepository.requestToJoinRoom(hostId)
                                            .onSuccess { Toaster.show(context, R.string.social_room_request_sent, Toast.LENGTH_SHORT) }
                                    }
                                },
                                onRemove = { pendingRemove = entry },
                            )
                        }
                    }
                } else {
                    if (incomingRoomRequests.isNotEmpty()) {
                        item(key = "room_req_hdr") {
                            Text(
                                text = stringResource(R.string.social_room_request_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(incomingRoomRequests, key = { "rreq_${it.id}" }) { req ->
                            RoomKnockCard(
                                request = req,
                                onAllow = { scope.launch { SocialRepository.respondRoomJoinRequest(req.id, approve = true) } },
                                onDeny = { scope.launch { SocialRepository.respondRoomJoinRequest(req.id, approve = false) } },
                            )
                        }
                    }

                    if (pendingIncoming.isNotEmpty()) {
                        item(key = "incoming_header") {
                            Text(
                                text = stringResource(R.string.social_pending_requests),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        items(pendingIncoming, key = { "in_${it.friendship.id}" }) { entry ->
                            PendingRequestCard(
                                entry = entry,
                                incoming = true,
                                onAccept = { scope.launch { SocialRepository.acceptRequest(entry.friendship.id) } },
                                onDecline = { scope.launch { SocialRepository.removeOrDeclineFriendship(entry.friendship.id) } },
                            )
                        }
                    }

                    if (pendingOutgoing.isNotEmpty()) {
                        item(key = "outgoing_header") {
                            Text(
                                text = stringResource(R.string.social_sent_requests),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        items(pendingOutgoing, key = { "out_${it.friendship.id}" }) { entry ->
                            PendingRequestCard(
                                entry = entry,
                                incoming = false,
                                onAccept = {},
                                onDecline = { scope.launch { SocialRepository.removeOrDeclineFriendship(entry.friendship.id) } },
                            )
                        }
                    }

                    if (incomingRoomRequests.isEmpty() && pendingIncoming.isEmpty() && pendingOutgoing.isEmpty()) {
                        item(key = "empty_requests") {
                            Text(
                                text = stringResource(R.string.social_no_requests),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(
            com.dd3boh.outertune.ui.component.LocalTopBarBack provides !isRootTab
        ) {
            FloatingTopBar(
                title = stringResource(R.string.social_friends_title),
                navController = navController,
                onBack = { navController.navigateUp() },
                onLongBack = { navController.backToMain() },
                actions = {
                    TopBarActions {
                        if (myProfile != null) {
                            IconButton(onClick = { showAddSheet = true }) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = stringResource(R.string.social_add_friend))
                            }
                            IconButton(onClick = { previewOwnProfile = true }) {
                                Icon(Icons.Rounded.Person, contentDescription = stringResource(R.string.social_profile_settings))
                            }
                        }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFriendBottomSheet(
    myProfile: SocialProfile,
    friends: List<FriendEntry>,
    pendingIncoming: List<FriendEntry>,
    pendingOutgoing: List<FriendEntry>,
    onCopyLink: () -> Unit,
    onShareLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SocialProfile>?>(null) }
    var searching by remember { mutableStateOf(false) }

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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.social_add_friend),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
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

            val results = searchResults
            if (results != null) {
                if (results.isEmpty()) {
                    Text(
                        text = stringResource(R.string.social_search_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                    ) {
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
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onCopyLink, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("@${myProfile.username}", maxLines = 1, overflow = TextOverflow.Ellipsis)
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

private fun recoveryErrorMessage(
    context: android.content.Context,
    err: Throwable,
    username: String,
): String {
    if (err is SupabaseClient.RecoveryException) {
        return when (err.code) {
            "INVALID_PIN" -> context.getString(R.string.social_recover_wrong_pin, err.attemptsLeft ?: 0)
            "TOO_MANY_ATTEMPTS" -> context.getString(R.string.social_recover_locked)
            "ACCOUNT_NOT_FOUND" -> context.getString(R.string.social_recover_not_found, username)
            "NO_RECOVERY_PIN" -> context.getString(R.string.social_recover_no_pin)
            else -> err.code
        }
    }
    return err.message ?: "Error"
}

@Composable
private fun ProfileSetupCard(
    existing: SocialProfile?,
    pendingAddUsername: String?,
    hasPinSet: Boolean,
    compactSheet: Boolean = false,
    onSaved: () -> Unit,
    onCancel: (() -> Unit)?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaults = remember { SocialRepository.suggestedDefaults() }
    val bioBringIntoView = remember { BringIntoViewRequester() }
    val pinBringIntoView = remember { BringIntoViewRequester() }

    var recoveryMode by rememberSaveable { mutableStateOf(false) }
    var username by rememberSaveable { mutableStateOf(existing?.username ?: defaults.first) }
    var displayName by rememberSaveable { mutableStateOf(existing?.displayName ?: defaults.second) }
    var bio by rememberSaveable { mutableStateOf(existing?.bio ?: "") }
    var pin by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val cleanUsername = SupabaseConfig.normalizeUsername(username)
    val validUsername = SupabaseConfig.isValidUsername(cleanUsername)
    val pinValidOrOptional = if (pin.isEmpty()) true else pin.length in 4..8
    val canSubmit = if (recoveryMode && existing == null) {
        validUsername && pin.length in 4..8 && !saving
    } else if (existing == null) {
        validUsername && pin.length in 4..8 && !saving
    } else {
        validUsername && pinValidOrOptional && !saving
    }

    val cardContent: @Composable () -> Unit = {
        Column(
            verticalArrangement = Arrangement.spacedBy(if (compactSheet) 10.dp else 12.dp),
            modifier = Modifier.padding(if (compactSheet) 4.dp else 20.dp),
        ) {
            if (!compactSheet) {
                Text(
                    text = if (recoveryMode && existing == null) {
                        stringResource(R.string.social_recover_prompt_title)
                    } else {
                        stringResource(R.string.social_setup_title)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = when {
                        recoveryMode && existing == null -> stringResource(R.string.social_pin_info)
                        !pendingAddUsername.isNullOrBlank() -> stringResource(R.string.social_create_profile_first_for_link, pendingAddUsername)
                        else -> stringResource(R.string.social_setup_subtitle)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (!pendingAddUsername.isNullOrBlank() && !recoveryMode) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            if (!recoveryMode || existing != null) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(40) },
                    label = { Text(stringResource(R.string.social_display_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it.replace(" ", "").take(24)
                    errorMsg = null
                },
                label = { Text(stringResource(R.string.social_username_label)) },
                placeholder = { Text(stringResource(R.string.social_username_hint)) },
                prefix = { Text("@") },
                supportingText = {
                    if (!recoveryMode || errorMsg != null) {
                        Text(errorMsg ?: stringResource(R.string.social_username_rule))
                    }
                },
                isError = errorMsg != null || (username.isNotBlank() && !validUsername),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (!recoveryMode || existing != null) {
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(120) },
                    label = { Text(stringResource(R.string.social_bio_label)) },
                    placeholder = { Text(stringResource(R.string.social_bio_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(bioBringIntoView)
                        .onFocusEvent { if (it.isFocused) scope.launch { bioBringIntoView.bringIntoView() } },
                )
            }

            OutlinedTextField(
                value = pin,
                onValueChange = { ch ->
                    pin = ch.filter { it.isDigit() }.take(8)
                    errorMsg = null
                },
                label = {
                    Text(
                        text = if (existing != null && hasPinSet) {
                            stringResource(R.string.social_pin_update_action)
                        } else {
                            stringResource(R.string.social_pin_label)
                        }
                    )
                },
                placeholder = { Text(stringResource(R.string.social_pin_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done,
                ),
                supportingText = {
                    Text(
                        if (pin.isNotEmpty() && pin.length !in 4..8) {
                            stringResource(R.string.social_pin_invalid)
                        } else {
                            stringResource(R.string.social_pin_info)
                        }
                    )
                },
                isError = pin.isNotEmpty() && pin.length !in 4..8,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(pinBringIntoView)
                    .onFocusEvent { if (it.isFocused) scope.launch { pinBringIntoView.bringIntoView() } },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (onCancel != null) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.social_cancel))
                    }
                }
                Button(
                    enabled = canSubmit,
                    onClick = {
                        scope.launch {
                            saving = true
                            if (recoveryMode && existing == null) {
                                val res = SocialRepository.recoverWithPin(cleanUsername, pin)
                                saving = false
                                res.onSuccess { restored ->
                                    Toaster.show(
                                        context,
                                        context.getString(R.string.social_recover_success, restored.username),
                                        Toast.LENGTH_SHORT,
                                    )
                                    onSaved()
                                }.onFailure { err ->
                                    errorMsg = recoveryErrorMessage(context, err, cleanUsername)
                                }
                            } else {
                                val result = SocialRepository.saveProfile(
                                    username = cleanUsername,
                                    displayName = displayName.ifBlank { cleanUsername },
                                    bio = bio,
                                )
                                if (result.isSuccess && pin.length in 4..8) {
                                    SocialRepository.setRecoveryPin(pin)
                                }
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
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    if (saving) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            stringResource(
                                if (recoveryMode && existing == null) R.string.social_recover_action
                                else R.string.social_setup_save
                            )
                        )
                    }
                }
            }

            if (existing == null) {
                TextButton(
                    onClick = {
                        recoveryMode = !recoveryMode
                        errorMsg = null
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        stringResource(
                            if (recoveryMode) R.string.social_recover_forgot_new
                            else R.string.social_recover_manual_link
                        )
                    )
                }
            }
        }
    }

    if (compactSheet) {
        cardContent()
    } else {
        ElevatedCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            cardContent()
        }
    }
}

@Composable
private fun MyProfileSheetContent(
    profile: SocialProfile,
    hasPinSet: Boolean,
    shareListening: Boolean,
    onShareListeningChange: (Boolean) -> Unit,
    onCopyLink: () -> Unit,
    onShareLink: () -> Unit,
    onPreviewCard: () -> Unit,
    onEdit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var uploadingAvatar by remember { mutableStateOf(false) }
    var pendingAvatarUri by remember { mutableStateOf<android.net.Uri?>(null) }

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

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(62.dp)
                        .clickable(enabled = !uploadingAvatar) {
                            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                ) {
                    AvatarCircle(
                        name = profile.displayName,
                        status = if (profile.isPlaying) "listening" else "online",
                        avatarUrl = profile.avatarUrl,
                        sizeDp = 58,
                    )
                    if (uploadingAvatar) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .matchParentSize()
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f)),
                        ) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = stringResource(R.string.social_change_avatar),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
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
                    if (profile.bio.isNotBlank()) {
                        Text(
                            text = profile.bio,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                }
            }

            Surface(
                color = if (hasPinSet) Color(0xFF34D399).copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onEdit),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = if (hasPinSet) Icons.Rounded.VerifiedUser else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (hasPinSet) Color(0xFF34D399) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(
                            if (hasPinSet) R.string.social_pin_badge_protected else R.string.social_pin_badge_missing
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (hasPinSet) Color(0xFF34D399) else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    if (!hasPinSet) {
                        Text(
                            text = stringResource(R.string.social_pin_set_action),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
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

            FilledTonalButton(onClick = onPreviewCard, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.social_profile_preview))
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
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            AvatarCircle(name = profile.displayName, status = profile.effectiveStatus(), avatarUrl = profile.avatarUrl, sizeDp = 40)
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
private fun RoomKnockCard(
    request: RoomJoinRequestRow,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Icon(Icons.Rounded.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = request.requesterName.ifBlank { "Friend" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.social_room_request_body, request.requesterName.ifBlank { "Friend" }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            IconButton(onClick = onDeny) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.social_deny))
            }
            FilledTonalButton(onClick = onAllow) {
                Text(stringResource(R.string.social_allow))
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
            modifier = Modifier.padding(12.dp),
        ) {
            AvatarCircle(name = entry.profile.displayName, status = entry.profile.effectiveStatus(), avatarUrl = entry.profile.avatarUrl, sizeDp = 40)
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
private fun CompactFriendRow(
    entry: FriendEntry,
    nowMs: Long,
    roomKnockStatus: String?,
    onViewProfile: () -> Unit,
    onChat: () -> Unit,
    onPlaySong: (String) -> Unit,
    onRequestRoomJoin: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val profile = entry.profile
    var menuOpen by remember { mutableStateOf(false) }
    val effStatus = profile.effectiveStatus(nowMs)
    val showTrack = profile.effectiveShowTrack(nowMs)
    val isPlayingNow = profile.effectiveIsPlaying(nowMs)
    val inRoomNow = profile.effectiveInRoom(nowMs)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onChat),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = onViewProfile),
            ) {
                AvatarCircle(
                    name = profile.displayName,
                    status = if (inRoomNow) "listening" else effStatus,
                    avatarUrl = profile.avatarUrl,
                    sizeDp = 42,
                    vinylArtworkUrl = if (showTrack) profile.currentSongArtwork else null,
                    showVinyl = showTrack,
                    spinning = showTrack && isPlayingNow,
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (entry.unreadCount > 0) {
                        Badge { Text(entry.unreadCount.toString()) }
                    }
                }

                when {
                    showTrack -> {
                        val artistSuffix = profile.currentSongArtist?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                        Text(
                            text = "${profile.currentSongTitle}$artistSuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inRoomNow -> {
                        Text(
                            text = stringResource(R.string.social_in_listen_together),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                    effStatus != "offline" -> {
                        Text(
                            text = stringResource(R.string.social_status_active_now),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    else -> {
                        Text(
                            text = stringResource(R.string.social_status_offline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (showTrack) {
                    FilledTonalIconButton(
                        onClick = { onPlaySong(profile.currentSongId!!) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.social_play_song),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (inRoomNow) {
                    val waiting = roomKnockStatus == "pending"
                    FilledTonalIconButton(
                        enabled = !waiting,
                        onClick = { onRequestRoomJoin(profile.id) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            if (waiting) Icons.Rounded.HourglassTop else Icons.Rounded.Group,
                            contentDescription = stringResource(
                                if (waiting) R.string.social_request_join_waiting else R.string.social_request_join_room
                            ),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.social_remove_friend)) },
                            onClick = { menuOpen = false; onRemove() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AvatarCircle(
    name: String,
    status: String,
    avatarUrl: String? = null,
    sizeDp: Int = 44,
    vinylArtworkUrl: String? = null,
    showVinyl: Boolean = false,
    spinning: Boolean = false,
) {
    // Textured picture-disc vinyl peeking smoothly from behind avatar when friend plays a song (no green dot!).
    val peekProgress by animateFloatAsState(
        targetValue = if (showVinyl) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = RecapMotion.Spring),
        label = "vinylPeekSlide",
    )
    var angleDeg by remember(vinylArtworkUrl) { mutableFloatStateOf(0f) }
    LaunchedEffect(showVinyl && spinning, vinylArtworkUrl) {
        if (!showVinyl || !spinning) return@LaunchedEffect
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val dt = (nowNs - lastNs) / 1_000_000_000f
                    angleDeg = (angleDeg + dt * 52f) % 360f
                }
                lastNs = nowNs
            }
        }
    }

    val discSizeDp = (sizeDp * 0.88f).coerceAtLeast(24f)
    val extraWidthDp = (discSizeDp * 0.48f) * peekProgress
    val totalWidthDp = sizeDp.toFloat() + extraWidthDp

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .width(totalWidthDp.dp)
            .height(sizeDp.dp),
    ) {
        if (peekProgress > 0.02f) {
            val discOffsetX = (sizeDp * 0.56f) * peekProgress
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(x = discOffsetX.dp)
                    .size(discSizeDp.dp)
                    .graphicsLayer {
                        alpha = peekProgress.coerceIn(0f, 1f)
                        rotationZ = angleDeg + (1f - peekProgress) * -75f
                    }
                    .clip(CircleShape),
            ) {
                if (!vinylArtworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = vinylArtworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF181920))
                    )
                }
                // Realistic vinyl groove texture + glossy specular sheen + spindle hole over the song artwork
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    drawCircle(
                        color = Color.Black.copy(alpha = if (vinylArtworkUrl.isNullOrBlank()) 0.0f else 0.16f),
                        radius = r,
                    )
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.30f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.White.copy(alpha = 0.22f),
                                Color.Transparent,
                            )
                        ),
                        radius = r,
                    )
                    drawCircle(color = Color.Black.copy(alpha = 0.36f), radius = r * 0.94f, style = Stroke(1.2f))
                    drawCircle(color = Color.White.copy(alpha = 0.24f), radius = r * 0.80f, style = Stroke(0.9f))
                    drawCircle(color = Color.Black.copy(alpha = 0.38f), radius = r * 0.64f, style = Stroke(1.0f))
                    drawCircle(color = Color.White.copy(alpha = 0.22f), radius = r * 0.48f, style = Stroke(0.9f))
                    drawCircle(color = Color(0xFF111217).copy(alpha = 0.88f), radius = r * 0.24f)
                    drawCircle(color = Color.White.copy(alpha = 0.28f), radius = r * 0.24f, style = Stroke(0.8f))
                    drawCircle(color = Color(0xFF0B0C10), radius = r * 0.09f)
                }
            }
        }

        Box(modifier = Modifier.size(sizeDp.dp)) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0xFF1B1B1F))
                        .border(0.9.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0xFF1B1B1F))
                        .border(0.9.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = name,
                        tint = Color.White.copy(alpha = 0.62f),
                        modifier = Modifier.size((sizeDp * 0.54f).dp),
                    )
                }
            }
        }
    }
}
