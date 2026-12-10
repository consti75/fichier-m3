package io.github.consti75.fichierm3.stats

import android.annotation.SuppressLint
import io.github.consti75.fichierm3.BuildConfig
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
 * Die API kennt keine Statistik; die Web-Konsole schon. Ihr Aufbau ist nicht dokumentiert:
 * - Anmeldung: Passwortfeld suchen, E-Mail-Feld daneben, Formular abschicken (2FA-Code danach).
 * - Die Konsole (`console/index.pl`) zeigt Dateien per JavaScript (`files.pl`), Downloads per
 *   `info.pl` (siehe [stats]). Länder werden in den Zeilen erkannt (Name, Kürzel oder Flagge).
 * Schlägt etwas fehl, liefert [diagnostics] den Seitenaufbau (ohne Passwort, E-Mails/IPs entfernt).
 *
 * Seitenaufrufe nur einzeln und mit Pause: 1fichier sperrt bei zu vielen Anfragen.
 */
class WebStats(private val web: WebView) {

    sealed interface Outcome {
        /** [files] ausgewertete Dateien, [missing] nicht in der Konsole gefundene. */
        data class Stats(val countries: List<CountryCount>, val total: Long, val files: Int = 1, val missing: Int = 0) : Outcome
        data object NeedLogin : Outcome
        data object NeedCode : Outcome
        data object LoggedIn : Outcome
        data class Failed(val reason: String) : Outcome
    }

    private var pageLoaded: CompletableDeferred<String>? = null
    private var infoOutline = ""
    private var filesRaw = ""
    private var infoRaw = ""
    private val log = StringBuilder()

    init {
        @SuppressLint("SetJavaScriptEnabled")
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptCookie(true)
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                // Ein neuer WebView meldet zuerst „about:blank“ fertig: das ist noch nicht die Seite.
                if (url.isNullOrEmpty() || url.startsWith("about:")) return
                CookieManager.getInstance().flush()
                pageLoaded?.complete(url)
            }
        }
    }

    // ---------- Ablauf ----------

    /**
     * Statistik für Dateien (auch viele, z. B. ein ganzer Ordner).
     *
     * So macht es die Konsole selbst: `files.pl?dir_id=…` liefert die Dateiliste eines Ordners
     * (`<li class="file …" rel="…_CODE">`), `info.pl` (POST `selected[]=<rel>`, mehrere auf einmal)
     * die Downloads dieser Dateien als Tabelle. Beide Anfragen laufen im angemeldeten, unsichtbaren
     * WebView (gleiche Cookies), nacheinander und mit Pause.
     */
    suspend fun stats(files: List<StatsFile>, progress: (done: Int, of: Int) -> Unit = { _, _ -> }): Outcome {
        val wanted = files.mapNotNull { f -> codeOf(f.url)?.let { it to f.dirId } }.toMap()
        val names = files.mapNotNull { f -> codeOf(f.url)?.let { it to f.name } }.toMap()
        if (wanted.isEmpty()) return Outcome.Failed("no code")
        note("files ${wanted.size} in ${wanted.values.toSet().size} folders")

        load(CONSOLE_URL)
        probe().let { if (it.password) return Outcome.NeedLogin; if (it.otp) return Outcome.NeedCode }

        // 1. rel-Werte aus den Dateilisten der Ordner
        val rels = LinkedHashMap<String, String>()
        val dirs = wanted.values.toSet().toList()
        val steps = dirs.size + (wanted.size + INFO_CHUNK - 1) / INFO_CHUNK
        var step = 0

        /** Eine Dateiliste holen und die gesuchten Dateien (Code im Element oder gleicher Name) merken. */
        suspend fun list(dir: Long, search: String, codes: Collection<String>): Boolean {
            delay(PAUSE)
            val script = LIST_JS.replace("@DIR@", dir.toString()).replace("@SEARCH@", JSONObject.quote(search))
                .replace("@CODES@", JSONArray(codes.toList()).toString())
            val o = runCatching { JSONObject(js(script)) }.getOrNull()
            if (o == null) { note("files.pl: no result"); return true }
            if (o.optBoolean("login")) return false
            if (filesRaw.isEmpty()) filesRaw = o.optString("raw")
            val items = o.optJSONArray("items") ?: JSONArray()
            note("files.pl dir=${if (dir == 0L) "0" else "n"} search=${search.isNotEmpty()} status ${o.optInt("status")} len ${o.optInt("len")} items ${items.length()}")
            val byName = codes.associateBy { names[it]?.trim().orEmpty() }
            for (i in 0 until items.length()) {
                val it = items.optJSONArray(i) ?: continue
                val rel = it.optString(0)
                val code = it.optString(3).takeIf { c -> c.isNotEmpty() && c in codes }
                    ?: codes.firstOrNull { c -> rel == c || rel.endsWith("_$c") }
                    ?: byName[it.optString(2).trim()]?.takeIf { _ -> it.optString(2).isNotBlank() }
                    ?: continue
                if (rel.isEmpty() || code in rels) continue
                rels[code] = rel
                if (rels.size == 1) note("rel shape ${rel.replace(code, "<code>").replace(Regex("\\d"), "9")} class ${it.optString(1)}")
            }
            return true
        }

        for (dir in dirs) {
            progress(step++, steps)
            if (!list(dir, "", wanted.filterValues { it == dir }.keys)) return Outcome.NeedLogin
        }
        // Nicht gefunden (z. B. andere Ordner-Nummer in der Konsole): nach dem Namen suchen.
        wanted.keys.filter { it !in rels && !names[it].isNullOrBlank() }.take(3).forEach { code ->
            if (!list(0, names[code].orEmpty(), listOf(code))) return Outcome.NeedLogin
        }
        val missing = wanted.size - rels.size
        if (rels.isEmpty()) return Outcome.Failed("files not found in console list")

        // 2. Statistik der Dateien (info.pl, mehrere Dateien pro Anfrage, Seite fasst sie zusammen)
        val countries = HashMap<String, Long>()
        var total = 0L
        var pages = 0
        for (chunk in rels.entries.chunked(INFO_CHUNK)) {
            progress(step++, steps)
            delay(PAUSE)
            val arg = JSONArray(chunk.map { it.value }).toString()
            val o = runCatching { JSONObject(js(INFO_JS.replace("@RELS@", arg))) }.getOrNull()
            if (o == null) { note("info.pl: no result"); continue }
            if (infoRaw.isEmpty()) infoRaw = o.optString("raw")
            if (infoOutline.isEmpty()) infoOutline = outline(o)
            val page = parseInfoPage(o)
            note("info.pl status ${o.optInt("status")} len ${o.optInt("len")} tables ${o.optJSONArray("tables")?.length()} -> $page")
            if (page == null) continue
            pages++
            total += page.total
            page.countries.forEach { (c, n) -> countries.merge(c, n, Long::plus) }
        }
        progress(steps, steps)
        if (pages == 0) return Outcome.Failed("no statistics in info.pl")
        return Outcome.Stats(
            countries = countries.map { CountryCount(it.key, it.value) }.sortedByDescending { it.count },
            total = total,
            files = rels.size,
            missing = missing,
        )
    }

    /** Aufbau der info.pl-Antwort für die Diagnose: Tabellen mit Überschrift, Kopf und Zeilen. */
    private fun outline(o: JSONObject): String = buildString {
        val tables = o.optJSONArray("tables") ?: JSONArray()
        for (i in 0 until tables.length()) {
            val t = tables.optJSONObject(i) ?: continue
            append("table \"").append(t.optString("title")).append("\" head ").append(t.optJSONArray("head")).append('\n')
            val rows = t.optJSONArray("rows") ?: JSONArray()
            for (r in 0 until minOf(rows.length(), 12)) append("  ").append(rows.optJSONArray(r).toString().take(300)).append('\n')
        }
        append("scripts with map data: ").append(o.optString("scripts").contains("vectorMap")).append('\n')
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
        val text = "Fichier M3 ${BuildConfig.VERSION_NAME} stats diagnostics\n--- log ---\n$log--- info.pl outline ---\n$infoOutline" +
            "--- files.pl raw ---\n$filesRaw\n--- info.pl raw ---\n$infoRaw\n--- page ---\n$raw"
        return text
            .replace(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""), "<email>")
            .replace(Regex("""\b\d{1,3}(\.\d{1,3}){3}\b"""), "<ip>")
            .take(200_000)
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
        delay(300)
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

        /** Wie viele Dateien pro info.pl-Anfrage (die Konsole selbst schickt bis zu 150). */
        private const val INFO_CHUNK = 100

        private val LIST_JS = """
            (function(dir, search, codes){
              var x = new XMLHttpRequest();
              x.open('GET', '/console/files.pl?dir_id=' + dir + '&oby=0&search=' + encodeURIComponent(search), false);
              x.setRequestHeader('X-Requested-With', 'XMLHttpRequest');
              x.send();
              var html = x.responseText || '';
              var d = new DOMParser().parseFromString(html, 'text/html');
              var items = Array.prototype.slice.call(d.querySelectorAll('li[rel],tr[rel],div[rel],[data-id],[data-rel]')).map(function(li){
                var outer = li.outerHTML, found = '';
                codes.forEach(function(c){ if (!found && outer.indexOf(c) >= 0) found = c; });
                var n = li.querySelector('.dF') || li;
                return [li.getAttribute('rel') || li.getAttribute('data-rel') || li.getAttribute('data-id') || '', li.className, (n.textContent || '').trim(), found];
              });
              return JSON.stringify({status: x.status, len: html.length, items: items, raw: html.replace(/\s+/g, ' ').slice(0, 15000),
                login: !!d.querySelector('input[type="password"]')});
            })(@DIR@, @SEARCH@, @CODES@)
        """

        private val INFO_JS = """
            (function(rels){
              var body = rels.map(function(r){ return 'selected%5B%5D=' + encodeURIComponent(r); }).join('&');
              var x = new XMLHttpRequest();
              x.open('POST', '/console/info.pl', false);
              x.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
              x.setRequestHeader('X-Requested-With', 'XMLHttpRequest');
              x.send(body);
              var html = x.responseText || '';
              var d = new DOMParser().parseFromString(html, 'text/html');
              function t(e){ return e ? (e.textContent || '').replace(/\s+/g, ' ').trim() : ''; }
              function cell(c){
                var imgs = Array.prototype.slice.call(c.querySelectorAll('img,[class*="flag"],[class*="fi-"]')).map(function(i){
                  return [i.getAttribute('alt'), i.getAttribute('title'), i.getAttribute('src'), i.className].filter(Boolean).join(' ');
                }).join(' ');
                return [t(c).slice(0, 120), (imgs + ' ' + (c.getAttribute('title') || '')).trim().slice(0, 200)];
              }
              var tables = Array.prototype.slice.call(d.querySelectorAll('table')).map(function(tb){
                var h = tb.previousElementSibling;
                while (h && !/^H[1-4]$/.test(h.tagName)) h = h.previousElementSibling;
                var head = Array.prototype.slice.call(tb.querySelectorAll('th')).map(t);
                var rows = Array.prototype.slice.call(tb.rows).filter(function(r){ return r.querySelector('td'); })
                  .map(function(r){ return Array.prototype.slice.call(r.cells).map(cell); });
                return {title: t(h), head: head, rows: rows.slice(0, 400)};
              });
              var scripts = Array.prototype.slice.call(d.querySelectorAll('script:not([src])')).map(function(s){ return s.textContent || ''; })
                .filter(function(s){ return /vectorMap|values|countr|pays/i.test(s); }).join('\n').slice(0, 100000);
              return JSON.stringify({status: x.status, len: html.length, tables: tables, scripts: scripts,
                login: !!d.querySelector('input[type="password"]'), raw: html.replace(/\s+/g, ' ').slice(0, 40000)});
            })(@RELS@)
        """

        internal val DIAG_JS = """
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
    if (Regex("""\b\d{1,3}(\.\d{1,3}){3}\b""").containsMatchIn(t)) return null // IP-Adresse
    val digits = t.replace(Regex("""[\s  .,']"""), "")
    return if (digits.matches(Regex("\\d{1,12}"))) digits.toLong() else null
}

/** Datei für die Statistik: Link und Ordner-Nummer (0 = Hauptordner), wie in der API. */
data class StatsFile(val url: String, val dirId: Long, val name: String = "")

internal fun codeOf(url: String): String? =
    url.substringAfter('?', "").substringBefore('&').trim().takeIf { it.isNotEmpty() }

internal data class InfoPage(val total: Long, val countries: Map<String, Long>)

private val DOWNLOADS_RE = Regex("""(?i)download|t[ée]l[ée]chargement""")
private val COUNTRY_HEAD_RE = Regex("""(?i)countr|pays|land|pa[ií]s|paese""")
private val MAP_PAIR_RE = Regex("""["']?\b([A-Z]{2})\b["']?\s*:\s*["']?(\d{1,12})\b""")

/**
 * Seite „File statistics“ von info.pl (Stand Dezember 2026): Tabelle mit Datei/Größe/Prüfsumme,
 * Tabelle „Downloads by date“ (Spalten Date | Downloads), dazu eine Weltkarte (jVectorMap), deren
 * Werte pro Land im Skript stehen, oder eine Tabelle mit Ländern.
 * Liefert null, wenn die Seite keine Statistik enthält.
 */
internal fun parseInfoPage(o: JSONObject): InfoPage? {
    val tables = o.optJSONArray("tables") ?: return null
    var total: Long? = null
    val fromTables = HashMap<String, Long>()
    for (i in 0 until tables.length()) {
        val t = tables.optJSONObject(i) ?: continue
        val title = t.optString("title")
        val head = t.optJSONArray("head")?.let { h -> (0 until h.length()).map { h.optString(it) } }.orEmpty()
        val rows = t.optJSONArray("rows") ?: JSONArray()
        val isCountry = COUNTRY_HEAD_RE.containsMatchIn(title) || head.any { COUNTRY_HEAD_RE.containsMatchIn(it) }
        val col = head.indexOfLast { DOWNLOADS_RE.containsMatchIn(it) }
        if (!isCountry && (col >= 0 || DOWNLOADS_RE.containsMatchIn(title))) {
            // Downloads nach Datum: Spalte „Downloads“ aufsummieren (leere Zeile = keine Downloads)
            var sum = 0L
            for (r in 0 until rows.length()) {
                val cells = rows.optJSONArray(r) ?: continue
                val j = if (col >= 0 && col < cells.length()) col else cells.length() - 1
                sum += number(cells.optJSONArray(j)?.optString(0).orEmpty()) ?: 0
            }
            total = (total ?: 0) + sum
            continue
        }
        for (r in 0 until rows.length()) {
            val cells = rows.optJSONArray(r) ?: continue
            var country: String? = null
            var count: Long? = null
            for (j in 0 until cells.length()) {
                val c = cells.optJSONArray(j) ?: continue
                if (country == null) countryOf(c.optString(0), c.optString(1))?.let { country = it; continue }
                number(c.optString(0))?.let { count = it }
            }
            val cc = country
            val n = count
            if (cc != null && n != null && (isCountry || rows.length() > 0)) fromTables.merge(cc, n, Long::plus)
        }
    }
    val fromMap = HashMap<String, Long>()
    val scripts = o.optString("scripts")
    if (scripts.isNotBlank()) {
        val iso = java.util.Locale.getISOCountries().toSet()
        MAP_PAIR_RE.findAll(scripts).forEach { m ->
            val c = m.groupValues[1]
            if (c in iso) fromMap.merge(c, m.groupValues[2].toLong(), ::maxOf)
        }
    }
    val countries = (if (fromMap.size > fromTables.size) fromMap else fromTables).filterValues { it > 0 }
    if (total == null && countries.isEmpty()) return null
    return InfoPage(total ?: countries.values.sum(), countries)
}
