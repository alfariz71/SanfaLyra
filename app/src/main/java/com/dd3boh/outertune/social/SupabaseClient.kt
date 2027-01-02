/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.social

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.util.Log
import androidx.datastore.preferences.core.edit
import com.dd3boh.outertune.constants.SupabaseAccessTokenKey
import com.dd3boh.outertune.constants.SupabaseRefreshTokenKey
import com.dd3boh.outertune.constants.SupabaseTokenExpiresAtKey
import com.dd3boh.outertune.constants.SupabaseUserIdKey
import com.dd3boh.outertune.utils.dataStore
import com.dd3boh.outertune.utils.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class SupabaseClient(private val context: Context) {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        isLenient = true
    }

    private val authMutex = Mutex()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    @Volatile
    var onTokenRefreshed: ((String) -> Unit)? = null

    @Serializable
    private data class AuthUser(val id: String)

    @Serializable
    private data class AuthSessionResponse(
        @SerialName("access_token") val accessToken: String? = null,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long = 3600L,
        @SerialName("expires_at") val expiresAt: Long? = null,
        val user: AuthUser? = null,
    )

    @Serializable
    private data class UnreadRow(
        val id: Long,
        @SerialName("sender_id") val senderId: String,
    )

    @Serializable
    private data class PostgrestError(
        val code: String? = null,
        val message: String? = null,
        val details: String? = null,
    )

    data class Session(val userId: String, val accessToken: String)

    class ApiException(val statusCode: Int, val pgCode: String?, message: String) : Exception(message)

    class RecoveryException(val code: String, val attemptsLeft: Int? = null) : Exception(code)

    @SuppressLint("HardwareIds")
    fun deviceIdHash(): String? {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()
        if (raw.isEmpty() || raw == "9774d56d682e549c") return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("sanfa-lyra-device:$raw".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun currentUserId(): String? = context.dataStore[SupabaseUserIdKey]

    suspend fun ensureSession(forceRefresh: Boolean = false): Result<Session> = authMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val ds = context.dataStore
                val existingToken = ds[SupabaseAccessTokenKey]
                val existingRefresh = ds[SupabaseRefreshTokenKey]
                val existingId = ds[SupabaseUserIdKey]
                val expiresAtMs = ds[SupabaseTokenExpiresAtKey] ?: 0L
                val now = System.currentTimeMillis()

                if (!forceRefresh && !existingToken.isNullOrBlank() && !existingId.isNullOrBlank() && expiresAtMs > now + 60_000L) {
                    return@runCatching Session(existingId, existingToken)
                }

                if (!existingRefresh.isNullOrBlank()) {
                    val refreshed = requestToken(
                        "${SupabaseConfig.URL}/auth/v1/token?grant_type=refresh_token",
                        buildJsonObject { put("refresh_token", existingRefresh) }.toString()
                    ).getOrNull()
                    if (refreshed != null) {
                        saveSession(refreshed)
                        val token = refreshed.accessToken ?: error("Missing access token")
                        val uid = refreshed.user?.id ?: existingId ?: error("Missing user id")
                        return@runCatching Session(uid, token)
                    }
                }

                val signedUp = requestToken("${SupabaseConfig.URL}/auth/v1/signup", "{}").getOrThrow()
                saveSession(signedUp)
                val token = signedUp.accessToken ?: error("Missing access token on signup")
                val uid = signedUp.user?.id ?: error("Missing user id on signup")
                Session(uid, token)
            }
        }
    }

    private fun requestToken(url: String, bodyJson: String): Result<AuthSessionResponse> {
        val req = Request.Builder()
            .url(url)
            .header("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(jsonMedia))
            .build()
        return runCatching {
            http.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    Log.w(TAG, "Auth call failed (${res.code}): $raw")
                    error("Auth HTTP ${res.code}: $raw")
                }
                json.decodeFromString<AuthSessionResponse>(raw)
            }
        }
    }

    private suspend fun saveSession(res: AuthSessionResponse) {
        val token = res.accessToken ?: return
        val uid = res.user?.id
        val expiresAtMs = res.expiresAt?.let { it * 1000L }
            ?: (System.currentTimeMillis() + res.expiresIn * 1000L)
        context.dataStore.edit { prefs ->
            prefs[SupabaseAccessTokenKey] = token
            res.refreshToken?.let { prefs[SupabaseRefreshTokenKey] = it }
            if (!uid.isNullOrBlank()) prefs[SupabaseUserIdKey] = uid
            prefs[SupabaseTokenExpiresAtKey] = expiresAtMs
        }
        onTokenRefreshed?.invoke(token)
    }

    private suspend fun <T> withAuthRequest(
        buildRequest: (Session) -> Request,
        parse: (String) -> T,
    ): Result<T> = withContext(Dispatchers.IO) {
        var session = ensureSession(forceRefresh = false).getOrElse { return@withContext Result.failure(it) }
        repeat(2) { attempt ->
            val req = buildRequest(session)
            val outcome = runCatching {
                http.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (res.code == 401 && attempt == 0) {
                        throw UnauthorizedRetryException()
                    }
                    if (!res.isSuccessful) {
                        val err = runCatching { json.decodeFromString<PostgrestError>(raw) }.getOrNull()
                        throw ApiException(res.code, err?.code, err?.message ?: "HTTP ${res.code}: $raw")
                    }
                    parse(raw)
                }
            }
            val ex = outcome.exceptionOrNull()
            if (ex is UnauthorizedRetryException && attempt == 0) {
                session = ensureSession(forceRefresh = true).getOrElse { return@withContext Result.failure(it) }
            } else {
                return@withContext outcome
            }
        }
        Result.failure(IllegalStateException("Unexpected auth retry exit"))
    }

    private class UnauthorizedRetryException : Exception()

    private fun restUrl(table: String, params: Map<String, String> = emptyMap()): HttpUrl {
        val builder = "${SupabaseConfig.URL}/rest/v1/$table".toHttpUrl().newBuilder()
        params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build()
    }

    private fun Request.Builder.supabaseHeaders(token: String, prefer: String? = null): Request.Builder {
        header("apikey", SupabaseConfig.PUBLISHABLE_KEY)
        header("Authorization", "Bearer $token")
        header("Content-Type", "application/json")
        if (prefer != null) header("Prefer", prefer)
        return this
    }

    suspend fun fetchMyProfile(): Result<SocialProfile?> {
        val s = ensureSession().getOrElse { return Result.failure(it) }
        return withAuthRequest(
            buildRequest = { sess ->
                Request.Builder()
                    .url(restUrl("profiles", mapOf("id" to "eq.${sess.userId}", "limit" to "1")))
                    .supabaseHeaders(sess.accessToken)
                    .get()
                    .build()
            },
            parse = { raw -> json.decodeFromString<List<SocialProfile>>(raw).firstOrNull() },
        )
    }

    suspend fun upsertMyProfile(
        username: String,
        displayName: String,
        avatarUrl: String? = null,
        bio: String? = null,
    ): Result<SocialProfile> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject {
                put("id", sess.userId)
                put("username", SupabaseConfig.normalizeUsername(username))
                put("display_name", displayName.trim().take(40).ifBlank { username })
                if (!avatarUrl.isNullOrBlank()) put("avatar_url", avatarUrl)
                if (bio != null) put("bio", bio.trim().take(120))
                put("status", "online")
                put("last_seen_at", nowIsoUtc())
            }
            Request.Builder()
                .url(restUrl("profiles", mapOf("on_conflict" to "id")))
                .supabaseHeaders(sess.accessToken, "resolution=merge-duplicates,return=representation")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw ->
            json.decodeFromString<List<SocialProfile>>(raw).firstOrNull()
                ?: error("Empty profile response")
        },
    )

    suspend fun updateProfileHighlights(
        favoriteSongs: List<ProfileFavoriteSong>,
        topArtists: List<ProfileTopArtist>,
        statsSummary: ProfileStatsSummary,
    ): Result<SocialProfile> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject {
                put("favorite_songs", json.encodeToJsonElement(favoriteSongs))
                put("top_artists", json.encodeToJsonElement(topArtists))
                put("stats_summary", json.encodeToJsonElement(statsSummary))
                put("last_seen_at", nowIsoUtc())
            }
            Request.Builder()
                .url(restUrl("profiles", mapOf("id" to "eq.${sess.userId}")))
                .supabaseHeaders(sess.accessToken, "return=representation")
                .patch(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw -> json.decodeFromString<List<SocialProfile>>(raw).first() },
    )

    private fun rpcUrl(fn: String): HttpUrl =
        "${SupabaseConfig.URL}/rest/v1/rpc/$fn".toHttpUrl()

    suspend fun setProfileRecovery(pin: String): Result<Boolean> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject {
                put("p_pin", pin.trim())
                putNullable("p_device_hash", deviceIdHash())
            }
            Request.Builder()
                .url(rpcUrl("set_profile_recovery"))
                .supabaseHeaders(sess.accessToken)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw -> raw.trim().toBooleanStrictOrNull() ?: true },
    )

    suspend fun bindDeviceHint(): Result<Boolean> {
        val hash = deviceIdHash() ?: return Result.success(false)
        return withAuthRequest(
            buildRequest = { sess ->
                val payload = buildJsonObject { put("p_device_hash", hash) }
                Request.Builder()
                    .url(rpcUrl("bind_device_hint"))
                    .supabaseHeaders(sess.accessToken)
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
            },
            parse = { raw -> raw.trim().toBooleanStrictOrNull() ?: false },
        )
    }

    suspend fun hasRecoveryPin(): Result<Boolean> = withAuthRequest(
        buildRequest = { sess ->
            Request.Builder()
                .url(rpcUrl("has_recovery_pin"))
                .supabaseHeaders(sess.accessToken)
                .post("{}".toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw -> raw.trim().toBooleanStrictOrNull() ?: false },
    )

    suspend fun lookupDeviceRecovery(): Result<DeviceRecoveryCandidate?> {
        val hash = deviceIdHash() ?: return Result.success(null)
        return withAuthRequest(
            buildRequest = { sess ->
                val payload = buildJsonObject { put("p_device_hash", hash) }
                Request.Builder()
                    .url(rpcUrl("lookup_device_recovery"))
                    .supabaseHeaders(sess.accessToken)
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
            },
            parse = { raw -> json.decodeFromString<List<DeviceRecoveryCandidate>>(raw).firstOrNull() },
        )
    }

    suspend fun recoverProfileWithPin(username: String, pin: String): Result<SocialProfile> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject {
                put("p_username", SupabaseConfig.normalizeUsername(username))
                put("p_pin", pin.trim())
                putNullable("p_new_device_hash", deviceIdHash())
            }
            Request.Builder()
                .url(rpcUrl("recover_profile_with_pin"))
                .supabaseHeaders(sess.accessToken)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw ->
            val obj = json.parseToJsonElement(raw).jsonObject
            val ok = obj["ok"]?.jsonPrimitive?.booleanOrNull == true
            if (!ok) {
                val err = obj["error"]?.jsonPrimitive?.contentOrNull ?: "UNKNOWN"
                val left = obj["attempts_left"]?.jsonPrimitive?.intOrNull
                throw RecoveryException(err, left)
            }
            val profileElem = obj["profile"] ?: error("Missing recovered profile")
            json.decodeFromJsonElement<SocialProfile>(profileElem)
        },
    )

    suspend fun updatePresence(
        status: String,
        songId: String?,
        songTitle: String?,
        songArtist: String?,
        songArtwork: String?,
        roomCode: String?,
        isPlaying: Boolean,
    ): Result<Unit> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject {
                put("status", status)
                put("is_playing", isPlaying)
                put("in_room", roomCode != null)
                put("last_seen_at", nowIsoUtc())
                putNullable("current_song_id", songId)
                putNullable("current_song_title", songTitle?.take(180))
                putNullable("current_song_artist", songArtist?.take(120))
                putNullable("current_song_artwork", songArtwork)
                // Keep room code private from public friend profiles; Knock-to-Join delivers code on host approval.
                putNullable("current_room_code", null)
            }
            Request.Builder()
                .url(restUrl("profiles", mapOf("id" to "eq.${sess.userId}")))
                .supabaseHeaders(sess.accessToken, "return=minimal")
                .patch(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { },
    )

    suspend fun searchUsersByUsername(query: String): Result<List<SocialProfile>> {
        val clean = SupabaseConfig.normalizeUsername(query)
        if (clean.isEmpty()) return Result.success(emptyList())
        return withAuthRequest(
            buildRequest = { sess ->
                Request.Builder()
                    .url(
                        restUrl(
                            "profiles",
                            mapOf(
                                "username" to "ilike.$clean*",
                                "id" to "neq.${sess.userId}",
                                "order" to "username.asc",
                                "limit" to "15",
                            )
                        )
                    )
                    .supabaseHeaders(sess.accessToken)
                    .get()
                    .build()
            },
            parse = { raw ->
                json.decodeFromString<List<SocialProfile>>(raw)
                    .filterNot { it.username.startsWith("old_") }
            },
        )
    }

    suspend fun getProfileByUsername(username: String): Result<SocialProfile?> {
        val clean = SupabaseConfig.normalizeUsername(username)
        if (!SupabaseConfig.isValidUsername(clean)) return Result.success(null)
        return withAuthRequest(
            buildRequest = { sess ->
                Request.Builder()
                    .url(restUrl("profiles", mapOf("username" to "eq.$clean", "limit" to "1")))
                    .supabaseHeaders(sess.accessToken)
                    .get()
                    .build()
            },
            parse = { raw -> json.decodeFromString<List<SocialProfile>>(raw).firstOrNull() },
        )
    }

    suspend fun fetchFriendships(): Result<List<FriendshipRow>> = withAuthRequest(
        buildRequest = { sess ->
            Request.Builder()
                .url(
                    restUrl(
                        "friendships",
                        mapOf(
                            "or" to "(user_low.eq.${sess.userId},user_high.eq.${sess.userId})",
                            "order" to "updated_at.desc",
                        )
                    )
                )
                .supabaseHeaders(sess.accessToken)
                .get()
                .build()
        },
        parse = { raw -> json.decodeFromString(raw) },
    )

    suspend fun fetchProfilesByIds(ids: List<String>): Result<List<SocialProfile>> {
        val distinct = ids.distinct().filter { it.isNotBlank() }
        if (distinct.isEmpty()) return Result.success(emptyList())
        return withAuthRequest(
            buildRequest = { sess ->
                Request.Builder()
                    .url(restUrl("profiles", mapOf("id" to "in.(${distinct.joinToString(",")})")))
                    .supabaseHeaders(sess.accessToken)
                    .get()
                    .build()
            },
            parse = { raw ->
                json.decodeFromString<List<SocialProfile>>(raw)
                    .filterNot { it.username.startsWith("old_") }
            },
        )
    }

    suspend fun sendFriendRequest(targetUserId: String): Result<FriendshipRow> = withAuthRequest(
        buildRequest = { sess ->
            val low = minOf(sess.userId, targetUserId)
            val high = maxOf(sess.userId, targetUserId)
            val payload = buildJsonObject {
                put("user_low", low)
                put("user_high", high)
                put("requester_id", sess.userId)
                put("status", "pending")
            }
            Request.Builder()
                .url(restUrl("friendships"))
                .supabaseHeaders(sess.accessToken, "return=representation")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw -> json.decodeFromString<List<FriendshipRow>>(raw).first() },
    )

    suspend fun acceptFriendRequest(friendshipId: Long): Result<FriendshipRow> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject { put("status", "accepted") }
            Request.Builder()
                .url(restUrl("friendships", mapOf("id" to "eq.$friendshipId")))
                .supabaseHeaders(sess.accessToken, "return=representation")
                .patch(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw -> json.decodeFromString<List<FriendshipRow>>(raw).first() },
    )

    suspend fun deleteFriendship(friendshipId: Long): Result<Unit> = withAuthRequest(
        buildRequest = { sess ->
            Request.Builder()
                .url(restUrl("friendships", mapOf("id" to "eq.$friendshipId")))
                .supabaseHeaders(sess.accessToken, "return=minimal")
                .delete()
                .build()
        },
        parse = { },
    )

    suspend fun requestToJoinRoom(hostId: String, requesterName: String): Result<RoomJoinRequestRow> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject {
                put("host_id", hostId)
                put("requester_id", sess.userId)
                put("requester_name", requesterName.trim().take(40).ifBlank { "Listener" })
                put("status", "pending")
                putNullable("room_code", null)
            }
            Request.Builder()
                .url(restUrl("room_join_requests", mapOf("on_conflict" to "host_id,requester_id")))
                .supabaseHeaders(sess.accessToken, "resolution=merge-duplicates,return=representation")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw -> json.decodeFromString<List<RoomJoinRequestRow>>(raw).first() },
    )

    suspend fun fetchRoomJoinRequests(): Result<List<RoomJoinRequestRow>> = withAuthRequest(
        buildRequest = { sess ->
            Request.Builder()
                .url(
                    restUrl(
                        "room_join_requests",
                        mapOf(
                            "or" to "(host_id.eq.${sess.userId},requester_id.eq.${sess.userId})",
                            "order" to "updated_at.desc",
                        )
                    )
                )
                .supabaseHeaders(sess.accessToken)
                .get()
                .build()
        },
        parse = { raw -> json.decodeFromString(raw) },
    )

    suspend fun respondRoomJoinRequest(
        requestId: Long,
        approve: Boolean,
        roomCode: String?,
    ): Result<RoomJoinRequestRow> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject {
                put("status", if (approve) "approved" else "rejected")
                putNullable("room_code", if (approve) roomCode else null)
            }
            Request.Builder()
                .url(restUrl("room_join_requests", mapOf("id" to "eq.$requestId")))
                .supabaseHeaders(sess.accessToken, "return=representation")
                .patch(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw -> json.decodeFromString<List<RoomJoinRequestRow>>(raw).first() },
    )

    suspend fun clearHostRoomJoinRequests(): Result<Unit> = withAuthRequest(
        buildRequest = { sess ->
            Request.Builder()
                .url(restUrl("room_join_requests", mapOf("host_id" to "eq.${sess.userId}")))
                .supabaseHeaders(sess.accessToken, "return=minimal")
                .delete()
                .build()
        },
        parse = { },
    )

    suspend fun fetchDirectMessages(friendId: String, limit: Int = 80): Result<List<DirectMessage>> = withAuthRequest(
        buildRequest = { sess ->
            Request.Builder()
                .url(
                    restUrl(
                        "direct_messages",
                        mapOf(
                            "or" to "(and(sender_id.eq.${sess.userId},receiver_id.eq.$friendId),and(sender_id.eq.$friendId,receiver_id.eq.${sess.userId}))",
                            "order" to "created_at.desc",
                            "limit" to limit.toString(),
                        )
                    )
                )
                .supabaseHeaders(sess.accessToken)
                .get()
                .build()
        },
        parse = { raw -> json.decodeFromString<List<DirectMessage>>(raw).asReversed() },
    )

    suspend fun fetchUnreadCounts(): Result<Map<String, Int>> = withAuthRequest(
        buildRequest = { sess ->
            Request.Builder()
                .url(
                    restUrl(
                        "direct_messages",
                        mapOf(
                            "receiver_id" to "eq.${sess.userId}",
                            "read_at" to "is.null",
                            "select" to "id,sender_id",
                        )
                    )
                )
                .supabaseHeaders(sess.accessToken)
                .get()
                .build()
        },
        parse = { raw ->
            json.decodeFromString<List<UnreadRow>>(raw).groupingBy { it.senderId }.eachCount()
        },
    )

    suspend fun fetchUnreadMessages(limit: Int = 20): Result<List<DirectMessage>> = withAuthRequest(
        buildRequest = { sess ->
            Request.Builder()
                .url(
                    restUrl(
                        "direct_messages",
                        mapOf(
                            "receiver_id" to "eq.${sess.userId}",
                            "read_at" to "is.null",
                            "order" to "created_at.desc",
                            "limit" to limit.toString(),
                        )
                    )
                )
                .supabaseHeaders(sess.accessToken)
                .get()
                .build()
        },
        parse = { raw -> json.decodeFromString<List<DirectMessage>>(raw).asReversed() },
    )

    suspend fun sendDirectMessage(
        receiverId: String,
        body: String,
        songId: String? = null,
        songTitle: String? = null,
        songArtist: String? = null,
        songArtwork: String? = null,
        roomCode: String? = null,
        imageUrl: String? = null,
        replyToId: Long? = null,
        replyPreview: String? = null,
        replySenderId: String? = null,
        isViewOnce: Boolean = false,
    ): Result<DirectMessage> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject {
                put("sender_id", sess.userId)
                put("receiver_id", receiverId)
                put("body", body.trim())
                if (!songId.isNullOrBlank()) put("song_id", songId)
                if (!songTitle.isNullOrBlank()) put("song_title", songTitle)
                if (!songArtist.isNullOrBlank()) put("song_artist", songArtist)
                if (!songArtwork.isNullOrBlank()) put("song_artwork", songArtwork)
                if (!roomCode.isNullOrBlank()) put("room_code", roomCode)
                if (!imageUrl.isNullOrBlank()) put("image_url", imageUrl)
                if (replyToId != null && replyToId > 0L) put("reply_to_id", replyToId)
                if (!replyPreview.isNullOrBlank()) put("reply_preview", replyPreview.trim().take(160))
                if (!replySenderId.isNullOrBlank()) put("reply_sender_id", replySenderId)
                if (isViewOnce) put("is_view_once", true)
            }
            Request.Builder()
                .url(restUrl("direct_messages"))
                .supabaseHeaders(sess.accessToken, "return=representation")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw -> json.decodeFromString<List<DirectMessage>>(raw).first() },
    )

    suspend fun markDirectMessageViewed(messageId: Long): Result<Unit> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject { put("viewed_at", nowIsoUtc()) }
            Request.Builder()
                .url(
                    restUrl(
                        "direct_messages",
                        mapOf(
                            "id" to "eq.$messageId",
                            "receiver_id" to "eq.${sess.userId}",
                            "viewed_at" to "is.null",
                        )
                    )
                )
                .supabaseHeaders(sess.accessToken, "return=minimal")
                .patch(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { },
    )

    suspend fun markConversationRead(friendId: String): Result<Unit> = withAuthRequest(
        buildRequest = { sess ->
            val now = nowIsoUtc()
            val payload = buildJsonObject {
                put("read_at", now)
                put("delivered_at", now)
            }
            Request.Builder()
                .url(
                    restUrl(
                        "direct_messages",
                        mapOf(
                            "sender_id" to "eq.$friendId",
                            "receiver_id" to "eq.${sess.userId}",
                            "read_at" to "is.null",
                        )
                    )
                )
                .supabaseHeaders(sess.accessToken, "return=minimal")
                .patch(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { },
    )

    suspend fun markMessagesDelivered(messageIds: List<Long>): Result<Unit> {
        val cleanIds = messageIds.filter { it > 0L }.distinct()
        if (cleanIds.isEmpty()) return Result.success(Unit)
        return withAuthRequest(
            buildRequest = { sess ->
                val payload = buildJsonObject { put("delivered_at", nowIsoUtc()) }
                Request.Builder()
                    .url(
                        restUrl(
                            "direct_messages",
                            mapOf(
                                "id" to "in.(${cleanIds.joinToString(",")})",
                                "receiver_id" to "eq.${sess.userId}",
                                "delivered_at" to "is.null",
                            )
                        )
                    )
                    .supabaseHeaders(sess.accessToken, "return=minimal")
                    .patch(payload.toString().toRequestBody(jsonMedia))
                    .build()
            },
            parse = { },
        )
    }

    suspend fun fetchRoomMessages(roomCode: String, limit: Int = 80): Result<List<RoomMessage>> = withAuthRequest(
        buildRequest = { sess ->
            Request.Builder()
                .url(
                    restUrl(
                        "room_messages",
                        mapOf(
                            "room_code" to "eq.$roomCode",
                            "order" to "created_at.desc",
                            "limit" to limit.toString(),
                        )
                    )
                )
                .supabaseHeaders(sess.accessToken)
                .get()
                .build()
        },
        parse = { raw -> json.decodeFromString<List<RoomMessage>>(raw).asReversed() },
    )

    suspend fun sendRoomMessage(
        roomCode: String,
        senderName: String,
        body: String,
        songId: String? = null,
        songTitle: String? = null,
    ): Result<RoomMessage> = withAuthRequest(
        buildRequest = { sess ->
            val payload = buildJsonObject {
                put("room_code", roomCode)
                put("sender_id", sess.userId)
                put("sender_name", senderName.trim().take(40).ifBlank { "Listener" })
                put("body", body.trim().take(1000))
                if (!songId.isNullOrBlank()) put("song_id", songId)
                if (!songTitle.isNullOrBlank()) put("song_title", songTitle)
            }
            Request.Builder()
                .url(restUrl("room_messages"))
                .supabaseHeaders(sess.accessToken, "return=representation")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
        },
        parse = { raw -> json.decodeFromString<List<RoomMessage>>(raw).first() },
    )

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullable(key: String, value: String?) {
        if (value == null) put(key, kotlinx.serialization.json.JsonNull)
        else put(key, JsonPrimitive(value))
    }

    private fun nowIsoUtc(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    companion object {
        private const val TAG = "SupabaseClient"
    }
}
