package io.github.consti75.fichierm3

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.view.View
import android.widget.RemoteViews

/** Widget: belegter Speicher und Schnellzugriffe. Zeigt den letzten bekannten Stand, fragt selbst nichts ab. */
class StorageWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

        /** Neue Zahlen vom Konto merken und anzeigen; null = abgemeldet. */
        fun update(context: Context, info: AccountInfo?) {
            val edit = prefs(context).edit().clear()
            if (info != null) edit.putLong("hot", info.hotStorage).putLong("cold", info.coldStorage).putLong("max", info.allowedColdStorage)
                .putLong("at", System.currentTimeMillis())
            edit.apply()
            val manager = AppWidgetManager.getInstance(context) ?: return
            ids(context).forEach { manager.updateAppWidget(it, views(context)) }
        }

        private fun ids(context: Context) =
            AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, StorageWidget::class.java)) ?: IntArray(0)

        /** Liegt ein Widget auf dem Startbildschirm, dessen Zahlen älter als eine Stunde sind? */
        fun wantsUpdate(context: Context): Boolean =
            runCatching { ids(context).isNotEmpty() && System.currentTimeMillis() - prefs(context).getLong("at", 0) > 3_600_000 }.getOrDefault(false)

        internal fun views(context: Context): RemoteViews {
            val p = prefs(context)
            val v = RemoteViews(context.packageName, R.layout.widget_storage)
            fun size(n: Long) = Formatter.formatShortFileSize(context, n)
            if (!p.contains("hot")) {
                v.setTextViewText(R.id.widget_hot, context.getString(R.string.widget_empty))
                v.setViewVisibility(R.id.widget_cold, View.GONE)
                v.setViewVisibility(R.id.widget_bar, View.GONE)
            } else {
                val cold = p.getLong("cold", 0)
                val max = p.getLong("max", 0)
                v.setTextViewText(R.id.widget_hot, context.getString(R.string.hot_storage) + ": " + size(p.getLong("hot", 0)))
                v.setViewVisibility(R.id.widget_cold, View.VISIBLE)
                v.setTextViewText(
                    R.id.widget_cold,
                    context.getString(R.string.cold_storage) + ": " +
                        if (max > 0) context.getString(R.string.x_of_y, size(cold), size(max)) else size(cold),
                )
                v.setViewVisibility(R.id.widget_bar, if (max > 0) View.VISIBLE else View.GONE)
                if (max > 0) v.setProgressBar(R.id.widget_bar, 1000, (cold * 1000 / max).toInt().coerceIn(0, 1000), false)
            }
            fun open(code: Int, action: String?) = PendingIntent.getActivity(
                context, 700 + code,
                Intent(context, AppActivity::class.java).setAction("widget.$code").putExtra(AppActivity.EXTRA_ACTION, action)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.widget_root, open(0, null))
            v.setOnClickPendingIntent(R.id.widget_search, open(1, AppActivity.ACTION_SEARCH))
            v.setOnClickPendingIntent(R.id.widget_favorites, open(2, AppActivity.ACTION_FAVORITES))
            v.setOnClickPendingIntent(R.id.widget_links, open(3, AppActivity.ACTION_LINKS))
            v.setOnClickPendingIntent(R.id.widget_transfers, open(4, AppActivity.ACTION_TRANSFERS))
            return v
        }
    }
}
