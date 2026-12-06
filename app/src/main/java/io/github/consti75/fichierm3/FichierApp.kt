package io.github.consti75.fichierm3

import android.app.Application
import io.github.consti75.fichierm3.transfer.TransferManager
import io.github.consti75.fichierm3.transfer.TransferNotifications

class FichierApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TransferNotifications.createChannels(this)
        if (Session.get(this).api.value != null) {
            TransferManager.get(this).restoreQueue()
        }
    }
}
