package com.garickbox.jecwebgo.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.garickbox.jecwebgo.data.model.GroupedTorrent
import com.garickbox.jecwebgo.data.network.DataRepository
import com.garickbox.jecwebgo.data.network.TorrentItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeState(
    val items: List<GroupedTorrent> = emptyList(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val lastUpdate: String = "",
    val error: String? = null
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()
    @Volatile private var cachedGroups: List<GroupedTorrent>? = null
    @Volatile private var cachedFromHash: Long = 0L
    @Volatile private var loadingInProgress: Boolean = false

    companion object {
        internal fun computeDataKey(items: List<TorrentItem>): Long {
            var h = 1125899906842597L
            h = h * 31L + items.size
            for (it in items) {
                h = h * 31L + it.magnet.hashCode()
                h = h * 31L + it.seeds
                h = h * 31L + it.leeches
                h = h * 31L + it.poster.hashCode()
                h = h * 31L + it.backdrop.hashCode()
                h = h * 31L + it.rating.toBits()
                h = h * 31L + it.next_episode_date.hashCode()
            }
            return h
        }
    }

    private fun dataKey(items: List<TorrentItem>): Long = computeDataKey(items)

    fun load() {
        if (loadingInProgress) {
            android.util.Log.d("JecWeb", "HomeVM: load() skipped (already in progress)")
            return
        }
        loadingInProgress = true
        viewModelScope.launch {
            try {
                val t0 = System.currentTimeMillis()
                _state.update { it.copy(loading = it.items.isEmpty()) }
                val raw = DataRepository.load(getApplication())
                val key = dataKey(raw)
                android.util.Log.d("JecWeb", "HomeVM: raw=${raw.size} cache=${cachedGroups?.size} cachedKey=$cachedFromHash")
                val grouped = cachedGroups?.takeIf { cachedFromHash == key } ?: run {
                    android.util.Log.d("JecWeb", "HomeVM: computing group() on Default for ${raw.size} items")
                    val g = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { group(raw) }
                    cachedGroups = g
                    cachedFromHash = key
                    g
                }
                android.util.Log.d("JecWeb", "HomeVM: grouped=${grouped.size} in ${System.currentTimeMillis() - t0}ms")
                _state.value = _state.value.copy(
                    items = grouped, loading = false,
                    error = if (grouped.isEmpty()) "База пуста. Обновите данные." else null
                )
                if (_state.value.lastUpdate.isBlank()) updateDateFromMeta(fetchRemote = false)
                if (DataRepository.shouldAutoRefresh(getApplication())) {
                    viewModelScope.launch {
                        kotlinx.coroutines.delay(2_000L)
                        val fresh = DataRepository.refresh(getApplication())
                        if (fresh.isNotEmpty()) {
                            val freshKey = dataKey(fresh)
                            if (freshKey != cachedFromHash) {
                                val g = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { group(fresh) }
                                cachedGroups = g
                                cachedFromHash = freshKey
                                _state.update { it.copy(items = g, error = null) }
                            }
                            updateDateFromMeta(fetchRemote = true)
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("JecWeb", "HomeVM load fail: ${e.message}")
                _state.value = _state.value.copy(loading = false, error = e.message)
            } finally {
                loadingInProgress = false
            }
        }
    }

    fun refresh() {
        if (loadingInProgress) {
            android.util.Log.d("JecWeb", "HomeVM: refresh() skipped (load in progress)")
            return
        }
        loadingInProgress = true
        viewModelScope.launch {
            try {
                _state.update { it.copy(refreshing = true, error = null) }
                val raw = DataRepository.refresh(getApplication())
                val grouped = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { group(raw) }
                cachedGroups = grouped
                cachedFromHash = dataKey(raw)
            _state.value = _state.value.copy(
                items = grouped, refreshing = false,
                error = if (grouped.isEmpty()) "Не удалось загрузить базу" else null
            )
            updateDateFromMeta(fetchRemote = true)
            } catch (e: Exception) {
                android.util.Log.e("JecWeb", "HomeVM refresh fail: ${e.message}")
                _state.value = _state.value.copy(refreshing = false, error = e.message)
            } finally {
                loadingInProgress = false
            }
        }
    }

    private val dateFmt = java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm")

    private suspend fun updateDateFromMeta(fetchRemote: Boolean = false) {
        if (fetchRemote) {
            val meta = DataRepository.loadMeta(getApplication())
            if (meta != null && meta.generated_at.isNotBlank()) {
                try {
                    val instant = java.time.Instant.parse(meta.generated_at)
                    val local = instant.atZone(java.time.ZoneId.systemDefault())
                    _state.value = _state.value.copy(lastUpdate = dateFmt.format(local))
                    return
                } catch (_: Exception) {}
            }
        }
        val age = DataRepository.cacheAge(getApplication())
        val text = if (age < Long.MAX_VALUE / 2) {
            val inst = java.time.Instant.ofEpochMilli(System.currentTimeMillis() - age)
            dateFmt.format(inst.atZone(java.time.ZoneId.systemDefault()))
        } else "—"
        _state.value = _state.value.copy(lastUpdate = text)
    }

    private fun cleanTitle(raw: String): String = com.garickbox.jecwebgo.util.TitleUtil.cleanTitle(raw)
    private fun mediaType(category: String): String = com.garickbox.jecwebgo.util.TitleUtil.mediaType(category)

    private fun group(items: List<TorrentItem>): List<GroupedTorrent> {
        return items
            .groupBy { "${cleanTitle(it.title)}|${it.year}|${mediaType(it.category)}" }
            .map { (_, list) ->
                val withPoster = list.firstOrNull { it.poster.isNotBlank() } ?: list.first()
                val withDesc = list.firstOrNull { it.description.isNotBlank() } ?: withPoster
                GroupedTorrent(
                    cleanTitle = cleanTitle(withPoster.title),
                    year = withPoster.year,
                    poster = withPoster.poster,
                    rating = list.maxOfOrNull { it.rating } ?: 0.0,
                    genre = withDesc.genre,
                    description = withDesc.description,
                    director = withDesc.director,
                    actors = withDesc.actors,
                    slogan = list.firstOrNull { it.slogan.isNotBlank() }?.slogan.orEmpty(),
                    duration = list.maxOfOrNull { it.duration } ?: 0,
                    ageRating = list.firstOrNull { it.age_rating.isNotBlank() }?.age_rating.orEmpty(),
                    countries = list.firstOrNull { it.countries.isNotBlank() }?.countries.orEmpty(),
                    ratingImdb = list.maxOfOrNull { it.rating_imdb } ?: 0.0,
                    backdrop = list.firstOrNull { it.backdrop.isNotBlank() }?.backdrop.orEmpty(),
                    trailer = list.firstOrNull { it.trailer.isNotBlank() }?.trailer.orEmpty(),
                    sequels = list.firstOrNull { it.sequels.isNotEmpty() }?.sequels.orEmpty(),
                    nextEpisode = list.firstOrNull { it.next_episode.isNotBlank() }?.next_episode.orEmpty(),
                    nextEpisodeDate = list.firstOrNull { it.next_episode_date.isNotBlank() }?.next_episode_date.orEmpty(),
                    bestQuality = com.garickbox.jecwebgo.util.ReleaseQuality.badge(
                        list.maxOfOrNull { com.garickbox.jecwebgo.util.ReleaseQuality.tier(it.title) } ?: 0
                    ),
                    hasHdr = list.any { com.garickbox.jecwebgo.util.ReleaseQuality.isHdr(it.title) },
                    mediaType = mediaType(withPoster.category),
                    items = list.sortedByDescending { it.seeds }
                )
            }
            .sortedByDescending { it.maxSeeds * it.count }
    }
}
