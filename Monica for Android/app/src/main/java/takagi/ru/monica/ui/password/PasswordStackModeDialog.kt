package takagi.ru.monica.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import takagi.ru.monica.ui.components.GroupedItemDefaults
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.repository.PasswordPageAggregateStackRepository
import takagi.ru.monica.ui.password.passwordIdFromSelectionKey
import takagi.ru.monica.viewmodel.PasswordViewModel

@Composable
internal fun PasswordStackModeDialog(
    count: Int,
    mode: ManualStackDialogMode,
    onModeChange: (ManualStackDialogMode) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerHigh,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = MaterialTheme.shapes.medium, color = colors.primaryContainer) {
                    Icon(Icons.Outlined.Layers, null, Modifier.padding(10.dp).size(24.dp))
                }
                Column {
                    Text(stringResource(R.string.batch_stack), style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() })
                    Text(stringResource(R.string.selected_items, count), style = MaterialTheme.typography.labelLarge,
                        color = colors.primary)
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(GroupedItemDefaults.Spacing)) {
                ManualStackDialogMode.entries.forEachIndexed { index, option ->
                    StackChoiceRow(stringResource(option.titleRes), stringResource(option.descRes), mode == option,
                        index, ManualStackDialogMode.entries.size, { onModeChange(option) })
                }
            }
        },
        confirmButton = { Button(onClick = onConfirm) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Shared manual stack membership contains identities only, never credential values. */
internal suspend fun applySharedPasswordStackMode(
    mode: ManualStackDialogMode,
    itemKeys: List<String>,
    repository: PasswordPageAggregateStackRepository,
    passwordViewModel: PasswordViewModel? = null,
): Int {
    val ids = itemKeys.mapNotNull(::passwordIdFromSelectionKey)
    if (ids.size != itemKeys.size || ids.size < 2) return 0
    val storedPasswords = ids.filter { it > 0 }
    if (storedPasswords.isNotEmpty()) checkNotNull(passwordViewModel).applyManualStackMode(storedPasswords,
        if (mode == ManualStackDialogMode.NEVER_STACK) PasswordViewModel.ManualStackMode.NEVER_STACK
        else PasswordViewModel.ManualStackMode.AUTO_STACK)
    return when (mode) {
        ManualStackDialogMode.STACK -> repository.applyManualStack(itemKeys)
        ManualStackDialogMode.AUTO_STACK -> repository.clearManualStack(itemKeys)
        ManualStackDialogMode.NEVER_STACK -> repository.markNeverStack(itemKeys)
    }
}
