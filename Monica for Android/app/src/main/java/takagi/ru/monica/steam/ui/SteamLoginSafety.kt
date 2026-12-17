package takagi.ru.monica.steam.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R

@Composable
internal fun SteamLoginHeading(title: String, onLocal: () -> Unit) {
    var showRisk by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        IconButton(onClick = { showRisk = true }) {
            Icon(
                Icons.Outlined.HelpOutline,
                contentDescription = stringResource(R.string.steam_online_risk_title),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
    if (showRisk) {
        AlertDialog(
            onDismissRequest = { showRisk = false },
            title = { Text(stringResource(R.string.steam_online_risk_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(stringResource(R.string.steam_online_risk_body))
                    FilledTonalButton(
                        onClick = {
                            showRisk = false
                            onLocal()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.steam_key_only_import_button)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRisk = false }) { Text(stringResource(R.string.ok)) }
            }
        )
    }
}

@Composable
internal fun SteamAuthenticatorConsentDialog(
    steamId: String,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.steam_guard_consent_title)) },
        text = {
            Text(
                stringResource(R.string.steam_guard_consent_body, steamId),
                Modifier.verticalScroll(rememberScrollState())
            )
        },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !busy) {
                Text(stringResource(R.string.steam_guard_consent_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
