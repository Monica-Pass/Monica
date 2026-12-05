package takagi.ru.monica.ui.password

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R

/**
 * 删源前降级确认对话框（U7/R8，沿 `AttachmentAwareMoveDialog` 形态）：
 * 批量级汇总——降级类型计数优先 + 可展开的封顶条目标识列表，无逐条目串行对话框。
 * 按钮：继续移动（确认，删源继续）/ 取消并保留原条目（中止整批）。
 *
 * 任何 dismissal 路由（返回键、点遮罩触发 onDismissRequest、宿主因自动锁定离开组合）
 * 与取消按钮走同一条取消路径：一律 complete(false) = 中止整批。
 */
@Composable
fun MappingDegradationConfirmDialog(
    prompt: MappingDegradationGatePrompt,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val summary = prompt.summary
    var expanded by remember { mutableStateOf(false) }
    // 宿主离开组合（含自动锁定拆栈）时提示仍未决 → 视为取消，防止执行流永久挂起。
    DisposableEffect(prompt) {
        onDispose {
            if (!prompt.response.isCompleted) {
                prompt.response.complete(false)
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(summary.titleRes))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = pluralStringResource(
                        summary.messagePluralsRes,
                        summary.degradedEntryCount,
                        summary.degradedEntryCount,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                summary.roleCounts.forEach { roleCount ->
                    Text(
                        text = stringResource(
                            R.string.entry_mapping_degradation_role_count,
                            roleCount.count,
                            stringResource(roleCount.roleTitleRes),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (summary.entryLines.isNotEmpty()) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.entry_mapping_degradation_dialog_details))
                    }
                    if (expanded) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(summary.entryLines) { line ->
                                Text(
                                    text = stringResource(
                                        R.string.entry_mapping_degradation_entry_line,
                                        line.entryTitle,
                                        stringResource(line.roleTitleRes),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        if (summary.overflowCount > 0) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.entry_mapping_degradation_dialog_overflow,
                                    summary.overflowCount,
                                    summary.overflowCount,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.entry_mapping_degradation_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.entry_mapping_degradation_dialog_cancel))
            }
        },
    )
}
