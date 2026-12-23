package io.github.consti75.fichierm3

/** Ein eingefügter 1fichier-Link: Datei oder öffentlicher Ordner. */
data class LinkRef(val url: String, val folderId: String? = null)

private val FILE_LINK = Regex("""https?://(?:www\.)?1fichier\.com/\?([A-Za-z0-9]{5,32})""")
private val DIR_LINK = Regex("""https?://(?:www\.)?1fichier\.com/dir/(?:[a-z]{2}/)?([A-Za-z0-9]{4,32})""")

/** Alle 1fichier-Links aus einem beliebigen Text, jeder nur einmal, in ihrer Reihenfolge. */
fun findLinks(text: String): List<LinkRef> {
    val files = FILE_LINK.findAll(text).map { it.range.first to LinkRef("https://1fichier.com/?" + it.groupValues[1]) }
    val dirs = DIR_LINK.findAll(text).map { it.range.first to LinkRef("https://1fichier.com/dir/" + it.groupValues[1], it.groupValues[1]) }
    return (files + dirs).sortedBy { it.first }.map { it.second }.distinctBy { it.url }.toList()
}

/** Zeile der Link-Prüfung. */
data class LinkItem(
    val url: String,
    val name: String = "",
    val size: Long = 0,
    val checksum: String = "",
    /** null = noch nicht geprüft. */
    val ok: Boolean? = null,
    val error: String? = null,
) {
    val file get() = RemoteFile(name.ifEmpty { url.substringAfter('?') }, size, url, "", checksum = checksum)
}
