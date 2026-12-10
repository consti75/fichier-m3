package io.github.consti75.fichierm3.stats

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/** Eine Laufzeit mit Preis, z. B. „1 year“ – „€30“ (statt „€60“), „-50 % · €30/year“. */
data class PlanPrice(
    val duration: String,
    val price: String,
    val old: String? = null,
    val meta: String = "",
    val tag: String = "",
    val url: String = "",
    val best: Boolean = false,
)

/** Ein Tarif (Premium Light, Premium, GOLD, CDN …) mit Leistungen und Laufzeiten. */
data class PlanCard(
    val name: String,
    val subtitle: String = "",
    val badge: String = "",
    val current: Boolean = false,
    val features: List<String> = emptyList(),
    val fromPrice: String = "",
    val notice: String = "",
    val prices: List<PlanPrice> = emptyList(),
)

/** Die ausgelesene Preisseite. */
data class PricePage(val promo: String, val promoUrl: String, val plans: List<PlanCard>, val notes: List<String>)

/**
 * Liest die Preisseite von 1fichier (tarifs.html) unsichtbar im Hintergrund und macht daraus
 * [LiveOffer]s für eine eigene Ansicht. Gekauft wird weiter nur auf der Seite von 1fichier.
 *
 * Der Aufbau der Seite ist nicht dokumentiert. Erkannt werden alle Preise (Zahl mit €) samt
 * Umgebung: in Tabellen Zeilen- und Spaltenkopf, sonst die nächste Überschrift und die Zeile.
 * Durchgestrichene Preise gelten als alter Preis.
 */
class WebPrices(private val web: WebView) {
    private var pageLoaded: CompletableDeferred<String>? = null
    var lastRaw: String = ""
        private set

    init {
        @SuppressLint("SetJavaScriptEnabled")
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                if (url.isNullOrEmpty() || url.startsWith("about:")) return
                pageLoaded?.complete(url)
            }
        }
    }

    suspend fun read(): PricePage? {
        val done = CompletableDeferred<String>()
        pageLoaded = done
        web.loadUrl(URL)
        withTimeout(30_000) { done.await() }
        delay(1000) // Preise werden evtl. per Skript eingesetzt
        lastRaw = js(PRICES_JS)
        return runCatching { parsePricePage(JSONObject(lastRaw)) }.getOrNull()
    }

    suspend fun diagnostics(): String {
        val page = runCatching { js(PAGE_HTML_JS) }.getOrDefault("")
        return "Fichier M3 ${io.github.consti75.fichierm3.BuildConfig.VERSION_NAME} prices diagnostics\n--- prices ---\n$lastRaw\n--- page html ---\n$page"
            .replace(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""), "<email>")
            .replace(Regex("""\b\d{1,3}(\.\d{1,3}){3}\b"""), "<ip>")
            .take(250_000)
    }

    private suspend fun js(script: String): String = suspendCancellableCoroutine { cont ->
        web.evaluateJavascript(script.trimIndent()) { result ->
            val value = runCatching { JSONArray("[$result]").opt(0) }.getOrNull()
            cont.resume(if (value == null || value == JSONObject.NULL) "" else value.toString())
        }
    }

    companion object {
        const val URL = "https://1fichier.com/tarifs.html"

        /**
         * Seiten-HTML für die Diagnose: ohne Skripte/Stile/Bilddaten, nur aussagekräftige Attribute;
         * unsichtbare Elemente bekommen `data-fm-hidden`, damit man Reiter/Umschalter erkennt.
         */
        private val PAGE_HTML_JS = """
            (function(){
              var all = document.body.querySelectorAll('*');
              all.forEach(function(e){
                var hidden = !e.getClientRects().length || (e.checkVisibility && !e.checkVisibility({opacityProperty: true, visibilityProperty: true}));
                if (hidden) e.setAttribute('data-fm-hidden', '1');
              });
              var c = document.body.cloneNode(true);
              all.forEach(function(e){ e.removeAttribute('data-fm-hidden'); });
              c.querySelectorAll('script,style,svg,noscript,iframe,link,meta,img').forEach(function(e){ e.remove(); });
              c.querySelectorAll('*').forEach(function(e){
                for (var i = e.attributes.length - 1; i >= 0; i--) {
                  var n = e.attributes[i].name, v = e.attributes[i].value;
                  if (!/^(class|id|hidden|aria-hidden|style|href|role|for|name|value|type|checked|selected|data-[\w-]+)$/.test(n)) e.removeAttribute(n);
                  else if (v.length > 120) e.setAttribute(n, v.slice(0, 120));
                }
              });
              return c.innerHTML.replace(/\s+/g, ' ').slice(0, 200000);
            })()
        """

        /** Aufbau von tarifs.html (Stand Dezember 2026): `.tier` (Stufen) und `.plans` mit `a.plan`. */
        internal val PRICES_JS = """
            (function(){
              function t(e){ return e ? (e.textContent || '').replace(/\s+/g, ' ').trim() : ''; }
              var promoA = document.querySelector('#promobar a');
              var promoBar = document.querySelector('#promobar');
              var promoVisible = promoBar && promoBar.getClientRects().length;
              var tiers = Array.prototype.slice.call(document.querySelectorAll('.tier')).map(function(e){
                return {name: t(e.querySelector('.tier-name')), from: t(e.querySelector('.tier-from')), badge: t(e.querySelector('.tier-badge')),
                  feat: t(e.querySelector('.tier-feat')), price: t(e.querySelector('.tier-price')), current: e.classList.contains('current')};
              });
              var sections = Array.prototype.slice.call(document.querySelectorAll('.plans')).map(function(p){
                var h = p.previousElementSibling, notice = '', desc = '', after = '';
                while (h && !/^H[1-4]$/.test(h.tagName)) {
                  if (h.classList.contains('notice')) notice = t(h);
                  if (h.classList.contains('tier-notes')) desc = t(h);
                  h = h.previousElementSibling;
                }
                var n = p.nextElementSibling;
                if (n && n.classList.contains('tier-notes')) after = t(n);
                var plans = Array.prototype.slice.call(p.querySelectorAll('a.plan')).map(function(a){
                  return {dur: t(a.querySelector('.plan-dur')), now: t(a.querySelector('.plan-now')), was: t(a.querySelector('.plan-was')),
                    meta: t(a.querySelector('.plan-meta')), tag: t(a.querySelector('.promo-tag')), href: a.href, best: a.classList.contains('best')};
                });
                return {title: t(h), notice: notice, desc: desc, after: after, plans: plans};
              });
              var notes = Array.prototype.slice.call(document.querySelectorAll('.tier-notes p')).map(t);
              return JSON.stringify({title: document.title, lang: document.documentElement.lang || '',
                promo: promoVisible ? t(promoA) : '', promoUrl: promoA ? promoA.href : '', tiers: tiers, sections: sections, notes: notes});
            })()
        """
    }
}

private fun JSONObject.str(k: String) = optString(k).trim()

/** Ergebnis von PRICES_JS in Tarif-Karten umwandeln: Stufe und gleichnamiger Preisblock gehören zusammen. */
internal fun parsePricePage(o: JSONObject): PricePage? {
    val tiers = o.optJSONArray("tiers") ?: JSONArray()
    val sections = o.optJSONArray("sections") ?: JSONArray()
    val bySection = LinkedHashMap<String, JSONObject>()
    for (i in 0 until sections.length()) sections.optJSONObject(i)?.let { bySection[it.str("title")] = it }

    fun prices(sec: JSONObject?): List<PlanPrice> {
        val plans = sec?.optJSONArray("plans") ?: return emptyList()
        return (0 until plans.length()).mapNotNull { plans.optJSONObject(it) }.filter { it.str("dur").isNotEmpty() }.map {
            PlanPrice(
                duration = it.str("dur"),
                price = it.str("now"),
                old = it.str("was").ifEmpty { null },
                meta = it.str("meta"),
                tag = it.str("tag"),
                url = it.str("href").takeIf { u -> u.startsWith("https://1fichier.com/") }.orEmpty(),
                best = it.optBoolean("best"),
            )
        }
    }

    val cards = ArrayList<PlanCard>()
    val used = HashSet<String>()
    for (i in 0 until tiers.length()) {
        val t = tiers.optJSONObject(i) ?: continue
        val name = t.str("name").ifEmpty { continue }
        val sec = bySection[name]
        val price = t.str("price")
        // Kostenlose Stufen (Besucher, Registriert) ohne Preisblock weglassen
        if (sec == null && !price.contains('€')) continue
        if (sec != null) used += name
        cards += PlanCard(
            name = name,
            subtitle = t.str("from"),
            badge = t.str("badge"),
            current = t.optBoolean("current"),
            features = t.str("feat").split(" · ").map { it.trim() }.filter { it.isNotEmpty() },
            fromPrice = price,
            notice = sec?.str("notice").orEmpty(),
            prices = prices(sec),
        )
    }
    for ((title, sec) in bySection) {
        if (title in used || title.isEmpty()) continue
        val p = prices(sec)
        if (p.isEmpty()) continue
        cards += PlanCard(
            name = title,
            subtitle = sec.str("desc"),
            notice = listOf(sec.str("notice"), sec.str("after")).filter { it.isNotEmpty() }.joinToString("\n"),
            prices = p,
        )
    }
    val inCards = (0 until sections.length()).mapNotNull { sections.optJSONObject(it) }.flatMap { listOf(it.str("desc"), it.str("after")) }.toSet()
    if (cards.isEmpty()) return null
    val notes = o.optJSONArray("notes")?.let { n -> (0 until n.length()).map { n.optString(it).trim() } }.orEmpty()
        .filter { it.isNotEmpty() && !it.startsWith("*") && it !in inCards }
    // eigener Tarif zuerst, sonst Reihenfolge der Seite
    val sorted = cards.sortedByDescending { it.current }
    return PricePage(o.str("promo"), o.str("promoUrl").takeIf { it.startsWith("https://1fichier.com/") }.orEmpty(), sorted, notes)
}
