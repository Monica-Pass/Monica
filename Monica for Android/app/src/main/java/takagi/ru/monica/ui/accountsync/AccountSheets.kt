package takagi.ru.monica.ui.accountsync

import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import takagi.ru.monica.navigation.Screen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountPanel(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(() -> Unit) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        modifier = modifier,
        sheetState = state, onDismissRequest = onClose,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
        ) {
            content { scope.launch { state.hide(); if (!state.isVisible) onClose() } }
        }
    }
}

@Composable
internal fun AddAccountSheet(providers: Set<Int>, onClose: () -> Unit, onAdd: (Int) -> Unit) {
    var choice by remember { mutableStateOf<Int?>(null) }
    AccountPanel(onClose = { choice?.let(onAdd) ?: onClose() }, modifier = Modifier.testTag("account_providers")) { close ->
        Text(stringResource(R.string.account_management_sign_in), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        providers.forEachIndexed { index, provider ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp).testTag("add_$provider"),
                color = approvalRaisedCardColor(), shape = staticGroupedShape(index, providers.size),
                onClick = { if (choice == null) { choice = provider; close() } },
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ProviderIcon(provider, Modifier.size(26.dp))
                    Text(stringResource(provider), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
        }
    }
}

@Composable
internal fun RemoveAccountDialog(account: SyncAccount, onDismiss: () -> Unit, onRemove: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.preview_remove_title)) },
        text = { Text(stringResource(R.string.preview_remove_detail, account.name)) },
        confirmButton = {
            TextButton(onClick = onRemove, enabled = !account.busy, modifier = Modifier.testTag("confirm_remove")) {
                Text(stringResource(R.string.preview_confirm_remove), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        modifier = Modifier.semantics { testTagsAsResourceId = true },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ConfigureAccountSheet(
    owner: SyncAccount, onClose: () -> Unit, onNavigate: (String) -> Unit,
) {
    var showBackup by remember { mutableStateOf(false) }
    var route by remember { mutableStateOf<String?>(null) }
    val options = listOfNotNull(TargetKind.KDBX, TargetKind.MDBX, TargetKind.BACKUP.takeUnless { owner.hasBackup })
    val enabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    AccountPanel(onClose = { route?.let(onNavigate) ?: onClose() }) { close ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProviderIcon(owner.provider, Modifier.size(30.dp))
            Column {
                Text(stringResource(owner.provider), style = MaterialTheme.typography.titleLarge)
                Text(owner.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        AnimatedContent(showBackup, transitionSpec = {
            if (enabled) (expandVertically(motion.defaultSpatialSpec(), Alignment.Top) togetherWith
                shrinkVertically(motion.defaultSpatialSpec(), Alignment.Top)).using(null)
            else EnterTransition.None togetherWith ExitTransition.None
        }, label = "targetChoice") { backup ->
            Column(Modifier.fillMaxWidth()) {
                if (!backup) {
                    options.forEachIndexed { index, option ->
                        val (icon, title, detail) = when (option) {
                            TargetKind.KDBX -> Triple(Icons.Rounded.Key, stringResource(R.string.account_management_kdbx), stringResource(R.string.account_management_compatible))
                            TargetKind.MDBX -> Triple(Icons.Rounded.Storage, stringResource(R.string.account_management_mdbx), stringResource(R.string.account_management_native))
                            TargetKind.BACKUP -> Triple(Icons.Rounded.CloudUpload, stringResource(R.string.account_management_setup_backup), stringResource(R.string.account_management_backup_summary))
                            TargetKind.BITWARDEN -> return@forEachIndexed
                        }
                        Surface(onClick = {
                            if (route == null) {
                                when (option) {
                                    TargetKind.KDBX -> route = Screen.LocalKeePass.route
                                    TargetKind.MDBX -> route = Screen.MdbxManager.createRoute()
                                    TargetKind.BACKUP -> showBackup = true
                                    TargetKind.BITWARDEN -> return@Surface
                                }
                                if (route != null) close()
                            }
                        }, shape = staticGroupedShape(index, options.size),
                            color = approvalRaisedCardColor(),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp).testTag("choose_${option.name}")) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.titleMedium)
                                    Text(detail, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                            }
                        }
                    }
                } else {
                    Text(stringResource(R.string.account_management_setup_backup), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.account_management_manual), Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        TextButton(onClick = { showBackup = false }) { Text(stringResource(R.string.back)) }
                        Button(onClick = {
                            if (route == null) {
                                route = owner.route
                                close()
                            }
                        }, modifier = Modifier.testTag("confirm_target"), shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(R.string.settings))
                        }
                    }
                }
            }
        }
    }
}
