package io.github.consti75.fichierm3

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Wählbares App-Symbol. Jedes Symbol ist ein eigener Eintrag (activity-alias) im Manifest, genau einer
 * ist eingeschaltet. Der Standard heißt wie die frühere Haupt-Activity: So bleibt das Symbol auf dem
 * Startbildschirm bei einem Update der App liegen.
 */
enum class AppIcon(val alias: String, val icon: Int, val label: Int) {
    WHITE("MainActivity", R.mipmap.ic_launcher, R.string.icon_white),
    DARK("IconDark", R.mipmap.ic_launcher_dark, R.string.icon_dark),
    BLUE("IconBlue", R.mipmap.ic_launcher_blue, R.string.icon_blue),
    SUNSET("IconSunset", R.mipmap.ic_launcher_sunset, R.string.icon_sunset),
    ;

    private fun component(context: Context) = ComponentName(context.packageName, "io.github.consti75.fichierm3.$alias")

    companion object {
        fun current(context: Context): AppIcon = entries.firstOrNull {
            context.packageManager.getComponentEnabledSetting(it.component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: WHITE

        fun set(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            // Erst das neue einschalten, damit die App nie ohne Symbol dasteht.
            pm.setComponentEnabledSetting(icon.component(context), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            entries.filter { it != icon }.forEach {
                pm.setComponentEnabledSetting(it.component(context), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
