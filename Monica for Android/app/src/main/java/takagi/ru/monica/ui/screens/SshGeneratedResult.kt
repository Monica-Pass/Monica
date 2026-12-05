package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.model.SshKeyData
import takagi.ru.monica.utils.ClipboardUtils

@Composable
internal fun SshGeneratedResult(key: SshKeyData, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    SshKeyResult(key, modifier) { value, sensitive ->
        ClipboardUtils.copyToClipboard(context, value, "SSH key", sensitive = sensitive)
    }
}

@Composable
internal fun SshKeyResult(
    key: SshKeyData,
    modifier: Modifier = Modifier,
    onCopy: (String, Boolean) -> Unit
) {
    val menuLock = rememberGeneratorMenuLockState()
    var expanded by remember(key, menuLock.lockGeneration) { mutableStateOf(false) }
    Box(modifier) {
        ElevatedCard(onClick = { menuLock.dispatchIfCurrent { expanded = true } }, modifier = Modifier.fillMaxWidth().testTag("ssh_result")) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.generator_ssh_key), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = { menuLock.dispatchIfCurrent { expanded = true } }) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.more_options))
                    }
                }
                Text(key.fingerprintSha256, fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.titleLarge)
                Text(key.algorithm, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (!menuLock.locked) {
            key(menuLock.lockGeneration) {
                val publicActions = buildList {
                    if (key.publicKeyOpenSsh.isNotBlank()) add(GeneratorKeyAction(R.string.ssh_key_copy_public, Icons.Rounded.Key) {
                        menuLock.dispatchIfCurrent { onCopy(key.publicKeyOpenSsh, false) }
                    })
                    if (key.fingerprintSha256.isNotBlank()) add(GeneratorKeyAction(R.string.ssh_key_copy_fingerprint, Icons.Rounded.Fingerprint) {
                        menuLock.dispatchIfCurrent { onCopy(key.fingerprintSha256, false) }
                    })
                }
                val privateActions = if (key.privateKeyOpenSsh.isNotBlank()) listOf(
                    GeneratorKeyAction(R.string.ssh_key_copy_private, Icons.Rounded.Lock) {
                        menuLock.dispatchIfCurrent { onCopy(key.privateKeyOpenSsh, true) }
                    }
                ) else emptyList()
                GeneratorKeyActionMenu(expanded, { expanded = false }, listOf(publicActions, privateActions), "ssh_actions")
            }
        }
    }
}
