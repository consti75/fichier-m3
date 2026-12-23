package io.github.consti75.fichierm3

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SortOrder { NAME, DATE, SIZE, TYPE }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class StartPage { FILES, FAVORITES, TRANSFERS }

/** Was Wischen über eine Zeile auslöst. */
enum class SwipeAction { NONE, FAVORITE, DOWNLOAD, SHARE, SELECT, DELETE }

data class Settings(
    val parallelDownloads: Int = 2,
    val parallelUploads: Int = 2,
    val wifiOnly: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val glassBlur: Boolean = true,
    /** Unschärfe gröber berechnen: flüssiger, weniger Akku. */
    val blurSaver: Boolean = false,
    val barLabels: Boolean = true,
    val sort: SortOrder = SortOrder.NAME,
    val sortDescending: Boolean = false,
    val grid: Boolean = false,
    /** Antippen spielt Musik/Videos ab und zeigt Bilder, statt das Menü zu öffnen. */
    val tapOpens: Boolean = true,
    /** Downloads mit der Prüfsumme von 1fichier vergleichen. */
    val verifyDownloads: Boolean = true,
    /** Hinweis, wenn Premium abläuft oder der Speicher voll wird. */
    val accountWarnings: Boolean = true,
    /** Dunkles Design mit echtem Schwarz. */
    val pureBlack: Boolean = false,
    /** Akzentfarbe als Farbton 0…359, -1 = Standard (gilt nur ohne Farben vom Hintergrundbild). */
    val accent: Int = -1,
    val startPage: StartPage = StartPage.FILES,
    /** Eigener Startordner als Pfad (JSON), leer = Meine Dateien. */
    val startFolder: String = "",
    /** Ausgeblendete Menüpunkte ([MenuAction.id]). */
    val hiddenActions: Set<String> = emptySet(),
    val swipeRight: SwipeAction = SwipeAction.FAVORITE,
    val swipeLeft: SwipeAction = SwipeAction.NONE,
    val appLock: Boolean = false,
    /** Beim Öffnen nach neuen Versionen auf GitHub schauen ([Updater]). */
    val updateCheck: Boolean = true,
)

/** Einfache Einstellungen in SharedPreferences, als StateFlow für die Oberfläche. */
class AppSettings private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<Settings> = _state.asStateFlow()
    val current get() = _state.value

    fun update(change: (Settings) -> Settings) {
        val next = change(_state.value).let {
            it.copy(
                parallelDownloads = it.parallelDownloads.coerceIn(1, 5),
                parallelUploads = it.parallelUploads.coerceIn(1, 5),
            )
        }
        _state.value = next
        prefs.edit()
            .putInt("parallel_downloads", next.parallelDownloads)
            .putInt("parallel_uploads", next.parallelUploads)
            .putBoolean("wifi_only", next.wifiOnly)
            .putString("theme", next.theme.name)
            .putBoolean("dynamic_color", next.dynamicColor)
            .putBoolean("glass_blur", next.glassBlur)
            .putBoolean("blur_saver", next.blurSaver)
            .putBoolean("bar_labels", next.barLabels)
            .putString("sort", next.sort.name)
            .putBoolean("sort_desc", next.sortDescending)
            .putBoolean("grid", next.grid)
            .putBoolean("tap_opens", next.tapOpens)
            .putBoolean("verify", next.verifyDownloads)
            .putBoolean("account_warnings", next.accountWarnings)
            .putBoolean("pure_black", next.pureBlack)
            .putInt("accent", next.accent)
            .putString("start_page", next.startPage.name)
            .putString("start_folder", next.startFolder)
            .putStringSet("hidden_actions", next.hiddenActions)
            .putString("swipe_right", next.swipeRight.name)
            .putString("swipe_left", next.swipeLeft.name)
            .putBoolean("app_lock", next.appLock)
            .putBoolean("update_check", next.updateCheck)
            .apply()
    }

    private fun read() = Settings(
        parallelDownloads = prefs.getInt("parallel_downloads", 2),
        parallelUploads = prefs.getInt("parallel_uploads", 2),
        wifiOnly = prefs.getBoolean("wifi_only", false),
        theme = enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM),
        dynamicColor = prefs.getBoolean("dynamic_color", true),
        glassBlur = prefs.getBoolean("glass_blur", true),
        blurSaver = prefs.getBoolean("blur_saver", false),
        barLabels = prefs.getBoolean("bar_labels", true),
        sort = enumOr(prefs.getString("sort", null), SortOrder.NAME),
        sortDescending = prefs.getBoolean("sort_desc", false),
        grid = prefs.getBoolean("grid", false),
        tapOpens = prefs.getBoolean("tap_opens", true),
        verifyDownloads = prefs.getBoolean("verify", true),
        accountWarnings = prefs.getBoolean("account_warnings", true),
        pureBlack = prefs.getBoolean("pure_black", false),
        accent = prefs.getInt("accent", -1),
        startPage = enumOr(prefs.getString("start_page", null), StartPage.FILES),
        startFolder = prefs.getString("start_folder", "").orEmpty(),
        hiddenActions = prefs.getStringSet("hidden_actions", null)?.toSet().orEmpty(),
        swipeRight = enumOr(prefs.getString("swipe_right", null), SwipeAction.FAVORITE),
        swipeLeft = enumOr(prefs.getString("swipe_left", null), SwipeAction.NONE),
        appLock = prefs.getBoolean("app_lock", false),
        updateCheck = prefs.getBoolean("update_check", true),
    )

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    companion object {
        @Volatile private var instance: AppSettings? = null
        fun get(context: Context): AppSettings =
            instance ?: synchronized(this) {
                instance ?: AppSettings(context.applicationContext).also { instance = it }
            }
    }
}
