package io.github.consti75.fichierm3

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

data class UiState(
    val loggedIn: Boolean = false,
    val path: List<RemoteFolder> = listOf(RemoteFolder(0, "")),
    val listing: Listing? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val vault = KeyVault(app)
    private var api: FichierApi? = null
    private val cache = mutableMapOf<Long, Listing>()
    private var job: Job? = null

    var state by mutableStateOf(UiState())
        private set

    init {
        vault.load()?.let { key ->
            api = FichierApi(key)
            state = UiState(loggedIn = true)
            load()
        }
    }

    fun login(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty() || state.loading) return
        val candidate = FichierApi(trimmed)
        state = state.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val root = candidate.list(0)
                vault.save(trimmed)
                api = candidate
                cache[0] = root
                state = UiState(loggedIn = true, listing = root)
            } catch (e: Exception) {
                state = state.copy(loading = false, error = e.message)
            }
        }
    }

    fun logout() {
        job?.cancel()
        vault.clear()
        cache.clear()
        api = null
        state = UiState()
    }

    fun open(folder: RemoteFolder) {
        state = state.copy(path = state.path + folder)
        load()
    }

    fun back() {
        if (state.path.size <= 1) return
        state = state.copy(path = state.path.dropLast(1))
        load()
    }

    fun refresh() = load(force = true)

    private fun load(force: Boolean = false) {
        val client = api ?: return
        val id = state.path.last().id
        job?.cancel()
        val cached = cache[id]
        if (cached != null && !force) {
            state = state.copy(listing = cached, loading = false, error = null)
            return
        }
        state = state.copy(listing = cached, loading = true, error = null)
        job = viewModelScope.launch {
            try {
                val listing = client.list(id)
                ensureActive()
                cache[id] = listing
                state = state.copy(listing = listing, loading = false)
            } catch (e: Exception) {
                ensureActive()
                state = state.copy(loading = false, error = e.message)
            }
        }
    }
}
