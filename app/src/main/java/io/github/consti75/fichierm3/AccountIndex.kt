package io.github.consti75.fichierm3

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Verzeichnis aller Dateien des Kontos für die Suche im ganzen Konto und das Aufräumen.
 * 1fichier liefert diese Liste höchstens **einmal pro Stunde**; dazwischen wird auf dem Gerät
 * gesucht und eigene Änderungen werden eingetragen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountIndex private constructor(private val context: Context) {

    data class State(
        val files: List<RemoteFile>? = null,
        /** Stand der Liste (Millisekunden). */
        val updatedAt: Long = 0,
        val loading: Boolean = false,
        val error: String? = null,
    )

    private val file = File(context.filesDir, "account_index.json")
    private val prefs = context.getSharedPreferences("account_index", Context.MODE_PRIVATE)
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + disk)
    private val lock = Mutex()

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Ab wann 1fichier die Liste wieder herausgibt. */
    val nextRefreshAt: Long get() = prefs.getLong("last_try", 0) + INTERVAL

    /** Gespeicherte Liste laden und auffrischen, wenn sie alt ist und 1fichier es erlaubt. */
    suspend fun ensure(force: Boolean = false) = lock.withLock {
        val demo = Session.get(context).demo.value
        if (_state.value.files == null && !demo) {
            withContext(disk) { read() }?.let { (at, files) -> _state.value = State(files, at) }
        }
        val now = System.currentTimeMillis()
        val old = now - _state.value.updatedAt > if (force) INTERVAL else MAX_AGE
        if (_state.value.files != null && !old) return@withLock
        if (now < nextRefreshAt && !demo) {
            if (_state.value.files == null) _state.value = _state.value.copy(error = tr(R.string.index_wait, minutesLeft()))
            return@withLock
        }
        val api = Session.get(context).api.value ?: return@withLock
        _state.value = _state.value.copy(loading = true, error = null)
        // Vor der Anfrage merken: Auch ein fehlgeschlagener Versuch zählt für die Sperre.
        if (!demo) prefs.edit().putLong("last_try", now).apply()
        try {
            val files = api.allFiles()
            _state.value = State(files, System.currentTimeMillis())
            save()
        } catch (e: java.io.IOException) {
            // Ohne Netz kam nichts bei 1fichier an: der nächste Versuch darf sofort sein.
            if (e !is ApiException) prefs.edit().remove("last_try").apply()
            _state.value = _state.value.copy(loading = false, error = e.message ?: e.javaClass.simpleName)
        } finally {
            if (_state.value.loading) _state.value = _state.value.copy(loading = false)
        }
    }

    fun minutesLeft(): Int = ((nextRefreshAt - System.currentTimeMillis()) / 60_000 + 1).toInt().coerceIn(1, 60)

    fun remove(urls: Set<String>) = change { list -> list.filterNot { it.url in urls } }

    fun changeFiles(urls: Set<String>, f: (RemoteFile) -> RemoteFile) = change { list -> list.map { if (it.url in urls) f(it) else it } }

    fun add(file: RemoteFile) = change { list -> list.filterNot { it.url == file.url } + file }

    private fun change(f: (List<RemoteFile>) -> List<RemoteFile>) {
        val s = _state.value
        val files = s.files ?: return
        _state.value = s.copy(files = f(files))
        save()
    }

    fun clear() {
        _state.value = State()
        prefs.edit().clear().apply()
        scope.launch { file.delete() }
    }

    private fun save() {
        if (Session.get(context).demo.value) return
        val s = _state.value
        val files = s.files ?: return
        scope.launch {
            if (_state.value.files !== files) return@launch
            val a = JSONArray()
            files.forEach { a.put(it.toJson()) }
            runCatching { writeAtomically(file, JSONObject().put("at", s.updatedAt).put("files", a).toString()) }
        }
    }

    private fun read(): Pair<Long, List<RemoteFile>>? = runCatching {
        val o = JSONObject(file.readText())
        val a = o.getJSONArray("files")
        o.getLong("at") to (0 until a.length()).map { fileFromJson(a.getJSONObject(it)) }
    }.getOrNull()

    companion object {
        private const val INTERVAL = 61 * 60_000L
        private const val MAX_AGE = 12 * 60 * 60_000L

        @Volatile private var instance: AccountIndex? = null
        fun get(context: Context): AccountIndex =
            instance ?: synchronized(this) {
                instance ?: AccountIndex(context.applicationContext).also { instance = it }
            }
    }
}

/** Gleiche Dateien (gleiche Prüfsumme und Größe), größter Platzgewinn zuerst; je Gruppe die älteste vorn. */
fun duplicateGroups(files: List<RemoteFile>): List<List<RemoteFile>> =
    files.filter { it.checksum.isNotBlank() && it.size > 0 }
        .groupBy { it.checksum to it.size }
        .values.filter { it.size > 1 }
        .map { g -> g.sortedBy { it.date } }
        .sortedByDescending { it[0].size * (it.size - 1) }
