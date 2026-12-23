@file:androidx.annotation.OptIn(UnstableApi::class)

package io.github.consti75.fichierm3.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import io.github.consti75.fichierm3.ApiException
import io.github.consti75.fichierm3.Session
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap

/**
 * Streaming-Links von 1fichier. Ein Link gilt nur kurz; der Player bekommt deshalb eine eigene
 * Adresse (`fichier://…`), und der echte Link wird erst beim Lesen geholt und bei Ablauf erneuert.
 * So geht Weiterschauen auch nach einer langen Pause.
 */
internal class StreamLinks(private val context: Context) {
    private class Link(val url: String, val at: Long)

    private val links = ConcurrentHashMap<String, Link>()

    /** [expired]: Dieser Link wurde gerade abgelehnt, also neu holen. */
    fun get(file: String, expired: String? = null): String {
        val known = links[file]
        if (known != null && known.url != expired && System.currentTimeMillis() - known.at < MAX_AGE) return known.url
        val api = Session.get(context).requireApi()
        // Läuft im Lade-Thread des Players; api hält den Mindestabstand zwischen Anfragen ein.
        val url = runBlocking { api.downloadToken(file, inline = true).url }
        links[file] = Link(url, System.currentTimeMillis())
        return url
    }

    private companion object {
        /** Links gelten 5 Minuten; laufende Verbindungen bleiben danach bestehen. */
        const val MAX_AGE = 4 * 60_000L
    }
}

internal class FichierDataSource(private val http: DefaultHttpDataSource, private val links: StreamLinks) : BaseDataSource(true) {
    private var opened: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        val file = dataSpec.uri.getQueryParameter(PARAM) ?: return http.open(dataSpec)
        opened = dataSpec.uri
        val first = links.get(file)
        fun open(url: String) = http.open(dataSpec.withUri(Uri.parse(url)))
        return try {
            open(first)
        } catch (e: HttpDataSource.HttpDataSourceException) {
            // Abgelaufene Links antworten mit 4xx oder mit einer HTML-Seite: genau einmal erneuern.
            val expired = e is HttpDataSource.InvalidContentTypeException ||
                (e is HttpDataSource.InvalidResponseCodeException && e.responseCode in 400..499 && e.responseCode != 416)
            if (!expired) throw e
            http.close()
            open(links.get(file, expired = first))
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = http.read(buffer, offset, length)
    override fun getUri(): Uri? = opened ?: http.uri
    override fun getResponseHeaders(): Map<String, List<String>> = http.responseHeaders

    override fun close() {
        opened = null
        http.close()
    }

    class Factory(context: Context) : DataSource.Factory {
        private val links = StreamLinks(context)
        private val http = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
            .setContentTypePredicate { type -> type?.startsWith("text/html", ignoreCase = true) != true }

        override fun createDataSource(): DataSource = FichierDataSource(http.createDataSource(), links)
    }

    companion object {
        private const val PARAM = "u"

        /** Der Dateiname im Pfad hilft dem Player, das Format zu erkennen. */
        fun uri(name: String, link: String): Uri =
            Uri.Builder().scheme("fichier").authority("file").appendPath(name).appendQueryParameter(PARAM, link).build()

        /** Auch für Dateien auf dem Gerät (`content://`). */
        fun factory(context: Context): DataSource.Factory = DefaultDataSource.Factory(context, Factory(context))
    }
}

/** Meldungen von 1fichier (gesperrt, Datei weg) nicht wiederholen, sonst droht eine IP-Sperre. */
internal class StreamErrorPolicy : DefaultLoadErrorHandlingPolicy(2) {
    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        var cause: Throwable? = info.exception
        while (cause != null) {
            if (cause is ApiException) return C.TIME_UNSET
            cause = cause.cause
        }
        return super.getRetryDelayMsFor(info)
    }
}
