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

/** Ein Preis aus der Preisseite, z. B. „1 an“ – „30 €“ (alt „60 €“). */
data class PriceRow(val label: String, val price: String, val old: String? = null)

/** Ein Angebot (Premium, GOLD, Cold Storage …) mit seinen Preisen. */
data class LiveOffer(val name: String, val rows: List<PriceRow>)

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
                pageLoaded?.complete(url.orEmpty())
            }
        }
    }

    suspend fun read(): List<LiveOffer> {
        val done = CompletableDeferred<String>()
        pageLoaded = done
        web.loadUrl(URL)
        withTimeout(30_000) { done.await() }
        delay(1000) // Preise werden evtl. per Skript eingesetzt
        lastRaw = js(PRICES_JS)
        return runCatching { parsePrices(JSONObject(lastRaw)) }.getOrDefault(emptyList())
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

        internal val PRICES_JS = """
            (function(){
              var re = /(\d{1,5}(?:[.,]\d{1,2})?)\s*(?:€|EUR)|€\s*(\d{1,5}(?:[.,]\d{1,2})?)/;
              var reAll = new RegExp(re.source, 'g');
              var instead = /(au lieu|instead|statt|invece|en vez|em vez|in plaats|zamiast|umjesto|вместо|yerine|代わり|原价)/i;
              function txt(e){ return (e ? (e.innerText || e.textContent || '') : '').replace(/\s+/g, ' ').trim(); }
              function struck(e){
                for (var n = e; n && n !== document.body; n = n.parentElement) {
                  if (/^(S|DEL|STRIKE)$/.test(n.tagName)) return true;
                  var d = getComputedStyle(n).textDecorationLine || getComputedStyle(n).textDecoration || '';
                  if (d.indexOf('line-through') >= 0) return true;
                }
                return false;
              }
              var out = [];
              var w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
              var n;
              while ((n = w.nextNode()) && out.length < 300) {
                var v = n.nodeValue || '';
                if (!re.test(v)) continue;
                var el = n.parentElement;
                if (!el || el.closest('script,style,noscript,select,option') || !el.getClientRects().length) continue;
                if (el.checkVisibility && !el.checkVisibility({opacityProperty: true, visibilityProperty: true})) continue;
                var matches = [], m, last = 0;
                reAll.lastIndex = 0;
                while ((m = reAll.exec(v))) { matches.push({p: m[0], old: matches.length > 0 && instead.test(v.slice(last, m.index))}); last = m.index + m[0].length; }
                var base = {old: struck(el), row: '', col: '', card: '', line: txt(el.closest('li,p,dd,dt,tr,div,section,article') || el).slice(0, 160)};
                var td = el.closest('td,th');
                if (td) {
                  var tr = td.parentElement, table = td.closest('table'), idx = Array.prototype.indexOf.call(tr.cells, td);
                  if (idx > 0) base.row = txt(tr.cells[0]).slice(0, 80);
                  var head = table.rows[0];
                  if (head && head !== tr && head.cells[idx]) base.col = txt(head.cells[idx]).slice(0, 80);
                }
                var c = el, h = null;
                for (var k = 0; k < 8 && c && c !== document.body; k++) {
                  c = c.parentElement;
                  if (!c) break;
                  h = c.querySelector('h1,h2,h3,h4,h5,h6,[class*="title"],[class*="name"],[class*="head"]');
                  if (h && txt(h) && !re.test(txt(h))) break;
                  h = null;
                }
                base.card = h ? txt(h).slice(0, 80) : '';
                matches.forEach(function(x){
                  out.push({price: x.p.replace(/\s+/g, ' ').trim(), old: base.old || x.old, row: base.row, col: base.col, card: base.card, line: base.line});
                });
              }
              return JSON.stringify({title: document.title, lang: document.documentElement.lang || '', items: out});
            })()
        """
    }
}

private val PRICE_RE = Regex("""(\d{1,5}(?:[.,]\d{1,2})?)\s*(?:€|EUR)|€\s*(\d{1,5}(?:[.,]\d{1,2})?)""")

private val INSTEAD_RE = Regex("""(?i)\b(au lieu de|au lieu|instead of|anstatt|statt|invece di|en vez de|em vez de|in plaats van|zamiast|umjesto|вместо|yerine)\b.*""")

private fun clean(s: String) = s.replace(INSTEAD_RE, " ").replace(PRICE_RE, " ").replace(Regex("""\s*:\s*(?=/|$)"""), " ").replace(Regex("""\s+"""), " ").trim(' ', '-', '–', ':', '·', '/', '|')

/** Ergebnis von PRICES_JS in Angebote umwandeln (gruppiert nach Angebot, alte Preise zugeordnet). */
internal fun parsePrices(data: JSONObject): List<LiveOffer> {
    val items = data.optJSONArray("items") ?: return emptyList()
    data class Item(val plan: String, val label: String, val price: String, val old: Boolean)
    val list = ArrayList<Item>()
    for (i in 0 until items.length()) {
        val o = items.optJSONObject(i) ?: continue
        val price = o.optString("price").replace("EUR", "€").trim()
        val inTable = o.optString("col").isNotBlank() || o.optString("row").isNotBlank()
        val plan = clean(if (inTable && o.optString("col").isNotBlank()) o.optString("col") else o.optString("card"))
        val label = clean(if (inTable && o.optString("row").isNotBlank()) o.optString("row") else o.optString("line")).take(60)
        list += Item(plan.ifBlank { "1fichier" }.take(40), label, price, o.optBoolean("old"))
    }
    val offers = LinkedHashMap<String, MutableList<PriceRow>>()
    var pendingOld: Item? = null
    for (it in list) {
        if (it.old) {
            // alter Preis nach dem neuen (z. B. „30 € statt 60 €“): an die letzte Zeile hängen
            val rows = offers[it.plan]
            val lastRow = rows?.lastOrNull()
            if (lastRow != null && lastRow.old == null && lastRow.label == it.label) {
                rows[rows.size - 1] = lastRow.copy(old = it.price)
            } else {
                pendingOld = it
            }
            continue
        }
        val rows = offers.getOrPut(it.plan) { ArrayList() }
        val old = pendingOld?.takeIf { p -> p.plan == it.plan }?.price
        pendingOld = null
        if (rows.none { r -> r.label == it.label && r.price == it.price }) rows += PriceRow(it.label, it.price, old)
    }
    return offers.filterValues { it.isNotEmpty() }.map { LiveOffer(it.key, it.value) }
}
