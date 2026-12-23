package io.github.consti75.fichierm3.transfer

import android.app.job.JobParameters
import android.app.job.JobService
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * „Vom Nutzer gestartete Datenübertragung“ (Android 14+): läuft weiter, wenn die App geschlossen
 * wird, und ist nicht an die 6-Stunden-Grenze für Vordergrunddienste gebunden.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class TransferJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val manager = TransferManager.get(this)
        val notifications = TransferNotifications(this)
        fun show(running: List<Transfer>) = setNotification(
            params,
            TransferNotifications.SUMMARY_ID,
            notifications.summary(running),
            JOB_END_NOTIFICATION_POLICY_REMOVE,
        )
        show(emptyList())
        manager.hostStarted(TransferManager.Host.JOB)
        work = scope.launch {
            val ticker = launch { manager.whileRunning { show(it) } }
            do manager.drain(longRunning = true) while (!manager.hostMayStop(TransferManager.Host.JOB, true))
            ticker.cancel()
            manager.scheduleLeftovers()
            jobFinished(params, false)
        }
        return true
    }

    /** true = Android startet den Job wieder, sobald die Bedingungen (Netz) passen. */
    override fun onStopJob(params: JobParameters): Boolean {
        val manager = TransferManager.get(this)
        manager.hostStopped(TransferManager.Host.JOB)
        work?.cancel()
        if (params.stopReason == JobParameters.STOP_REASON_USER) {
            // Im Task-Manager beendet: nicht gleich wieder anfangen.
            TransferKind.entries.forEach { manager.pauseAll(it) }
            return false
        }
        // Von uns selbst abgebrochen (neue Netz-Einstellung): der neue Job ist schon eingeplant.
        if (params.stopReason == JobParameters.STOP_REASON_CANCELLED_BY_APP) return false
        return manager.hasQueued()
    }

    companion object {
        const val JOB_ID = 7001
    }
}
