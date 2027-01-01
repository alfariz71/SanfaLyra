/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialPresenceTest {

    @Test
    fun `parseIsoUtcMillis handles Z, Postgres offsets, space separator, and invalid inputs`() {
        val utcMillis = SupabaseConfig.parseIsoUtcMillis("2027-01-01T12:00:00.250Z")
        assertNotNull(utcMillis)
        assertEquals(utcMillis, SupabaseConfig.parseIsoUtcMillis("2027-01-01 12:00:00.250+00"))
        assertEquals(utcMillis, SupabaseConfig.parseIsoUtcMillis("2027-01-01T12:00:00.250+00:00"))
        assertEquals(utcMillis, SupabaseConfig.parseIsoUtcMillis("2027-01-01T19:00:00.250123+07:00"))

        assertNull(SupabaseConfig.parseIsoUtcMillis(null))
        assertNull(SupabaseConfig.parseIsoUtcMillis("   "))
        assertNull(SupabaseConfig.parseIsoUtcMillis("not-a-timestamp"))
    }

    @Test
    fun `stale heartbeat flips listening profile cleanly to offline with no vinyl`() {
        val seenAt = "2027-01-01T12:00:00.000Z"
        val seenMs = SupabaseConfig.parseIsoUtcMillis(seenAt)!!
        val profile = SocialProfile(
            id = "u1",
            username = "note_123",
            displayName = "note9",
            status = "listening",
            currentSongId = "song1",
            currentSongTitle = "Yang Telah Merelakanmu",
            currentSongArtist = "Seventeen",
            isPlaying = true,
            inRoom = true,
            lastSeenAt = seenAt,
        )

        val stillFreshNow = seenMs + 90_000L
        assertEquals("listening", profile.effectiveStatus(stillFreshNow))
        assertTrue(profile.effectiveShowTrack(stillFreshNow))
        assertTrue(profile.effectiveIsPlaying(stillFreshNow))
        assertTrue(profile.effectiveInRoom(stillFreshNow))

        val staleNow = seenMs + SupabaseConfig.PRESENCE_STALE_MS + 1_000L
        assertEquals("offline", profile.effectiveStatus(staleNow))
        assertFalse(profile.effectiveShowTrack(staleNow))
        assertFalse(profile.effectiveIsPlaying(staleNow))
        assertFalse(profile.effectiveInRoom(staleNow))
    }

    @Test
    fun `paused fresh user shows stationary vinyl while explicit offline hides vinyl`() {
        val seenAt = "2027-01-01T12:00:00.000Z"
        val seenMs = SupabaseConfig.parseIsoUtcMillis(seenAt)!!
        val nowMs = seenMs + 10_000L

        val paused = SocialProfile(
            id = "u2",
            username = "fadilpc",
            displayName = "fadilll",
            status = "online",
            currentSongId = "song2",
            currentSongTitle = "Separuh Aku",
            currentSongArtist = "Noah",
            isPlaying = false,
            lastSeenAt = seenAt,
        )
        assertEquals("online", paused.effectiveStatus(nowMs))
        assertTrue(paused.effectiveShowTrack(nowMs))
        assertFalse(paused.effectiveIsPlaying(nowMs))

        val explicitOffline = paused.copy(status = "offline")
        assertEquals("offline", explicitOffline.effectiveStatus(nowMs))
        assertFalse(explicitOffline.effectiveShowTrack(nowMs))
        assertFalse(explicitOffline.effectiveIsPlaying(nowMs))
    }
}
