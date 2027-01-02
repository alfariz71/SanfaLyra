/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.social

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.TimeZone

object SupabaseConfig {
    const val URL = "https://rwiblzbazflmosdvtqbl.supabase.co"
    const val PUBLISHABLE_KEY = "sb_publishable_HUHUo8v080RjY-RwDOT7Iw_sbOqJ8D9"
    const val REALTIME_WSS =
        "wss://rwiblzbazflmosdvtqbl.supabase.co/realtime/v1/websocket?apikey=$PUBLISHABLE_KEY&vsn=1.0.0"

    /** Friend presence older than 2.5 minutes without a heartbeat is treated as offline. */
    const val PRESENCE_STALE_MS = 150_000L

    private val USERNAME_REGEX = Regex("^[a-z0-9_]{3,24}$")
    private val ISO_UTC_REGEX = Regex(
        """^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.(\d+))?(Z|[+-]\d{2}(?::?\d{2})?)?$"""
    )

    fun normalizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase()
            .replace(Regex("[^a-z0-9_]"), "")
            .take(24)

    fun isValidUsername(username: String): Boolean = USERNAME_REGEX.matches(username)

    /** Parses Postgres / ISO-8601 timestamps into UTC epoch milliseconds, or null if malformed. */
    fun parseIsoUtcMillis(raw: String?): Long? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = ISO_UTC_REGEX.matchEntire(text) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        val hour = match.groupValues[4].toIntOrNull() ?: return null
        val minute = match.groupValues[5].toIntOrNull() ?: return null
        val second = match.groupValues[6].toIntOrNull() ?: return null
        val fracRaw = match.groupValues[7]
        val millis = if (fracRaw.isEmpty()) 0 else fracRaw.take(3).padEnd(3, '0').toIntOrNull() ?: 0
        val zoneToken = match.groupValues[8]

        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            isLenient = false
            clear()
            set(year, month - 1, day, hour, minute, second)
            set(Calendar.MILLISECOND, millis)
        }
        val baseUtc = runCatching { cal.timeInMillis }.getOrNull() ?: return null
        val offsetMs = when {
            zoneToken.isEmpty() || zoneToken == "Z" -> 0L
            else -> {
                val sign = if (zoneToken[0] == '-') -1L else 1L
                val digits = zoneToken.substring(1).replace(":", "")
                val offH = digits.take(2).toIntOrNull() ?: return null
                val offM = if (digits.length >= 4) digits.substring(2, 4).toIntOrNull() ?: return null else 0
                sign * ((offH * 60L) + offM) * 60_000L
            }
        }
        return baseUtc - offsetMs
    }
}

@Serializable
data class ProfileFavoriteSong(
    val id: String,
    val title: String,
    val artist: String = "",
    val artwork: String? = null,
)

@Serializable
data class ProfileTopArtist(
    val name: String,
    val plays: Int = 0,
)

@Serializable
data class ProfileStatsSummary(
    @SerialName("total_hours") val totalHours: Int = 0,
    @SerialName("total_minutes") val totalMinutes: Int = 0,
    @SerialName("total_plays") val totalPlays: Int = 0,
)

@Serializable
data class DeviceRecoveryCandidate(
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class SocialProfile(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val bio: String = "",
    @SerialName("favorite_songs") val favoriteSongs: List<ProfileFavoriteSong> = emptyList(),
    @SerialName("top_artists") val topArtists: List<ProfileTopArtist> = emptyList(),
    @SerialName("stats_summary") val statsSummary: ProfileStatsSummary? = null,
    val status: String = "offline",
    @SerialName("current_song_id") val currentSongId: String? = null,
    @SerialName("current_song_title") val currentSongTitle: String? = null,
    @SerialName("current_song_artist") val currentSongArtist: String? = null,
    @SerialName("current_song_artwork") val currentSongArtwork: String? = null,
    @SerialName("current_room_code") val currentRoomCode: String? = null,
    @SerialName("in_room") val inRoom: Boolean = false,
    @SerialName("is_playing") val isPlaying: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
) {
    /** True only when the user isn't marked offline and sent a heartbeat recently. */
    fun isPresenceFresh(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (status == "offline") return false
        val seenMs = SupabaseConfig.parseIsoUtcMillis(lastSeenAt) ?: return false
        return (nowMs - seenMs) <= SupabaseConfig.PRESENCE_STALE_MS
    }

    fun effectiveStatus(nowMs: Long = System.currentTimeMillis()): String =
        if (!isPresenceFresh(nowMs)) "offline" else status

    fun effectiveIsPlaying(nowMs: Long = System.currentTimeMillis()): Boolean =
        isPresenceFresh(nowMs) && isPlaying

    fun effectiveShowTrack(nowMs: Long = System.currentTimeMillis()): Boolean =
        isPresenceFresh(nowMs) &&
            !currentSongId.isNullOrBlank() &&
            !currentSongTitle.isNullOrBlank()

    fun effectiveInRoom(nowMs: Long = System.currentTimeMillis()): Boolean =
        isPresenceFresh(nowMs) && inRoom
}

@Serializable
data class FriendshipRow(
    val id: Long = 0L,
    @SerialName("user_low") val userLow: String,
    @SerialName("user_high") val userHigh: String,
    @SerialName("requester_id") val requesterId: String,
    val status: String,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
) {
    fun otherUserId(myId: String): String = if (userLow == myId) userHigh else userLow
}

@Serializable
data class DirectMessage(
    val id: Long = 0L,
    @SerialName("sender_id") val senderId: String,
    @SerialName("receiver_id") val receiverId: String,
    val body: String = "",
    @SerialName("song_id") val songId: String? = null,
    @SerialName("song_title") val songTitle: String? = null,
    @SerialName("song_artist") val songArtist: String? = null,
    @SerialName("song_artwork") val songArtwork: String? = null,
    @SerialName("room_code") val roomCode: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("delivered_at") val deliveredAt: String? = null,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("reply_to_id") val replyToId: Long? = null,
    @SerialName("reply_preview") val replyPreview: String? = null,
    @SerialName("reply_sender_id") val replySenderId: String? = null,
    @SerialName("is_view_once") val isViewOnce: Boolean = false,
    @SerialName("viewed_at") val viewedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class RoomMessage(
    val id: Long = 0L,
    @SerialName("room_code") val roomCode: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("sender_name") val senderName: String,
    val body: String = "",
    @SerialName("song_id") val songId: String? = null,
    @SerialName("song_title") val songTitle: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class FriendEntry(
    val friendship: FriendshipRow,
    val profile: SocialProfile,
    val unreadCount: Int = 0,
)

@Serializable
data class RoomJoinRequestRow(
    val id: Long = 0L,
    @SerialName("host_id") val hostId: String,
    @SerialName("requester_id") val requesterId: String,
    @SerialName("requester_name") val requesterName: String = "",
    val status: String = "pending",
    @SerialName("room_code") val roomCode: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

data class RoomSyncPacket(
    val roomTag: String,
    val senderPubkey: String,
    val sealedPayload: String,
)
