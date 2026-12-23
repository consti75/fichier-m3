package io.github.consti75.fichierm3

import android.app.Application
import io.github.consti75.fichierm3.backup.Backup
import io.github.consti75.fichierm3.transfer.FolderSync
import io.github.consti75.fichierm3.transfer.TransferManager
import io.github.consti75.fichierm3.transfer.TransferNotifications

class FichierApp : Application() {
    override fun onCreate() {
        super.onCreate()
        L.ctx = this
        registerActivityLifecycleCallbacks(AppLock.callbacks)
        TransferNotifications.createChannels(this)
        TransferManager.get(this).tidyUp()
        // Automatisches Sichern: Job (falls eingeschaltet) sicherstellen, z. B. nach einem Update der App.
        runCatching {
            Backup.get(this).schedule()
            FolderSync.get(this).schedule()
            AccountWatch.schedule(this)
        }
    }
}
