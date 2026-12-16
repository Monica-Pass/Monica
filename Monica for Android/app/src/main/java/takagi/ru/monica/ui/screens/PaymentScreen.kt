package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R

@Composable
fun PaymentScreen(
    onNavigateBack: () -> Unit,
    onActivatePlus: () -> Unit,
) {
    var showUnlockConfirmation by rememberSaveable { mutableStateOf(false) }

    SupportAuthorScreen(onNavigateBack = onNavigateBack) {
        Button(
            onClick = { showUnlockConfirmation = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.payment_paid_button))
        }
    }

    if (showUnlockConfirmation) {
        AlertDialog(
            onDismissRequest = { showUnlockConfirmation = false },
            title = { Text(stringResource(R.string.monica_plus_title)) },
            text = { Text(stringResource(R.string.payment_unlock_confirmation)) },
            confirmButton = {
                TextButton(onClick = {
                    if (showUnlockConfirmation) {
                        showUnlockConfirmation = false
                        onActivatePlus()
                        onNavigateBack()
                    }
                }) {
                    Text(stringResource(R.string.payment_unlock_confirm_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnlockConfirmation = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
