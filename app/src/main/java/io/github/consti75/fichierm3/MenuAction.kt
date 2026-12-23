package io.github.consti75.fichierm3

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.ui.graphics.vector.ImageVector

/** Menüpunkte, die sich ausblenden lassen. Öffnen und Löschen bleiben immer erreichbar. */
enum class MenuAction(val icon: ImageVector, val label: Int, val file: Boolean, val folder: Boolean) {
    PLAY(Icons.Outlined.PlayCircle, R.string.play, false, true),
    SHUFFLE(Icons.Outlined.Shuffle, R.string.play_folder_shuffle, false, true),
    ENQUEUE(Icons.AutoMirrored.Outlined.QueueMusic, R.string.player_enqueue, true, false),
    DOWNLOAD(Icons.Outlined.CloudDownload, R.string.download, true, true),
    SYNC(Icons.Outlined.Sync, R.string.sync, false, true),
    JD(Icons.AutoMirrored.Outlined.Send, R.string.send_to_jd, true, true),
    EXTERNAL(Icons.AutoMirrored.Outlined.OpenInNew, R.string.play_external, true, false),
    SHARE(Icons.Outlined.Share, R.string.share_link, true, true),
    SHARE_SETTINGS(Icons.Outlined.ManageAccounts, R.string.share_settings, false, true),
    COPY_LINK(Icons.Outlined.Link, R.string.copy_link, true, false),
    DETAILS(Icons.Outlined.Info, R.string.details, true, false),
    STATS(Icons.Outlined.QueryStats, R.string.download_stats, true, true),
    START(Icons.Outlined.Home, R.string.start_folder_set, false, true),
    RENAME(Icons.Outlined.DriveFileRenameOutline, R.string.rename, true, true),
    MOVE(Icons.AutoMirrored.Outlined.DriveFileMove, R.string.move, true, true),
    COPY(Icons.Outlined.ContentCopy, R.string.copy, true, false),
    PASSWORD(Icons.Outlined.Lock, R.string.password_set, true, false),
    ACCESS(Icons.Outlined.Shield, R.string.access, true, false),
    SCAN(Icons.Outlined.BugReport, R.string.scan, true, false),
    DESCRIPTION(Icons.Outlined.EditNote, R.string.description_edit, true, false),
    ;

    fun id(folder: Boolean) = (if (folder) "d:" else "f:") + name
}
