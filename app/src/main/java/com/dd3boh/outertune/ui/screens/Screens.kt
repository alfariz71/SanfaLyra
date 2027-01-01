/*
 * Copyright (C) 2024 z-huang/InnerTune
 * Copyright (C) 2025 OuterTune Project
 *
 * SPDX-License-Identifier: GPL-3.0
 *
 * For any other attributions, refer to the git commit history
 */

package com.dd3boh.outertune.ui.screens

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import com.dd3boh.outertune.R

@Immutable
sealed class Screens(
    @StringRes val titleId: Int,
    val icon: ImageVector,
    val route: String,
) {
    data object Home : Screens(R.string.home, Icons.Rounded.Home, "home")
    data object Friends : Screens(R.string.social_friends_title, Icons.Rounded.Forum, "friends")
    data object Songs : Screens(R.string.tab_local, Icons.Rounded.MusicNote, "songs")
    data object Artists : Screens(R.string.artists, Icons.Rounded.Person, "artists")
    data object Albums : Screens(R.string.albums, Icons.Rounded.Album, "albums")
    data object Playlists : Screens(R.string.playlists, Icons.AutoMirrored.Rounded.QueueMusic, "playlists")
    data object Library : Screens(R.string.library, Icons.Rounded.LibraryMusic, "library")

    enum class LibraryFilter {
        ALL, ALBUMS, ARTISTS, PLAYLISTS, SONGS, CACHED
    }

    companion object {
        /*
        Screens
         */

        /**
         * H: Home
         * N: Friends
         * S: Local (Songs)
         * A: Artists
         * B: Albums
         * L: Playlists
         * M: Library
         *
         * Not/won't implement
         * F: Folders (removed)
         * P: Player
         * Q: Queue
         * E: Search
         */
        val screenPairs = listOf(
            Home to 'H',
            Friends to 'N',
            Songs to 'S',
            Artists to 'A',
            Albums to 'B',
            Playlists to 'L',
            Library to 'M'
        )

        fun getAllScreens() = screenPairs.map { it.first }

        fun getScreens(screens: String): List<Screens> {
            val charToScreenMap = screenPairs.associate { (screen, char) -> char to screen }

            return screens
                .mapNotNull { char -> charToScreenMap[char] }
                .distinct()
                .ifEmpty { listOf(Home) }
        }

        fun encodeScreens(list: List<Screens>): String {
            val charToScreenMap = screenPairs.associate { (screen, char) -> char to screen }

            return list.distinct().joinToString("") { screen ->
                charToScreenMap.entries.first { it.value == screen }.key.toString()
            }
        }

        /** Migrates legacy tab strings (e.g. `"HSFM"` with removed Folders `'F'`) to the Friends/Local layout. */
        fun normalizeEnabledTabs(raw: String): String {
            if (raw == "HSFM") return "HNSM"
            if (!raw.contains('F')) return raw
            var addedFriends = raw.contains('N')
            val out = buildString {
                raw.forEach { ch ->
                    when (ch) {
                        'F' -> if (!addedFriends) {
                            append('N')
                            addedFriends = true
                        }
                        else -> if (screenPairs.any { it.second == ch }) append(ch)
                    }
                }
            }.let { s ->
                val seen = LinkedHashSet<Char>()
                s.filter { seen.add(it) }
            }
            return if ('H' in out) out else "H$out"
        }

        /*
        Filters
         */

        /**
         * A: Albums
         * R: Artists
         * P: Playlists
         * S: Songs
         * L: All
         */
        val filterPairs = listOf(
            LibraryFilter.ALBUMS to 'A',
            LibraryFilter.ARTISTS to 'R',
            LibraryFilter.PLAYLISTS to 'P',
            LibraryFilter.SONGS to 'S',
            // 'C' for cached: the Offline chip, on by default since 9 Dec 2026 (DEFAULT_ENABLED_FILTERS).
            LibraryFilter.CACHED to 'C',
            LibraryFilter.ALL to 'L'
        )

        fun getAllFilters() = filterPairs.map { it.first }

        fun getFilters(filters: String): List<LibraryFilter> {
            val charToFilterMap = filterPairs.associate { (screen, char) -> char to screen }

            return filters.toCharArray().map { char -> charToFilterMap[char] ?: LibraryFilter.ALL }
        }

        fun encodeFilters(list: List<LibraryFilter>): String {
            val charToFilterMap = filterPairs.associate { (screen, char) -> char to screen }

            return list.distinct().joinToString("") { filter ->
                charToFilterMap.entries.first { it.value == filter }.key.toString()
            }
        }
    }
}
