package io.github.consti75.fichierm3.reader

import io.github.consti75.fichierm3.RemoteFile

/** Was die App selbst lesen kann (außer Musik, Videos und einzelnen Bildern). */
enum class ReadKind {
    COMIC, PDF, BOOK, TEXT, ARCHIVE;

    companion object {
        private val COMICS = setOf("cbz", "cbr", "cb7", "cbt")
        private val ARCHIVES = setOf(
            "zip", "rar", "7z", "tar", "tgz", "tbz", "tbz2", "txz", "tzst", "gz", "bz2", "xz", "zst", "lz4", "lzma",
            "iso", "cab", "lha", "lzh", "cpio", "xar", "jar",
        )
        private val TEXTS = setOf(
            "txt", "text", "md", "markdown", "nfo", "diz", "log", "json", "xml", "csv", "tsv", "yml", "yaml", "toml", "ini", "cfg", "conf",
            "properties", "srt", "ass", "ssa", "vtt", "sub", "lrc", "ttml", "m3u", "m3u8", "cue", "sfv", "md5", "sha1", "sha256", "url",
            "html", "htm", "css", "js", "kt", "kts", "java", "py", "c", "h", "cpp", "hpp", "cs", "go", "rs", "rb", "php", "sh", "bat", "cmd",
            "ps1", "sql", "lua", "swift", "gradle", "tex", "bib", "opml", "reg",
        )

        /** Einzeln gepackte Datei (`foto.txt.gz`), kein Archiv mit mehreren Dateien. */
        private val SINGLE = setOf("gz", "bz2", "xz", "zst", "lz4", "lzma")

        fun of(name: String, type: String = ""): ReadKind? {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when {
                ext in COMICS || type.startsWith("application/vnd.comicbook") || type.startsWith("application/x-cb") -> COMIC
                ext == "pdf" || type == "application/pdf" -> PDF
                ext == "epub" || type == "application/epub+zip" -> BOOK
                ext in ARCHIVES -> ARCHIVE
                ext in TEXTS -> TEXT
                ext.isEmpty() && type.startsWith("text/") -> TEXT
                else -> null
            }
        }

        fun packedSingle(name: String): Boolean {
            val low = name.lowercase()
            return low.substringAfterLast('.') in SINGLE && !low.substringBeforeLast('.').endsWith(".tar")
        }
    }
}

/** Musik, Videos und Bilder haben Vorrang vor dem Lesen (z. B. `.ts`). */
val RemoteFile.readKind: ReadKind? get() = if (isVideo || isAudio || isImage) null else ReadKind.of(name, contentType)

/** Grund, warum sich eine Datei nicht lesen lässt; der Text steht in den Übersetzungen. */
class ReadException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason { UNREADABLE, LOCKED, DRM, EMPTY, TOO_BIG }
}
