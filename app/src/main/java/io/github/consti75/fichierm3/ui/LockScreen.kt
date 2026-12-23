package io.github.consti75.fichierm3.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.tr

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    GlassBackdrop(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.Center).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.size(112.dp).glassPanel(CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Fingerprint, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Text(tr(R.string.lock_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Button(onClick = onUnlock) { Text(tr(R.string.lock_open)) }
        }
    }
}
