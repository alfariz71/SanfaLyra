/*
 * Copyright (C) 2026 SanfaLyra
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.utils

import com.dd3boh.outertune.models.MediaMetadata
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File

/**
 * Lightweight local history of regular non-music YouTube videos watched by the user,
 * used to personalize the Home "YouTube" chip without requiring a Room schema migration.
 */
object WatchedYouTubeHistory {
    private const val FILE_NAME = "watched_youtube_history.json"
    private const val MAX_ENTRIES = 15
    private val lock = Any()

    data class Entry(
        val id: String,
        val title: String,
        val channel: String,
    )

    fun record(filesDir: File, media: MediaMetadata) {
        if (!media.isYouTubeVideo || media.id.isBlank()) return
        val channel = media.artists.firstOrNull()?.name?.trim().orEmpty()
        val entry = Entry(id = media.id, title = media.title.trim(), channel = channel)
        synchronized(lock) {
            val current = readUnlocked(filesDir).filterNot { it.id == entry.id }
            val updated = (listOf(entry) + current).take(MAX_ENTRIES)
            writeUnlocked(filesDir, updated)
        }
    }

    fun read(filesDir: File): List<Entry> = synchronized(lock) {
        readUnlocked(filesDir)
    }

    private fun readUnlocked(filesDir: File): List<Entry> = runCatching {
        val file = File(filesDir, FILE_NAME)
        if (!file.isFile) return emptyList()
        val arr = Json.parseToJsonElement(file.readText()).jsonArray
        arr.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val channel = obj["channel"]?.jsonPrimitive?.contentOrNull.orEmpty()
            Entry(id = id, title = title, channel = channel)
        }
    }.getOrDefault(emptyList())

    private fun writeUnlocked(filesDir: File, entries: List<Entry>) {
        runCatching {
            val arr = buildJsonArray {
                entries.forEach { e ->
                    add(
                        buildJsonObject {
                            put("id", e.id)
                            put("title", e.title)
                            put("channel", e.channel)
                        }
                    )
                }
            }
            val tmp = File(filesDir, "$FILE_NAME.tmp")
            tmp.writeText(arr.toString())
            val dest = File(filesDir, FILE_NAME)
            if (!tmp.renameTo(dest)) {
                dest.writeText(arr.toString())
                tmp.delete()
            }
        }
    }
}
