package takagi.ru.monica.ui.cardwallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.WalletStack

@Composable
internal fun WalletStackCreateDialog(
    selectedCount: Int,
    stacks: List<WalletStack>,
    cardsById: Map<Long, WalletListItem>,
    saving: Boolean,
    onCreate: () -> Unit,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultName = stringResource(R.string.wallet_stack_default_name)
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(if (selectedCount >= 2) R.string.wallet_stack_create else R.string.wallet_stack_add_to_existing)) },
        text = {
            Column(
                Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.wallet_stack_selected_count, selectedCount))
                if (stacks.isNotEmpty()) {
                    HorizontalDivider()
                    Text(stringResource(R.string.wallet_stack_add_to_existing), style = MaterialTheme.typography.labelLarge)
                    stacks.forEach { stack ->
                        val cover = cardsById[stack.coverId] ?: stack.memberIds.firstNotNullOfOrNull(cardsById::get)
                        TextButton(onClick = { onAdd(stack.id) }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(cover?.item?.title ?: defaultName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(stringResource(R.string.wallet_stack_count, stack.memberIds.size),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onCreate,
                enabled = !saving && selectedCount >= 2,
                modifier = Modifier.testTag("wallet_stack_create_confirm")
            ) { Text(stringResource(R.string.wallet_stack_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.cancel)) } }
    )
}
