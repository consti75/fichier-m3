package io.github.consti75.fichierm3.ui

import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.consti75.fichierm3.L
import io.github.consti75.fichierm3.RemoteFile
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

fun Context.size(bytes: Long): String = if (bytes < 0) "?" else Formatter.formatShortFileSize(this, bytes)

private val DATE = Regex("""(\d{4})-(\d{2})-(\d{2})(?:[ T](\d{2}):(\d{2}))?""")

fun appLocale(): Locale = runCatching { L.ctx.resources.configuration.locales[0] }.getOrNull() ?: Locale.getDefault()

/** 1fichier liefert Datumsangaben wie „2024-05-01 12:34:56“: für die Anzeige im Format der App-Sprache kürzen. */
fun shortDate(raw: String, withTime: Boolean = true): String {
    val m = DATE.find(raw) ?: return raw
    val (y, mo, d, h, mi) = m.destructured
    return runCatching {
        if (h.isNotEmpty() && withTime) {
            LocalDateTime.of(y.toInt(), mo.toInt(), d.toInt(), h.toInt(), mi.toInt())
                .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(appLocale()))
        } else {
            LocalDate.of(y.toInt(), mo.toInt(), d.toInt())
                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale()))
        }
    }.getOrDefault(raw)
}

/** Zeitpunkt (Millisekunden) als Datum und Uhrzeit in der App-Sprache. */
fun formatTime(millis: Long): String =
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(appLocale()))

fun fileIcon(file: RemoteFile): ImageVector = when {
    file.isVideo -> Icons.Outlined.VideoFile
    file.isImage -> Icons.Outlined.Image
    file.isAudio -> Icons.Outlined.AudioFile
    file.extension == "pdf" -> Icons.Outlined.PictureAsPdf
    file.extension in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso") -> Icons.Outlined.Archive
    file.extension in setOf("txt", "doc", "docx", "odt", "rtf", "md", "nfo", "srt") -> Icons.Outlined.Description
    else -> Icons.AutoMirrored.Outlined.InsertDriveFile
}

/** Eigene Akzentfarbe je Dateityp (für die Symbol-Kachel). */
fun fileTint(file: RemoteFile): Color = when {
    file.isVideo -> Color(0xFFE5534B)
    file.isImage -> Color(0xFF2EA043)
    file.isAudio -> Color(0xFFA371F7)
    file.extension == "pdf" -> Color(0xFFD1242F)
    file.extension in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso") -> Color(0xFFBF8700)
    else -> Color(0xFF57606A)
}

fun shareText(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, subject))
}
