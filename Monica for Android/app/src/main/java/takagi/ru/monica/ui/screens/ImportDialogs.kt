package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.transfer.ExpressiveDynamicBadge
import takagi.ru.monica.utils.KeePassOperationException

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PasswordKeyboardTagDialog(
    onDismiss: () -> Unit,
    onConvert: () -> Unit,
    onDrop: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ExpressiveDynamicBadge(
                icon = Icons.Default.Keyboard,
                polygon = MaterialShapes.Square,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.import_password_keyboard_tag_dialog_title),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(stringResource(R.string.import_password_keyboard_tag_dialog_message))
        },
        confirmButton = {
            Button(onClick = onConvert, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.import_password_keyboard_tag_convert_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDrop) {
                Text(stringResource(R.string.import_password_keyboard_tag_drop_action))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZipRestoreConfirmDialog(
    selectedFileName: String?,
    isImporting: Boolean,
    restoreConfig: Boolean = false,
    onRestoreConfigChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ExpressiveDynamicBadge(
                icon = Icons.Default.Archive,
                polygon = MaterialShapes.Cookie9Sided,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.webdav_restore_backup_title),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.webdav_restore_backup_confirm_message,
                        selectedFileName ?: stringResource(R.string.import_data_file_selected),
                    )
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (restoreConfig) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = restoreConfig,
                                enabled = !isImporting,
                                role = Role.Checkbox,
                                onValueChange = onRestoreConfigChange,
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.zip_restore_config),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Checkbox(checked = restoreConfig, onCheckedChange = null, enabled = !isImporting)
                    }
                }
                Text(
                    text = stringResource(R.string.zip_restore_config_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shapes = ButtonDefaults.shapes(),
                enabled = !isImporting,
            ) {
                Text(stringResource(R.string.webdav_restore_action))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isImporting,
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EncryptedImportPasswordDialog(
    importType: String,
    password: String,
    passwordError: String?,
    isImporting: Boolean,
    onPasswordChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    var passwordVisible by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ExpressiveDynamicBadge(
                icon = Icons.Default.Lock,
                polygon = MaterialShapes.SoftBurst,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
        },
        title = {
            val title = when (importType) {
                "monica_zip" -> stringResource(R.string.transfer_zip_password_title)
                "stratum" -> stringResource(R.string.stratum_decrypt_password_title)
                else -> stringResource(R.string.aegis_decrypt_password_title)
            }
            Text(title, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    when (importType) {
                        "monica_zip" -> stringResource(R.string.transfer_zip_password_description)
                        "stratum" -> stringResource(R.string.stratum_decrypt_password_hint)
                        else -> stringResource(R.string.aegis_decrypt_password_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TransferPasswordField(
                    value = password,
                    onValueChange = onPasswordChange,
                    label = stringResource(R.string.password),
                    passwordVisible = passwordVisible,
                    onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                    enabled = !isImporting,
                    errorMessage = passwordError,
                    groupPosition = TransferFieldGroupPosition.Single,
                    imeAction = ImeAction.Done,
                    keyboardActions = KeyboardActions(onDone = {
                        if (!isImporting) onConfirm()
                    }),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shapes = ButtonDefaults.shapes(),
                enabled = !isImporting,
            ) {
                if (isImporting) {
                    LoadingIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.confirm))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isImporting,
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KdbxImportPasswordDialog(
    password: String,
    passwordVisible: Boolean,
    keyFileName: String,
    hasKeyFile: Boolean,
    isImporting: Boolean,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisible: () -> Unit,
    onPickKeyFile: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ExpressiveDynamicBadge(
                icon = Icons.Default.Key,
                polygon = MaterialShapes.Gem,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.kdbx_import_password_title),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.kdbx_import_password_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TransferPasswordField(
                        value = password,
                        onValueChange = onPasswordChange,
                        label = stringResource(R.string.password),
                        passwordVisible = passwordVisible,
                        onTogglePasswordVisible = onTogglePasswordVisible,
                        enabled = !isImporting,
                        groupPosition = TransferFieldGroupPosition.Top,
                        imeAction = ImeAction.Done,
                        keyboardActions = KeyboardActions(onDone = {
                            if ((password.isNotEmpty() || hasKeyFile) && !isImporting) onConfirm()
                        }),
                    )
                    Surface(
                        onClick = onPickKeyFile,
                        enabled = !isImporting,
                        shape = transferFieldShape(TransferFieldGroupPosition.Bottom),
                        color = if (hasKeyFile) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            transferFieldUnfocusedContainerColor()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.local_keepass_key_file_optional),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (hasKeyFile) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Text(
                                    text = keyFileName.ifEmpty {
                                        stringResource(R.string.local_keepass_key_file_tap_to_select)
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (keyFileName.isNotEmpty()) {
                                        if (hasKeyFile) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            IconButton(
                                onClick = onPickKeyFile,
                                enabled = !isImporting,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = stringResource(R.string.local_keepass_select_key_file),
                                    tint = if (hasKeyFile) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
                Text(
                    if (!hasKeyFile) {
                        stringResource(R.string.local_keepass_no_key_file_selected)
                    } else {
                        stringResource(R.string.local_keepass_key_file_selected)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasKeyFile) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shapes = ButtonDefaults.shapes(),
                enabled = (password.isNotEmpty() || hasKeyFile) && !isImporting,
            ) {
                if (isImporting) {
                    LoadingIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.import_data_btn))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isImporting,
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KeepassImportErrorDialog(
    error: KeePassOperationException,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ExpressiveDynamicBadge(
                icon = Icons.Default.ErrorOutline,
                polygon = MaterialShapes.SoftBurst,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.import_data_keepass_error_title),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Text(
                        text = stringResource(R.string.import_data_keepass_error_code_value, error.code.name),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Text(
                    error.message ?: stringResource(R.string.import_data_error),
                    style = MaterialTheme.typography.bodyMedium,
                )
                HorizontalDivider()
                Text(
                    stringResource(R.string.import_data_keepass_error_suggestion_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    keepassImportSuggestion(LocalContext.current, error.code),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.ok))
            }
        }
    )
}
