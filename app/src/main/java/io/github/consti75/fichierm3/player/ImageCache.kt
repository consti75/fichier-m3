package io.github.consti75.fichierm3.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Dateien zum Ansehen (Bilder, Songtexte, Titelbilder, Comics, Bücher) im App-Cache, höchstens [LIMIT] Bytes.
 * Jede Datei kostet eine 1fichier-Anfrage: deshalb nur laden, was wirklich angesehen wird.
 */
class ImageCache private constructor(private val context: Context) {
    private val dir = File(context.cacheDir, "view")
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun file(file: RemoteFile, onProgress: (Float) -> Unit = {}): File = withContext(Dispatchers.IO) {
        val key = keyOf(file)
        val target = File(dir, key)
        locks.getOrPut(key) { Mutex() }.withLock {
            if (target.exists()) {
                target.setLastModified(System.currentTimeMillis())
                return@withLock target
            }
            val token = Session.get(context).requireApi().downloadToken(file.url)
            dir.mkdirs()
            val part = File(dir, "$key.part")
            val c = URL(token.url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 20_000
                c.readTimeout = 30_000
                if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
                c.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            if (file.size > 0) onProgress((done.toFloat() / file.size).coerceAtMost(1f))
                        }
                    }
                }
                if (!part.renameTo(target)) throw IOException("rename")
            } finally {
                c.disconnect()
                part.delete()
            }
            trim(target)
            target
        }
    }

    private fun keyOf(file: RemoteFile) =
        Integer.toHexString(file.url.hashCode()) + "_" + file.size + "." + file.extension.take(5).filter { it.isLetterOrDigit() }

    /** Liegt die Datei schon im Cache? */
    fun cached(file: RemoteFile): File? = File(dir, keyOf(file)).takeIf { it.exists() }

    /** Bild laden und auf höchstens [maxSide] Pixel verkleinern. */
    suspend fun bitmap(file: RemoteFile, maxSide: Int, onProgress: (Float) -> Unit = {}): Bitmap? {
        val f = file(file, onProgress)
        return withContext(Dispatchers.IO) { decode(f, maxSide) }
    }

    private fun decode(file: File, maxSide: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val scale = maxSide.toFloat() / maxOf(info.size.width, info.size.height)
                if (scale < 1f) {
                    decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun trim(keep: File) {
        val files = dir.listFiles().orEmpty().sortedBy { it.lastModified() }
        var sum = files.sumOf { it.length() }
        for (f in files) {
            if (sum <= LIMIT) break
            if (f == keep) continue
            sum -= f.length()
            f.delete()
        }
    }

    fun clear() { dir.deleteRecursively() }

    companion object {
        private const val LIMIT = 600_000_000L

        @SuppressLint("StaticFieldLeak") // Application-Kontext
        @Volatile private var instance: ImageCache? = null
        fun get(context: Context): ImageCache =
            instance ?: synchronized(this) {
                instance ?: ImageCache(context.applicationContext).also { instance = it }
            }
    }
}
