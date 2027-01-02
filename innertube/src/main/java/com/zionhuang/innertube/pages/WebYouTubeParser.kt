package com.zionhuang.innertube.pages

import com.zionhuang.innertube.models.Artist
import com.zionhuang.innertube.models.ArtistItem
import com.zionhuang.innertube.models.BrowseEndpoint
import com.zionhuang.innertube.models.PlaylistItem
import com.zionhuang.innertube.models.SongItem
import com.zionhuang.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.zionhuang.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_PODCAST_EPISODE
import com.zionhuang.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_UGC
import com.zionhuang.innertube.models.YTItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal object WebYouTubeParser {

    const val WEB_PREFIX = "WEB:"
    const val WEB_PODCAST_PREFIX = "WEB_POD:"
    const val WEB_CHANNEL_PREFIX = "WEB_CHANNEL:"
    const val WEB_VIDEOS_PARAMS = "EgZ2aWRlb3PyBgQKAjoA"

    data class WebChannelTab(
        val title: String,
        val params: String?,
        val selected: Boolean,
        val items: List<YTItem>,
        val continuation: String?,
    )

    data class ParsedChannelData(
        val channelId: String,
        val title: String,
        val thumbnail: String?,
        val subscriberCount: String?,
        val description: String?,
        val tabs: List<WebChannelTab>,
    )

    fun parseDurationSeconds(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val upper = text.uppercase()
        if ("LIVE" in upper || "SHORTS" in upper || "UPCOMING" in upper || "TAYANG" in upper) {
            return null
        }
        // Indonesian locale (hl=id) renders durations with dots (e.g., 57.48 or 1.02.30),
        // while English uses colons (57:48 or 1:02:30).
        val clean = text.replace(" ", "")
        if (!clean.matches(Regex("""^\d+([:.]\d{1,2}){1,2}$"""))) return null
        val parts = clean.split(':', '.').mapNotNull { it.toIntOrNull() }
        if (parts.size < 2 || parts.size > 3) return null
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    fun normalizeThumbnailUrl(raw: String?): String? {
        val url = raw?.trim().orEmpty()
        if (url.isEmpty()) return null
        return when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http://") -> "https://" + url.removePrefix("http://")
            else -> url
        }
    }

    fun parseSearchResponse(root: JsonObject, asPodcast: Boolean = false): SearchResult {
        val items = mutableListOf<YTItem>()
        var continuation: String? = null

        val primarySections = root["contents"]?.asObj()
            ?.get("twoColumnSearchResultsRenderer")?.asObj()
            ?.get("primaryContents")?.asObj()
            ?.get("sectionListRenderer")?.asObj()
            ?.get("contents")?.asArr()

        if (primarySections != null) {
            for (secEl in primarySections) {
                val secObj = secEl.asObj() ?: continue
                val itemContents = secObj["itemSectionRenderer"]?.asObj()?.get("contents")?.asArr()
                if (itemContents != null) {
                    for (entryEl in itemContents) {
                        val entry = entryEl.asObj() ?: continue
                        parseSearchEntry(entry, asPodcast)?.let { items += it }
                    }
                }
                val contToken = extractContinuationCommandToken(secObj)
                if (contToken != null) continuation = contToken
            }
        } else {
            // Continuation response for WEB /search
            val actions = root["onResponseReceivedCommands"]?.asArr()
                ?: root["onResponseReceivedActions"]?.asArr()
                ?: JsonArray(emptyList())
            for (actionEl in actions) {
                val contItems = actionEl.asObj()
                    ?.get("appendContinuationItemsAction")?.asObj()
                    ?.get("continuationItems")?.asArr()
                    ?: continue
                for (contEntryEl in contItems) {
                    val contEntry = contEntryEl.asObj() ?: continue
                    val nested = contEntry["itemSectionRenderer"]?.asObj()?.get("contents")?.asArr()
                    if (nested != null) {
                        for (nEl in nested) {
                            nEl.asObj()?.let { parseSearchEntry(it, asPodcast)?.let { parsed -> items += parsed } }
                        }
                    } else {
                        parseSearchEntry(contEntry, asPodcast)?.let { items += it }
                    }
                    extractContinuationCommandToken(contEntry)?.let { continuation = it }
                }
            }
        }

        return SearchResult(
            items = items.distinctBy { it.id }.let { list ->
                if (asPodcast) list.filter(::isLikelyPodcastItem) else list
            },
            continuation = continuation?.let { "$WEB_PREFIX$it" },
        )
    }

    private val podcastKeywords = listOf(
        "podcast", "episode", "eps", "ep.", "ep ", "storytelling",
        "cerita", "horor", "horror", "talkshow", "talk show", "obrolan",
        "diskusi", "interview", "wawancara", "bintang tamu", "curhat",
    )

    private val musicNoisePatterns = listOf(
        "official music video", "official lyric video", "official audio",
        "official video", "lyric video", "lyrics video", "video lirik",
        "lirik lagu", "(lyrics)", "[lyrics]", "(lirik)", "[lirik]",
        "(mv)", "[mv]", "m/v", "karaoke", "instrumental",
    )

    fun isMusicTrackNoise(item: SongItem): Boolean {
        if (item.musicVideoType == MUSIC_VIDEO_TYPE_ATV || item.album != null) return true
        val artistNames = item.artists.joinToString(" ") { it.name }
        if (item.artists.any { it.name.trim().endsWith("- Topic", ignoreCase = true) }) return true
        val combined = "${item.title} $artistNames".lowercase()
        return musicNoisePatterns.any { it in combined }
    }

    private fun isLikelyPodcastItem(item: YTItem): Boolean = when (item) {
        is ArtistItem -> true
        is PlaylistItem -> true
        is SongItem -> {
            if (isMusicTrackNoise(item)) {
                false
            } else {
                val dur = item.duration ?: 0
                val combined = "${item.title} ${item.artists.joinToString(" ") { it.name }}".lowercase()
                dur >= 600 || (dur >= 180 && podcastKeywords.any { it in combined })
            }
        }
        else -> false
    }

    private fun parseSearchEntry(entry: JsonObject, asPodcast: Boolean): YTItem? {
        entry["videoRenderer"]?.asObj()?.let { return parseVideoRenderer(it, asPodcast) }
        entry["channelRenderer"]?.asObj()?.let { return parseChannelRenderer(it) }
        entry["playlistRenderer"]?.asObj()?.let { if (!asPodcast) return parsePlaylistRenderer(it) else return null }
        entry["lockupViewModel"]?.asObj()?.let { lockup ->
            val contentType = lockup["contentType"]?.str().orEmpty()
            if (asPodcast && contentType == "LOCKUP_CONTENT_TYPE_PLAYLIST") {
                val metaTitle = lockup["metadata"]?.asObj()
                    ?.get("lockupMetadataViewModel")?.asObj()
                    ?.get("title")?.asObj()?.get("content")?.str().orEmpty().lowercase()
                if (podcastKeywords.none { it in metaTitle }) return null
            }
            return parseLockupViewModel(lockup, forcePodcast = asPodcast)
        }
        return null
    }

    fun parseVideoRenderer(
        v: JsonObject,
        asPodcast: Boolean = false,
        fallbackChannelName: String? = null,
        fallbackChannelId: String? = null,
    ): SongItem? {
        val videoId = v["videoId"]?.str()?.takeIf { it.isNotBlank() } ?: return null
        val title = readText(v["title"])?.takeIf { it.isNotBlank() } ?: return null

        // Skip live broadcasts / upcoming premieres that cannot play as static media
        val badgesText = v["badges"]?.asArr().orEmpty()
            .mapNotNull { it.asObj()?.get("metadataBadgeRenderer")?.asObj()?.get("label")?.str() }
            .joinToString(" ").uppercase()
        val lengthText = readText(v["lengthText"])
        val publishedTime = readText(v["publishedTimeText"])?.trim()?.takeIf { it.isNotEmpty() }
        val duration = parseDurationSeconds(lengthText)
        if (duration == null && ("LIVE" in badgesText || "UPCOMING" in badgesText || lengthText.isNullOrBlank())) {
            val overlays = v["thumbnailOverlays"]?.asArr().orEmpty()
                .mapNotNull { it.asObj()?.get("thumbnailOverlayTimeStatusRenderer")?.asObj()?.get("text")?.let(::readText) }
                .firstOrNull()
            val overlayDuration = parseDurationSeconds(overlays)
            if (overlayDuration == null) return null
            return buildSongItem(
                videoId = videoId,
                title = title,
                duration = overlayDuration,
                ownerObj = v["ownerText"] ?: v["longBylineText"] ?: v["shortBylineText"],
                thumbnailObj = v["thumbnail"],
                asPodcast = asPodcast || overlayDuration >= 900,
                fallbackChannelName = fallbackChannelName,
                fallbackChannelId = fallbackChannelId,
                publishedTime = publishedTime,
            )
        }

        return buildSongItem(
            videoId = videoId,
            title = title,
            duration = duration,
            ownerObj = v["ownerText"] ?: v["longBylineText"] ?: v["shortBylineText"],
            thumbnailObj = v["thumbnail"],
            asPodcast = asPodcast || (duration != null && duration >= 900),
            fallbackChannelName = fallbackChannelName,
            fallbackChannelId = fallbackChannelId,
            publishedTime = publishedTime,
        )
    }

    private fun buildSongItem(
        videoId: String,
        title: String,
        duration: Int?,
        ownerObj: JsonElement?,
        thumbnailObj: JsonElement?,
        asPodcast: Boolean,
        fallbackChannelName: String?,
        fallbackChannelId: String?,
        publishedTime: String? = null,
    ): SongItem? {
        val runs = ownerObj?.asObj()?.get("runs")?.asArr()
        val firstRun = runs?.firstOrNull()?.asObj()
        val ownerName = firstRun?.get("text")?.str()?.trim()?.takeIf { it.isNotEmpty() }
            ?: readText(ownerObj)?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallbackChannelName
            ?: "YouTube"
        val ownerId = firstRun?.get("navigationEndpoint")?.asObj()
            ?.get("browseEndpoint")?.asObj()
            ?.get("browseId")?.str()
            ?: fallbackChannelId

        val thumb = extractBestThumbnail(thumbnailObj) ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        return SongItem(
            id = videoId,
            title = title,
            artists = listOf(Artist(name = ownerName, id = ownerId)),
            album = null,
            duration = duration,
            thumbnail = thumb,
            musicVideoType = if (asPodcast) MUSIC_VIDEO_TYPE_PODCAST_EPISODE else MUSIC_VIDEO_TYPE_UGC,
            publishedTime = publishedTime,
        )
    }

    fun parseChannelRenderer(c: JsonObject): ArtistItem? {
        val channelId = c["channelId"]?.str()?.takeIf { it.isNotBlank() } ?: return null
        val title = readText(c["title"])?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val thumb = extractBestThumbnail(c["thumbnail"])
        return ArtistItem(
            id = channelId,
            title = title,
            thumbnail = thumb,
            channelId = channelId,
            playEndpoint = null,
            shuffleEndpoint = null,
            radioEndpoint = null,
        )
    }

    fun parsePlaylistRenderer(p: JsonObject): PlaylistItem? {
        val playlistId = p["playlistId"]?.str()?.takeIf { it.isNotBlank() } ?: return null
        val title = readText(p["title"])?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val ownerRun = p["longBylineText"]?.asObj()?.get("runs")?.asArr()?.firstOrNull()?.asObj()
            ?: p["shortBylineText"]?.asObj()?.get("runs")?.asArr()?.firstOrNull()?.asObj()
        val ownerName = ownerRun?.get("text")?.str()?.trim()
        val ownerId = ownerRun?.get("navigationEndpoint")?.asObj()?.get("browseEndpoint")?.asObj()?.get("browseId")?.str()
        val countText = readText(p["videoCountText"]) ?: p["videoCount"]?.str()?.let { "$it videos" }
        val thumb = extractBestThumbnail(p["thumbnails"]?.asArr()?.firstOrNull() ?: p["thumbnail"])
        return PlaylistItem(
            id = playlistId,
            title = title,
            author = ownerName?.let { Artist(name = it, id = ownerId) },
            songCountText = countText,
            thumbnail = thumb,
            playEndpoint = null,
            shuffleEndpoint = null,
            radioEndpoint = null,
        )
    }

    fun parseLockupViewModel(
        lockup: JsonObject,
        fallbackChannelName: String? = null,
        fallbackChannelId: String? = null,
        forcePodcast: Boolean = false,
    ): YTItem? {
        val contentId = lockup["contentId"]?.str()?.takeIf { it.isNotBlank() } ?: return null
        val contentType = lockup["contentType"]?.str().orEmpty()
        val metaVm = lockup["metadata"]?.asObj()?.get("lockupMetadataViewModel")?.asObj() ?: return null
        val title = metaVm["title"]?.asObj()?.get("content")?.str()?.trim()?.takeIf { it.isNotEmpty() } ?: return null

        val metaRows = metaVm["metadata"]?.asObj()
            ?.get("contentMetadataViewModel")?.asObj()
            ?.get("metadataRows")?.asArr().orEmpty()

        if (contentType == "LOCKUP_CONTENT_TYPE_PLAYLIST" || contentType == "LOCKUP_CONTENT_TYPE_PODCAST") {
            val playlistThumb = extractBestThumbnail(
                lockup["contentImage"]?.asObj()
                    ?.get("collectionThumbnailViewModel")?.asObj()
                    ?.get("primaryThumbnail")?.asObj()
                    ?.get("thumbnailViewModel")?.asObj()
                    ?.get("image")
                    ?: lockup["contentImage"]?.asObj()?.get("thumbnailViewModel")?.asObj()?.get("image")
            )
            val countBadge = extractLockupBadge(lockup)
            val firstRowText = metaRows.firstOrNull()?.asObj()?.get("metadataParts")?.asArr()
                ?.firstOrNull()?.asObj()?.get("text")?.asObj()?.get("content")?.str()
            val author = if (fallbackChannelName != null) {
                Artist(name = fallbackChannelName, id = fallbackChannelId)
            } else {
                firstRowText?.let { Artist(name = it, id = null) }
            }
            return PlaylistItem(
                id = contentId,
                title = title,
                author = author,
                songCountText = countBadge ?: firstRowText,
                thumbnail = playlistThumb,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null,
            )
        }

        // Video / Podcast episode
        val badgeText = extractLockupBadge(lockup)
        val duration = parseDurationSeconds(badgeText)
        if (duration == null) {
            val upper = badgeText?.uppercase().orEmpty()
            if (upper.isEmpty() || "LIVE" in upper || "SHORTS" in upper || "UPCOMING" in upper) return null
        }

        // Extract channel ID & name cleanly without mixing view counts into Artist name
        val avatarCommand = metaVm["image"]?.asObj()
            ?.get("decoratedAvatarViewModel")?.asObj()
            ?.get("rendererContext")?.asObj()
            ?.get("commandContext")?.asObj()
            ?.get("onTap")?.asObj()
            ?.get("innertubeCommand")?.asObj()
            ?.get("browseEndpoint")?.asObj()
        val avatarBrowseId = avatarCommand?.get("browseId")?.str()

        val firstPart = metaRows.firstOrNull()?.asObj()?.get("metadataParts")?.asArr()
            ?.firstOrNull()?.asObj()?.get("text")?.asObj()?.get("content")?.str()?.trim()

        val resolvedChannelId = avatarBrowseId ?: fallbackChannelId
        val resolvedChannelName = when {
            fallbackChannelName != null && avatarBrowseId == null -> fallbackChannelName
            firstPart != null && !looksLikeViewOrDate(firstPart) -> firstPart
            fallbackChannelName != null -> fallbackChannelName
            else -> "YouTube"
        }

        val thumb = extractBestThumbnail(
            lockup["contentImage"]?.asObj()?.get("thumbnailViewModel")?.asObj()?.get("image")
        ) ?: "https://i.ytimg.com/vi/$contentId/hqdefault.jpg"

        val publishedTime = metaRows.flatMap { row ->
            row.asObj()?.get("metadataParts")?.asArr().orEmpty()
                .mapNotNull { it.asObj()?.get("text")?.asObj()?.get("content")?.str()?.trim() }
        }.firstOrNull(::looksLikePublishedTime)

        return SongItem(
            id = contentId,
            title = title,
            artists = listOf(Artist(name = resolvedChannelName, id = resolvedChannelId)),
            album = null,
            duration = duration,
            thumbnail = thumb,
            musicVideoType = if (forcePodcast || (duration != null && duration >= 900)) {
                MUSIC_VIDEO_TYPE_PODCAST_EPISODE
            } else {
                MUSIC_VIDEO_TYPE_UGC
            },
            publishedTime = publishedTime,
        )
    }

    fun parseChannelPage(channelId: String, root: JsonObject): ParsedChannelData {
        val pageHeader = root["header"]?.asObj()?.get("pageHeaderRenderer")?.asObj()
        val c4Header = root["header"]?.asObj()?.get("c4TabbedHeaderRenderer")?.asObj()
        val phVm = pageHeader?.get("content")?.asObj()?.get("pageHeaderViewModel")?.asObj()

        val title = phVm?.get("title")?.asObj()?.get("dynamicTextViewModel")?.asObj()?.get("text")?.asObj()?.get("content")?.str()
            ?: pageHeader?.get("pageTitle")?.str()
            ?: c4Header?.get("title")?.str()
            ?: root["metadata"]?.asObj()?.get("channelMetadataRenderer")?.asObj()?.get("title")?.str()
            ?: "YouTube Channel"

        val thumb = extractBestThumbnail(
            phVm?.get("image")?.asObj()
                ?.get("decoratedAvatarViewModel")?.asObj()
                ?.get("avatar")?.asObj()
                ?.get("avatarViewModel")?.asObj()
                ?.get("image")
        ) ?: extractBestThumbnail(c4Header?.get("avatar"))
            ?: extractBestThumbnail(root["metadata"]?.asObj()?.get("channelMetadataRenderer")?.asObj()?.get("avatar"))

        val metaRows = phVm?.get("metadata")?.asObj()
            ?.get("contentMetadataViewModel")?.asObj()
            ?.get("metadataRows")?.asArr().orEmpty()
        val subscriberCount = metaRows.flatMap { row ->
            row.asObj()?.get("metadataParts")?.asArr().orEmpty()
                .mapNotNull { it.asObj()?.get("text")?.asObj()?.get("content")?.str() }
        }.firstOrNull { "subscriber" in it.lowercase() || "pengikut" in it.lowercase() }
            ?: readText(c4Header?.get("subscriberCountText"))

        val description = phVm?.get("description")?.asObj()
            ?.get("descriptionPreviewViewModel")?.asObj()
            ?.get("description")?.asObj()
            ?.get("content")?.str()
            ?: root["metadata"]?.asObj()?.get("channelMetadataRenderer")?.asObj()?.get("description")?.str()

        val rawTabs = root["contents"]?.asObj()
            ?.get("twoColumnBrowseResultsRenderer")?.asObj()
            ?.get("tabs")?.asArr().orEmpty()

        val parsedTabs = mutableListOf<WebChannelTab>()
        for (tabEl in rawTabs) {
            val tr = tabEl.asObj()?.get("tabRenderer")?.asObj() ?: continue
            val tabTitle = tr["title"]?.str()?.trim().orEmpty()
            if (tabTitle.isEmpty()) continue
            val params = tr["endpoint"]?.asObj()?.get("browseEndpoint")?.asObj()?.get("params")?.str()
            val selected = tr["selected"]?.jsonPrimitive?.booleanOrNull == true
            val contentObj = tr["content"]?.asObj()
            val (items, cont) = if (selected && contentObj != null) {
                parseChannelTabContent(contentObj, title, channelId, forcePodcast = tabTitle.contains("podcast", ignoreCase = true))
            } else {
                emptyList<YTItem>() to null
            }
            parsedTabs += WebChannelTab(
                title = tabTitle,
                params = params,
                selected = selected,
                items = items,
                continuation = cont?.let { "$WEB_PREFIX$it" },
            )
        }

        return ParsedChannelData(
            channelId = channelId,
            title = title,
            thumbnail = thumb,
            subscriberCount = subscriberCount,
            description = description,
            tabs = parsedTabs,
        )
    }

    fun parseChannelItemsContinuation(
        root: JsonObject,
        channelName: String,
        channelId: String,
        forcePodcast: Boolean = false,
    ): ArtistItemsContinuationPage {
        val items = mutableListOf<YTItem>()
        var nextToken: String? = null

        val actions = root["onResponseReceivedActions"]?.asArr()
            ?: root["onResponseReceivedCommands"]?.asArr()
            ?: JsonArray(emptyList())

        for (actEl in actions) {
            val contItems = actEl.asObj()
                ?.get("appendContinuationItemsAction")?.asObj()
                ?.get("continuationItems")?.asArr()
                ?: continue
            for (el in contItems) {
                val obj = el.asObj() ?: continue
                parseChannelGridEntry(obj, channelName, channelId, forcePodcast)?.let { items += it }
                extractContinuationCommandToken(obj)?.let { nextToken = it }
            }
        }

        return ArtistItemsContinuationPage(
            items = items.distinctBy { it.id },
            continuation = nextToken?.let { "$WEB_PREFIX$it" },
        )
    }

    fun parseWatchNextRelated(root: JsonObject, excludeMusic: Boolean = false): NextResult? {
        val secondary = root["contents"]?.asObj()
            ?.get("twoColumnWatchNextResults")?.asObj()
            ?.get("secondaryResults")?.asObj()
            ?.get("secondaryResults")?.asObj()
            ?.get("results")?.asArr()
        val items = mutableListOf<SongItem>()
        var continuation: String? = null

        if (secondary != null) {
            for (el in secondary) {
                val obj = el.asObj() ?: continue
                obj["lockupViewModel"]?.asObj()?.let { lockup ->
                    (parseLockupViewModel(lockup, forcePodcast = false) as? SongItem)?.let { items += it }
                }
                obj["compactVideoRenderer"]?.asObj()?.let { cvr ->
                    parseCompactVideoRenderer(cvr)?.let { items += it }
                }
                extractContinuationCommandToken(obj)?.let { continuation = it }
            }
        } else {
            val actions = root["onResponseReceivedEndpoints"]?.asArr()
                ?: root["onResponseReceivedActions"]?.asArr()
                ?: JsonArray(emptyList())
            for (act in actions) {
                val contItems = act.asObj()
                    ?.get("appendContinuationItemsAction")?.asObj()
                    ?.get("continuationItems")?.asArr()
                    ?: continue
                for (el in contItems) {
                    val obj = el.asObj() ?: continue
                    obj["lockupViewModel"]?.asObj()?.let { lockup ->
                        (parseLockupViewModel(lockup, forcePodcast = false) as? SongItem)?.let { items += it }
                    }
                    obj["compactVideoRenderer"]?.asObj()?.let { cvr ->
                        parseCompactVideoRenderer(cvr)?.let { items += it }
                    }
                    extractContinuationCommandToken(obj)?.let { continuation = it }
                }
            }
        }

        val filtered = items.distinctBy { it.id }.let { list ->
            if (excludeMusic) list.filterNot(::isMusicTrackNoise).ifEmpty { list } else list
        }
        if (filtered.isEmpty()) return null
        return NextResult(
            title = "Up Next",
            items = filtered,
            currentIndex = 0,
            lyricsEndpoint = null,
            relatedEndpoint = null,
            continuation = continuation?.let { "$WEB_PREFIX$it" },
            endpoint = com.zionhuang.innertube.models.WatchEndpoint(videoId = filtered.first().id),
        )
    }

    private fun parseCompactVideoRenderer(c: JsonObject): SongItem? {
        val videoId = c["videoId"]?.str()?.takeIf { it.isNotBlank() } ?: return null
        val title = readText(c["title"])?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val duration = parseDurationSeconds(readText(c["lengthText"])) ?: return null
        val publishedTime = readText(c["publishedTimeText"])?.trim()?.takeIf { it.isNotEmpty() }
        return buildSongItem(
            videoId = videoId,
            title = title,
            duration = duration,
            ownerObj = c["shortBylineText"] ?: c["longBylineText"],
            thumbnailObj = c["thumbnail"],
            asPodcast = duration >= 900,
            fallbackChannelName = null,
            fallbackChannelId = null,
            publishedTime = publishedTime,
        )
    }

    private fun parseChannelTabContent(
        content: JsonObject,
        channelName: String,
        channelId: String,
        forcePodcast: Boolean,
    ): Pair<List<YTItem>, String?> {
        val items = mutableListOf<YTItem>()
        var continuation: String? = null

        val richGrid = content["richGridRenderer"]?.asObj()?.get("contents")?.asArr()
        if (richGrid != null) {
            for (el in richGrid) {
                val obj = el.asObj() ?: continue
                parseChannelGridEntry(obj, channelName, channelId, forcePodcast)?.let { items += it }
                extractContinuationCommandToken(obj)?.let { continuation = it }
            }
            return items.distinctBy { it.id } to continuation
        }

        val sectionContents = content["sectionListRenderer"]?.asObj()?.get("contents")?.asArr().orEmpty()
        for (secEl in sectionContents) {
            val secObj = secEl.asObj() ?: continue
            val itemSec = secObj["itemSectionRenderer"]?.asObj()?.get("contents")?.asArr().orEmpty()
            for (itemEl in itemSec) {
                val itemObj = itemEl.asObj() ?: continue
                val gridItems = itemObj["gridRenderer"]?.asObj()?.get("items")?.asArr()
                    ?: itemObj["shelfRenderer"]?.asObj()?.get("content")?.asObj()?.get("horizontalListRenderer")?.asObj()?.get("items")?.asArr()
                if (gridItems != null) {
                    for (gEl in gridItems) {
                        gEl.asObj()?.let { gObj ->
                            parseChannelGridEntry(gObj, channelName, channelId, forcePodcast)?.let { items += it }
                            extractContinuationCommandToken(gObj)?.let { continuation = it }
                        }
                    }
                    itemObj["gridRenderer"]?.asObj()?.get("continuations")?.asArr()?.firstOrNull()?.asObj()
                        ?.get("nextContinuationData")?.asObj()?.get("continuation")?.str()?.let { continuation = it }
                } else {
                    parseChannelGridEntry(itemObj, channelName, channelId, forcePodcast)?.let { items += it }
                    extractContinuationCommandToken(itemObj)?.let { continuation = it }
                }
            }
            extractContinuationCommandToken(secObj)?.let { continuation = it }
        }

        return items.distinctBy { it.id } to continuation
    }

    private fun parseChannelGridEntry(
        obj: JsonObject,
        channelName: String,
        channelId: String,
        forcePodcast: Boolean,
    ): YTItem? {
        val richContent = obj["richItemRenderer"]?.asObj()?.get("content")?.asObj() ?: obj
        richContent["lockupViewModel"]?.asObj()?.let { lockup ->
            return parseLockupViewModel(
                lockup = lockup,
                fallbackChannelName = channelName,
                fallbackChannelId = channelId,
                forcePodcast = forcePodcast,
            )
        }
        richContent["gridVideoRenderer"]?.asObj()?.let { gv ->
            return parseVideoRenderer(gv, asPodcast = forcePodcast, fallbackChannelName = channelName, fallbackChannelId = channelId)
        }
        richContent["videoRenderer"]?.asObj()?.let { v ->
            return parseVideoRenderer(v, asPodcast = forcePodcast, fallbackChannelName = channelName, fallbackChannelId = channelId)
        }
        richContent["gridPlaylistRenderer"]?.asObj()?.let { gp ->
            return parsePlaylistRenderer(gp)
        }
        richContent["playlistRenderer"]?.asObj()?.let { p ->
            return parsePlaylistRenderer(p)
        }
        return null
    }

    private fun extractLockupBadge(lockup: JsonObject): String? {
        val overlays = lockup["contentImage"]?.asObj()
            ?.get("thumbnailViewModel")?.asObj()
            ?.get("overlays")?.asArr()
            ?: lockup["contentImage"]?.asObj()
                ?.get("collectionThumbnailViewModel")?.asObj()
                ?.get("primaryThumbnail")?.asObj()
                ?.get("thumbnailViewModel")?.asObj()
                ?.get("overlays")?.asArr()
            ?: return null
        for (ov in overlays) {
            val badges = ov.asObj()
                ?.get("thumbnailBottomOverlayViewModel")?.asObj()
                ?.get("badges")?.asArr()
                ?: ov.asObj()?.get("thumbnailOverlayBadgeViewModel")?.asObj()?.get("thumbnailBadges")?.asArr()
                ?: continue
            for (b in badges) {
                val txt = b.asObj()?.get("thumbnailBadgeViewModel")?.asObj()?.get("text")?.str()
                if (!txt.isNullOrBlank()) return txt
            }
        }
        return null
    }

    private fun extractContinuationCommandToken(obj: JsonObject): String? =
        obj["continuationItemRenderer"]?.asObj()
            ?.get("continuationEndpoint")?.asObj()
            ?.get("continuationCommand")?.asObj()
            ?.get("token")?.str()

    private fun extractBestThumbnail(el: JsonElement?): String? {
        val obj = el?.asObj() ?: return null
        val arr = obj["thumbnails"]?.asArr() ?: obj["sources"]?.asArr() ?: return null
        return arr.lastOrNull()?.asObj()?.get("url")?.str()?.let(::normalizeThumbnailUrl)
    }

    private fun readText(el: JsonElement?): String? {
        val obj = el?.asObj() ?: return null
        obj["simpleText"]?.str()?.let { return it }
        val runs = obj["runs"]?.asArr() ?: return null
        val joined = runs.mapNotNull { it.asObj()?.get("text")?.str() }.joinToString("")
        return joined.ifEmpty { null }
    }

    private fun looksLikePublishedTime(text: String): Boolean {
        val lower = text.lowercase()
        return ("yang lalu" in lower || " ago" in lower || "streamed" in lower || "premiered" in lower || "tayang" in lower) &&
            "ditonton" !in lower &&
            "views" !in lower &&
            "watching" !in lower
    }

    private fun looksLikeViewOrDate(text: String): Boolean {
        val lower = text.lowercase()
        return "ditonton" in lower ||
            "views" in lower ||
            "watching" in lower ||
            "yang lalu" in lower ||
            " ago" in lower ||
            "streamed" in lower ||
            "premiered" in lower ||
            "episode" in lower
    }

    private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArr(): JsonArray? = this as? JsonArray
    private fun JsonElement.str(): String? = runCatching { this.jsonPrimitive.contentOrNull }.getOrNull()
}
