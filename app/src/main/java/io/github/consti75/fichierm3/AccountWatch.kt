package io.github.consti75.fichierm3

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.consti75.fichierm3.transfer.TransferNotifications
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/** Hinweise zum Konto: Premium läuft bald ab, Speicher fast voll. */
object AccountWatch {
    private const val WORK = "account-watch"
    const val DAYS_BEFORE = 14
    private const val FULL_PERCENT = 90

    fun daysLeft(info: AccountInfo, today: LocalDate = LocalDate.now(ZoneId.of("Europe/Paris"))): Long? =
        runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(info.subscriptionEnd.take(10))) }.getOrNull()

    /** Belegter Cold Storage in Prozent (Hot Storage hat keine Grenze). */
    fun usedPercent(info: AccountInfo): Int? {
        if (info.allowedColdStorage <= 0) return null
        return (info.coldStorage * 100 / info.allowedColdStorage).toInt().coerceAtLeast(0)
    }

    /** Aktuelle Hinweise als fertige Texte. */
    fun warnings(info: AccountInfo): List<String> = buildList {
        daysLeft(info)?.let { d ->
            if (d < 0) add(tr(R.string.warn_premium_over))
            else if (d <= DAYS_BEFORE) add(tr(R.string.warn_premium, d.toInt()))
        }
        if (info.overQuota) add(tr(R.string.warn_over_quota))
        else usedPercent(info)?.let { if (it >= FULL_PERCENT) add(tr(R.string.warn_storage, it)) }
    }

    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        if (!AppSettings.get(context).current.accountWarnings || Session.get(context).api.value == null) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<AccountWatchWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Eine Meldung mit demselben Inhalt höchstens alle 3 Tage. */
    internal fun shouldNotify(context: Context, info: AccountInfo): Boolean {
        val prefs = context.getSharedPreferences("account_watch", Context.MODE_PRIVATE)
        val state = "${daysLeft(info)?.let { it <= DAYS_BEFORE }}|${info.overQuota}|${(usedPercent(info) ?: 0) >= FULL_PERCENT}"
        val now = System.currentTimeMillis()
        if (prefs.getString("state", null) == state && now - prefs.getLong("at", 0) < 3 * 86_400_000L) return false
        prefs.edit().putString("state", state).putLong("at", now).apply()
        return true
    }
}

class AccountWatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val session = Session.get(applicationContext)
        val api = session.api.value ?: return Result.success()
        if (session.demo.value) return Result.success()
        val info = runCatching { api.accountInfo() }.getOrNull() ?: return Result.success() // morgen wieder
        StorageWidget.update(applicationContext, info)
        val warnings = AccountWatch.warnings(info)
        if (warnings.isNotEmpty() && AccountWatch.shouldNotify(applicationContext, info)) {
            TransferNotifications(applicationContext).account(warnings.joinToString("\n"))
        }
        return Result.success()
    }
}
