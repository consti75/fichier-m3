package io.github.consti75.fichierm3

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes

/**
 * Übersetzte Texte überall abrufen (auch außerhalb von Compose).
 * [ctx] ist die aktuelle Activity (richtige Sprache) bzw. sonst die Application.
 */
object L {
    @Volatile lateinit var ctx: Context

    /** Sprachen der App: Code (BCP 47) und Name in der eigenen Sprache. */
    val languages = listOf(
        "de" to "Deutsch",
        "en" to "English",
        "fr" to "Français",
        "es" to "Español",
        "it" to "Italiano",
        "pt" to "Português",
        "nl" to "Nederlands",
        "pl" to "Polski",
        "hr" to "Hrvatski",
        "ru" to "Русский",
        "tr" to "Türkçe",
        "ja" to "日本語",
        "zh-CN" to "中文（简体）",
    )

    /** Gewählte App-Sprache oder null = Systemsprache (Android 13+). */
    fun current(context: Context): String? {
        if (Build.VERSION.SDK_INT < 33) return null
        val list = context.getSystemService(LocaleManager::class.java).applicationLocales
        return if (list.isEmpty) null else list[0].toLanguageTag()
    }

    fun set(context: Context, tag: String?) {
        if (Build.VERSION.SDK_INT < 33) return
        context.getSystemService(LocaleManager::class.java).applicationLocales =
            if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }
}

fun tr(@StringRes id: Int): String = L.ctx.getString(id)

fun tr(@StringRes id: Int, vararg args: Any): String = L.ctx.getString(id, *args)
