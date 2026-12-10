package io.github.consti75.fichierm3.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.tr
import java.io.File

/**
 * Diagnose als Textdatei teilen (statt als langer Text): lässt sich in Chats als Anhang schicken
 * und wird nicht abgeschnitten. Die Datei liegt im Cache der App.
 */
fun shareDiagnostics(context: Context, name: String, text: String) {
    runCatching {
        val dir = File(context.cacheDir, "diag").apply { mkdirs() }
        val file = File(dir, "$name.txt").apply { writeText(text) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(name, uri)
        context.startActivity(Intent.createChooser(send, tr(R.string.stats_diag)))
    }
}
