package takagi.ru.monica.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.utils.BackupFile
import takagi.ru.monica.utils.BackupRestoreApplier
import takagi.ru.monica.utils.RestoreResult
import takagi.ru.monica.utils.WebDavHelper
import java.util.Locale

private fun monicaConfigEntryDisplayName(context: Context, entry: String): String {
    val normalized = entry.substringAfterLast('/').lowercase(Locale.ROOT)
    return when (normalized) {
        "webdav_connection.json", "webdav_config.json" -> context.getString(R.string.legacy_ui_config_webdav)
        "page_adjustment_settings.json" -> context.getString(R.string.legacy_ui_config_page_adjustment)
        "autofill_blocked_fields.json" -> context.getString(R.string.legacy_ui_config_autofill_blocked_fields)
        "autofill_save_blocked_targets.json" -> context.getString(R.string.legacy_ui_config_autofill_save_blocklist)
        "autofill_blacklist.json" -> context.getString(R.string.legacy_ui_config_autofill_blocklist)
        "bitwarden_vaults.json" -> context.getString(R.string.legacy_ui_config_bitwarden)
        "security_questions.json" -> context.getString(R.string.legacy_ui_config_security_questions)
        "common_account.json" -> context.getString(R.string.legacy_ui_config_account_templates)
        "monica_config.json" -> context.getString(R.string.legacy_ui_config_monica)
        else -> entry.substringAfterLast('/')
    }
}

private enum class RestoreMode {
    MERGE_LOCAL,
    REPLACE_LOCAL,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackupRestoreDialogs(
    backup: BackupFile,
    readBackup: suspend (String?, Boolean, Boolean?) -> Result<RestoreResult>,
    passwordRepository: PasswordRepository,
    secureItemRepository: SecureItemRepository,
    onRestoreSuccess: () -> Unit,
    onDismiss: () -> Unit,
    onBusyChanged: (Boolean) -> Unit,
) {
    val unlocked by takagi.ru.monica.security.SessionManager.isUnlocked.collectAsState()
    if (!unlocked) return
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val coroutineScope = rememberCoroutineScope()
    val generation = remember { takagi.ru.monica.security.SessionManager.lockGeneration.value }
    fun checkSession() {
        check(takagi.ru.monica.security.SessionManager.isUnlocked.value &&
            generation == takagi.ru.monica.security.SessionManager.lockGeneration.value)
    }
    var showRestoreDialog by remember { mutableStateOf(true) }
    var isRestoring by remember { mutableStateOf(false) }
    var selectedRestoreMode by remember { mutableStateOf(RestoreMode.MERGE_LOCAL) }
    var restoreGlobalDedup by remember { mutableStateOf(false) }
    var showMonicaConfigOverwriteDialog by remember { mutableStateOf(false) }
    var pendingMonicaConfigEntries by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingDecryptPassword by remember { mutableStateOf<String?>(null) }
    var showRestartRequiredDialog by remember { mutableStateOf(false) }
    var restartCountdownSeconds by remember { mutableStateOf(5) }

    // New state variables for smart decryption
    var showPasswordInputDialog by remember { mutableStateOf(false) }
    var tempPassword by remember { mutableStateOf("") }

    fun resolveRestoreOverwrite(): Boolean = selectedRestoreMode == RestoreMode.REPLACE_LOCAL

    fun resolveLocalOnlyDedup(): Boolean = when (selectedRestoreMode) {
        RestoreMode.MERGE_LOCAL -> !restoreGlobalDedup
        RestoreMode.REPLACE_LOCAL -> true
    }

    suspend fun handleRestoreResult(
        result: Result<RestoreResult>,
        localOnlyDedup: Boolean,
        decryptPassword: String?,
    ) {
        if (result.isSuccess) {
            val restoreResult = result.getOrNull() ?: return
            val report = restoreResult.report
            val stats = BackupRestoreApplier.applyRestoreResult(
                context = context,
                restoreResult = restoreResult,
                passwordRepository = passwordRepository,
                secureItemRepository = secureItemRepository,
                localOnlyDedup = localOnlyDedup,
                logTag = "WebDavBackup"
            )

            isRestoring = false
            pendingDecryptPassword = null
            pendingMonicaConfigEntries = emptyList()
            showMonicaConfigOverwriteDialog = false
            // P0修复：显示详细报告
            val message = if (report.hasIssues()) {
                // 有问题，显示详细报告
                report.getSummary(context)
            } else {
                // 无问题，显示简洁消息
                buildString {
                    val summaryParts = mutableListOf<String>()
                    summaryParts += screenStrings.get(R.string.webdav_restore_summary_part_passwords, stats.passwordImported)
                    summaryParts += screenStrings.get(R.string.webdav_restore_summary_part_other_data, stats.secureItemImported)
                    if (stats.passkeyImported > 0) {
                        summaryParts += screenStrings.get(R.string.legacy_ui_restore_passkey_count, stats.passkeyImported)
                    }
                    if (stats.steamAccountImported > 0) {
                        summaryParts += "Steam maFile ${stats.steamAccountImported}"
                    }
                    append(
                        screenStrings.get(
                            R.string.webdav_restore_summary_success,
                            summaryParts.joinToString(", ")
                        )
                    )

                    val issuesParts = mutableListOf<String>()
                    if (stats.passwordSkipped > 0) {
                        issuesParts += screenStrings.get(
                            R.string.webdav_restore_summary_part_duplicate_passwords,
                            stats.passwordSkipped
                        )
                    }
                    if (stats.secureItemSkipped > 0) {
                        issuesParts += screenStrings.get(
                            R.string.webdav_restore_summary_part_duplicate_data,
                            stats.secureItemSkipped
                        )
                    }
                    if (stats.passwordFailed > 0) {
                        issuesParts += screenStrings.get(
                            R.string.webdav_restore_summary_part_password_failed,
                            stats.passwordFailed
                        )
                    }
                    if (stats.secureItemFailed > 0) {
                        issuesParts += screenStrings.get(
                            R.string.webdav_restore_summary_part_data_failed,
                            stats.secureItemFailed
                        )
                    }
                    if (stats.passkeySkipped > 0) {
                        issuesParts += screenStrings.get(R.string.legacy_ui_restore_passkey_duplicate_count, stats.passkeySkipped)
                    }
                    if (stats.passkeyFailed > 0) {
                        issuesParts += screenStrings.get(R.string.legacy_ui_restore_passkey_failed_count, stats.passkeyFailed)
                    }

                    if (issuesParts.isNotEmpty()) {
                        append(
                            "\n" + screenStrings.get(
                                R.string.webdav_restore_summary_issues_prefix,
                                issuesParts.joinToString(", ")
                            )
                        )
                    }

                    // 如果有导入失败，显示详细信息
                    if (stats.passwordFailed > 0 || stats.secureItemFailed > 0) {
                        append("\n\n${screenStrings.get(R.string.webdav_restore_summary_failed_details)}")
                        stats.failedPasswordDetails.take(5).forEach { append("\n• $it") }
                        stats.failedSecureItemDetails.take(5).forEach { append("\n• $it") }
                        if (stats.passwordFailed + stats.secureItemFailed > 10) {
                            append("\n${screenStrings.get(R.string.webdav_restore_summary_more_logs)}")
                        }
                    }
                }
            }
            Toast.makeText(
                context,
                message,
                Toast.LENGTH_LONG
            ).show()

            if (restoreResult.restartRecommended) {
                restartCountdownSeconds = 5
                showRestartRequiredDialog = true
            }
            onRestoreSuccess()
        } else {
            isRestoring = false
            val exception = result.exceptionOrNull()
            if (exception is WebDavHelper.PasswordRequiredException) {
                tempPassword = decryptPassword.orEmpty()
                showPasswordInputDialog = true
            } else if (exception is WebDavHelper.MonicaConfigDecisionRequiredException) {
                pendingDecryptPassword = decryptPassword
                pendingMonicaConfigEntries = exception.configEntries
                showMonicaConfigOverwriteDialog = true
            } else {
                val error = exception?.message ?: screenStrings.get(R.string.import_data_unknown_error)
                Toast.makeText(
                    context,
                    screenStrings.get(R.string.webdav_restore_failed, error),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun startRestore(
        decryptPassword: String? = null,
        restoreMonicaConfig: Boolean? = null,
    ) {
        isRestoring = true
        coroutineScope.launch {
            var parsed: RestoreResult? = null
            try {
                checkSession()
                val result = readBackup(decryptPassword, resolveRestoreOverwrite(), restoreMonicaConfig)
                parsed = result.getOrNull()
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                checkSession()
                handleRestoreResult(
                    result = result,
                    localOnlyDedup = resolveLocalOnlyDedup(),
                    decryptPassword = decryptPassword,
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                isRestoring = false
                Toast.makeText(
                    context,
                    screenStrings.get(R.string.webdav_restore_failed, e.message ?: screenStrings.get(R.string.import_data_unknown_error)),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
                    parsed?.content?.portableAttachments?.close()
                }
            }
        }
    }

    LaunchedEffect(showRestartRequiredDialog) {
        if (showRestartRequiredDialog) {
            while (restartCountdownSeconds > 0) {
                delay(1000)
                restartCountdownSeconds -= 1
            }
        }
    }

    val restartCountdownProgress by animateFloatAsState(
        targetValue = ((5 - restartCountdownSeconds).coerceAtLeast(0) / 5f),
        animationSpec = tween(durationMillis = 350),
        label = "restore_restart_progress",
    )
    val restartCountdownRingProgress by animateFloatAsState(
        targetValue = (restartCountdownSeconds.coerceAtLeast(0) / 5f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 350),
        label = "restore_restart_ring",
    )

    LaunchedEffect(isRestoring) { onBusyChanged(isRestoring) }
    DisposableEffect(Unit) { onDispose { onBusyChanged(false) } }
    LaunchedEffect(showRestoreDialog, isRestoring, showPasswordInputDialog,
        showMonicaConfigOverwriteDialog, showRestartRequiredDialog) {
        if (!showRestoreDialog && !isRestoring && !showPasswordInputDialog &&
            !showMonicaConfigOverwriteDialog && !showRestartRequiredDialog) onDismiss()
    }
    if (showRestoreDialog) {
        CloudBackupRestoreSheet(
            backup = backup, sizeLabel = android.text.format.Formatter.formatShortFileSize(context, backup.size),
            merge = selectedRestoreMode == RestoreMode.MERGE_LOCAL, globalDedup = restoreGlobalDedup,
            onMergeChange = { selectedRestoreMode = if (it) RestoreMode.MERGE_LOCAL else RestoreMode.REPLACE_LOCAL },
            onGlobalDedupChange = { restoreGlobalDedup = it },
            onDismiss = { showRestoreDialog = false },
            onRestore = {
                showRestoreDialog = false
                startRestore(decryptPassword = null, restoreMonicaConfig = null)
            },
        )
    }

    // 密码输入对话框
    if (showPasswordInputDialog) {
        BackupRestoreAlertDialog(
            onDismissRequest = { showPasswordInputDialog = false },
            title = { Text(stringResource(R.string.webdav_enter_decrypt_password)) },
            text = {
                Column {
                    Text(stringResource(R.string.webdav_restore_encrypted_hint))
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        shape = DatabaseManagementFieldShape,
                        value = tempPassword,
                        onValueChange = { tempPassword = it },
                        label = { Text(stringResource(R.string.password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPasswordInputDialog = false
                        pendingDecryptPassword = tempPassword
                        startRestore(
                            decryptPassword = tempPassword,
                            restoreMonicaConfig = null,
                        )
                    }
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordInputDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showMonicaConfigOverwriteDialog) {
        val displayEntries = pendingMonicaConfigEntries
            .map { monicaConfigEntryDisplayName(context, it) }
            .distinct()
        BackupRestoreAlertDialog(
            onDismissRequest = {
                if (!isRestoring) {
                    showMonicaConfigOverwriteDialog = false
                }
            },
            title = { Text(stringResource(R.string.webdav_restore_config_detected_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(
                            R.string.webdav_restore_config_detected_desc,
                            displayEntries.size,
                        )
                    )
                    displayEntries.take(4).forEach { entry ->
                        Text(
                            text = "• $entry",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (displayEntries.size > 4) {
                        Text(
                            text = stringResource(
                                R.string.webdav_restore_config_detected_more,
                                displayEntries.size - 4,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isRestoring,
                    onClick = {
                        showMonicaConfigOverwriteDialog = false
                        startRestore(
                            decryptPassword = pendingDecryptPassword,
                            restoreMonicaConfig = true,
                        )
                    }
                ) {
                    Text(stringResource(R.string.webdav_restore_config_overwrite_action))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isRestoring,
                    onClick = {
                        showMonicaConfigOverwriteDialog = false
                        startRestore(
                            decryptPassword = pendingDecryptPassword,
                            restoreMonicaConfig = false,
                        )
                    }
                ) {
                    Text(stringResource(R.string.webdav_restore_config_keep_local_action))
                }
            }
        )
    }

    if (showRestartRequiredDialog) {
        BackupRestoreAlertDialog(
            onDismissRequest = {
                if (restartCountdownSeconds <= 0) {
                    showRestartRequiredDialog = false
                }
            },
            title = { Text(stringResource(R.string.webdav_restore_restart_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(
                            R.string.webdav_restore_restart_desc,
                            backup.name,
                        )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            progress = { restartCountdownRingProgress },
                            strokeWidth = 4.dp,
                        )
                        Text(
                            text = if (restartCountdownSeconds > 0) {
                                screenStrings.get(
                                    R.string.webdav_restore_restart_countdown,
                                    restartCountdownSeconds,
                                )
                            } else {
                                screenStrings.get(R.string.webdav_restore_restart_ready)
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { restartCountdownProgress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(R.string.webdav_restore_restart_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = restartCountdownSeconds <= 0,
                    onClick = { showRestartRequiredDialog = false }
                ) {
                    Text(
                        if (restartCountdownSeconds > 0) {
                            screenStrings.get(
                                R.string.webdav_restore_restart_wait_action,
                                restartCountdownSeconds,
                            )
                        } else {
                            screenStrings.get(R.string.confirm)
                        }
                    )
                }
            },
        )
    }

}

@Composable
private fun BackupRestoreAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    val window = backupWindowEnvironment()
    AlertDialog(onDismissRequest = onDismissRequest,
        title = { window.Provide(title) }, text = { window.Provide(text) },
        confirmButton = { window.Provide(confirmButton) },
        dismissButton = dismissButton?.let { action -> { window.Provide(action) } })
}
