package io.github.consti75.fichierm3

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { App() } }
    }
}

@Composable
private fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = colors) {
        Surface(Modifier.fillMaxSize(), content = content)
    }
}

@Composable
private fun App(model: MainViewModel = viewModel()) {
    if (model.state.loggedIn) BrowserScreen(model) else LoginScreen(model)
}

@Composable
private fun LoginScreen(model: MainViewModel) {
    var key by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, androidx.compose.ui.Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.disclaimer), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text(stringResource(R.string.api_key)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        model.state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = { model.login(key) },
            enabled = key.isNotBlank() && !model.state.loading,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.login)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowserScreen(model: MainViewModel) {
    val state = model.state
    val context = LocalContext.current
    BackHandler(enabled = state.path.size > 1) { model.back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.path.last().name.ifEmpty { stringResource(R.string.root) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (state.path.size > 1) {
                        IconButton(onClick = model::back) {
                            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    TextButton(onClick = model::logout) { Text(stringResource(R.string.logout)) }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = model::refresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(Modifier.fillMaxSize()) {
                state.error?.let { message ->
                    item { Text(message, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
                }
                val listing = state.listing ?: return@LazyColumn
                if (listing.folders.isEmpty() && listing.files.isEmpty()) {
                    item { Text(stringResource(R.string.empty), Modifier.padding(16.dp)) }
                }
                items(listing.folders) { folder ->
                    ListItem(
                        headlineContent = { Text(folder.name) },
                        leadingContent = { Icon(painterResource(R.drawable.ic_folder), null) },
                        modifier = Modifier.clickable { model.open(folder) },
                    )
                }
                items(listing.files) { file ->
                    ListItem(
                        headlineContent = { Text(file.name) },
                        supportingContent = {
                            Text("${Formatter.formatShortFileSize(context, file.size)} · ${file.date}")
                        },
                        leadingContent = { Icon(painterResource(R.drawable.ic_file), null) },
                        modifier = Modifier.clickable { shareLink(context, file) },
                    )
                }
            }
        }
    }
}

private fun shareLink(context: Context, file: RemoteFile) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, file.name)
        .putExtra(Intent.EXTRA_TEXT, file.url)
    context.startActivity(Intent.createChooser(send, file.name))
}
