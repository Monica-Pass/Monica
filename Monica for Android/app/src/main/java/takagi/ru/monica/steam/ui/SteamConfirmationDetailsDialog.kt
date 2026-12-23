package takagi.ru.monica.steam.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import takagi.ru.monica.R
import takagi.ru.monica.steam.network.SteamConfirmation

@Composable
internal fun SteamConfirmationDetailsDialog(
    accountLabel: String,
    confirmation: SteamConfirmation,
    loadDetails: suspend (SteamConfirmation) -> String?,
    onDismiss: () -> Unit,
    onDecision: (Boolean) -> Unit
) {
    var loading by remember(confirmation) { mutableStateOf(true) }
    var details by remember(confirmation) { mutableStateOf<String?>(null) }
    LaunchedEffect(confirmation) {
        details = try {
            loadDetails(confirmation)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        loading = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(confirmation.typeName.ifBlank { stringResource(R.string.details) }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.VerifiedUser, null)
                    Text(accountLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
                Text(confirmation.headline.ifBlank { confirmation.id }, style = MaterialTheme.typography.titleMedium)
                if (confirmation.summary.isNotBlank()) Text(confirmation.summary)
                if (confirmation.creationTime > 0) {
                    Text(DateFormat.getDateTimeInstance().format(Date(confirmation.creationTime * 1000L)))
                }
                if (loading) LinearProgressIndicator()
                else Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text(details ?: stringResource(R.string.steam_confirmation_details_unavailable),
                    Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
            }
        },
        confirmButton = {
            Button(onClick = { onDecision(true) }, enabled = !loading) { Text(stringResource(R.string.steam_approve)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                TextButton(onClick = { onDecision(false) }) {
                    Text(stringResource(R.string.steam_reject), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}
