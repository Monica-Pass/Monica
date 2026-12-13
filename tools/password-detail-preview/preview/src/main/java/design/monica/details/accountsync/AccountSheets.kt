package design.monica.details.accountsync

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import design.monica.details.approvaldesign.*
import kotlinx.coroutines.launch
import takagi.ru.monica.bitwarden.ui.BitwardenVaultMotion
import takagi.ru.monica.bitwarden.ui.bitwardenActionEntrance

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountPanel(onClose: () -> Unit, content: @Composable ColumnScope.(() -> Unit) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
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
internal fun AddAccountSheet(onClose: () -> Unit, onAdd: (Provider) -> Unit) {
    var choice by remember { mutableStateOf<Provider?>(null) }
    AccountPanel(onClose = { choice?.let(onAdd) ?: onClose() }) { close ->
        Text("添加账号", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        Provider.entries.forEachIndexed { index, provider ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp).testTag("add_${provider.name}"),
                color = approvalRaisedCardColor(), shape = staticGroupedShape(index, Provider.entries.size),
                onClick = { if (choice == null) { choice = provider; close() } },
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ProviderIcon(provider, Modifier.size(26.dp))
                    Text(provider.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
        }
        Text("预览使用示例账号，无需登录。", Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AccountActions(
    account: SyncAccount, motion: BitwardenVaultMotion, expanded: Boolean, onRun: () -> Unit, onRemove: () -> Unit,
) {
    val action = if (account.backup) "备份" else "同步"
    val busy = account.phase == SyncPhase.RUNNING
    var confirming by remember(expanded) { mutableStateOf(false) }
    if (confirming && !busy) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("移除账号？") },
            text = { Text("从此设备移除 ${account.identity}，云端文件会保留。") },
            confirmButton = {
                TextButton(onClick = onRemove, modifier = Modifier.testTag("confirm_remove")) {
                    Text("确认移除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("取消") } },
            modifier = Modifier.semantics { testTagsAsResourceId = true },
        )
    }
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp)) {
        account.issue?.let { issue ->
            Text(issue, Modifier.padding(vertical = 4.dp).bitwardenActionEntrance(motion),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        FlowRow(Modifier.fillMaxWidth().bitwardenActionEntrance(motion, stage = 1),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = { confirming = true }, enabled = expanded && !busy,
                modifier = Modifier.testTag("remove_account")) { Text("移除账号") }
            FilledTonalButton(onClick = onRun, enabled = expanded && !busy, shapes = ButtonDefaults.shapes(),
                modifier = Modifier.testTag("run_target")) {
                Text(when (account.phase) {
                    SyncPhase.RUNNING -> "正在$action"
                    SyncPhase.FAILED -> "重试$action"
                    SyncPhase.SIGN_IN -> "模拟重新登录"
                    SyncPhase.LOCKED -> "模拟解锁"
                    else -> "立即$action"
                })
            }
        }
    }
}
