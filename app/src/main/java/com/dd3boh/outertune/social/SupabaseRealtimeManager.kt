/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.social

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicInteger

class SupabaseRealtimeManager(private val client: SupabaseClient) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refSeq = AtomicInteger(1)

    private var socket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var started = false
    private var connected = false
    private var currentAccessToken: String? = null

    private var activeRoomTag: String? = null
    private var activeRoomPretty: String? = null

    @Volatile
    var onSocialJoined: (() -> Unit)? = null

    val isConnected: Boolean
        get() = connected

    data class DbChange<T>(val type: String, val record: T?, val oldRecord: JsonObject?)

    private val _profileChanges = MutableSharedFlow<DbChange<SocialProfile>>(extraBufferCapacity = 64)
    val profileChanges: SharedFlow<DbChange<SocialProfile>> = _profileChanges.asSharedFlow()

    private val _friendshipChanges = MutableSharedFlow<DbChange<FriendshipRow>>(extraBufferCapacity = 32)
    val friendshipChanges: SharedFlow<DbChange<FriendshipRow>> = _friendshipChanges.asSharedFlow()

    private val _directMessageInserts = MutableSharedFlow<DirectMessage>(extraBufferCapacity = 64)
    val directMessageInserts: SharedFlow<DirectMessage> = _directMessageInserts.asSharedFlow()

    private val _directMessageUpdates = MutableSharedFlow<DirectMessage>(extraBufferCapacity = 32)
    val directMessageUpdates: SharedFlow<DirectMessage> = _directMessageUpdates.asSharedFlow()

    private val _roomMessageInserts = MutableSharedFlow<RoomMessage>(extraBufferCapacity = 64)
    val roomMessageInserts: SharedFlow<RoomMessage> = _roomMessageInserts.asSharedFlow()

    private val _roomSyncPackets = MutableSharedFlow<RoomSyncPacket>(extraBufferCapacity = 128)
    val roomSyncPackets: SharedFlow<RoomSyncPacket> = _roomSyncPackets.asSharedFlow()

    private val _roomJoinRequestChanges = MutableSharedFlow<DbChange<RoomJoinRequestRow>>(extraBufferCapacity = 32)
    val roomJoinRequestChanges: SharedFlow<DbChange<RoomJoinRequestRow>> = _roomJoinRequestChanges.asSharedFlow()

    fun start() {
        if (started) return
        started = true
        connect()
    }

    fun stop() {
        started = false
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        socket?.close(1000, "Stopped")
        socket = null
        connected = false
    }

    fun ensureConnected() {
        if (!started) {
            start()
        } else if (!connected) {
            connect()
        }
    }

    fun joinRoom(roomTag: String, roomPretty: String) {
        if (activeRoomTag == roomTag && activeRoomPretty == roomPretty) return
        leaveRoom()
        activeRoomTag = roomTag
        activeRoomPretty = roomPretty
        if (!started) start()
        if (connected) {
            scope.launch { sendRoomJoin(roomTag, roomPretty) }
        }
    }

    fun leaveRoom() {
        val oldTag = activeRoomTag ?: return
        activeRoomTag = null
        activeRoomPretty = null
        if (connected) {
            sendJson(
                buildJsonObject {
                    put("topic", roomTopic(oldTag))
                    put("event", "phx_leave")
                    put("payload", buildJsonObject { })
                    put("ref", nextRef())
                }
            )
        }
    }

    fun sendRoomSync(roomTag: String, senderPubkey: String, sealedPayload: String): Boolean {
        val ws = socket ?: return false
        if (!connected || activeRoomTag != roomTag) return false
        val msg = buildJsonObject {
            put("topic", roomTopic(roomTag))
            put("event", "broadcast")
            put("payload", buildJsonObject {
                put("type", "broadcast")
                put("event", "sync")
                put("payload", buildJsonObject {
                    put("k", senderPubkey)
                    put("c", sealedPayload)
                })
            })
            put("ref", nextRef())
        }
        return ws.send(msg.toString())
    }

    fun pushUpdatedToken(token: String) {
        currentAccessToken = token
        if (!connected) return
        listOfNotNull(SOCIAL_TOPIC, activeRoomTag?.let(::roomTopic)).forEach { topic ->
            sendJson(
                buildJsonObject {
                    put("topic", topic)
                    put("event", "access_token")
                    put("payload", buildJsonObject { put("access_token", token) })
                    put("ref", nextRef())
                }
            )
        }
    }

    private fun connect() {
        reconnectJob?.cancel()
        scope.launch {
            val session = client.ensureSession().getOrNull() ?: run {
                scheduleReconnect(5_000L)
                return@launch
            }
            currentAccessToken = session.accessToken
            socket?.cancel()
            val req = Request.Builder().url(SupabaseConfig.REALTIME_WSS).build()
            socket = client.http.newWebSocket(req, listener)
        }
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            connected = true
            startHeartbeat()
            scope.launch {
                val token = client.ensureSession().getOrNull()?.accessToken ?: currentAccessToken
                if (!token.isNullOrBlank()) {
                    currentAccessToken = token
                    sendSocialJoin(token)
                    val tag = activeRoomTag
                    val pretty = activeRoomPretty
                    if (tag != null && pretty != null) sendRoomJoin(tag, pretty)
                }
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            handleFrame(text)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            connected = false
            heartbeatJob?.cancel()
            if (started) scheduleReconnect(3_000L)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            connected = false
            heartbeatJob?.cancel()
            Log.w(TAG, "Realtime socket failure: ${t.message}")
            if (started) scheduleReconnect(4_000L)
        }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && connected) {
                delay(25_000L)
                sendJson(
                    buildJsonObject {
                        put("topic", "phoenix")
                        put("event", "heartbeat")
                        put("payload", buildJsonObject { })
                        put("ref", nextRef())
                    }
                )
            }
        }
    }

    private fun scheduleReconnect(delayMs: Long) {
        if (!started) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (started && !connected) connect()
        }
    }

    private fun sendSocialJoin(token: String) {
        sendJson(
            buildJsonObject {
                put("topic", SOCIAL_TOPIC)
                put("event", "phx_join")
                put("payload", buildJsonObject {
                    put("access_token", token)
                    put("config", buildJsonObject {
                        put("broadcast", buildJsonObject { put("self", false) })
                        put("presence", buildJsonObject { put("key", "") })
                        put("postgres_changes", buildJsonArray {
                            add(pgChange("*", "profiles"))
                            add(pgChange("*", "friendships"))
                            add(pgChange("*", "direct_messages"))
                            add(pgChange("*", "room_join_requests"))
                        })
                    })
                })
                put("ref", nextRef())
            }
        )
    }

    private suspend fun sendRoomJoin(roomTag: String, roomPretty: String) {
        val token = currentAccessToken ?: client.ensureSession().getOrNull()?.accessToken ?: return
        sendJson(
            buildJsonObject {
                put("topic", roomTopic(roomTag))
                put("event", "phx_join")
                put("payload", buildJsonObject {
                    put("access_token", token)
                    put("config", buildJsonObject {
                        put("broadcast", buildJsonObject { put("self", false) })
                        put("presence", buildJsonObject { put("key", "") })
                        put("postgres_changes", buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("event", "INSERT")
                                    put("schema", "public")
                                    put("table", "room_messages")
                                    put("filter", "room_code=eq.$roomPretty")
                                }
                            )
                        })
                    })
                })
                put("ref", nextRef())
            }
        )
    }

    private fun pgChange(event: String, table: String) = buildJsonObject {
        put("event", event)
        put("schema", "public")
        put("table", table)
    }

    private fun handleFrame(raw: String) {
        val root = runCatching { client.json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return
        val topic = root["topic"]?.jsonPrimitive?.contentOrNull ?: return
        val event = root["event"]?.jsonPrimitive?.contentOrNull ?: return
        val payload = root["payload"] as? JsonObject ?: return

        when (event) {
            "phx_reply" -> {
                if (topic == SOCIAL_TOPIC &&
                    payload["status"]?.jsonPrimitive?.contentOrNull == "ok"
                ) {
                    onSocialJoined?.invoke()
                }
            }
            "postgres_changes" -> handlePostgresChange(payload)
            "broadcast" -> handleBroadcast(topic, payload)
        }
    }

    private fun handlePostgresChange(payload: JsonObject) {
        val data = payload["data"] as? JsonObject ?: return
        val table = data["table"]?.jsonPrimitive?.contentOrNull ?: return
        val type = data["type"]?.jsonPrimitive?.contentOrNull ?: return
        val record = data["record"] as? JsonObject
        val oldRecord = data["old_record"] as? JsonObject

        when (table) {
            "profiles" -> {
                val parsed = record?.let { decode<SocialProfile>(it) }
                _profileChanges.tryEmit(DbChange(type, parsed, oldRecord))
            }
            "friendships" -> {
                val parsed = record?.let { decode<FriendshipRow>(it) }
                _friendshipChanges.tryEmit(DbChange(type, parsed, oldRecord))
            }
            "direct_messages" -> {
                val parsed = record?.let { decode<DirectMessage>(it) } ?: return
                if (type == "INSERT") _directMessageInserts.tryEmit(parsed)
                else if (type == "UPDATE") _directMessageUpdates.tryEmit(parsed)
            }
            "room_messages" -> {
                if (type == "INSERT") {
                    val parsed = record?.let { decode<RoomMessage>(it) } ?: return
                    _roomMessageInserts.tryEmit(parsed)
                }
            }
            "room_join_requests" -> {
                val parsed = record?.let { decode<RoomJoinRequestRow>(it) }
                _roomJoinRequestChanges.tryEmit(DbChange(type, parsed, oldRecord))
            }
        }
    }

    private fun handleBroadcast(topic: String, payload: JsonObject) {
        if (!topic.startsWith(ROOM_TOPIC_PREFIX)) return
        val evName = payload["event"]?.jsonPrimitive?.contentOrNull ?: return
        if (evName != "sync") return
        val inner = payload["payload"] as? JsonObject ?: return
        val k = inner["k"]?.jsonPrimitive?.contentOrNull ?: return
        val c = inner["c"]?.jsonPrimitive?.contentOrNull ?: return
        _roomSyncPackets.tryEmit(RoomSyncPacket(topic.removePrefix(ROOM_TOPIC_PREFIX), k, c))
    }

    private inline fun <reified T> decode(obj: JsonElement): T? =
        runCatching { client.json.decodeFromJsonElement<T>(kotlinx.serialization.serializer(), obj) }.getOrNull()

    private fun sendJson(obj: JsonObject) {
        socket?.send(obj.toString())
    }

    private fun roomTopic(tag: String) = "$ROOM_TOPIC_PREFIX$tag"
    private fun nextRef(): String = refSeq.getAndIncrement().toString()

    companion object {
        private const val TAG = "SupabaseRealtime"
        private const val SOCIAL_TOPIC = "realtime:social-user"
        private const val ROOM_TOPIC_PREFIX = "realtime:room:"
    }
}
