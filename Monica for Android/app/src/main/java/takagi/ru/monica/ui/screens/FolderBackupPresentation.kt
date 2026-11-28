package takagi.ru.monica.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.backup.FolderBackupRecord
import java.text.DateFormat
import java.util.Date

@Composable
internal fun FolderSectionLabel(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.padding(start = 8.dp, top = 6.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun FolderPasswordForm(password: String, confirmation: String, onPassword: (String) -> Unit,
    onConfirmation: (String) -> Unit, existing: Boolean, busy: Boolean) {
    Column(Modifier.padding(top = 22.dp).settingsSearchAnchor(Setting.FOLDER_BACKUP_PASSWORD.title())) {
        FolderSectionLabel(Setting.FOLDER_BACKUP_PASSWORD.title())
        val mismatch = confirmation.isNotEmpty() && confirmation != password
        val colors = MaterialTheme.colorScheme
        val fieldColors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHigh, unfocusedContainerColor = colors.surfaceContainer,
            errorContainerColor = colors.errorContainer,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent)
        TextField(password, onPassword, Modifier.fillMaxWidth().testTag("folder_backup_password"),
            label = { Text(stringResource(R.string.password)) }, leadingIcon = { Icon(Icons.Default.Lock, null) },
            singleLine = true, visualTransformation = PasswordVisualTransformation(), enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
            shape = settingsSectionItemShape(0, 2), colors = fieldColors)
        Spacer(Modifier.height(2.dp))
        TextField(confirmation, onConfirmation, Modifier.fillMaxWidth().testTag("folder_backup_password_confirm"),
            label = { Text(stringResource(R.string.confirm_password)) }, leadingIcon = { Icon(Icons.Default.Key, null) },
            singleLine = true, visualTransformation = PasswordVisualTransformation(), isError = mismatch, enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            shape = settingsSectionItemShape(1, 2), colors = fieldColors)
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (mismatch) Text(stringResource(R.string.db_compare_password_mismatch),
                style = MaterialTheme.typography.bodySmall, color = colors.error)
            Text(if (existing) Setting.FOLDER_BACKUP_PASSWORD.summary() else stringResource(R.string.folder_backup_new_password_hint),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun FolderRetentionDialog(initial: Int, busy: Boolean, error: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var input by remember { mutableStateOf(initial.toString()) }
    val count = input.toIntOrNull()
    val title = Setting.FOLDER_BACKUP_KEEP.title()
    val hint = Setting.FOLDER_BACKUP_KEEP.summary()
    val save = stringResource(R.string.save)
    val cancel = stringResource(R.string.cancel)
    val errorText = error.takeIf { it != 0 }?.let { stringResource(it) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(input, { text -> if (text.length <= 4 && text.all { it in '0'..'9' }) input = text },
                modifier = Modifier.fillMaxWidth().testTag("folder_backup_keep"), label = { Text(title) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                singleLine = true, enabled = !busy)
            Text(hint, style = MaterialTheme.typography.bodySmall)
            errorText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(onClick = { count?.let(onSave) }, enabled = !busy && count in 1..1000 && count != initial) {
            Text(save)
        } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(cancel) } })
}

@Composable
internal fun FolderHelpDialog(onDismiss: () -> Unit) {
    val title = Setting.FOLDER_BACKUP.title()
    val scope = stringResource(R.string.folder_backup_scope)
    val provider = stringResource(R.string.folder_backup_provider_note)
    val close = stringResource(R.string.close)
    AlertDialog(onDismissRequest = onDismiss, icon = { Icon(Icons.Default.FolderOpen, null) },
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(scope)
            Text(provider)
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(close) } })
}
