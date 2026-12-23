package io.github.consti75.fichierm3.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.consti75.fichierm3.BuildConfig
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.UpdateState
import io.github.consti75.fichierm3.Updater
import io.github.consti75.fichierm3.tr

/** Fragt beim Öffnen der App nach Updates und zeigt das Fenster dazu. */
@Composable
fun UpdateHost(auto: Boolean) {
    val context = LocalContext.current
    val updater = Updater.get(context)
    val state by updater.state.collectAsState()
    LaunchedEffect(auto) { if (auto) updater.checkOnStart() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { updater.onResume() }
    UpdateDialog(
        state,
        onDownload = updater::download,
        onInstall = updater::install,
        onSkip = updater::skip,
        onClose = updater::close,
        onPage = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updater.PAGE))) }
            updater.close()
        },
    )
}

@Composable
internal fun UpdateDialog(
    state: UpdateState,
    onDownload: (io.github.consti75.fichierm3.UpdateInfo) -> Unit,
    onInstall: () -> Unit,
    onSkip: (io.github.consti75.fichierm3.UpdateInfo) -> Unit,
    onClose: () -> Unit,
    onPage: () -> Unit,
) {
    if (state == UpdateState.Idle) return
    val context = LocalContext.current
    AlertDialog(
        // Während des Ladens nicht aus Versehen schließen
        onDismissRequest = { if (state !is UpdateState.Downloading) onClose() },
        icon = {
            Icon(
                when (state) {
                    UpdateState.UpToDate -> Icons.Outlined.CheckCircle
                    UpdateState.CheckFailed, is UpdateState.DownloadFailed -> Icons.Outlined.ErrorOutline
                    else -> Icons.Outlined.SystemUpdate
                },
                null,
            )
        },
        title = {
            Text(
                when (state) {
                    is UpdateState.Available -> tr(R.string.update_available, state.info.version)
                    is UpdateState.Downloading -> tr(R.string.update_loading, state.info.version)
                    is UpdateState.Ready -> tr(R.string.update_ready)
                    is UpdateState.DownloadFailed -> tr(R.string.update_load_failed)
                    UpdateState.CheckFailed -> tr(R.string.update_check_failed)
                    UpdateState.UpToDate -> tr(R.string.update_none)
                    else -> tr(R.string.update_checking)
                },
            )
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (state) {
                    is UpdateState.Available -> {
                        Text(
                            tr(R.string.update_installed, BuildConfig.VERSION_NAME) + " · " + context.size(state.info.size),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Column(
                            Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.info.news.forEach { (version, lines) ->
                                Text(tr(R.string.update_news, version), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                lines.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
                            }
                        }
                    }
                    is UpdateState.Downloading -> {
                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                        Text("${(state.progress * 100).toInt()} %")
                    }
                    is UpdateState.Ready -> Text(tr(if (state.needsPermission) R.string.update_permission else R.string.update_ready_text))
                    is UpdateState.DownloadFailed -> Text(tr(R.string.update_failed_text))
                    UpdateState.CheckFailed -> Text(tr(R.string.update_failed_text))
                    UpdateState.UpToDate -> Text(tr(R.string.update_installed, BuildConfig.VERSION_NAME))
                    else -> LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> Button(onClick = { onDownload(state.info) }) { Text(tr(R.string.update_now)) }
                is UpdateState.DownloadFailed -> Button(onClick = { onDownload(state.info) }) { Text(tr(R.string.retry)) }
                is UpdateState.Ready -> Button(onClick = onInstall) { Text(tr(R.string.update_install)) }
                is UpdateState.Downloading, UpdateState.Checking -> TextButton(onClick = onClose) { Text(tr(R.string.cancel)) }
                else -> TextButton(onClick = onClose) { Text(tr(R.string.close)) }
            }
        },
        dismissButton = {
            when (state) {
                is UpdateState.Available -> {
                    TextButton(onClick = { onSkip(state.info) }) { Text(tr(R.string.update_skip)) }
                    TextButton(onClick = onClose) { Text(tr(R.string.update_later)) }
                }
                is UpdateState.Ready -> TextButton(onClick = onClose) { Text(tr(R.string.update_later)) }
                is UpdateState.DownloadFailed, UpdateState.CheckFailed -> TextButton(onClick = onPage) { Text(tr(R.string.update_page)) }
                else -> Unit
            }
        },
    )
}
