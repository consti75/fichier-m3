package io.github.consti75.fichierm3

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App-Sperre über Fingerabdruck, Gesicht oder die Displaysperre des Geräts (nur Mittel von Android). */
object AppLock {
    /** Kurzes Wechseln (z. B. Dateiauswahl, Teilen) fragt nicht jedes Mal neu. */
    private const val GRACE_MS = 30_000L

    var locked by mutableStateOf(true)
        private set
    private var leftAt = 0L
    private var prompting = false

    fun available(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** Gesperrt ist nur, wenn die Funktion an ist und das Gerät überhaupt eine Displaysperre hat. */
    fun active(context: Context): Boolean = AppSettings.get(context).current.appLock && available(context)

    private var visible = 0

    /** Zählt die sichtbaren Fenster der App: Vom Player zurück zur Liste ist kein Verlassen. */
    val callbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) { if (visible++ == 0) entered(activity) }
        override fun onActivityStopped(activity: Activity) {
            visible = (visible - 1).coerceAtLeast(0)
            if (visible == 0) leftAt = SystemClock.elapsedRealtime()
        }
        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    internal fun entered(context: Context) {
        prompting = false
        if (!active(context)) locked = false
        else if (leftAt == 0L || SystemClock.elapsedRealtime() - leftAt > GRACE_MS) locked = true
    }

    fun unlocked() {
        locked = false
        prompting = false
    }

    /** Beim Einschalten: Die App ist gerade offen und bleibt es bis zum Verlassen. */
    fun enabledNow() { locked = false }

    fun prompt(activity: Activity, requestCode: Int) {
        if (prompting) return
        val title = activity.getString(R.string.lock_title)
        if (Build.VERSION.SDK_INT < 29) {
            @Suppress("DEPRECATION")
            val intent = activity.getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(title, null)
            @Suppress("DEPRECATION")
            if (intent != null) { prompting = true; activity.startActivityForResult(intent, requestCode) } else unlocked()
            return
        }
        val builder = BiometricPrompt.Builder(activity).setTitle(title)
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }
        prompting = true
        builder.build().authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = unlocked()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) { prompting = false }
            },
        )
    }

    fun promptFailed() { prompting = false }
}
