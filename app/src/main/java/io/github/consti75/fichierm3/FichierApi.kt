package io.github.consti75.fichierm3

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class RemoteFolder(val id: Long, val name: String)
data class RemoteFile(val name: String, val size: Long, val url: String, val date: String)
data class Listing(val folders: List<RemoteFolder>, val files: List<RemoteFile>)

class ApiException(message: String) : IOException(message)

/**
 * Kleiner Client für die öffentliche 1fichier-API (siehe docs/API.md).
 * 1fichier sperrt bei zu vielen Anfragen die IP, deshalb laufen alle Aufrufe
 * nacheinander mit Mindestabstand und ohne automatische Wiederholung.
 */
class FichierApi(private val apiKey: String) {

    suspend fun list(folderId: Long): Listing {
        val body = JSONObject().put("folder_id", folderId)

        val folderJson = post("folder/ls.cgi", body).optJSONArray("sub_folders")
        val folders = (0 until (folderJson?.length() ?: 0)).map { i ->
            val o = folderJson!!.getJSONObject(i)
            RemoteFolder(o.getLong("id"), o.getString("name"))
        }

        val fileJson = post("file/ls.cgi", body).optJSONArray("items")
        val files = (0 until (fileJson?.length() ?: 0)).map { i ->
            val o = fileJson!!.getJSONObject(i)
            RemoteFile(
                name = o.getString("filename"),
                size = o.optLong("size"),
                url = o.getString("url"),
                date = o.optString("date"),
            )
        }

        return Listing(
            folders.sortedBy { it.name.lowercase() },
            files.sortedBy { it.name.lowercase() },
        )
    }

    private suspend fun post(path: String, body: JSONObject): JSONObject = gate.withLock {
        val wait = lastRequest + MIN_INTERVAL_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        try {
            withContext(Dispatchers.IO) { execute(path, body) }
        } finally {
            lastRequest = System.currentTimeMillis()
        }
    }

    private fun execute(path: String, body: JSONObject): JSONObject {
        val connection = URL(BASE_URL + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: throw ApiException("Unerwartete Antwort (HTTP $code)")

            // Fehler sehen so aus: {"status":"KO","message":"..."}
            val status = json.optString("status", json.optString("Status"))
            if (code !in 200..299 || status == "KO") {
                throw ApiException(json.optString("message", "HTTP $code"))
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val BASE_URL = "https://api.1fichier.com/v1/"
        const val MIN_INTERVAL_MS = 500L
        val gate = Mutex()
        var lastRequest = 0L
    }
}
