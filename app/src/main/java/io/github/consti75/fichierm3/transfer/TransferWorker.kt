package io.github.consti75.fichierm3.transfer

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Arbeitet die Warteschlange im Hintergrund ab (bis Android 13 immer, danach nur, wenn die App
 * nicht sichtbar ist, z. B. beim automatischen Sichern). Siehe [TransferManager].
 */
class TransferWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val manager = TransferManager.get(context)
    private val notifications = TransferNotifications(context)

    override suspend fun doWork(): Result = coroutineScope {
        manager.hostStarted(TransferManager.Host.WORKER)
        try {
            // Aus dem Hintergrund verbietet Android 12+ den Vordergrunddienst meist: dann bleiben nur Minuten.
            val foreground = runCatching { setForeground(getForegroundInfo()) }.isSuccess
            val ticker = launch { manager.whileRunning { if (foreground) notifications.showSummary(it) } }
            do manager.drain(foreground) while (!manager.hostMayStop(TransferManager.Host.WORKER, foreground))
            ticker.cancel()
            val stuck = manager.stuckInBackground()
            if (stuck > 0) notifications.openAppToContinue(stuck)
            manager.scheduleLeftovers()
            Result.success()
        } finally {
            manager.hostStopped(TransferManager.Host.WORKER)
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = notifications.summary(emptyList())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(TransferNotifications.SUMMARY_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(TransferNotifications.SUMMARY_ID, notification)
        }
    }
}
