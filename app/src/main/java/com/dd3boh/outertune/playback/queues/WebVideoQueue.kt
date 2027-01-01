package com.dd3boh.outertune.playback.queues

import com.dd3boh.outertune.models.ContentFilter
import com.dd3boh.outertune.models.MediaMetadata
import com.dd3boh.outertune.models.toMediaMetadata
import com.zionhuang.innertube.YouTube
import com.zionhuang.innertube.models.SongItem
import com.zionhuang.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_PODCAST_EPISODE
import com.zionhuang.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_UGC
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext

/**
 * Queue for podcasts and regular YouTube videos. Uses YouTube WEB's related feed
 * instead of YT Music song radio so podcasts continue into related podcasts/videos.
 */
class WebVideoQueue(
    private val seed: MediaMetadata,
    private val queueTitle: String? = null,
) : Queue {

    override val preloadItem: MediaMetadata = seed
    override val playlistId: String? = null
    override val startShuffled: Boolean = false

    private var continuation: String? = null
    private val seenIds = HashSet<String>().apply { add(seed.id) }

    override suspend fun getInitialStatus(): Queue.Status {
        val nextResult = withContext(IO) {
            YouTube.webRelated(seed.id).getOrNull()
        }
        continuation = nextResult?.continuation
        val blocked = ContentFilter.current.blocked
        val related = nextResult?.items.orEmpty()
            .filter { item ->
                seenIds.add(item.id) && !blocked.hides(item)
            }
            .map { it.toMediaMetadata() }
        return Queue.Status(
            title = queueTitle ?: seed.artists.firstOrNull()?.name ?: seed.title,
            items = listOf(seed) + related,
            mediaItemIndex = 0,
        )
    }

    override fun hasNextPage(): Boolean = continuation != null

    override suspend fun nextPage(): List<MediaMetadata> {
        val token = continuation ?: return emptyList()
        val nextResult = withContext(IO) {
            YouTube.webRelated(seed.id, token).getOrNull()
        }
        continuation = nextResult?.continuation
        val blocked = ContentFilter.current.blocked
        return nextResult?.items.orEmpty()
            .filter { item -> seenIds.add(item.id) && !blocked.hides(item) }
            .map { it.toMediaMetadata() }
    }

    companion object {
        const val PODCAST_MIN_DURATION_SECONDS = 900

        fun isPodcastOrWebVideo(item: SongItem): Boolean =
            item.musicVideoType == MUSIC_VIDEO_TYPE_PODCAST_EPISODE ||
                item.musicVideoType == MUSIC_VIDEO_TYPE_UGC ||
                (item.duration != null && item.duration!! >= PODCAST_MIN_DURATION_SECONDS)
    }
}
