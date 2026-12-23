package io.github.consti75.fichierm3

import io.github.consti75.fichierm3.transfer.Transfer
import io.github.consti75.fichierm3.transfer.TransferKind
import io.github.consti75.fichierm3.transfer.TransferStatus

/**
 * Demo-Modus (Entwickler-Optionen): erfundene Beispieldaten statt des eigenen Kontos, für
 * Screenshots ohne persönliche Daten. Nichts davon geht an 1fichier; Änderungen werden abgelehnt.
 */
class DemoApi : FichierApi("demo") {
    private fun blocked(): Nothing = throw ApiException(tr(R.string.demo_blocked))

    override suspend fun list(folderId: Long, owner: String?): Listing {
        return Demo.listings[folderId] ?: Listing(folderId, "", emptyList(), emptyList())
    }

    override suspend fun fileInfo(url: String, password: String?): FileInfo {
        val f = Demo.listings.values.flatMap { it.files }.firstOrNull { it.url == url } ?: blocked()
        return FileInfo(
            name = f.name, size = f.size, date = f.date, contentType = f.contentType,
            checksum = "3f8a1c0e9b7d4f2a6c5e8b1d0a9f7e3c", description = "", path = "/",
            hasPassword = f.hasPassword, url = f.url,
            folderId = Demo.listings.values.first { f in it.files }.id,
        )
    }

    override suspend fun accountInfo(): AccountInfo {
        return Demo.account
    }

    override suspend fun remoteUploads(): List<RemoteUploadRequest> =
        listOf(RemoteUploadRequest(1, "2026-12-01 18:20:00", "2026-12-01 18:21:00"))

    override suspend fun createFolder(parentId: Long, name: String): Long? = blocked()
    override suspend fun allFiles(): List<RemoteFile> = Demo.listings.values.flatMap { it.files }
    override suspend fun publicFolder(id: String, password: String?): List<RemoteFile> = blocked()
    override suspend fun setAccess(urls: List<String>, rules: AccessRules) = blocked()
    override suspend fun scan(url: String): String = blocked()
    override suspend fun renameFolder(folderId: Long, parentId: Long, newName: String) = blocked()
    override suspend fun moveFolder(folderId: Long, destinationId: Long) = blocked()
    override suspend fun deleteFolder(folderId: Long) = blocked()
    override suspend fun shareFolder(folderId: Long): String = blocked()
    override suspend fun shareFolder(folderId: Long, public: Boolean, password: String?, users: List<UserShare>): String = blocked()
    override suspend fun renameFile(url: String, newName: String) = blocked()
    override suspend fun setPassword(urls: List<String>, password: String) = blocked()
    override suspend fun setDescription(urls: List<String>, description: String) = blocked()
    override suspend fun moveFiles(urls: List<String>, destinationId: Long) = blocked()
    override suspend fun copyFiles(urls: List<String>, destinationId: Long, password: String?) = blocked()
    override suspend fun deleteFiles(urls: List<String>) = blocked()
    override suspend fun downloadToken(url: String, inline: Boolean, password: String?): DownloadToken = blocked()
    override suspend fun uploadServer(): UploadServer = blocked()
    override suspend fun remoteUpload(urls: List<String>, folderId: Long) = blocked()
    override suspend fun setUseCdn(enabled: Boolean) = blocked()
    override suspend fun checkVoucher(code: String): String = blocked()
    override suspend fun useVoucher(code: String, email: String?): String = blocked()
}

object Demo {
    private const val GB = 1_000_000_000L
    private const val MB = 1_000_000L

    private fun file(name: String, size: Long, date: String, type: String = "", pass: Boolean = false) =
        RemoteFile(name, size, "https://1fichier.com/?demo" + name.hashCode().toUInt().toString(36), date, type, pass)

    val account = AccountInfo(
        email = "demo@example.com",
        offer = 1,
        subscriptionEnd = "2027-12-31 23:59:59",
        hotStorage = 486 * GB,
        coldStorage = 1_240 * GB,
        availableStorage = 0,
        allowedColdStorage = 3_000 * GB,
        availableColdStorage = 1_760 * GB,
        uploadForbidden = false,
        twoFactor = true,
        cdnGb = 250.0,
        useCdn = true,
        extendedColdTb = 1.0,
        extendedColdEnd = "2027-06-30 00:00:00",
    )

    val listings: Map<Long, Listing> = mapOf(
        0L to Listing(
            0, "",
            listOf(
                RemoteFolder(10, "Videos", created = "2026-03-02 10:00:00", shared = true),
                RemoteFolder(11, "Photos", created = "2026-01-15 09:30:00"),
                RemoteFolder(12, "Documents", created = "2025-11-20 14:00:00"),
                RemoteFolder(13, "Music", created = "2025-10-04 20:10:00"),
                RemoteFolder(14, "Projects", created = "2025-08-19 08:45:00", hasPassword = true),
                RemoteFolder(15, "Team share", owner = "team@example.com"),
            ),
            listOf(
                file("Holiday 2026.mp4", 3_800 * MB, "2026-11-28 19:42:00", "video/mp4"),
                file("Presentation.pdf", 4 * MB, "2026-11-20 11:05:00", "application/pdf"),
                file("Backup 2026-12.zip", 12 * GB, "2026-12-01 02:00:00", "application/zip", pass = true),
                file("Sunset.jpg", 6 * MB, "2026-10-12 18:31:00", "image/jpeg"),
                file("Podcast episode 12.mp3", 78 * MB, "2026-09-30 07:15:00", "audio/mpeg"),
            ),
        ),
        10L to Listing(
            10, "Videos", emptyList(),
            listOf(
                file("Mountains 4K.mkv", 21 * GB, "2026-08-02 21:00:00", "video/x-matroska"),
                file("Birthday party.mp4", 2_400 * MB, "2026-06-14 16:20:00", "video/mp4"),
                file("Drone flight.mov", 5_100 * MB, "2026-05-09 12:00:00", "video/quicktime"),
            ),
        ),
        11L to Listing(
            11, "Photos", listOf(RemoteFolder(20, "2026", created = "2026-01-01 00:00:00")),
            listOf(
                file("Beach.jpg", 5 * MB, "2026-07-21 15:10:00", "image/jpeg"),
                file("City at night.png", 14 * MB, "2026-04-03 22:40:00", "image/png"),
            ),
        ),
        20L to Listing(20, "2026", emptyList(), listOf(file("Camera roll.zip", 9 * GB, "2026-12-03 09:00:00", "application/zip"))),
        12L to Listing(
            12, "Documents", emptyList(),
            listOf(
                file("Invoice 2026-11.pdf", 180_000, "2026-11-30 10:00:00", "application/pdf", pass = true),
                file("Notes.txt", 12_000, "2026-11-02 08:00:00", "text/plain"),
            ),
        ),
        13L to Listing(13, "Music", emptyList(), listOf(file("Live concert.flac", 640 * MB, "2026-02-11 23:00:00", "audio/flac"))),
        14L to Listing(14, "Projects", emptyList(), listOf(file("Source code.tar.gz", 230 * MB, "2026-09-01 17:30:00", "application/gzip"))),
        15L to Listing(15, "Team share", emptyList(), listOf(file("Team video.mp4", 1_200 * MB, "2026-11-11 11:11:00", "video/mp4"))),
    )

    val stats = listOf(
        io.github.consti75.fichierm3.stats.CountryCount("FR", 812),
        io.github.consti75.fichierm3.stats.CountryCount("DE", 240),
        io.github.consti75.fichierm3.stats.CountryCount("US", 133),
        io.github.consti75.fichierm3.stats.CountryCount("BE", 77),
        io.github.consti75.fichierm3.stats.CountryCount("CA", 41),
        io.github.consti75.fichierm3.stats.CountryCount("CH", 22),
        io.github.consti75.fichierm3.stats.CountryCount("ES", 9),
    )

    /** Beispiel-Preisseite für Screenshots (Aufbau wie tarifs.html, keine Live-Daten). */
    val prices = io.github.consti75.fichierm3.stats.PricePage(
        promo = "🎄 Christmas & New Year deals — 1 year of Premium for €30",
        promoUrl = "",
        plans = listOf(
            io.github.consti75.fichierm3.stats.PlanCard(
                name = "Premium",
                subtitle = "everything in Premium Light, plus",
                badge = "Your plan, until 2027-12-31",
                current = true,
                features = listOf("Unlimited downloads, with no monthly allowance", "cold storage raised to 4 TB", "200 GB of CDN credits per month"),
                fromPrice = "from €30/year",
                prices = listOf(
                    io.github.consti75.fichierm3.stats.PlanPrice("1 month", "€5", meta = "€60/year"),
                    io.github.consti75.fichierm3.stats.PlanPrice("1 year", "€30", "€60", "-50 % · €30/year", "🎄 Christmas"),
                    io.github.consti75.fichierm3.stats.PlanPrice("5 years", "€142", "€300", "-52 % · €28/year", "🎄 Christmas"),
                ),
            ),
            io.github.consti75.fichierm3.stats.PlanCard(
                name = "Premium GOLD",
                subtitle = "everything in Premium, plus",
                features = listOf("Support for common VPNs", "cold storage raised to 10 TB", "CDN credits raised to 500 GB per month"),
                fromPrice = "from €50/year",
                prices = listOf(io.github.consti75.fichierm3.stats.PlanPrice("Upgrade to Premium GOLD", "", meta = "Reduced rate, based on the time left on your subscription", best = true)),
            ),
        ),
        notes = listOf("Additional cold storage at €1/TB/month, from your management console."),
    )

    val transfers: List<Transfer> = listOf(
        Transfer("d1", TransferKind.DOWNLOAD, "Mountains 4K.mkv", 21 * GB, done = 13 * GB, status = TransferStatus.RUNNING, speed = 38 * MB),
        Transfer("d2", TransferKind.DOWNLOAD, "Birthday party.mp4", 2_400 * MB, status = TransferStatus.QUEUED),
        Transfer("d3", TransferKind.DOWNLOAD, "Presentation.pdf", 4 * MB, done = 4 * MB, status = TransferStatus.DONE),
        Transfer("u1", TransferKind.UPLOAD, "Holiday 2026.mp4", 3_800 * MB, done = 1_100 * MB, status = TransferStatus.RUNNING, speed = 9 * MB),
        Transfer(
            "u2", TransferKind.UPLOAD, "Sunset.jpg", 6 * MB, done = 6 * MB, status = TransferStatus.DONE,
            fileUrl = "https://1fichier.com/?demo" + "Sunset.jpg".hashCode().toUInt().toString(36), folderName = "My files",
        ),
    )
}
