package io.github.consti75.fichierm3.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.AccessRules
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.tr
import java.util.Locale

private val ISO by lazy { Locale.getISOCountries().toSet() }
private val IP = Regex("""^(?:\d{1,3}\.){3}\d{1,3}(?:/\d{1,2})?$|^[0-9a-fA-F:]*:[0-9a-fA-F:]+(?:/\d{1,3})?$""")

private fun parts(text: String) = text.split(',', ';', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

/** Festlegen, wer eine Datei laden darf: Länder, Konten, IP-Adressen, nur Premium. */
@Composable
fun AccessDialog(initial: AccessRules, onDismiss: () -> Unit, onConfirm: (AccessRules) -> Unit) {
    var countries by remember { mutableStateOf(initial.countries.joinToString(", ")) }
    var emails by remember { mutableStateOf(initial.emails.joinToString(", ")) }
    var ips by remember { mutableStateOf(initial.ips.joinToString(", ")) }
    var premium by remember { mutableStateOf(initial.premiumOnly) }
    val codes = parts(countries).map { it.uppercase() }
    val codesOk = codes.all { it in ISO }
    val mails = parts(emails)
    val mailsOk = mails.all { '@' in it && '.' in it.substringAfter('@') }
    val addresses = parts(ips)
    val ipsOk = addresses.all { IP.matches(it) }
    val rules = AccessRules(codes, mails, addresses, premium)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.access)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr(R.string.access_text), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    countries, { countries = it }, Modifier.fillMaxWidth(),
                    label = { Text(tr(R.string.access_countries)) },
                    isError = !codesOk,
                    supportingText = {
                        val names = codes.filter { it in ISO }.joinToString { Locale.Builder().setRegion(it).build().getDisplayCountry(appLocale()) }
                        Text(names.ifEmpty { "DE, FR, CH" })
                    },
                )
                OutlinedTextField(
                    emails, { emails = it }, Modifier.fillMaxWidth(),
                    label = { Text(tr(R.string.access_emails)) }, isError = !mailsOk,
                )
                OutlinedTextField(
                    ips, { ips = it }, Modifier.fillMaxWidth(),
                    label = { Text(tr(R.string.access_ips)) }, isError = !ipsOk, supportingText = { Text("203.0.113.5, 198.51.100.0/24") },
                )
                Row(Modifier.fillMaxWidth().clickable { premium = !premium }, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(R.string.access_premium), Modifier.weight(1f))
                    Switch(premium, { premium = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(rules) }, enabled = codesOk && mailsOk && ipsOk) {
                Text(tr(if (rules.isEmpty) R.string.access_remove else R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
    )
}
