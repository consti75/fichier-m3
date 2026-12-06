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

    fun progress(t: Transfer): Notification {
        val title = when (t.kind) {
            TransferKind.DOWNLOAD -> context.getString(R.string.notif_downloading, t.name)
            TransferKind.UPLOAD -> context.getString(R.string.notif_uploading, t.name)
        }
        val text = if (t.total > 0) {
            "${Formatter.formatShortFileSize(context, t.done)} / ${Formatter.formatShortFileSize(context, t.total)}" +
                if (t.speed > 0) " · ${Formatter.formatShortFileSize(context, t.speed)}/s" else ""
        } else {
            context.getString(R.string.status_waiting)
        }
        return NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(if (t.kind == TransferKind.DOWNLOAD) android.R.drawable.stat_sys_download else android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openApp())
            .setProgress(100, (t.progress * 100).toInt(), t.total <= 0)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    fun showProgress(t: Transfer) = notify(idFor(t.id), progress(t))

    fun cancelProgress(transferId: String) = manager.cancel(idFor(transferId))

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
