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
import io.github.consti75.fichierm3.reader.ReadKind
import io.github.consti75.fichierm3.reader.readKind
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoStories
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
    file.readKind == ReadKind.PDF -> Icons.Outlined.PictureAsPdf
    file.readKind == ReadKind.COMIC -> Icons.Outlined.AutoStories
    file.readKind == ReadKind.BOOK -> Icons.AutoMirrored.Outlined.MenuBook
    file.readKind == ReadKind.ARCHIVE -> Icons.Outlined.Archive
    file.readKind == ReadKind.TEXT || file.extension in setOf("doc", "docx", "odt", "rtf") -> Icons.Outlined.Description
    else -> Icons.AutoMirrored.Outlined.InsertDriveFile
}

/** Eigene Akzentfarbe je Dateityp (für die Symbol-Kachel). */
fun fileTint(file: RemoteFile): Color = when {
    file.isVideo -> Color(0xFFE5534B)
    file.isImage -> Color(0xFF2EA043)
    file.isAudio -> Color(0xFFA371F7)
    file.readKind == ReadKind.PDF -> Color(0xFFD1242F)
    file.readKind == ReadKind.COMIC -> Color(0xFFDB61A2)
    file.readKind == ReadKind.BOOK -> Color(0xFF1F8A9E)
    file.readKind == ReadKind.ARCHIVE -> Color(0xFFBF8700)
    else -> Color(0xFF57606A)
}

fun shareText(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, subject))
}

/** Pakete von Apps, die Links an JDownloader auf dem PC weitergeben (MyJD von AstroByte, offizielle App). */
private val JD_APPS = listOf("com.simonsturge.myjdownloader", "org.appwork.myjdandroid")

/**
 * Links an die MyJD-App senden (Android-Teilen). Ist keine bekannte App installiert oder nimmt sie
 * nichts an, kommen die Links in die Zwischenablage und die normale Teilen-Auswahl öffnet sich.
 * Rückgabe: true, wenn eine JDownloader-App direkt geöffnet wurde.
 */
fun sendToJDownloader(context: Context, links: List<String>): Boolean {
    val text = links.joinToString("\n")
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    for (pkg in JD_APPS) {
        try {
            context.startActivity(Intent(send).setPackage(pkg))
            return true
        } catch (_: android.content.ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    context.getSystemService(android.content.ClipboardManager::class.java)
        ?.setPrimaryClip(android.content.ClipData.newPlainText("links", text))
    context.startActivity(Intent.createChooser(send, io.github.consti75.fichierm3.tr(io.github.consti75.fichierm3.R.string.send_to_jd)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return false
}

/** Sortiert Zahlen in Namen nach ihrem Wert: „Folge 2“ vor „Folge 10“. Erwartet Kleinbuchstaben. */
object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val x = a[i]
            val y = b[j]
            if (x.isAsciiDigit() && y.isAsciiDigit()) {
                var ei = i; while (ei < a.length && a[ei].isAsciiDigit()) ei++
                var ej = j; while (ej < b.length && b[ej].isAsciiDigit()) ej++
                var si = i; while (si < ei - 1 && a[si] == '0') si++
                var sj = j; while (sj < ej - 1 && b[sj] == '0') sj++
                if (ei - si != ej - sj) return (ei - si) - (ej - sj)
                while (si < ei) {
                    if (a[si] != b[sj]) return a[si] - b[sj]
                    si++; sj++
                }
                i = ei; j = ej
            } else {
                if (x != y) return x - y
                i++; j++
            }
        }
        return (a.length - i) - (b.length - j)
    }

    private fun Char.isAsciiDigit() = this in '0'..'9'
}

/** Nach Namen sortieren; der Kleinbuchstaben-Name wird je Eintrag nur einmal gebildet. */
inline fun <T> List<T>.sortedNaturally(crossinline name: (T) -> String): List<T> =
    map { name(it).lowercase() to it }.sortedWith { a, b -> NaturalOrder.compare(a.first, b.first) }.map { it.second }
