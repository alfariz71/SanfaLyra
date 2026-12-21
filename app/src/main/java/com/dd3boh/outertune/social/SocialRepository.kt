/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.social

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import com.dd3boh.outertune.constants.AccountChannelHandleKey
import com.dd3boh.outertune.constants.AccountNameKey
import com.dd3boh.outertune.constants.SocialShareListeningKey
import com.dd3boh.outertune.constants.SupabaseDisplayNameKey
import com.dd3boh.outertune.constants.SupabaseUsernameKey
import com.dd3boh.outertune.models.MediaMetadata
import com.dd3boh.outertune.utils.dataStore
import com.dd3boh.outertune.utils.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object SocialRepository {
    private const val TAG = "SocialRepository"

    private lateinit var appContext: Context
    private lateinit var client: SupabaseClient
    lateinit var realtime: SupabaseRealtimeManager
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var initialized = false
    private var presenceDebounceJob: Job? = null

    private val _myProfile = MutableStateFlow<SocialProfile?>(null)
    val myProfile: StateFlow<SocialProfile?> = _myProfile.asStateFlow()

    private val _friends = MutableStateFlow<List<FriendEntry>>(emptyList())
    val friends: StateFlow<List<FriendEntry>> = _friends.asStateFlow()

    private val _pendingIncoming = MutableStateFlow<List<FriendEntry>>(emptyList())
    val pendingIncoming: StateFlow<List<FriendEntry>> = _pendingIncoming.asStateFlow()

    private val _pendingOutgoing = MutableStateFlow<List<FriendEntry>>(emptyList())
    val pendingOutgoing: StateFlow<List<FriendEntry>> = _pendingOutgoing.asStateFlow()

    private val _totalUnreadCount = MutableStateFlow(0)
    val totalUnreadCount: StateFlow<Int> = _totalUnreadCount.asStateFlow()

    private val _activeChatFriendId = MutableStateFlow<String?>(null)
    val activeChatFriendId: StateFlow<String?> = _activeChatFriendId.asStateFlow()

    private val _activeChatMessages = MutableStateFlow<List<DirectMessage>>(emptyList())
    val activeChatMessages: StateFlow<List<DirectMessage>> = _activeChatMessages.asStateFlow()

    private val _roomMessages = MutableStateFlow<List<RoomMessage>>(emptyList())
    val roomMessages: StateFlow<List<RoomMessage>> = _roomMessages.asStateFlow()

    private var activeRoomCode: String? = null
    private var lastSentSignature: String? = null
    private var cachedUnreadBySender: MutableMap<String, Int> = mutableMapOf()
    private val profilesById = mutableMapOf<String, SocialProfile>()
    private var friendshipsCache: List<FriendshipRow> = emptyList()

    fun start(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        client = SupabaseClient(appContext)
        realtime = SupabaseRealtimeManager(client)

        scope.launch {
            observeRealtime()
        }
        scope.launch {
            bootstrapSessionAndProfile()
        }
    }

    private suspend fun bootstrapSessionAndProfile() {
        val sess = client.ensureSession().getOrElse {
            Log.w(TAG, "Bootstrap session failed: ${it.message}")
            return
        }
        realtime.start()
        refreshAll(sess.userId)
    }

    suspend fun refreshAll(userIdOverride: String? = null) {
        if (!initialized) return
        val myId = userIdOverride ?: client.ensureSession().getOrNull()?.userId ?: return
        val mine = client.fetchMyProfile().getOrNull()
        if (mine != null) {
            _myProfile.value = mine
            profilesById[mine.id] = mine
            appContext.dataStore.edit {
                it[SupabaseUsernameKey] = mine.username
                it[SupabaseDisplayNameKey] = mine.displayName
            }
        }
        val rows = client.fetchFriendships().getOrNull() ?: emptyList()
        friendshipsCache = rows
        val otherIds = rows.map { it.otherUserId(myId) }
        val profiles = client.fetchProfilesByIds(otherIds).getOrNull() ?: emptyList()
        profiles.forEach { profilesById[it.id] = it }
        cachedUnreadBySender = (client.fetchUnreadCounts().getOrNull() ?: emptyMap()).toMutableMap()
        rebuildFriendLists(myId)
    }

    private fun rebuildFriendLists(myId: String) {
        val accepted = mutableListOf<FriendEntry>()
        val incoming = mutableListOf<FriendEntry>()
        val outgoing = mutableListOf<FriendEntry>()

        for (row in friendshipsCache) {
            val otherId = row.otherUserId(myId)
            val profile = profilesById[otherId] ?: continue
            val entry = FriendEntry(
                friendship = row,
                profile = profile,
                unreadCount = cachedUnreadBySender[otherId] ?: 0,
            )
            when (row.status) {
                "accepted" -> accepted += entry
                "pending" -> {
                    if (row.requesterId == myId) outgoing += entry else incoming += entry
                }
            }
        }
        accepted.sortWith(
            compareByDescending<FriendEntry> { it.unreadCount > 0 }
                .thenByDescending { it.profile.status == "listening" || it.profile.isPlaying }
                .thenByDescending { it.profile.status == "online" }
                .thenBy { it.profile.displayName.lowercase() }
        )
        _friends.value = accepted
        _pendingIncoming.value = incoming
        _pendingOutgoing.value = outgoing
        _totalUnreadCount.value = accepted.sumOf { it.unreadCount }
    }

    private suspend fun observeRealtime() {
        scope.launch {
            realtime.profileChanges.collect { change ->
                val p = change.record ?: return@collect
                profilesById[p.id] = p
                val myId = client.currentUserId() ?: return@collect
                if (p.id == myId) _myProfile.value = p
                else rebuildFriendLists(myId)
            }
        }
        scope.launch {
            realtime.friendshipChanges.collect {
                refreshAll()
            }
        }
        scope.launch {
            realtime.directMessageInserts.collect { msg ->
                val myId = client.currentUserId() ?: return@collect
                val otherId = if (msg.senderId == myId) msg.receiverId else msg.senderId
                val currentChat = _activeChatFriendId.value
                if (currentChat == otherId) {
                    val existing = _activeChatMessages.value
                    if (existing.none { it.id == msg.id }) {
                        _activeChatMessages.value = existing + msg
                    }
                    if (msg.receiverId == myId) {
                        client.markConversationRead(otherId)
                    }
                } else if (msg.receiverId == myId) {
                    cachedUnreadBySender[msg.senderId] = (cachedUnreadBySender[msg.senderId] ?: 0) + 1
                    rebuildFriendLists(myId)
                    val senderName = profilesById[msg.senderId]?.displayName
                        ?: profilesById[msg.senderId]?.username?.let { "@$it" }
                        ?: "SanfaLyra"
                    SocialChatNotice.showMessageNotification(appContext, senderName, msg.senderId, msg)
                }
            }
        }
        scope.launch {
            realtime.roomMessageInserts.collect { msg ->
                if (msg.roomCode == activeRoomCode) {
                    val existing = _roomMessages.value
                    if (existing.none { it.id == msg.id }) {
                        _roomMessages.value = existing + msg
                    }
                }
            }
        }
    }

    suspend fun saveProfile(username: String, displayName: String): Result<SocialProfile> {
        val clean = SupabaseConfig.normalizeUsername(username)
        val res = client.upsertMyProfile(clean, displayName)
        res.getOrNull()?.let { saved ->
            _myProfile.value = saved
            profilesById[saved.id] = saved
            appContext.dataStore.edit {
                it[SupabaseUsernameKey] = saved.username
                it[SupabaseDisplayNameKey] = saved.displayName
            }
            realtime.start()
        }
        return res
    }

    fun suggestedDefaults(): Pair<String, String> {
        if (!initialized) return "" to ""
        val ds = appContext.dataStore
        val savedName = ds[SupabaseDisplayNameKey] ?: ds[AccountNameKey] ?: ""
        val rawHandle = ds[SupabaseUsernameKey] ?: ds[AccountChannelHandleKey] ?: savedName
        return SupabaseConfig.normalizeUsername(rawHandle) to savedName
    }

    suspend fun searchUsers(query: String): Result<List<SocialProfile>> =
        client.searchUsersByUsername(query)

    suspend fun findByUsername(username: String): Result<SocialProfile?> =
        client.getProfileByUsername(username)

    suspend fun sendFriendRequest(targetUserId: String): Result<FriendshipRow> {
        val res = client.sendFriendRequest(targetUserId)
        if (res.isSuccess) refreshAll()
        return res
    }

    suspend fun acceptRequest(friendshipId: Long): Result<FriendshipRow> {
        val res = client.acceptFriendRequest(friendshipId)
        if (res.isSuccess) refreshAll()
        return res
    }

    suspend fun removeOrDeclineFriendship(friendshipId: Long): Result<Unit> {
        val res = client.deleteFriendship(friendshipId)
        if (res.isSuccess) refreshAll()
        return res
    }

    suspend fun openDirectChat(friendId: String) {
        _activeChatFriendId.value = friendId
        SocialChatNotice.cancelForFriend(appContext, friendId)
        val myId = client.currentUserId()
        if (myId != null && (cachedUnreadBySender[friendId] ?: 0) > 0) {
            cachedUnreadBySender[friendId] = 0
            rebuildFriendLists(myId)
        }
        val history = client.fetchDirectMessages(friendId).getOrNull() ?: emptyList()
        if (_activeChatFriendId.value == friendId) {
            _activeChatMessages.value = history
        }
        client.markConversationRead(friendId)
    }

    fun closeDirectChat(friendId: String) {
        if (_activeChatFriendId.value == friendId) {
            _activeChatFriendId.value = null
            _activeChatMessages.value = emptyList()
        }
    }

    suspend fun sendDirectMessage(
        friendId: String,
        body: String,
        song: MediaMetadata? = null,
        roomCode: String? = null,
    ): Result<DirectMessage> {
        val res = client.sendDirectMessage(
            receiverId = friendId,
            body = body,
            songId = song?.id,
            songTitle = song?.title,
            songArtist = song?.artists?.joinToString { it.name },
            songArtwork = song?.thumbnailUrl?.takeIf { it.startsWith("https://") },
            roomCode = roomCode,
        )
        res.getOrNull()?.let { sent ->
            if (_activeChatFriendId.value == friendId && _activeChatMessages.value.none { it.id == sent.id }) {
                _activeChatMessages.value = _activeChatMessages.value + sent
            }
        }
        return res
    }

    fun enterRoom(roomTag: String, roomPretty: String) {
        if (!initialized) return
        activeRoomCode = roomPretty
        realtime.joinRoom(roomTag, roomPretty)
        scope.launch {
            val msgs = client.fetchRoomMessages(roomPretty).getOrNull() ?: emptyList()
            if (activeRoomCode == roomPretty) {
                _roomMessages.value = msgs
            }
        }
    }

    fun exitRoom() {
        if (!initialized) return
        activeRoomCode = null
        _roomMessages.value = emptyList()
        realtime.leaveRoom()
    }

    suspend fun sendRoomChatMessage(
        roomCode: String,
        senderName: String,
        body: String,
        song: MediaMetadata? = null,
    ): Result<RoomMessage> {
        val display = _myProfile.value?.displayName ?: senderName
        val res = client.sendRoomMessage(
            roomCode = roomCode,
            senderName = display,
            body = body,
            songId = song?.id,
            songTitle = song?.title,
        )
        res.getOrNull()?.let { sent ->
            if (activeRoomCode == roomCode && _roomMessages.value.none { it.id == sent.id }) {
                _roomMessages.value = _roomMessages.value + sent
            }
        }
        return res
    }

    fun onPlaybackStateChanged(
        song: MediaMetadata?,
        isPlaying: Boolean,
        roomCode: String?,
        offline: Boolean = false,
    ) {
        if (!initialized) return
        if (_myProfile.value == null && appContext.dataStore[SupabaseUsernameKey].isNullOrBlank()) return
        val shareListening = appContext.dataStore[SocialShareListeningKey] != false

        val effectiveSong = if (shareListening && !offline) song else null
        val status = when {
            offline -> "offline"
            isPlaying && effectiveSong != null -> "listening"
            else -> "online"
        }
        val songId = effectiveSong?.id
        val title = effectiveSong?.title
        val artist = effectiveSong?.artists?.joinToString { it.name }
        val artwork = effectiveSong?.thumbnailUrl?.takeIf { it.startsWith("https://") }
        val effectiveRoom = if (shareListening && !offline) roomCode else null

        val sig = "$status|$songId|$isPlaying|$effectiveRoom"
        if (sig == lastSentSignature) return
        lastSentSignature = sig

        presenceDebounceJob?.cancel()
        presenceDebounceJob = scope.launch {
            if (!offline) delay(400L)
            client.updatePresence(
                status = status,
                songId = songId,
                songTitle = title,
                songArtist = artist,
                songArtwork = artwork,
                roomCode = effectiveRoom,
                isPlaying = isPlaying && !offline && shareListening,
            )
        }
    }
}
