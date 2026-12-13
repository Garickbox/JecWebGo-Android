package com.garickbox.jecwebgo.ui.search
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.garickbox.jecwebgo.domain.SearchRepository
import com.garickbox.jecwebgo.domain.model.SearchItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
data class SearchState(
    val query: String = "", val loading: Boolean = false,
    val items: List<SearchItem> = emptyList(), val error: String? = null
)
class SearchViewModel(app: android.app.Application) : androidx.lifecycle.AndroidViewModel(app) {
    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()
    fun reset() { _state.value = SearchState() }

    fun onQuery(q: String) { _state.update { it.copy(query = q) } }
    fun search() {
        val q = _state.value.query.trim()
        if (q.length < 2) return
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null, items = emptyList())
            try {
                com.garickbox.jecwebgo.data.store.HistoryStore.add(getApplication<android.app.Application>(), q, 50)
                val st = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.garickbox.jecwebgo.data.store.SettingsStore.load(getApplication<android.app.Application>())
                }
                var jacredError: String? = null
                var r: List<SearchItem> = try {
                    SearchRepository.jacred(q, apiKey = st.jacred_api_key, baseUrl = st.jacred_base_url)
                } catch (e: Exception) { jacredError = e.message; emptyList() }
                if (r.isEmpty()) {
                    // JacRed недоступен/пуст — безключевой фолбэк apibay.org
                    try { r = SearchRepository.apibay(q) } catch (_: Exception) { /* оставим ошибку JacRed */ }
                }
                _state.value = _state.value.copy(loading = false, items = r, error = if (r.isEmpty()) jacredError else null)
            } catch (e: Exception) {
                _state.value = _state.value.copy(loading = false, error = e.message ?: "error")
            }
        }
    }
}
