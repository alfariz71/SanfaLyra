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
import com.dd3boh.outertune.constants.SocialPinnedSongIdKey
import com.dd3boh.outertune.constants.SocialShareListeningKey
import com.dd3boh.outertune.constants.SocialStatsSyncSignatureKey
import com.dd3boh.outertune.constants.SupabaseDisplayNameKey
import com.dd3boh.outertune.constants.SupabaseUsernameKey
import com.dd3boh.outertune.db.MusicDatabase
import com.dd3boh.outertune.models.MediaMetadata
import com.dd3boh.outertune.together.RoomCode
import com.dd3boh.outertune.utils.dataStore
import com.dd3boh.outertune.utils.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File

object SocialRepository {
    private const val TAG = "SocialRepository"
    private const val CACHE_FILE_NAME = "social_cache_v1.json"
    private const val NOTIFIED_IDS_FILE_NAME = "social_notified_ids_v1.txt"
    private const val PRESENCE_HEARTBEAT_MS = 45_000L
    private const val SYNC_TICK_MS = 4_000L
    private const val MAX_NOTIFIED_IDS = 500

    @Serializable
    private data class SocialLocalCache(
        val myId: String? = null,
        val myProfile: SocialProfile? = null,
        val friends: List<FriendEntry> = emptyList(),
        val pendingIncoming: List<FriendEntry> = emptyList(),
        val pendingOutgoing: List<FriendEntry> = emptyList(),
    )

    private lateinit var appContext: Context
    private lateinit var client: SupabaseClient
    lateinit var realtime: SupabaseRealtimeManager
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheMutex = Mutex()
    private val notifiedMessageIds = LinkedHashSet<Long>()
    private var initialized = false
    private var presenceDebounceJob: Job? = null
    private var heartbeatJob: Job? = null
    private var fallbackSyncJob: Job? = null
    private var syncPollCounter = 0

    private val _myProfile = MutableStateFlow<SocialProfile?>(null)
    val myProfile: StateFlow<SocialProfile?> = _myProfile.asStateFlow()

    private val _hasRecoveryPin = MutableStateFlow(false)
    val hasRecoveryPin: StateFlow<Boolean> = _hasRecoveryPin.asStateFlow()

    private val _friends = MutableStateFlow<List<FriendEntry>>(emptyList())
    val friends: StateFlow<List<FriendEntry>> = _friends.asStateFlow()

    private val _pendingIncoming = MutableStateFlow<List<FriendEntry>>(emptyList())
    val pendingIncoming: StateFlow<List<FriendEntry>> = _pendingIncoming.asStateFlow()

    private val _pendingOutgoing = MutableStateFlow<List<FriendEntry>>(emptyList())
    val pendingOutgoing: StateFlow<List<FriendEntry>> = _pendingOutgoing.asStateFlow()

    private val _totalUnreadCount = MutableStateFlow(0)
    val totalUnreadCount: StateFlow<Int> = _totalUnreadCount.asStateFlow()

    private val _totalBadgeCount = MutableStateFlow(0)
    val totalBadgeCount: StateFlow<Int> = _totalBadgeCount.asStateFlow()

    private val _activeChatFriendId = MutableStateFlow<String?>(null)
    val activeChatFriendId: StateFlow<String?> = _activeChatFriendId.asStateFlow()

    private val _activeChatMessages = MutableStateFlow<List<DirectMessage>>(emptyList())
    val activeChatMessages: StateFlow<List<DirectMessage>> = _activeChatMessages.asStateFlow()

    private val _roomMessages = MutableStateFlow<List<RoomMessage>>(emptyList())
    val roomMessages: StateFlow<List<RoomMessage>> = _roomMessages.asStateFlow()

    private val _incomingRoomRequests = MutableStateFlow<List<RoomJoinRequestRow>>(emptyList())
    val incomingRoomRequests: StateFlow<List<RoomJoinRequestRow>> = _incomingRoomRequests.asStateFlow()

    private val _outgoingRoomRequests = MutableStateFlow<Map<String, RoomJoinRequestRow>>(emptyMap())
    val outgoingRoomRequests: StateFlow<Map<String, RoomJoinRequestRow>> = _outgoingRoomRequests.asStateFlow()

    private val _approvedRoomToJoin = MutableStateFlow<Pair<String, RoomCode>?>(null)
    val approvedRoomToJoin: StateFlow<Pair<String, RoomCode>?> = _approvedRoomToJoin.asStateFlow()

    private var activeRoomCode: String? = null
    private var currentHostedRoomCode: String? = null
    private var lastSentSignature: String? = null
    private var cachedUnreadBySender: MutableMap<String, Int> = mutableMapOf()
    private val profilesById = mutableMapOf<String, SocialProfile>()
    private var friendshipsCache: List<FriendshipRow> = emptyList()
    @Volatile private var lastDatabaseRef: MusicDatabase? = null
    @Volatile private var isAppForeground = false
    @Volatile private var currentSongState: MediaMetadata? = null
    @Volatile private var currentIsPlayingState = false
    @Volatile private var currentRoomCodeState: String? = null
    @Volatile private var isMarkedOffline = false

    fun start(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        client = SupabaseClient(appContext)
        realtime = SupabaseRealtimeManager(client)
        client.onTokenRefreshed = { token -> realtime.pushUpdatedToken(token) }
        realtime.onSocialJoined = {
            scope.launch { syncAfterRealtimeReconnect() }
        }
        SocialChatNotice.ensureChannels(appContext)
        SocialChatNotice.registerActionReceiver(appContext)

        scope.launch {
            loadNotifiedIds()
            loadLocalCache()
            observeRealtime()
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
        ensureBackgroundLoops()
    }

    private suspend fun loadLocalCache() {
        cacheMutex.withLock {
            if (profilesById.isNotEmpty() || _friends.value.isNotEmpty() || _myProfile.value != null) return
            val file = File(appContext.filesDir, CACHE_FILE_NAME)
            if (!file.exists()) return
            val cached = runCatching {
                client.json.decodeFromString<SocialLocalCache>(file.readText())
            }.getOrNull() ?: return

            cached.myProfile?.let { mine ->
                _myProfile.value = mine
                profilesById[mine.id] = mine
            }
            val rows = mutableListOf<FriendshipRow>()
            (cached.friends + cached.pendingIncoming + cached.pendingOutgoing).forEach { entry ->
                rows += entry.friendship
                profilesById[entry.profile.id] = entry.profile
                if (entry.unreadCount > 0) cachedUnreadBySender[entry.profile.id] = entry.unreadCount
            }
            friendshipsCache = rows.distinctBy { it.id }
            _friends.value = cached.friends
            _pendingIncoming.value = cached.pendingIncoming
            _pendingOutgoing.value = cached.pendingOutgoing
            val unread = cached.friends.sumOf { it.unreadCount }
            _totalUnreadCount.value = unread
            _totalBadgeCount.value = unread + cached.pendingIncoming.size
        }
    }

    private suspend fun saveLocalCache(myId: String) {
        cacheMutex.withLock {
            val snapshot = SocialLocalCache(
                myId = myId,
                myProfile = _myProfile.value,
                friends = _friends.value,
                pendingIncoming = _pendingIncoming.value,
                pendingOutgoing = _pendingOutgoing.value,
            )
            runCatching {
                val tmp = File(appContext.filesDir, "$CACHE_FILE_NAME.tmp")
                val target = File(appContext.filesDir, CACHE_FILE_NAME)
                tmp.writeText(client.json.encodeToString(snapshot))
                if (!tmp.renameTo(target)) {
                    target.writeText(tmp.readText())
                    tmp.delete()
                }
            }
        }
    }

    private suspend fun clearLocalCache() {
        cacheMutex.withLock {
            runCatching { File(appContext.filesDir, CACHE_FILE_NAME).delete() }
        }
    }

    suspend fun refreshAll(userIdOverride: String? = null) {
        if (!initialized) return
        val myId = userIdOverride ?: client.ensureSession().getOrNull()?.userId ?: return
        val myProfileRes = client.fetchMyProfile()
        val mine = myProfileRes.getOrNull()
        if (myProfileRes.isSuccess) {
            if (mine != null) {
                _myProfile.value = mine
                profilesById[mine.id] = mine
                persistProfileIdentity(mine)
                _hasRecoveryPin.value = client.hasRecoveryPin().getOrDefault(_hasRecoveryPin.value)
                scope.launch { client.bindDeviceHint() }
            } else {
                _myProfile.value = null
                _hasRecoveryPin.value = false
                clearLocalCache()
            }
        }

        val rowsRes = client.fetchFriendships()
        if (rowsRes.isSuccess) {
            val rows = rowsRes.getOrDefault(emptyList())
            friendshipsCache = rows
            val otherIds = rows.map { it.otherUserId(myId) }
            client.fetchProfilesByIds(otherIds).getOrNull()?.forEach { profilesById[it.id] = it }
        }
        client.fetchUnreadCounts().getOrNull()?.let { counts ->
            cachedUnreadBySender = counts.toMutableMap()
        }
        rebuildFriendLists(myId)
        saveLocalCache(myId)
        refreshRoomJoinRequests(myId)
        if (_myProfile.value != null) {
            lastDatabaseRef?.let { db ->
                scope.launch { syncHighlightsFromDatabase(db) }
            }
        }
    }

    private suspend fun refreshRoomJoinRequests(myId: String) {
        val rows = client.fetchRoomJoinRequests().getOrNull() ?: return
        _incomingRoomRequests.value = rows.filter { it.hostId == myId && it.status == "pending" }
        _outgoingRoomRequests.value = rows.filter { it.requesterId == myId }.associateBy { it.hostId }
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
        val nowMs = System.currentTimeMillis()
        accepted.sortWith(
            compareByDescending<FriendEntry> { it.unreadCount > 0 }
                .thenByDescending {
                    val effStatus = it.profile.effectiveStatus(nowMs)
                    effStatus == "listening" ||
                        it.profile.effectiveIsPlaying(nowMs) ||
                        it.profile.effectiveInRoom(nowMs)
                }
                .thenByDescending { it.profile.effectiveStatus(nowMs) != "offline" }
                .thenBy { it.profile.displayName.lowercase() }
        )
        _friends.value = accepted
        _pendingIncoming.value = incoming
        _pendingOutgoing.value = outgoing
        val unread = accepted.sumOf { it.unreadCount }
        _totalUnreadCount.value = unread
        _totalBadgeCount.value = unread + incoming.size
    }

    private suspend fun resolveProfile(userId: String): SocialProfile? =
        profilesById[userId] ?: client.fetchProfilesByIds(listOf(userId)).getOrNull()?.firstOrNull()?.also {
            profilesById[it.id] = it
        }

    private fun observeRealtime() {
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
            realtime.friendshipChanges.collect { change ->
                val myId = client.currentUserId() ?: return@collect
                val row = change.record
                val previous = row?.let { r -> friendshipsCache.firstOrNull { it.id == r.id } }

                if (row != null && (row.userLow == myId || row.userHigh == myId)) {
                    if (change.type == "INSERT" && row.status == "pending" && row.requesterId != myId) {
                        resolveProfile(row.requesterId)?.let { sender ->
                            SocialChatNotice.showFriendRequestNotification(appContext, sender)
                        }
                    } else if (change.type == "UPDATE" && row.status == "accepted" && row.requesterId == myId && previous?.status != "accepted") {
                        resolveProfile(row.otherUserId(myId))?.let { friend ->
                            SocialChatNotice.showFriendAcceptedNotification(appContext, friend)
                        }
                    }
                }
                refreshAll(myId)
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
                        markMessageIdNotified(msg.id)
                        client.markConversationRead(otherId)
                    }
                } else if (msg.receiverId == myId) {
                    if (msg.deliveredAt.isNullOrBlank() && msg.id > 0L) {
                        scope.launch { client.markMessagesDelivered(listOf(msg.id)) }
                    }
                    val alreadyCounted = !markMessageIdNotified(msg.id)
                    if (!alreadyCounted) {
                        cachedUnreadBySender[msg.senderId] = (cachedUnreadBySender[msg.senderId] ?: 0) + 1
                        rebuildFriendLists(myId)
                        saveLocalCache(myId)
                        val senderName = resolveProfile(msg.senderId)?.displayName
                            ?: profilesById[msg.senderId]?.username?.let { "@$it" }
                            ?: "SanfaLyra"
                        SocialChatNotice.showMessageNotification(appContext, senderName, msg.senderId, msg)
                    }
                }
            }
        }
        scope.launch {
            realtime.directMessageUpdates.collect { updated ->
                val myId = client.currentUserId() ?: return@collect
                val otherId = if (updated.senderId == myId) updated.receiverId else updated.senderId
                if (_activeChatFriendId.value == otherId) {
                    val current = _activeChatMessages.value
                    if (current.any { it.id == updated.id }) {
                        _activeChatMessages.value = current.map { if (it.id == updated.id) updated else it }
                    }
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
        scope.launch {
            realtime.roomJoinRequestChanges.collect { change ->
                val myId = client.currentUserId() ?: return@collect
                val req = change.record
                if (req != null && req.hostId == myId && req.status == "pending" && (change.type == "INSERT" || change.type == "UPDATE")) {
                    if (!SocialChatNotice.inFront()) {
                        SocialChatNotice.showRoomJoinRequestNotification(appContext, req)
                    }
                } else if (req != null && req.requesterId == myId && change.type == "UPDATE") {
                    val hostName = resolveProfile(req.hostId)?.displayName ?: "Host"
                    if (req.status == "approved" && !req.roomCode.isNullOrBlank()) {
                        RoomCode.parse(req.roomCode)?.let { code ->
                            _approvedRoomToJoin.value = hostName to code
                        }
                        if (!SocialChatNotice.inFront()) {
                            SocialChatNotice.showRoomJoinResultNotification(appContext, hostName, true, req.roomCode)
                        }
                    } else if (req.status == "rejected") {
                        SocialChatNotice.showRoomJoinResultNotification(appContext, hostName, false, null)
                    }
                }
                refreshRoomJoinRequests(myId)
            }
        }
    }

    suspend fun saveProfile(
        username: String,
        displayName: String,
        avatarUrl: String? = _myProfile.value?.avatarUrl,
        bio: String? = null,
    ): Result<SocialProfile> {
        val clean = SupabaseConfig.normalizeUsername(username)
        val res = client.upsertMyProfile(clean, displayName, avatarUrl, bio)
        res.getOrNull()?.let { saved ->
            _myProfile.value = saved
            profilesById[saved.id] = saved
            persistProfileIdentity(saved)
            realtime.start()
            scope.launch { client.bindDeviceHint() }
        }
        return res
    }

    suspend fun setRecoveryPin(pin: String): Result<Boolean> {
        val res = client.setProfileRecovery(pin)
        if (res.getOrNull() == true) {
            _hasRecoveryPin.value = true
        }
        return res
    }

    suspend fun lookupDeviceRecovery(): DeviceRecoveryCandidate? =
        client.lookupDeviceRecovery().getOrNull()

    suspend fun recoverWithPin(username: String, pin: String): Result<SocialProfile> {
        val res = client.recoverProfileWithPin(username, pin)
        res.getOrNull()?.let { restored ->
            _myProfile.value = restored
            _hasRecoveryPin.value = true
            profilesById[restored.id] = restored
            persistProfileIdentity(restored)
            realtime.start()
            refreshAll(restored.id)
        }
        return res
    }

    private suspend fun persistProfileIdentity(profile: SocialProfile) {
        val cleanDisplay = profile.displayName.trim()
        appContext.dataStore.edit { prefs ->
            val previousDisplay = prefs[SupabaseDisplayNameKey]?.trim()
            val currentTogether = prefs[com.dd3boh.outertune.constants.TogetherNameKey]?.trim()
            prefs[SupabaseUsernameKey] = profile.username
            prefs[SupabaseDisplayNameKey] = profile.displayName
            // Keep Listen Together room display name synced with the user's account unless manually customized.
            if (cleanDisplay.isNotEmpty() && (
                    currentTogether.isNullOrEmpty() ||
                        (!previousDisplay.isNullOrEmpty() && currentTogether == previousDisplay) ||
                        currentTogether == android.os.Build.MODEL?.trim()
                    )
            ) {
                prefs[com.dd3boh.outertune.constants.TogetherNameKey] = cleanDisplay.take(40)
            }
        }
    }

    suspend fun syncHighlightsFromDatabase(
        database: MusicDatabase,
        pinnedSongOverride: ProfileFavoriteSong? = null,
        force: Boolean = false,
    ) {
        lastDatabaseRef = database
        if (!initialized) return
        val mine = _myProfile.value ?: return
        withContext(Dispatchers.IO) {
            val ds = appContext.dataStore
            if (pinnedSongOverride != null) {
                ds.edit { it[SocialPinnedSongIdKey] = pinnedSongOverride.id }
            }
            val pinnedId = pinnedSongOverride?.id ?: ds[SocialPinnedSongIdKey]

            val mostPlayed = runCatching { database.mostPlayedSongs(0L, 12, 0).first() }.getOrDefault(emptyList())
            val liked = runCatching { database.likedSongsByPlayCountAsc().first() }.getOrDefault(emptyList())
            val topArtistRows = runCatching { database.statsMostPlayedArtists(0L, 5).first() }.getOrDefault(emptyList())
            val listenTotals = runCatching { database.statsTotals(0L, Long.MAX_VALUE) }.getOrNull()
            val eventTotals = runCatching { database.eventTotals() }.getOrNull()

            val totalPlayedMs = maxOf(listenTotals?.playedMs ?: 0L, eventTotals?.playedMs ?: 0L)
            val totalListens = maxOf(listenTotals?.listens ?: 0, eventTotals?.listens ?: 0)

            val candidates = (mostPlayed + liked)
                .filter { !it.song.isLocal && it.song.title.isNotBlank() }
                .distinctBy { it.id }
                .map { song ->
                    ProfileFavoriteSong(
                        id = song.id,
                        title = song.song.title.take(120),
                        artist = song.artists.joinToString { a -> a.name }.ifBlank { "SanfaLyra" }.take(100),
                        artwork = song.song.thumbnailUrl?.takeIf { url -> url.startsWith("https://") },
                    )
                }

            val orderedSongs = buildList {
                if (pinnedSongOverride != null) {
                    add(pinnedSongOverride)
                } else if (!pinnedId.isNullOrBlank()) {
                    val fromLocal = candidates.firstOrNull { it.id == pinnedId }
                        ?: mine.favoriteSongs.firstOrNull { it.id == pinnedId }
                    if (fromLocal != null) add(fromLocal)
                }
                for (c in candidates) {
                    if (size >= 5) break
                    if (none { it.id == c.id }) add(c)
                }
            }

            val topArtists = topArtistRows
                .map { ProfileTopArtist(name = it.artist.artist.name.take(80), plays = it.plays) }
                .filter { it.name.isNotBlank() }
                .take(3)

            val statsSummary = ProfileStatsSummary(
                totalHours = (totalPlayedMs / 3_600_000L).toInt(),
                totalMinutes = (totalPlayedMs / 60_000L).toInt(),
                totalPlays = totalListens,
            )

            val sig = "${orderedSongs.joinToString(",") { it.id }}|${topArtists.joinToString(",") { "${it.name}:${it.plays}" }}|${statsSummary.totalHours}:${statsSummary.totalMinutes}:${statsSummary.totalPlays}"
            val needsZeroRepair = (mine.statsSummary?.totalPlays ?: 0) == 0 && statsSummary.totalPlays > 0
            if (!force && !needsZeroRepair && ds[SocialStatsSyncSignatureKey] == sig && mine.favoriteSongs.isNotEmpty()) {
                return@withContext
            }

            client.updateProfileHighlights(orderedSongs, topArtists, statsSummary).getOrNull()?.let { updated ->
                _myProfile.value = updated
                profilesById[updated.id] = updated
                ds.edit { it[SocialStatsSyncSignatureKey] = sig }
            }
        }
    }

    suspend fun clearPinnedSongAndSync(database: MusicDatabase) {
        if (!initialized) return
        appContext.dataStore.edit { it.remove(SocialPinnedSongIdKey) }
        syncHighlightsFromDatabase(database, pinnedSongOverride = null, force = true)
    }

    fun computeMusicMatchPercent(mine: SocialProfile?, other: SocialProfile): Int? {
        if (mine == null || mine.id == other.id) return null
        val mySongIds = mine.favoriteSongs.map { it.id }.toSet()
        val otherSongIds = other.favoriteSongs.map { it.id }.toSet()
        val myArtists = (mine.topArtists.map { it.name.lowercase() } +
            mine.favoriteSongs.map { it.artist.lowercase() }).filter { it.isNotBlank() }.toSet()
        val otherArtists = (other.topArtists.map { it.name.lowercase() } +
            other.favoriteSongs.map { it.artist.lowercase() }).filter { it.isNotBlank() }.toSet()

        if ((mySongIds.isEmpty() && myArtists.isEmpty()) || (otherSongIds.isEmpty() && otherArtists.isEmpty())) {
            return null
        }

        val songOverlap = if (mySongIds.isNotEmpty() && otherSongIds.isNotEmpty()) {
            mySongIds.intersect(otherSongIds).size.toFloat() / maxOf(mySongIds.size, otherSongIds.size)
        } else 0f

        val artistOverlap = if (myArtists.isNotEmpty() && otherArtists.isNotEmpty()) {
            myArtists.intersect(otherArtists).size.toFloat() / maxOf(myArtists.size, otherArtists.size)
        } else 0f

        val raw = ((songOverlap * 0.55f + artistOverlap * 0.45f) * 100f).toInt()
        return raw.coerceIn(18, 99)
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

    suspend fun requestToJoinRoom(hostId: String): Result<RoomJoinRequestRow> {
        val myName = _myProfile.value?.displayName ?: _myProfile.value?.username ?: "Listener"
        val res = client.requestToJoinRoom(hostId, myName)
        res.getOrNull()?.let { row ->
            _outgoingRoomRequests.value = _outgoingRoomRequests.value + (hostId to row)
        }
        return res
    }

    suspend fun respondRoomJoinRequest(requestId: Long, approve: Boolean): Result<RoomJoinRequestRow> {
        SocialChatNotice.cancelRoomJoinRequest(appContext, requestId)
        val roomCode = currentHostedRoomCode ?: activeRoomCode
        val canApprove = approve && !roomCode.isNullOrBlank()
        val res = client.respondRoomJoinRequest(requestId, approve = canApprove, roomCode = if (canApprove) roomCode else null)
        _incomingRoomRequests.value = _incomingRoomRequests.value.filterNot { it.id == requestId }
        return res
    }

    fun respondRoomJoinFromBackground(requestId: Long, approve: Boolean) {
        if (!initialized) return
        scope.launch { respondRoomJoinRequest(requestId, approve) }
    }

    fun consumeApprovedRoom() {
        _approvedRoomToJoin.value = null
    }

    suspend fun openDirectChat(friendId: String) {
        _activeChatFriendId.value = friendId
        SocialChatNotice.cancelForFriend(appContext, friendId)
        val myId = client.currentUserId()
        if (myId != null && (cachedUnreadBySender[friendId] ?: 0) > 0) {
            cachedUnreadBySender[friendId] = 0
            rebuildFriendLists(myId)
            saveLocalCache(myId)
        }
        val history = client.fetchDirectMessages(friendId).getOrNull() ?: emptyList()
        if (_activeChatFriendId.value == friendId) {
            _activeChatMessages.value = history
        }
        history.forEach { markMessageIdNotified(it.id) }
        client.markConversationRead(friendId)
        realtime.ensureConnected()
        ensureBackgroundLoops()
    }

    suspend fun syncActiveChatIfOpen() {
        val friendId = _activeChatFriendId.value ?: return
        val myId = client.currentUserId() ?: return
        val history = client.fetchDirectMessages(friendId).getOrNull() ?: return
        if (_activeChatFriendId.value != friendId) return
        val current = _activeChatMessages.value
        val changed = history.size != current.size ||
            history.lastOrNull()?.id != current.lastOrNull()?.id ||
            history.lastOrNull()?.readAt != current.lastOrNull()?.readAt ||
            history.lastOrNull()?.deliveredAt != current.lastOrNull()?.deliveredAt ||
            history.count { it.readAt != null } != current.count { it.readAt != null } ||
            history.count { it.deliveredAt != null } != current.count { it.deliveredAt != null } ||
            history.count { it.viewedAt != null } != current.count { it.viewedAt != null }
        if (changed) {
            _activeChatMessages.value = history
        }
        val hasUnreadIncoming = history.any { it.receiverId == myId && it.readAt == null }
        if (hasUnreadIncoming) {
            client.markConversationRead(friendId)
            SocialChatNotice.cancelForFriend(appContext, friendId)
        }
        history.forEach { markMessageIdNotified(it.id) }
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
        imageUrl: String? = null,
        replyToId: Long? = null,
        replyPreview: String? = null,
        replySenderId: String? = null,
        isViewOnce: Boolean = false,
    ): Result<DirectMessage> {
        val res = client.sendDirectMessage(
            receiverId = friendId,
            body = body,
            songId = song?.id,
            songTitle = song?.title,
            songArtist = song?.artists?.joinToString { it.name },
            songArtwork = song?.thumbnailUrl?.takeIf { it.startsWith("https://") },
            roomCode = roomCode,
            imageUrl = imageUrl,
            replyToId = replyToId,
            replyPreview = replyPreview,
            replySenderId = replySenderId,
            isViewOnce = isViewOnce,
        )
        res.getOrNull()?.let { sent ->
            if (_activeChatFriendId.value == friendId && _activeChatMessages.value.none { it.id == sent.id }) {
                _activeChatMessages.value = _activeChatMessages.value + sent
            }
        }
        return res
    }

    suspend fun markDirectMessageViewed(messageId: Long) {
        if (messageId <= 0L) return
        val nowIso = "opened"
        val current = _activeChatMessages.value
        if (current.any { it.id == messageId && it.viewedAt == null }) {
            _activeChatMessages.value = current.map { msg ->
                if (msg.id == messageId && msg.viewedAt == null) msg.copy(viewedAt = nowIso) else msg
            }
        }
        client.markDirectMessageViewed(messageId)
    }

    fun enterRoom(roomTag: String, roomPretty: String) {
        if (!initialized) return
        activeRoomCode = roomPretty
        currentHostedRoomCode = roomPretty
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
        currentHostedRoomCode = null
        _roomMessages.value = emptyList()
        _incomingRoomRequests.value = emptyList()
        realtime.leaveRoom()
        scope.launch { client.clearHostRoomJoinRequests() }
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

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppForeground = inForeground
        if (!initialized) return
        if (inForeground) {
            isMarkedOffline = false
            realtime.ensureConnected()
            if (hasSocialAccount()) {
                schedulePresenceUpdate(forceOffline = false, bypassSigCheck = true, debounceMs = 0L)
            }
            ensureBackgroundLoops()
            scope.launch {
                refreshAll()
                syncActiveChatIfOpen()
            }
        } else {
            ensureBackgroundLoops()
        }
    }

    fun markOfflineNow() {
        if (!initialized) return
        isMarkedOffline = true
        currentIsPlayingState = false
        currentRoomCodeState = null
        currentHostedRoomCode = null
        lastSentSignature = null
        presenceDebounceJob?.cancel()
        heartbeatJob?.cancel()
        fallbackSyncJob?.cancel()
        if (!hasSocialAccount()) return
        scope.launch(NonCancellable) {
            client.updatePresence(
                status = "offline",
                songId = null,
                songTitle = null,
                songArtist = null,
                songArtwork = null,
                roomCode = null,
                isPlaying = false,
            )
        }
    }

    fun markOfflineIfIdle() {
        if (!currentIsPlayingState) {
            markOfflineNow()
        }
    }

    fun onPlaybackStateChanged(
        song: MediaMetadata?,
        isPlaying: Boolean,
        roomCode: String?,
        offline: Boolean = false,
    ) {
        if (!initialized) return
        if (offline) {
            markOfflineNow()
            return
        }
        currentSongState = song
        currentIsPlayingState = isPlaying
        currentRoomCodeState = roomCode
        isMarkedOffline = false
        currentHostedRoomCode = roomCode
        if (!hasSocialAccount()) return
        schedulePresenceUpdate(forceOffline = false, bypassSigCheck = false, debounceMs = 400L)
        ensureBackgroundLoops()
    }

    private fun hasSocialAccount(): Boolean =
        _myProfile.value != null || !appContext.dataStore[SupabaseUsernameKey].isNullOrBlank()

    private fun schedulePresenceUpdate(
        forceOffline: Boolean,
        bypassSigCheck: Boolean,
        debounceMs: Long,
    ) {
        val shareListening = appContext.dataStore[SocialShareListeningKey] != false
        val effectiveSong = if (shareListening && !forceOffline) currentSongState else null
        val isPlayingNow = currentIsPlayingState && !forceOffline && shareListening
        val status = when {
            forceOffline -> "offline"
            isPlayingNow && effectiveSong != null -> "listening"
            else -> "online"
        }
        val songId = effectiveSong?.id
        val title = effectiveSong?.title
        val artist = effectiveSong?.artists?.joinToString { it.name }
        val artwork = effectiveSong?.thumbnailUrl?.takeIf { it.startsWith("https://") }
        val effectiveRoom = if (shareListening && !forceOffline) currentRoomCodeState else null

        val sig = "$status|$songId|$isPlayingNow|$effectiveRoom"
        if (!bypassSigCheck && sig == lastSentSignature) return
        lastSentSignature = sig

        presenceDebounceJob?.cancel()
        presenceDebounceJob = scope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            client.updatePresence(
                status = status,
                songId = songId,
                songTitle = title,
                songArtist = artist,
                songArtwork = artwork,
                roomCode = effectiveRoom,
                isPlaying = isPlayingNow,
            )
        }
    }

    private fun ensureBackgroundLoops() {
        if (!initialized || isMarkedOffline) return
        if (heartbeatJob?.isActive != true) {
            heartbeatJob = scope.launch {
                while (isActive && !isMarkedOffline) {
                    delay(PRESENCE_HEARTBEAT_MS)
                    if (isMarkedOffline) break
                    if ((isAppForeground || currentIsPlayingState || currentSongState != null) && hasSocialAccount()) {
                        schedulePresenceUpdate(forceOffline = false, bypassSigCheck = true, debounceMs = 0L)
                    }
                }
            }
        }
        if (fallbackSyncJob?.isActive != true) {
            fallbackSyncJob = scope.launch {
                while (isActive && !isMarkedOffline) {
                    delay(SYNC_TICK_MS)
                    if (isMarkedOffline) break
                    if (_activeChatFriendId.value != null) {
                        syncActiveChatIfOpen()
                    }
                    syncPollCounter = (syncPollCounter + 1) % 4
                    if (syncPollCounter == 0 && (isAppForeground || currentIsPlayingState)) {
                        if (isAppForeground) realtime.ensureConnected()
                        pollMissedUnreadAndNotify()
                    }
                }
            }
        }
    }

    private suspend fun syncAfterRealtimeReconnect() {
        if (!initialized || isMarkedOffline) return
        refreshAll()
        syncActiveChatIfOpen()
    }

    private suspend fun pollMissedUnreadAndNotify() {
        val myId = client.currentUserId() ?: return
        val unreadMsgs = client.fetchUnreadMessages().getOrNull() ?: return
        val openFriend = _activeChatFriendId.value
        val bySender = mutableMapOf<String, Int>()
        val undeliveredIds = mutableListOf<Long>()
        var hasNewNotification = false

        unreadMsgs.forEach { msg ->
            if (msg.deliveredAt.isNullOrBlank() && msg.id > 0L) {
                undeliveredIds += msg.id
            }
            if (msg.senderId == openFriend) {
                markMessageIdNotified(msg.id)
                return@forEach
            }
            bySender[msg.senderId] = (bySender[msg.senderId] ?: 0) + 1
            if (markMessageIdNotified(msg.id)) {
                hasNewNotification = true
                val senderName = resolveProfile(msg.senderId)?.displayName
                    ?: profilesById[msg.senderId]?.username?.let { "@$it" }
                    ?: "SanfaLyra"
                SocialChatNotice.showMessageNotification(appContext, senderName, msg.senderId, msg)
            }
        }

        if (undeliveredIds.isNotEmpty()) {
            client.markMessagesDelivered(undeliveredIds)
        }

        if (bySender != cachedUnreadBySender || hasNewNotification) {
            cachedUnreadBySender = bySender
            rebuildFriendLists(myId)
            saveLocalCache(myId)
        }
    }

    private fun loadNotifiedIds() {
        val file = File(appContext.filesDir, NOTIFIED_IDS_FILE_NAME)
        if (!file.exists()) return
        val ids = runCatching {
            file.readText()
                .split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .filter { it > 0L }
                .takeLast(MAX_NOTIFIED_IDS)
        }.getOrDefault(emptyList())
        if (ids.isEmpty()) return
        synchronized(notifiedMessageIds) {
            notifiedMessageIds.addAll(ids)
        }
    }

    private fun persistNotifiedIdsSnapshot(snapshot: List<Long>) {
        runCatching {
            val target = File(appContext.filesDir, NOTIFIED_IDS_FILE_NAME)
            val tmp = File(appContext.filesDir, "$NOTIFIED_IDS_FILE_NAME.tmp")
            tmp.writeText(snapshot.joinToString(","))
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    private fun markMessageIdNotified(id: Long): Boolean {
        if (id <= 0L) return true
        val snapshot = synchronized(notifiedMessageIds) {
            if (!notifiedMessageIds.add(id)) return false
            while (notifiedMessageIds.size > MAX_NOTIFIED_IDS) {
                val it = notifiedMessageIds.iterator()
                if (it.hasNext()) {
                    it.next()
                    it.remove()
                }
            }
            notifiedMessageIds.toList()
        }
        persistNotifiedIdsSnapshot(snapshot)
        return true
    }
}
