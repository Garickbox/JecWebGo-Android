package com.garickbox.jecwebgo.ui.search
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.garickbox.jecwebgo.data.network.DataRepository
import com.garickbox.jecwebgo.domain.SearchRepository
import com.garickbox.jecwebgo.domain.model.SearchItem
import com.garickbox.jecwebgo.util.MagnetUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
data class SearchState(
    val query: String = "", val loading: Boolean = false,
    val items: List<SearchItem> = emptyList(), val error: String? = null,
    val hideZeroSeeds: Boolean = false,
    val sort: SearchSort = SearchSort.SEEDS
)
class SearchViewModel(app: android.app.Application) : androidx.lifecycle.AndroidViewModel(app) {
    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()
    private var searchJob: Job? = null

    fun reset() {
        searchJob?.cancel()
        searchJob = null
        _state.value = SearchState()
    }

    fun onQuery(q: String) { _state.update { it.copy(query = q) } }

    fun setHideZeroSeeds(hide: Boolean) { _state.update { it.copy(hideZeroSeeds = hide) } }

    fun setSort(sort: SearchSort) { _state.update { it.copy(sort = sort) } }

    fun search() {
        val q = _state.value.query.trim()
        if (q.length < 2) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null, items = emptyList())
            try {
                val app = getApplication<android.app.Application>()
                val tokens = q.lowercase().split(Regex("""\s+""")).filter { it.isNotBlank() }
                val cachedMatches = withContext(Dispatchers.IO) {
                    DataRepository.loadCached(app)
                        .asSequence()
                        .filter { item ->
                            val hay = "${item.title} ${item.year}".lowercase()
                            tokens.all { t -> hay.contains(t) }
                        }
                        .sortedByDescending { it.seeds }
                        .take(50)
                        .map { item ->
                            SearchItem(
                                title = item.title,
                                relased = item.year,
                                sizeName = item.size,
                                sid = 0,
                                pir = item.seeds,
                                magnet = item.magnet
                            )
                        }
                        .toList()
                }
                if (cachedMatches.isNotEmpty()) {
                    _state.update { it.copy(loading = true, error = null, items = cachedMatches) }
                }

                com.garickbox.jecwebgo.data.store.HistoryStore.add(app, q, 50)
                val st = withContext(Dispatchers.IO) {
                    com.garickbox.jecwebgo.data.store.SettingsStore.load(app)
                }
                var jacredError: String? = null
                var r: List<SearchItem> = try {
                    SearchRepository.jacred(q, apiKey = st.jacred_api_key, baseUrl = st.jacred_base_url)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    jacredError = e.message
                    emptyList()
                }
                if (r.isEmpty()) {
                    // JacRed недоступен/пуст — безключевой фолбэк apibay.org
                    try {
                        r = SearchRepository.apibay(q)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) { /* оставим ошибку JacRed */ }
                }
                val merged = if (cachedMatches.isEmpty()) {
                    r
                } else {
                    (r + cachedMatches).distinctBy { item ->
                        MagnetUtil.hashOf(item.magnet).ifBlank { item.magnet.lowercase() }
                    }
                }
                _state.value = _state.value.copy(
                    loading = false,
                    items = merged,
                    error = if (merged.isEmpty()) jacredError else null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(loading = false, error = e.message ?: "error")
            }
        }
    }
}
