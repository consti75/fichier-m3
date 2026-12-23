package io.github.consti75.fichierm3.transfer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.consti75.fichierm3.MainActivity
import io.github.consti75.fichierm3.R

class TransferNotifications(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun idFor(transferId: String) = 1000 + (transferId.hashCode() and 0x7fffff)

    /** Eine Benachrichtigung für alles, was gerade läuft. */
    fun summary(running: List<Transfer>): Notification {
        val one = running.singleOrNull()
        val title = when {
            running.isEmpty() -> context.getString(R.string.status_waiting)
            one?.kind == TransferKind.DOWNLOAD -> context.getString(R.string.notif_downloading, one.name)
            one != null -> context.getString(R.string.notif_uploading, one.name)
            else -> context.getString(R.string.notif_many, running.size)
        }
        val done = running.sumOf { it.done }
        val total = running.sumOf { it.total.coerceAtLeast(it.done) }
        val speed = running.sumOf { it.speed }
        val known = running.isNotEmpty() && running.all { it.total > 0 }
        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(
                if (running.isNotEmpty() && running.all { it.kind == TransferKind.UPLOAD }) android.R.drawable.stat_sys_upload
                else android.R.drawable.stat_sys_download,
            )
            .setContentTitle(title)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openApp())
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setProgress(100, if (known) (done * 100 / total.coerceAtLeast(1)).toInt() else 0, !known)
        if (known) {
            builder.setContentText(
                "${Formatter.formatShortFileSize(context, done)} / ${Formatter.formatShortFileSize(context, total)}" +
                    if (speed > 0) " · ${Formatter.formatShortFileSize(context, speed)}/s" else "",
            )
        }
        return builder.build()
    }

    fun showSummary(running: List<Transfer>) = notify(SUMMARY_ID, summary(running))

    /** Große Dateien schaffen es im Hintergrund nicht: App öffnen lässt sie ohne Zeitgrenze weiterlaufen. */
    fun openAppToContinue(count: Int) = notify(
        STUCK_ID,
        NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(context.getString(R.string.notif_stuck_title, count))
            .setContentText(context.getString(R.string.notif_stuck_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.notif_stuck_text)))
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build(),
    )

    fun cancelStuck() = manager.cancel(STUCK_ID)

    fun finished(t: Transfer, success: Boolean) {
        val title = when {
            success && t.kind == TransferKind.DOWNLOAD -> context.getString(R.string.notif_download_done)
            success -> context.getString(R.string.notif_upload_done)
            t.kind == TransferKind.DOWNLOAD -> context.getString(R.string.notif_download_failed)
            else -> context.getString(R.string.notif_upload_failed)
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(if (success) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(if (success) t.name else "${t.name}: ${t.error.orEmpty()}")
            .setAutoCancel(true)
        val open = if (success && t.kind == TransferKind.DOWNLOAD) TransferManager.get(context).openIntent(t) else null
        builder.setContentIntent(
            if (open != null) {
                PendingIntent.getActivity(context, idFor(t.id), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            } else {
                openApp()
            },
        )
        notify(idFor(t.id) + 1, builder.build())
    }

    /** Prüfsumme stimmt nicht: die Datei auf dem Gerät ist wohl beschädigt. */
    fun damaged(t: Transfer) = notify(idFor(t.id) + 1, simple(android.R.drawable.stat_notify_error, context.getString(R.string.check_bad), t.name).build())

    /** Hinweise zum Konto (Premium läuft ab, Speicher fast voll). */
    fun account(text: String) = notify(ACCOUNT_ID, simple(android.R.drawable.stat_notify_error, context.getString(R.string.warnings), text).build())

    private fun simple(icon: Int, title: String, text: String) = NotificationCompat.Builder(context, CHANNEL_DONE)
        .setSmallIcon(icon)
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setAutoCancel(true)
        .setContentIntent(openApp())

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_TRANSFERS, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notify(id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching { manager.notify(id, notification) }
    }

    companion object {
        const val SUMMARY_ID = 900
        private const val STUCK_ID = 901
        private const val ACCOUNT_ID = 902
        const val CHANNEL_PROGRESS = "transfers"
        const val CHANNEL_DONE = "transfers_done"

        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, context.getString(R.string.channel_progress), NotificationManager.IMPORTANCE_LOW),
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, context.getString(R.string.channel_done), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }
}
