package takagi.ru.monica.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import takagi.ru.monica.R
import takagi.ru.monica.keepass.KeePassPasskeyNaming
import takagi.ru.monica.utils.rememberDialogScreenshotPolicy

@Composable
internal fun KeePassPasskeyNamingSetting() {
    val context = LocalContext.current
    var saved by remember(context) { mutableStateOf(KeePassPasskeyNaming.read(context)) }
    var editing by remember { mutableStateOf(false) }
    AutofillActionRow(
        icon = Icons.Outlined.VpnKey,
        setting = Setting.KEEPASS_PASSKEY_SUFFIX,
        subtitle = KeePassPasskeyNaming.title("Example", saved),
        onClick = { editing = true },
    )
    if (!editing) return
    var suffix by remember { mutableStateOf(saved) }
    val valid = KeePassPasskeyNaming.valid(suffix)
    AlertDialog(
        properties = DialogProperties(securePolicy = rememberDialogScreenshotPolicy()),
        onDismissRequest = { editing = false },
        title = { Text(stringResource(R.string.keepass_passkey_suffix)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.keepass_passkey_suffix_hint))
                OutlinedTextField(
                    value = suffix,
                    onValueChange = { suffix = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = !valid,
                    label = { Text(stringResource(R.string.keepass_passkey_suffix)) },
                    supportingText = {
                        Text(if (valid) KeePassPasskeyNaming.title("Example", suffix)
                            else stringResource(R.string.keepass_passkey_suffix_invalid))
                    },
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (option in listOf(KeePassPasskeyNaming.DEFAULT_SUFFIX, KeePassPasskeyNaming.LEGACY_SUFFIX)) {
                        FilterChip(selected = suffix == option, onClick = { suffix = option }, label = { Text(option.trim()) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                KeePassPasskeyNaming.save(context, suffix)
                saved = suffix
                editing = false
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) } },
    )
}
