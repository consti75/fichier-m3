@file:androidx.annotation.OptIn(UnstableApi::class)

package io.github.consti75.fichierm3.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import io.github.consti75.fichierm3.MainActivity

/**
 * Hält die Wiedergabe im Hintergrund am Leben und zeigt die Mediensteuerung (Benachrichtigung,
 * Sperrbildschirm, Kopfhörertasten). Der Player selbst gehört [PlayerHub].
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        running = this
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(android.R.drawable.ic_media_play) })
        attach()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        attach()
        super.onStartCommand(intent, flags, startId)
        // Nach einem Neustart des Prozesses gibt es keine Warteschlange mehr.
        return START_NOT_STICKY
    }

    /** Sitzung für den aktuellen Player; nach dem Beenden gibt es beim nächsten Titel einen neuen. */
    private fun attach() {
        val player = PlayerHub.get(this).player()
        if (session?.player === player) return
        detach()
        val open = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).build().also(::addSession)
    }

    private fun detach() {
        session?.let { if (isSessionAdded(it)) removeSession(it); it.release() }
        session = null
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** App weggewischt: Musik läuft weiter, eine pausierte Wiedergabe endet. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val hub = PlayerHub.get(this)
        if (hub.state.value.video || !hub.state.value.playing) hub.stop()
    }

    override fun onDestroy() {
        if (running === this) running = null
        detach()
        super.onDestroy()
    }

    companion object {
        @android.annotation.SuppressLint("StaticFieldLeak") // nur solange der Dienst läuft
        private var running: PlaybackService? = null

        /** Sitzung schließen, bevor der Player freigegeben wird. */
        fun release() {
            running?.apply { detach(); stopSelf() }
        }
    }
}
