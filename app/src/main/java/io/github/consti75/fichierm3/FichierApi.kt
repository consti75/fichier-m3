package io.github.consti75.fichierm3

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class RemoteFolder(
    val id: Long,
    val name: String,
    /** E-Mail des Besitzers, wenn jemand anderes den Ordner freigegeben hat. */
    val owner: String? = null,
    val shared: Boolean = false,
    val hasPassword: Boolean = false,
    val created: String = "",
)

data class RemoteFile(
    val name: String,
    val size: Long,
    val url: String,
    val date: String,
    val contentType: String = "",
    val hasPassword: Boolean = false,
    val checksum: String = "",
) {
    val isVideo get() = contentType.startsWith("video/") || extension in VIDEO_EXT
    val isImage get() = contentType.startsWith("image/") || extension in IMAGE_EXT
    val isAudio get() = contentType.startsWith("audio/") || extension in AUDIO_EXT
    val extension get() = name.substringAfterLast('.', "").lowercase()

    private companion object {
        val VIDEO_EXT = setOf("mp4", "mkv", "avi", "mov", "webm", "m4v", "wmv", "flv", "ts", "m2ts", "mts", "mpg", "mpeg", "3gp", "ogv")
        val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "heif", "avif", "jfif")
        val AUDIO_EXT = setOf("mp3", "flac", "m4a", "aac", "ogg", "wav", "opus", "m4b", "mka", "oga", "weba", "amr", "ac3", "eac3")
    }
}

data class Listing(
    val id: Long,
    val name: String,
    val folders: List<RemoteFolder>,
    val files: List<RemoteFile>,
)

data class FileInfo(
    val name: String,
    val size: Long,
    val date: String,
    val contentType: String,
    val checksum: String,
    val description: String,
    val path: String,
    val hasPassword: Boolean,
    val url: String,
    /** Ordner der Datei (nur bei eigenen Dateien bekannt). */
    val folderId: Long? = null,
    /** Eingestellte Zugriffsbeschränkung (nur bei eigenen Dateien bekannt). */
    val access: AccessRules? = null,
)

data class AccountInfo(
    val email: String,
    val offer: Int,
    val subscriptionEnd: String,
    val hotStorage: Long,
    val coldStorage: Long,
    val availableStorage: Long,
    val allowedColdStorage: Long,
    val availableColdStorage: Long,
    val uploadForbidden: Boolean,
    val twoFactor: Boolean,
    /** CDN-Guthaben in GB. */
    val cdnGb: Double = 0.0,
    /** CDN-Guthaben für eigene Downloads verwenden. */
    val useCdn: Boolean = false,
    /** Zusätzlich gekaufter Cold Storage in TB und dessen Ende. */
    val extendedColdTb: Double = 0.0,
    val extendedColdEnd: String = "",
    val overQuota: Boolean = false,
)

/** Freigabe eines Ordners für einen anderen 1fichier-Nutzer. */
data class UserShare(val email: String, val write: Boolean, val hideLinks: Boolean)

data class RemoteUploadRequest(val id: Long, val requested: String, val executed: String)

/** Wer eine Datei herunterladen darf (leer = alle). */
data class AccessRules(
    val countries: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val ips: List<String> = emptyList(),
    val premiumOnly: Boolean = false,
) {
    val isEmpty get() = countries.isEmpty() && emails.isEmpty() && ips.isEmpty() && !premiumOnly
}

data class DownloadToken(val url: String, val contentType: String)

data class UploadServer(val host: String, val id: String)

class ApiException(message: String, val code: Int = 0) : IOException(message) {
    val unauthorized get() = code == 401 || code == 403 && message?.contains("flood", true) != true
}

/**
 * Client für die 1fichier-API (siehe docs/API.md).
 *
 * 1fichier sperrt die IP, wenn zu viele Anfragen kommen. Deshalb laufen **alle** API-Aufrufe
 * der ganzen App nacheinander, mit mindestens 500 ms Abstand und ohne automatische Wiederholung.
 * Die eigentlichen Datei-Übertragungen (Upload-/Download-Server) laufen nicht über diese Sperre.
 */
open class FichierApi(keyOf: () -> String) {
    constructor(apiKey: String) : this({ apiKey })

    /** Erst bei der ersten Anfrage entschlüsselt (im Hintergrund), damit der App-Start nicht wartet. */
    private val apiKey by lazy(keyOf)


    // ---------- Ordner ----------

    open suspend fun list(folderId: Long, owner: String? = null): Listing {
        val body = JSONObject().put("folder_id", folderId).put("files", 1)
        if (owner != null) body.put("sharing_user", owner)
        val json = post("folder/ls.cgi", body)
        val folders = json.optJSONArray("sub_folders").objects().map { o ->
            RemoteFolder(
                id = o.optLong("id"),
                name = o.optString("name"),
                owner = o.optString("email").takeIf { it.isNotBlank() } ?: owner,
                shared = o.optInt("shared") != 0 || o.optString("shared").let { it.isNotBlank() && it != "0" },
                hasPassword = o.optInt("pass") != 0,
                created = o.optString("create_date"),
            )
        }
        val files = json.optJSONArray("items").objects().map { it.toRemoteFile() }
        return Listing(
            id = folderId,
            name = json.optString("name"),
            folders = folders,
            files = files,
        )
    }

    /** Legt einen Ordner an und liefert seine Nummer (null, falls der Server keine nennt). */
    open suspend fun createFolder(parentId: Long, name: String): Long? =
        post("folder/mkdir.cgi", JSONObject().put("name", name).put("folder_id", parentId))
            .optLong("folder_id", -1).takeIf { it > 0 }

    /**
     * Alle Dateien des Kontos auf einmal (ohne Ordnerangabe).
     * 1fichier erlaubt das nur **einmal pro Stunde**: nur über [AccountIndex] aufrufen.
     */
    open suspend fun allFiles(): List<RemoteFile> =
        post("file/ls.cgi", JSONObject().put("folder_id", -1)).optJSONArray("items").objects().map { it.toRemoteFile() }

    /** Dateien eines öffentlich freigegebenen Ordners (`https://1fichier.com/dir/…`). */
    open suspend fun publicFolder(id: String, password: String?): List<RemoteFile> =
        throttled { fetchPublicFolder(id, password) }

    open suspend fun renameFolder(folderId: Long, parentId: Long, newName: String) {
        post(
            "folder/mv.cgi",
            JSONObject().put("folder_id", folderId).put("destination_folder_id", parentId).put("rename", newName),
        )
    }

    open suspend fun moveFolder(folderId: Long, destinationId: Long) {
        post("folder/mv.cgi", JSONObject().put("folder_id", folderId).put("destination_folder_id", destinationId))
    }

    open suspend fun deleteFolder(folderId: Long) {
        post("folder/rm.cgi", JSONObject().put("folder_id", folderId))
    }

    /** Gibt den Ordner frei und liefert den Freigabelink. */
    open suspend fun shareFolder(folderId: Long): String =
        post("folder/share.cgi", JSONObject().put("folder_id", folderId).put("share", 1)).optString("url")

    /**
     * Freigabe-Einstellungen eines Ordners setzen: öffentlicher Link (optional mit Passwort, mind. 6 Zeichen)
     * und Freigaben für andere registrierte Nutzer. Liefert den Link (leer, wenn nicht öffentlich).
     */
    open suspend fun shareFolder(folderId: Long, public: Boolean, password: String?, users: List<UserShare>): String {
        val body = JSONObject().put("folder_id", folderId).put("share", if (public) 1 else 0)
        if (public && !password.isNullOrEmpty()) body.put("pass", password)
        val shares = JSONArray()
        users.forEach {
            shares.put(
                JSONObject().put("email", it.email).put("rw", if (it.write) 1 else 0).put("hide_links", if (it.hideLinks) 1 else 0),
            )
        }
        // Ein leeres "shares" würde bestehende Nutzer-Freigaben löschen: nur senden, wenn welche eingetragen sind.
        if (shares.length() > 0) body.put("shares", shares)
        return post("folder/share.cgi", body).optString("url")
    }

    // ---------- Dateien ----------

    open suspend fun fileInfo(url: String, password: String? = null): FileInfo {
        val o = post("file/info.cgi", JSONObject().put("url", url).withPass(password))
        return FileInfo(
            name = o.optString("filename"),
            size = o.optLong("size"),
            date = o.optString("date"),
            contentType = o.optString("content-type", o.optString("content_type")),
            checksum = o.optString("checksum"),
            description = o.optString("description"),
            path = o.optString("path"),
            hasPassword = o.optInt("pass") != 0,
            url = o.optString("url", url),
            folderId = if (o.has("folder_id")) o.optLong("folder_id") else null,
            access = o.optJSONObject("acl")?.let { a ->
                AccessRules(
                    countries = a.optJSONArray("country").strings(),
                    emails = a.optJSONArray("email").strings(),
                    ips = a.optJSONArray("ip").strings(),
                    premiumOnly = a.optInt("premium") != 0,
                )
            },
        )
    }

    /** Zugriff einschränken (leere Regeln heben die Einschränkung auf). */
    open suspend fun setAccess(urls: List<String>, rules: AccessRules) {
        val acl = JSONObject()
        if (rules.ips.isNotEmpty()) acl.put("ip", JSONArray(rules.ips))
        if (rules.countries.isNotEmpty()) acl.put("country", JSONArray(rules.countries))
        if (rules.emails.isNotEmpty()) acl.put("email", JSONArray(rules.emails))
        if (rules.premiumOnly) acl.put("premium", 1)
        post("file/chattr.cgi", JSONObject().put("urls", JSONArray(urls)).put("acl", acl))
    }

    /** Virenprüfung (unter 5 GB). Achtung: Findet 1fichier einen Virus, löscht es die Datei. */
    open suspend fun scan(url: String): String =
        post("file/scan.cgi", JSONObject().put("url", url)).optString("message")

    open suspend fun renameFile(url: String, newName: String) {
        val entry = JSONObject().put("url", url).put("filename", newName)
        post("file/rename.cgi", JSONObject().put("urls", JSONArray().put(entry)))
    }

    /** Passwort setzen (mind. 6 Zeichen) oder mit leerem Text entfernen. */
    open suspend fun setPassword(urls: List<String>, password: String) {
        post("file/chattr.cgi", JSONObject().put("urls", JSONArray(urls)).put("pass", password))
    }

    open suspend fun setDescription(urls: List<String>, description: String) {
        post("file/chattr.cgi", JSONObject().put("urls", JSONArray(urls)).put("description", description))
    }

    open suspend fun moveFiles(urls: List<String>, destinationId: Long) {
        post("file/mv.cgi", JSONObject().put("urls", JSONArray(urls)).put("destination_folder_id", destinationId))
    }

    open suspend fun copyFiles(urls: List<String>, destinationId: Long, password: String? = null) {
        post("file/cp.cgi", JSONObject().put("urls", JSONArray(urls)).put("folder_id", destinationId).withPass(password))
    }

    open suspend fun deleteFiles(urls: List<String>) {
        val files = JSONArray()
        urls.forEach { files.put(JSONObject().put("url", it)) }
        post("file/rm.cgi", JSONObject().put("files", files))
    }

    /** Kurzlebiger Download-Link. [inline] = zum Abspielen im Player. */
    open suspend fun downloadToken(url: String, inline: Boolean = false, password: String? = null): DownloadToken {
        val body = JSONObject().put("url", url).withPass(password)
        if (inline) body.put("inline", 1)
        val o = post("download/get_token.cgi", body)
        return DownloadToken(o.getString("url"), o.optString("content-type", o.optString("content_type")))
    }

    // ---------- Upload ----------

    open suspend fun uploadServer(): UploadServer {
        val o = request("upload/get_upload_server.cgi", null)
        return UploadServer(o.getString("url"), o.getString("id"))
    }

    open suspend fun remoteUpload(urls: List<String>, folderId: Long) {
        post("remote/request.cgi", JSONObject().put("urls", JSONArray(urls)).put("folder_id", folderId))
    }

    open suspend fun remoteUploads(): List<RemoteUploadRequest> =
        request("remote/ls.cgi", null).optJSONArray("data").objects().map {
            RemoteUploadRequest(it.optLong("id"), it.optString("request_date"), it.optString("execution_date"))
        }

    // ---------- Konto ----------

    open suspend fun accountInfo(): AccountInfo {
        val o = post("user/info.cgi", JSONObject())
        return AccountInfo(
            email = o.optString("email"),
            offer = o.optInt("offer"),
            subscriptionEnd = o.optString("subscription_end"),
            hotStorage = o.optLong("hot_storage"),
            coldStorage = o.optLong("cold_storage"),
            availableStorage = o.optLong("available_storage"),
            allowedColdStorage = o.optLong("allowed_cold_storage"),
            availableColdStorage = o.optLong("available_cold_storage"),
            uploadForbidden = o.optInt("upload_forbidden") != 0,
            twoFactor = o.optInt("2fa", o.optInt("two_fa")) != 0,
            cdnGb = o.optDouble("cdn", 0.0).takeUnless { it.isNaN() } ?: 0.0,
            useCdn = o.optInt("use_cdn") != 0,
            extendedColdTb = o.optDouble("extended_quota", 0.0).takeUnless { it.isNaN() } ?: 0.0,
            extendedColdEnd = o.optString("extended_quota_end").takeUnless { it == "null" }.orEmpty(),
            overQuota = o.optInt("overquota") != 0,
        )
    }

    /** CDN-Guthaben für eigene Downloads verwenden (an/aus). */
    open suspend fun setUseCdn(enabled: Boolean) {
        post("user/info.cgi", JSONObject().put("use_cdn", if (enabled) 1 else 0))
    }

    /** Prüft einen Gutschein und gibt die Server-Meldung zurück. */
    open suspend fun checkVoucher(code: String): String =
        post("vouchers/check.cgi", JSONObject().put("voucher", code)).optString("message")

    open suspend fun useVoucher(code: String, email: String?): String {
        val body = JSONObject().put("voucher", code)
        if (!email.isNullOrBlank()) body.put("user_email", email)
        return post("vouchers/use.cgi", body).optString("message")
    }

    // ---------- Technik ----------

    private suspend fun post(path: String, body: JSONObject) = request(path, body)

    private suspend fun request(path: String, body: JSONObject?): JSONObject =
        throttled { execute(path, body, apiKey) }

    companion object {
        private const val BASE_URL = "https://api.1fichier.com/v1/"
        private const val MIN_INTERVAL_MS = 500L
        private val gate = Mutex()
        private var lastRequest = 0L

        /**
         * Verknüpft dieses Gerät mit dem Konto (Inhalt des QR-Codes aus
         * „Einstellungen → Verknüpfte Geräte“). Danach ist [token] der API-Schlüssel.
         */
        suspend fun registerDevice(token: String, deviceName: String) {
            throttled {
                execute("device/register.cgi", JSONObject().put("registration_id", token).put("device", deviceName), null)
            }
        }

        private suspend fun <T> throttled(block: () -> T): T = gate.withLock {
            val wait = lastRequest + MIN_INTERVAL_MS - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            try {
                withContext(Dispatchers.IO) { block() }
            } finally {
                lastRequest = System.currentTimeMillis()
            }
        }

        private fun JSONObject.withPass(password: String?): JSONObject =
            if (password.isNullOrEmpty()) this else put("pass", password)

        /** Öffentlicher Ordner als JSON-Liste (ohne API-Schlüssel, so macht es auch rclone). */
        private fun fetchPublicFolder(id: String, password: String?): List<RemoteFile> {
            val base = "https://1fichier.com/dir/" + URLEncoder.encode(id, "UTF-8")
            val connection = URL(if (password.isNullOrEmpty()) "$base?json=1" else base).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 30_000
                connection.readTimeout = 60_000
                if (!password.isNullOrEmpty()) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    connection.outputStream.use { it.write("json=1&pass=${URLEncoder.encode(password, "UTF-8")}".toByteArray()) }
                }
                val code = connection.responseCode
                if (code !in 200..299) throw ApiException("HTTP $code", code)
                val text = connection.inputStream.bufferedReader().use { it.readText() }
                val array = runCatching { JSONArray(text) }.getOrNull() ?: throw ApiException(tr(R.string.err_public_folder), code)
                return array.objects().map {
                    RemoteFile(name = it.optString("filename"), size = it.optLong("size"), url = it.optString("link"), date = "")
                }
            } finally {
                connection.disconnect()
            }
        }

        private fun execute(path: String, body: JSONObject?, apiKey: String?): JSONObject {
            val connection = URL(BASE_URL + path).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = if (body == null) "GET" else "POST"
                connection.connectTimeout = 30_000
                connection.readTimeout = 60_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                if (apiKey != null) connection.setRequestProperty("Authorization", "Bearer $apiKey")
                if (body != null) {
                    connection.doOutput = true
                    connection.outputStream.use { it.write(body.toString().toByteArray()) }
                }

                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(text) }.getOrNull()
                    ?: throw ApiException(tr(R.string.err_unexpected, code), code)

                // Fehler sehen so aus: {"status":"KO","message":"..."}
                val status = json.optString("status", json.optString("Status"))
                if (code !in 200..299 || status.equals("KO", ignoreCase = true)) {
                    throw ApiException(json.optString("message").ifBlank { "HTTP $code" }, code)
                }
                return json
            } finally {
                connection.disconnect()
            }
        }

        private fun JSONArray?.strings(): List<String> =
            if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }

        private fun JSONArray?.objects(): List<JSONObject> =
            if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

        private fun JSONObject.toRemoteFile() = RemoteFile(
            name = optString("filename"),
            size = optLong("size"),
            url = optString("url"),
            date = optString("date"),
            contentType = optString("content-type", optString("content_type")),
            hasPassword = optInt("pass") != 0,
            checksum = optString("checksum"),
        )
    }
}
