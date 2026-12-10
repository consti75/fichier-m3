package io.github.consti75.fichierm3.stats

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Lädt Seiten im unsichtbaren WebView und wartet nur, bis der Seitentext da ist (nicht auf Bilder,
 * Karten oder Werbung): Beim ersten Öffnen dauerte das vollständige Laden der 1fichier-Seiten sonst
 * länger als die Wartezeit. Bilder werden gar nicht geladen.
 *
 * Erkennung der neuen Seite: Vor dem Laden bekommt die alte Seite eine Markierung
 * (`window.__fm_old`); bereit ist, wer sie nicht hat, nicht `about:` ist und nicht mehr „loading“.
 */
internal class PageLoader(private val web: WebView) {

    init {
        @SuppressLint("SetJavaScriptEnabled")
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.blockNetworkImage = true
        CookieManager.getInstance().setAcceptCookie(true)
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                CookieManager.getInstance().flush()
            }
        }
    }

    /** Seite laden; false, wenn sie in [timeoutMs] nicht bereit war. */
    suspend fun load(url: String, timeoutMs: Long = 45_000): Boolean {
        mark()
        web.loadUrl(url)
        return awaitNewPage(timeoutMs)
    }

    /** Alte Seite markieren, dann [action] ausführen (z. B. Formular abschicken) und neue Seite abwarten. */
    suspend fun <T> navigate(timeoutMs: Long = 30_000, action: suspend () -> T): Pair<T, Boolean> {
        mark()
        val r = action()
        return r to awaitNewPage(timeoutMs)
    }

    private suspend fun mark() {
        js("window.__fm_old = true; 'ok'")
    }

    private suspend fun awaitNewPage(timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) {
            while (true) {
                val s = js(
                    "(location.href.indexOf('about:') !== 0 && !window.__fm_old && document.readyState !== 'loading') ? 'ready' : ''",
                )
                if (s == "ready") break
                delay(250)
            }
            delay(300)
            true
        } ?: false

    suspend fun js(script: String): String = suspendCancellableCoroutine { cont ->
        web.evaluateJavascript(script.trimIndent()) { result ->
            // Ergebnis ist JSON-kodiert (String in Anführungszeichen).
            val value = runCatching { JSONArray("[$result]").opt(0) }.getOrNull()
            if (cont.isActive) cont.resume(if (value == null || value == JSONObject.NULL) "" else value.toString())
        }
    }
}
