package io.github.consti75.fichierm3

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Hält den API-Zugang der ganzen App (Oberfläche und Hintergrund-Übertragungen). */
class Session private constructor(private val context: Context) {
    private val vault = KeyVault(context)
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val _demo = MutableStateFlow(prefs.getBoolean("demo", false))
    /** Demo-Modus: Beispieldaten statt des eigenen Kontos (für Screenshots). */
    val demo: StateFlow<Boolean> = _demo.asStateFlow()
    private val _api = MutableStateFlow(if (_demo.value) DemoApi() else vault.load()?.let { FichierApi(it) })
    val api: StateFlow<FichierApi?> = _api.asStateFlow()

    /** Entwickler-Optionen in den Einstellungen sichtbar (7× auf die Versionsnummer tippen). */
    var developer: Boolean
        get() = prefs.getBoolean("developer", false)
        set(value) { prefs.edit().putBoolean("developer", value).apply() }

    fun setDemo(on: Boolean) {
        prefs.edit().putBoolean("demo", on).apply()
        _demo.value = on
        _api.value = if (on) DemoApi() else vault.load()?.let { FichierApi(it) }
        FichierDocumentsProvider.notifyRootsChanged(context)
    }

    fun requireApi(): FichierApi = _api.value ?: throw ApiException(tr(R.string.err_not_logged_in))

    /** Anmelden mit API-Schlüssel: erst prüfen (Hauptordner laden), dann speichern. */
    suspend fun loginWithKey(key: String): Listing {
        val candidate = FichierApi(key.trim())
        val root = candidate.list(0)
        vault.save(key.trim())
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
