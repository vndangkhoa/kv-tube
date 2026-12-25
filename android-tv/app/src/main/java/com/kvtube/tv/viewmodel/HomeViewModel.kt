package com.kvtube.tv.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kvtube.tv.data.model.TvVideo
import com.kvtube.tv.data.repository.InvidiousRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class HomeUiState(
    val hero: List<TvVideo> = emptyList(),
    val isSmartHero: Boolean = false,
    val rows: Map<String, List<TvVideo>> = emptyMap(),
    val filtered: List<TvVideo> = emptyList(),
    val filterLabel: String? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
)

class HomeViewModel : ViewModel() {
    companion object {
        private const val MAX_ITEMS_PER_ROW = 12
        private const val FAST_TIMEOUT_MS = 8_000L
    }

    private val repo = InvidiousRepository()

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state

    // Default region wired to VN — mirrors frontend regionContent.ts + docker-compose NEXT_PUBLIC_DEFAULT_REGION=VN
    private val defaultRegion = "VN"
    // VN-localized queries from regionContent.ts → VN.categories (verified to return 20 VN videos each)
    private val categoryQueries = mapOf(
        "Music" to com.kvtube.tv.data.VnRegionContent.queryFor("Music"),
        "Gaming" to com.kvtube.tv.data.VnRegionContent.queryFor("Gaming"),
        "Movies" to com.kvtube.tv.data.VnRegionContent.queryFor("Movies"),
        "News" to com.kvtube.tv.data.VnRegionContent.queryFor("News"),
        "Tech" to com.kvtube.tv.data.VnRegionContent.queryFor("Tech"),
        "Coding" to com.kvtube.tv.data.VnRegionContent.queryFor("Coding"),
        "Sports" to com.kvtube.tv.data.VnRegionContent.queryFor("Sports"),
        "Live" to com.kvtube.tv.data.VnRegionContent.queryFor("Live"),
        "Comedy" to com.kvtube.tv.data.VnRegionContent.queryFor("Comedy"),
        "Food" to com.kvtube.tv.data.VnRegionContent.queryFor("Food"),
        "Travel" to com.kvtube.tv.data.VnRegionContent.queryFor("Travel"),
    )

    private var loadJob: kotlinx.coroutines.Job? = null

    init {
        load()
        viewModelScope.launch {
            var lastInstance = com.kvtube.tv.data.api.ApiClient.instanceFlow.value
            com.kvtube.tv.data.api.ApiClient.instanceFlow.collect { newInst ->
                if (newInst != lastInstance) {
                    lastInstance = newInst
                    load(isRefresh = true)
                }
            }
        }
    }

    fun load(isRefresh: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            try {
                // Stage 1: Instant first paint — only 2 fast requests so splash dismisses immediately.
                val popularDeferred = async {
                    withTimeoutOrNull(FAST_TIMEOUT_MS) { runCatching { repo.popular() }.getOrDefault(emptyList()) }.orEmpty()
                }
                val musicDeferred = async {
                    withTimeoutOrNull(FAST_TIMEOUT_MS) {
                        runCatching {
                            repo.search(
                                com.kvtube.tv.data.VnRegionContent.queryFor("Music"),
                                region = defaultRegion,
                                page = (1..3).random(),
                            )
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }

                val p = popularDeferred.await().shuffled()
                val m = musicDeferred.await().shuffled()

                val rows = linkedMapOf<String, List<TvVideo>>()
                if (m.isNotEmpty()) rows["Nhạc"] = m.take(MAX_ITEMS_PER_ROW)
                if (p.isNotEmpty()) rows["Popular"] = p.take(MAX_ITEMS_PER_ROW)
                val initialHero = (p + m).distinctBy { it.id }.take(6)

                if (initialHero.isNotEmpty() || rows.isNotEmpty()) {
                    _state.value = HomeUiState(
                        hero = initialHero,
                        isSmartHero = false,
                        rows = rows.toMap(),
                        isLoading = false,
                        error = null,
                    )
                }

                // Stage 2: Incremental fill — core rows (3 requests max in parallel).
                val gamingDeferred = async {
                    withTimeoutOrNull(FAST_TIMEOUT_MS) {
                        runCatching {
                            repo.search(
                                com.kvtube.tv.data.VnRegionContent.queryFor("Gaming"),
                                region = defaultRegion,
                                page = (1..2).random(),
                            )
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val moviesDeferred = async {
                    withTimeoutOrNull(FAST_TIMEOUT_MS) {
                        runCatching {
                            repo.search(com.kvtube.tv.data.VnRegionContent.queryFor("Movies"), region = defaultRegion)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val newsDeferred = async {
                    withTimeoutOrNull(FAST_TIMEOUT_MS) {
                        runCatching {
                            repo.search(com.kvtube.tv.data.VnRegionContent.queryFor("News"), region = defaultRegion)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }

                val g = gamingDeferred.await().shuffled()
                val mv = moviesDeferred.await().shuffled()
                val n = newsDeferred.await().shuffled()

                if (g.isNotEmpty()) rows["Gaming VN"] = g.take(MAX_ITEMS_PER_ROW)
                if (mv.isNotEmpty()) rows["Phim & Trailer"] = mv.take(MAX_ITEMS_PER_ROW)
                if (n.isNotEmpty()) rows["Tin tức"] = n.take(MAX_ITEMS_PER_ROW)

                // Lightweight smart hero from at most 2 recent watch history seeds
                val history = try {
                    com.kvtube.tv.data.repository.TvHistoryRepository.getInstance().getHistory()
                } catch (_: Exception) {
                    emptyList()
                }
                val seedIds = history.take(2).map { it.videoId }.filter { it.isNotBlank() }
                val smartHero = if (seedIds.isNotEmpty()) {
                    withTimeoutOrNull(FAST_TIMEOUT_MS) {
                        runCatching { repo.getSmartSuggestions(seedIds, limit = 6) }.getOrDefault(emptyList())
                    }.orEmpty()
                } else {
                    emptyList()
                }

                val isSmartHero = smartHero.isNotEmpty()
                val hero = if (isSmartHero) smartHero.take(6) else initialHero

                if (hero.isNotEmpty() || rows.isNotEmpty()) {
                    _state.value = HomeUiState(
                        hero = hero,
                        isSmartHero = isSmartHero,
                        rows = rows.toMap(),
                        isLoading = false,
                        error = null,
                    )
                }

                // Stage 3: Extra category rows in small batches of 2–3 to protect old TVs' RAM/network.
                val extraEntries = categoryQueries.entries.filter { it.key !in setOf("Music", "Gaming", "Movies", "News") }
                for (batch in extraEntries.chunked(3)) {
                    val results = kotlinx.coroutines.coroutineScope {
                        batch.map { (label, q) ->
                            async {
                                val list = withTimeoutOrNull(FAST_TIMEOUT_MS) {
                                    runCatching { repo.search(q, region = defaultRegion) }.getOrDefault(emptyList())
                                }.orEmpty()
                                val title = when (label) {
                                    "Tech" -> "Công nghệ"
                                    "Coding" -> "Lập trình"
                                    "Sports" -> "Bóng đá"
                                    "Live" -> "Trực tiếp"
                                    "Comedy" -> "Giải trí"
                                    "Food" -> "Ẩm thực"
                                    "Travel" -> "Du lịch"
                                    else -> label
                                }
                                title to list.take(MAX_ITEMS_PER_ROW)
                            }
                        }.awaitAll()
                    }
                    var updated = false
                    for ((k, v) in results) {
                        if (v.isNotEmpty()) {
                            rows[k] = v
                            updated = true
                        }
                    }
                    if (updated) {
                        _state.value = _state.value.copy(
                            hero = hero,
                            isSmartHero = isSmartHero,
                            rows = rows.toMap(),
                            isLoading = false,
                            error = null,
                        )
                    }
                }

                if (hero.isEmpty() && rows.isEmpty()) {
                    _state.value = HomeUiState(
                        isLoading = false,
                        error = "Could not load feed from ${com.kvtube.tv.data.api.ApiClient.baseUrl}. Check instance in Settings.",
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.value = _state.value.copy(isLoading = false, error = e.message ?: "Failed to load")
            }
        }
    }

    fun refresh() {
        load(isRefresh = true)
    }

    fun filterBy(category: String) {
        if (category == "All") {
            _state.value = _state.value.copy(filterLabel = null, filtered = emptyList())
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, filterLabel = category)
            val q = categoryQueries[category] ?: category
            // Fetch fresh pages
            val page1 = try { repo.search(q, region = defaultRegion, page = 1) } catch (_: Exception) { emptyList() }
            val page2 = try { repo.search(q, region = defaultRegion, page = (2..5).random()) } catch (_: Exception) { emptyList() }
            val page3 = try { repo.search(q, region = defaultRegion, page = (6..10).random()) } catch (_: Exception) { emptyList() }
            val merged = (page1 + page2 + page3).distinctBy { it.id }.shuffled().take(60)
            _state.value = _state.value.copy(isLoading = false, filterLabel = category, filtered = merged)
        }
    }

    fun clearFilter() {
        _state.value = _state.value.copy(filterLabel = null, filtered = emptyList())
    }
}
