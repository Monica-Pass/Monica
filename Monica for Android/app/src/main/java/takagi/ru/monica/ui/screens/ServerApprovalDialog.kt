package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import takagi.ru.monica.R
import takagi.ru.monica.security.ServerApproval
import takagi.ru.monica.security.ServerTransport
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.rememberDialogScreenshotPolicy

@Composable
internal fun ServerApprovalDialog(
    approval: ServerApproval,
    onDismiss: () -> Unit,
    onContinue: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    val requestedAt = remember(approval) { generation }
    if (!unlocked || generation != requestedAt || !lifecycleState.isAtLeast(Lifecycle.State.STARTED)) {
        LaunchedEffect(approval) { onDismiss() }
        return
    }
    val http = approval.fingerprint == null
    val enable = http || !ServerTransport.selfSignedAllowed
    AlertDialog(
        properties = DialogProperties(securePolicy = rememberDialogScreenshotPolicy()),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(when {
            http -> R.string.transport_http
            enable -> R.string.transport_self_signed
            else -> R.string.transport_verify
        })) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.legacy_ui_certificate_host, approval.authority))
                approval.fingerprint?.let {
                    Text("SHA-256\n$it", style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(if (http) R.string.transport_http_description else R.string.transport_verify_hint))
            }
        },
        confirmButton = {
            TextButton(modifier = Modifier.testTag("server_approval_confirm"), onClick = {
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@TextButton
                SessionManager.publishAtGeneration(requestedAt) { approval.accept(context) } ?: return@TextButton
                onContinue()
            }) { Text(stringResource(if (enable) R.string.transport_enable else R.string.legacy_ui_continue_connect)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("server_approval_cancel")) { Text(stringResource(R.string.cancel)) }
        },
    )
}
