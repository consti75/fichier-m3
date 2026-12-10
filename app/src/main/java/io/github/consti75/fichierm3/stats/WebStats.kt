package io.github.consti75.fichierm3.stats

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Download-Statistik von der 1fichier-Webseite, unsichtbar im Hintergrund gelesen.
 *
 * Die API kennt keine Statistik; die Webseite schon. Ihr Aufbau ist nicht dokumentiert und war
 * beim Schreiben nicht einsehbar (1fichier.com aus der Entwicklungsumgebung nicht erreichbar).
 * Deshalb arbeitet alles mit Erkennung statt fester Felder:
 * - Anmeldung: Passwortfeld suchen, E-Mail-Feld daneben, Formular abschicken.
 * - Statistikseite: Links mit „stat“, die den Datei-Code enthalten.
 * - Länder: Tabellenzeilen/Listen mit Ländername bzw. Flagge und einer Zahl, oder Diagrammdaten
 *   der Form ['Land', 12] in Skripten.
 * Schlägt etwas fehl, liefert [diagnostics] den Seitenaufbau (ohne Passwort, E-Mails/IPs entfernt).
 *
 * Seitenaufrufe nur einzeln und mit Pause: 1fichier sperrt bei zu vielen Anfragen.
 */
class WebStats(private val web: WebView) {

    sealed interface Outcome {
        data class Stats(val countries: List<CountryCount>, val total: Long) : Outcome
        data object NeedLogin : Outcome
        data object NeedCode : Outcome
        data object LoggedIn : Outcome
        data class Failed(val reason: String) : Outcome
    }

    private var pageLoaded: CompletableDeferred<String>? = null
    private val log = StringBuilder()

    init {
        @SuppressLint("SetJavaScriptEnabled")
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptCookie(true)
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                CookieManager.getInstance().flush()
                pageLoaded?.complete(url.orEmpty())
            }
        }
    }

    // ---------- Ablauf ----------

    /** Statistik einer Datei (Link wie https://1fichier.com/?abc123). */
    suspend fun fileStats(fileUrl: String): Outcome {
        val code = fileUrl.substringAfter('?').substringBefore('&').trim()
        if (code.isEmpty()) return Outcome.Failed("no code")
        note("file code length ${code.length}")

        load(CONSOLE_URL)
        probe().let { if (it.password) return Outcome.NeedLogin; if (it.otp) return Outcome.NeedCode }

        // Dateiliste lädt die Konsole evtl. nachträglich: ein paar Sekunden nach dem Link suchen.
        var link: String? = null
        repeat(6) {
            link = findStatsLink(code)
            if (link != null) return@repeat
            delay(800)
        }
        if (link == null) {
            // Gibt es eine allgemeine Statistikseite, dort nach der Datei suchen.
            val general = generalStatsLink()
            if (general != null) {
                delay(PAUSE)
                load(general)
                link = findStatsLink(code)
                if (link == null) return readStats() // die Seite selbst könnte schon Länder zeigen
            }
        }
        val target = link ?: return Outcome.Failed("stats link not found")
        delay(PAUSE)
        load(target)
        return readStats()
    }

    /** Anmelden auf der Webseite. Danach erneut [fileStats] aufrufen. */
    suspend fun login(email: String, password: String): Outcome {
        if (!probe().password) {
            load(LOGIN_URL)
            if (!probe().password) return Outcome.Failed("no login form")
        }
        val r = submit(
            """
            (function(email, pass){
              var p = document.querySelector('input[type="password"]');
              if (!p) return 'nologin';
              var f = p.form || document;
              var e = f.querySelector('input[type="email"],input[name*="mail" i],input[id*="mail" i],input[name*="login" i],input[name*="user" i]');
              if (!e) { var t = f.querySelectorAll('input[type="text"]'); e = t.length ? t[0] : null; }
              if (!e) return 'noemail';
              function set(el, v) {
                var s = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
                s.call(el, v);
                el.dispatchEvent(new Event('input', {bubbles: true}));
                el.dispatchEvent(new Event('change', {bubbles: true}));
              }
              set(e, email); set(p, pass);
              var b = f.querySelector('button[type="submit"],input[type="submit"],button:not([type])');
              if (b) b.click(); else if (p.form) p.form.submit(); else return 'nosubmit';
              return 'ok';
            })(${JSONObject.quote(email)}, ${JSONObject.quote(password)})
            """,
        )
        note("login submit: $r")
        if (r != "ok") return Outcome.Failed("login form: $r")
        val p = probe()
        return when {
            p.otp && !p.password -> Outcome.NeedCode
            p.password -> Outcome.Failed(p.error.ifBlank { "login rejected" })
            else -> Outcome.LoggedIn
        }
    }

    /** Zwei-Faktor-Code eingeben. */
    suspend fun code(code: String): Outcome {
        val r = submit(
            """
            (function(code){
              var c = document.querySelector('input[autocomplete="one-time-code"],input[name*="otp" i],input[name*="code" i],input[name*="2fa" i],input[name*="totp" i],input[type="number"],input[inputmode="numeric"]');
              if (!c) return 'nofield';
              var s = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
              s.call(c, code);
              c.dispatchEvent(new Event('input', {bubbles: true}));
              var f = c.form || document;
              var b = f.querySelector('button[type="submit"],input[type="submit"],button:not([type])');
              if (b) b.click(); else if (c.form) c.form.submit(); else return 'nosubmit';
              return 'ok';
            })(${JSONObject.quote(code)})
            """,
        )
        note("code submit: $r")
        if (r != "ok") return Outcome.Failed("code form: $r")
        val p = probe()
        return if (p.otp || p.password) Outcome.Failed(p.error.ifBlank { "code rejected" }) else Outcome.LoggedIn
    }

    fun logout() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        web.clearCache(true)
    }

    // ---------- Lesen ----------

    private suspend fun readStats(): Outcome {
        // Diagramme werden oft erst nach dem Laden gezeichnet: kurz warten.
        delay(1200)
        val raw = js(EXTRACT_JS)
        val data = runCatching { JSONObject(raw) }.getOrNull() ?: return Outcome.Failed("extract")
        val countries = parseCountries(data)
        val total = parseTotal(data.optString("text"))
        note("rows ${data.optJSONArray("rows")?.length()} scripts ${data.optString("scripts").length} -> ${countries.size} countries, total $total")
        if (countries.isEmpty() && total == null) return Outcome.Failed("no statistics found")
        return Outcome.Stats(countries, total ?: countries.sumOf { it.count })
    }

    private suspend fun findStatsLink(code: String): String? {
        val raw = js(
            """
            (function(code){
              var out = [];
              document.querySelectorAll('a,[onclick],[data-url],[data-href],option,button').forEach(function(e){
                var h = [e.getAttribute('href'), e.getAttribute('onclick'), e.getAttribute('data-url'), e.getAttribute('data-href'), e.value].filter(Boolean).join(' ');
                var t = ((e.textContent || '') + ' ' + (e.title || '')).trim();
                if (/stat/i.test(h + ' ' + t) && h.indexOf(code) >= 0) out.push(e.href || h);
              });
              return JSON.stringify(out);
            })(${JSONObject.quote(code)})
            """,
        )
        val list = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        for (i in 0 until list.length()) {
            val s = list.optString(i)
            val url = absolute(s) ?: Regex("""['"]([^'"]*stat[^'"]*)['"]""", RegexOption.IGNORE_CASE).find(s)?.groupValues?.get(1)?.let { absolute(it) }
            if (url != null) return url
        }
        return null
    }

    private suspend fun generalStatsLink(): String? {
        val raw = js(
            """
            JSON.stringify(Array.prototype.slice.call(document.querySelectorAll('a[href]'))
              .filter(function(a){ return /stat/i.test(a.getAttribute('href') + ' ' + a.textContent); })
              .map(function(a){ return a.href; }))
            """,
        )
        val list = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        return (0 until list.length()).map { list.optString(it) }.firstOrNull { isOwn(it) }
    }

    private fun absolute(s: String): String? {
        val t = s.trim()
        return when {
            t.startsWith("http") && isOwn(t) -> t
            t.startsWith("/") -> "https://1fichier.com$t"
            else -> null
        }
    }

    private fun isOwn(url: String) = Regex("""^https://([a-z0-9-]+\.)?1fichier\.com(/|$)""").containsMatchIn(url)

    // ---------- Erkennung ----------

    private data class Probe(val password: Boolean, val otp: Boolean, val error: String)

    private suspend fun probe(): Probe {
        val raw = js(
            """
            JSON.stringify({
              pw: !!document.querySelector('input[type="password"]'),
              otp: !!document.querySelector('input[autocomplete="one-time-code"],input[name*="otp" i],input[name*="totp" i],input[name*="2fa" i]'),
              err: ((document.querySelector('.error,.alert-danger,.bg-danger,.text-danger,.alert,[class*="error"]') || {}).textContent || '').trim().slice(0, 200),
              url: location.pathname
            })
            """,
        )
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
        note("probe ${o.optString("url")} pw=${o.optBoolean("pw")} otp=${o.optBoolean("otp")}")
        return Probe(o.optBoolean("pw"), o.optBoolean("otp"), o.optString("err"))
    }

    /** Seitenaufbau für die Fehlersuche, ohne Eingabewerte; E-Mails und IPs werden entfernt. */
    suspend fun diagnostics(): String {
        val raw = runCatching { js(DIAG_JS) }.getOrDefault("")
        val text = "Fichier M3 stats diagnostics\n--- log ---\n$log--- page ---\n$raw"
        return text
            .replace(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""), "<email>")
            .replace(Regex("""\b\d{1,3}(\.\d{1,3}){3}\b"""), "<ip>")
            .take(60_000)
    }

    private fun note(s: String) {
        log.append(s.take(300)).append('\n')
    }

    // ---------- WebView-Hilfen ----------

    private suspend fun load(url: String) {
        note("load ${url.substringBefore('?')}")
        val done = CompletableDeferred<String>()
        pageLoaded = done
        web.loadUrl(url)
        withTimeout(30_000) { done.await() }
    }

    /** JavaScript ausführen, das ein Formular abschickt, und auf die nächste Seite warten. */
    private suspend fun submit(script: String): String {
        val done = CompletableDeferred<String>()
        pageLoaded = done
        val r = js(script)
        if (r == "ok") {
            runCatching { withTimeout(30_000) { done.await() } }
            delay(600)
        }
        return r
    }

    private suspend fun js(script: String): String = suspendCancellableCoroutine { cont ->
        web.evaluateJavascript(script.trimIndent()) { result ->
            // Ergebnis ist JSON-kodiert (String in Anführungszeichen).
            val value = runCatching { JSONArray("[$result]").opt(0) }.getOrNull()
            cont.resume(if (value == null || value == JSONObject.NULL) "" else value.toString())
        }
    }

    companion object {
        const val CONSOLE_URL = "https://1fichier.com/console/index.pl"
        const val LOGIN_URL = "https://1fichier.com/login.pl"
        private const val PAUSE = 700L

        private val EXTRACT_JS = """
            (function(){
              function cellInfo(c){
                var imgs = Array.prototype.slice.call(c.querySelectorAll('img,[class*="flag"],[class*="fi-"]')).map(function(i){
                  return [i.getAttribute('alt'), i.getAttribute('title'), i.getAttribute('src'), i.className].filter(Boolean).join(' ');
                }).join(' ');
                return [(c.textContent || '').trim().slice(0, 120), imgs.slice(0, 200)];
              }
              var rows = [];
              document.querySelectorAll('tr').forEach(function(tr){
                rows.push(Array.prototype.slice.call(tr.children).map(cellInfo));
              });
              document.querySelectorAll('li,div.row,.list-group-item').forEach(function(li){
                if (li.children.length >= 2 && li.children.length <= 6 && (li.textContent || '').length < 200)
                  rows.push(Array.prototype.slice.call(li.children).map(cellInfo));
              });
              var scripts = Array.prototype.slice.call(document.scripts).map(function(s){ return s.text || ''; }).join('\n');
              return JSON.stringify({rows: rows.slice(0, 600), scripts: scripts.slice(0, 300000), text: (document.body ? document.body.innerText : '').slice(0, 20000)});
            })()
        """

        private val DIAG_JS = """
            (function(){
              var o = {url: location.pathname + (location.search ? '?…' : ''), title: document.title};
              o.forms = Array.prototype.slice.call(document.forms).map(function(f){
                return {action: f.getAttribute('action'), inputs: Array.prototype.slice.call(f.elements).map(function(e){
                  return [e.tagName, e.type, e.name, e.id, e.getAttribute('autocomplete'), e.className].join('|'); })};
              });
              o.links = Array.prototype.slice.call(document.querySelectorAll('a,[onclick]')).slice(0, 250).map(function(a){
                return [(a.getAttribute('href') || '').slice(0, 150), (a.getAttribute('onclick') || '').slice(0, 150), (a.textContent || '').trim().slice(0, 60)].join(' | ');
              });
              o.tables = Array.prototype.slice.call(document.querySelectorAll('table')).slice(0, 8).map(function(t){
                return Array.prototype.slice.call(t.rows).slice(0, 15).map(function(r){
                  return Array.prototype.slice.call(r.cells).map(function(c){
                    var i = c.querySelector('img'); return (c.textContent || '').trim().slice(0, 40) + (i ? ' [img ' + (i.getAttribute('alt') || '') + ' ' + (i.getAttribute('src') || '').slice(-40) + ']' : '');
                  }).join(' ; ');
                });
              });
              o.scripts = Array.prototype.slice.call(document.scripts).map(function(s){
                return s.src ? 'src:' + s.src.slice(-80) : (s.text || '').replace(/\s+/g, ' ').slice(0, 1500);
              }).slice(0, 25);
              o.classes = Array.prototype.slice.call(document.querySelectorAll('[class]')).slice(0, 400).map(function(e){ return e.tagName + '.' + e.className; })
                .filter(function(v, i, a){ return a.indexOf(v) === i; }).slice(0, 120);
              return JSON.stringify(o, null, 1);
            })()
        """
    }
}

data class CountryCount(val code: String, val count: Long)

// ---------- Länder erkennen (auch ohne die Seite zu kennen) ----------

private fun norm(s: String): String =
    Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

/** Ländernamen (fr, en, de, es, it, pt, nl) → ISO-Code. */
private val COUNTRY_NAMES: Map<String, String> by lazy {
    val langs = listOf("fr", "en", "de", "es", "it", "pt", "nl")
    val m = HashMap<String, String>()
    for (code in Locale.getISOCountries()) {
        val loc = Locale.Builder().setRegion(code).build()
        for (l in langs) {
            val n = norm(loc.getDisplayCountry(Locale.forLanguageTag(l)))
            if (n.length >= 3) m.putIfAbsent(n, code)
        }
    }
    // häufige Kurzformen
    m["usa"] = "US"; m["etats unis"] = "US"; m["royaume uni"] = "GB"; m["uk"] = "GB"; m["russie"] = "RU"
    m
}

private val ISO = Locale.getISOCountries().toSet()

internal fun countryOf(text: String, imageInfo: String): String? {
    val t = text.trim()
    if (t.length == 2 && t.uppercase() in ISO && t == t.uppercase()) return t
    COUNTRY_NAMES[norm(t)]?.let { return it }
    // Flagge: alt/title mit Name, Dateiname (fr.png, flags/fr.gif) oder Klasse (fi-fr, flag-fr)
    if (imageInfo.isNotBlank()) {
        COUNTRY_NAMES[norm(imageInfo)]?.let { return it }
        val patterns = listOf(
            Regex("""(?:^|[\s/_-])(?:fi|flag|flags|flag-icon|country)[-_/]([a-zA-Z]{2})(?![a-zA-Z])"""),
            Regex("""(?:^|/)([a-zA-Z]{2})\.(?:png|gif|svg|jpg|jpeg|webp)\b"""),
            Regex("""(?:^|\s)([A-Z]{2})(?:\s|$)"""),
        )
        for (re in patterns) {
            re.findAll(imageInfo).forEach { m ->
                val c = m.groupValues[1].uppercase()
                if (c in ISO) return c
            }
        }
        imageInfo.split(Regex("""[\s|]+""")).forEach { w -> if (w.length > 3) COUNTRY_NAMES[norm(w)]?.let { return it } }
    }
    return null
}

private fun number(text: String): Long? {
    val t = text.trim()
    if (t.isEmpty() || '%' in t || ':' in t || '/' in t) return null
    val digits = t.replace(Regex("""[\s  .,']"""), "")
    return if (digits.matches(Regex("\\d{1,12}"))) digits.toLong() else null
}

internal fun parseCountries(data: JSONObject): List<CountryCount> {
    val fromRows = HashMap<String, Long>()
    val rows = data.optJSONArray("rows") ?: JSONArray()
    for (i in 0 until rows.length()) {
        val cells = rows.optJSONArray(i) ?: continue
        var country: String? = null
        var count: Long? = null
        for (j in 0 until cells.length()) {
            val c = cells.optJSONArray(j) ?: continue
            val text = c.optString(0)
            val img = c.optString(1)
            if (country == null) {
                val c2 = countryOf(text, img)
                if (c2 != null) { country = c2; continue }
            }
            if (count == null) count = number(text)
        }
        if (country != null && count != null) fromRows.merge(country, count, ::maxOf)
    }

    val fromScripts = HashMap<String, Long>()
    Regex("""\[\s*['"]([^'"\]]{2,40})['"]\s*,\s*['"]?(\d{1,12})['"]?\s*[,\]]""")
        .findAll(data.optString("scripts")).forEach { m ->
            val c = countryOf(m.groupValues[1], "") ?: return@forEach
            fromScripts.merge(c, m.groupValues[2].toLong(), ::maxOf)
        }

    val best = if (fromScripts.size > fromRows.size) fromScripts else fromRows
    return best.filter { it.value > 0 }.map { CountryCount(it.key, it.value) }.sortedByDescending { it.count }
}

internal fun parseTotal(text: String): Long? =
    Regex("""(\d[\d\s  .,]{0,14})\s*(?:t[ée]l[ée]chargements?|downloads?|descargas?|download)""", RegexOption.IGNORE_CASE)
        .find(text)?.groupValues?.get(1)?.let { number(it) }
        ?: Regex("""(?:t[ée]l[ée]chargements?|downloads?)\s*:?\s*(\d[\d\s  .,]{0,14})""", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.let { number(it) }
