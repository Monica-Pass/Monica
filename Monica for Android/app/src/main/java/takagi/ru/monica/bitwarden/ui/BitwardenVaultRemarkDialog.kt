package takagi.ru.monica.bitwarden.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.BitwardenVaultLabels
import takagi.ru.monica.bitwarden.localRemark
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.screens.Setting

@Composable
internal fun BitwardenVaultRemarkDialog(
    vault: BitwardenVault,
    remarks: Map<String, String>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember(vault.id) { mutableStateOf(vault.localRemark(remarks)) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(vault.id) {
        try {
            draft = vault.localRemark(BitwardenVaultLabels.get(context).data.first())
        } catch (_: java.io.IOException) {
            failed = true
        } finally {
            loading = false
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) dismiss()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(Setting.BITWARDEN_VAULT_REMARK.titleRes)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it; failed = false },
                    enabled = !saving && !loading, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("bitwarden_remark_input"),
                    label = { Text(stringResource(Setting.BITWARDEN_VAULT_REMARK.titleRes)) },
                    supportingText = { Text(stringResource(if (failed) R.string.save_failed else R.string.bitwarden_vault_remark_hint)) },
                    isError = failed,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && !loading, modifier = Modifier.testTag("bitwarden_remark_save"), onClick = {
                saving = true
                scope.launch {
                    try {
                        BitwardenVaultLabels.save(context, vault, draft)
                        onDismiss()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: java.io.IOException) {
                        failed = true
                    } finally {
                        saving = false
                    }
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving,
                modifier = Modifier.testTag("bitwarden_remark_cancel")) { Text(stringResource(R.string.cancel)) }
        },
    )
}
