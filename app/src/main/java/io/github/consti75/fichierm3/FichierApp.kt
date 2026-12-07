package io.github.consti75.fichierm3

import android.app.Application
import io.github.consti75.fichierm3.backup.Backup
import io.github.consti75.fichierm3.transfer.TransferManager
import io.github.consti75.fichierm3.transfer.TransferNotifications

class FichierApp : Application() {
    override fun onCreate() {
        super.onCreate()
        L.ctx = this
        TransferNotifications.createChannels(this)
        if (Session.get(this).api.value != null) {
            TransferManager.get(this).restoreQueue()
        }
        // Automatisches Sichern: Job (falls eingeschaltet) sicherstellen, z. B. nach einem Update der App.
        runCatching { Backup.get(this).schedule() }
    }
}
