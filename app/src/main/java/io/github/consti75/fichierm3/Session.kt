package io.github.consti75.fichierm3

import io.github.consti75.fichierm3.player.ImageCache
import io.github.consti75.fichierm3.player.PlayerHub
import io.github.consti75.fichierm3.reader.ReadMarks
import io.github.consti75.fichierm3.stats.StatsHistory
import io.github.consti75.fichierm3.transfer.FolderSync
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Hält den API-Zugang der ganzen App (Oberfläche und Hintergrund-Übertragungen). */
class Session private constructor(private val context: Context) {
    val vault = KeyVault(context)
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val _demo = MutableStateFlow(prefs.getBoolean("demo", false))
    /** Demo-Modus: Beispieldaten statt des eigenen Kontos (für Screenshots). */
    val demo: StateFlow<Boolean> = _demo.asStateFlow()
    private val _api = MutableStateFlow(if (_demo.value) DemoApi() else storedApi())
    val api: StateFlow<FichierApi?> = _api.asStateFlow()

    /** Zugang mit gespeichertem Schlüssel; entschlüsselt wird erst bei der ersten Anfrage. */
    private fun storedApi(): FichierApi? =
        if (vault.exists()) FichierApi { vault.load() ?: throw ApiException(tr(R.string.err_unauthorized), 401) } else null

    /** Entwickler-Optionen in den Einstellungen sichtbar (7× auf die Versionsnummer tippen). */
    var developer: Boolean
        get() = prefs.getBoolean("developer", false)
        set(value) { prefs.edit().putBoolean("developer", value).apply() }

    /** Gemerkte Dateilisten gehören zum Konto: bei jedem Wechsel löschen. */
    private fun clearLocalData() {
        ListingStore.get(context).clear()
        AccountIndex.get(context).clear()
    }

    fun setDemo(on: Boolean) {
        clearLocalData()
        prefs.edit().putBoolean("demo", on).apply()
        _demo.value = on
        _api.value = if (on) DemoApi() else storedApi()
        FichierDocumentsProvider.notifyRootsChanged(context)
    }

    fun requireApi(): FichierApi = _api.value ?: throw ApiException(tr(R.string.err_not_logged_in))

    /** Anmelden mit API-Schlüssel: erst prüfen (Hauptordner laden), dann speichern. */
    suspend fun loginWithKey(key: String): Listing {
        val candidate = FichierApi(key.trim())
        val root = candidate.list(0)
        vault.save(key.trim())
        clearLocalData()
        prefs.edit().putBoolean("demo", false).apply()
        _demo.value = false
        _api.value = candidate
        FichierDocumentsProvider.notifyRootsChanged(context)
        return root
    }

    /** Anmelden per QR-Code aus „Einstellungen → Verknüpfte Geräte“ auf 1fichier.com. */
    suspend fun loginWithQr(token: String): Listing {
        val clean = token.trim()
        FichierApi.registerDevice(clean, deviceName())
        return loginWithKey(clean)
    }

    fun logout() {
        if (_demo.value) { setDemo(false); return }
        vault.clear()
        clearLocalData()
        // Was zum alten Konto gehört, nicht liegen lassen.
        FolderSync.get(context).clear()
        StatsHistory.get(context).clear()
        ImageCache.get(context).clear()
        ReadMarks.get(context).clear()
        PlayerHub.get(context).forget()
        Marks.get(context).clear()
        AppSettings.get(context).update { it.copy(startFolder = "") }
        StorageWidget.update(context, null)
        AccountWatch.schedule(context)
        _api.value = null
        FichierDocumentsProvider.notifyRootsChanged(context)
    }

    companion object {
        @Volatile private var instance: Session? = null
        fun get(context: Context): Session =
            instance ?: synchronized(this) {
                instance ?: Session(context.applicationContext).also { instance = it }
            }

        /** Name, unter dem das Gerät in der 1fichier-Geräteliste erscheint. */
        fun deviceName(): String {
            val model = Build.MODEL.orEmpty()
            val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
            val base = if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model"
            val clean = base.filter { it.isLetterOrDigit() }.take(40)
            val suffix = (1..4).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString("")
            return "FichierM3$clean$suffix"
        }
    }
}
