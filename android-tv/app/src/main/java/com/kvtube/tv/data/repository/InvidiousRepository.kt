package com.kvtube.tv.data.repository

import com.kvtube.tv.data.api.InnerTubeApi
import com.kvtube.tv.data.model.InvidiousChannel
import com.kvtube.tv.data.model.InvidiousPlaylist
import com.kvtube.tv.data.model.InvidiousVideo
import com.kvtube.tv.data.model.SearchResultItem
import com.kvtube.tv.data.model.TvVideo
import com.kvtube.tv.data.model.toTvVideo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Standalone YouTube Innertube repository (v2.0.0-tv) — zero Invidious dependency.
 */
class InvidiousRepository {
    suspend fun trending(region: String = "VN"): List<TvVideo> = try {
        InnerTubeApi.getHomeFeed(region).map { it.toTvVideo() }
    } catch (_: Exception) { emptyList() }

    suspend fun popular(): List<TvVideo> = trending("VN")

    suspend fun search(
        query: String,
        region: String = "VN",
        page: Int = 1,
        sortBy: String = "relevance",
        date: String? = null,
    ): List<TvVideo> = try {
        InnerTubeApi.searchVideos(query, region, sortBy).map { it.toTvVideo() }
    } catch (_: Exception) { emptyList() }

    suspend fun searchRaw(query: String): List<SearchResultItem> = try {
        InnerTubeApi.searchRaw(query)
    } catch (_: Exception) { emptyList() }

    suspend fun video(videoId: String): InvidiousVideo = InnerTubeApi.getVideo(videoId)

    suspend fun videoOrNull(videoId: String): InvidiousVideo? = try { video(videoId) } catch (_: Exception) { null }

    suspend fun channel(channelId: String): InvidiousChannel? = try { InnerTubeApi.getChannel(channelId) } catch (_: Exception) { null }

    suspend fun channelVideos(channelId: String): List<TvVideo> =
        channel(channelId)?.latestVideos?.map { it.toTvVideo() } ?: emptyList()

    suspend fun playlist(playlistId: String): InvidiousPlaylist? = null

    suspend fun related(video: InvidiousVideo): List<TvVideo> = video.recommendedVideos.map { it.toTvVideo() }

    suspend fun suggestions(query: String): List<String> = InnerTubeApi.suggestions(query)

    suspend fun authSubscriptions(): List<InvidiousChannel> = try { InnerTubeApi.getSubscriptions() } catch (_: Exception) { emptyList() }

    suspend fun authPlaylists(): List<InvidiousPlaylist> = emptyList()

    suspend fun authFeed(page: Int = 1): List<TvVideo> = try {
        InnerTubeApi.getSubscriptionFeed().map { it.toTvVideo() }
    } catch (_: Exception) { emptyList() }

    suspend fun authHistory(): List<TvVideo> = emptyList()

    suspend fun comments(videoId: String) = InnerTubeApi.getComments(videoId)

    suspend fun getSmartSuggestions(seedIds: List<String>, limit: Int = 12): List<TvVideo> {
        if (seedIds.isEmpty()) return emptyList()
        val seeds = seedIds.take(4)
        val watchedSet = seedIds.toSet()

        return coroutineScope {
            val jobs = seeds.map { seedId ->
                async {
                    val v = videoOrNull(seedId)
                    v?.recommendedVideos?.map { it.toTvVideo() } ?: emptyList()
                }
            }
            val pools = jobs.awaitAll()

            val seen = mutableSetOf<String>()
            seen.addAll(watchedSet)

            val suggestions = mutableListOf<TvVideo>()
            val maxDepth = 12
            for (depth in 0 until maxDepth) {
                for (pool in pools) {
                    if (depth < pool.size) {
                        val video = pool[depth]
                        if (video.id.isNotBlank() && seen.add(video.id)) {
                            suggestions.add(video)
                            if (suggestions.size >= limit) {
                                return@coroutineScope suggestions
                            }
                        }
                    }
                }
            }
            suggestions
        }
    }
}
