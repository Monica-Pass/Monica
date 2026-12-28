package takagi.ru.monica.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.R

/** Shared folder action surface; persistence and confirmations stay with the owning database. */
@Composable
internal fun FolderActionsDialog(
    name: String, onDismiss: () -> Unit,
    onRename: (() -> Unit)?, onDelete: (() -> Unit)?,
    onMove: (() -> Unit)? = null, onCopy: (() -> Unit)? = null,
    onProperties: (() -> Unit)? = null,
) {
    // Dialog windows install system density; retain the caller's interface and font scale.
    val callerDensity = LocalDensity.current
    val actions = listOfNotNull(
        onProperties?.let { FolderDialogAction(stringResource(R.string.keepass_native_group_properties), Icons.Default.Folder, it) },
        onRename?.let { FolderDialogAction(stringResource(R.string.rename_category), Icons.Default.Edit, it) },
        onMove?.let { FolderDialogAction(stringResource(R.string.move), Icons.AutoMirrored.Filled.DriveFileMove, it) },
        onCopy?.let { FolderDialogAction(stringResource(R.string.copy), Icons.Default.ContentCopy, it) },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { CompositionLocalProvider(LocalDensity provides callerDensity) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
                Text(stringResource(R.string.edit_category), modifier = Modifier.weight(1f))
            }
        } },
        text = { CompositionLocalProvider(LocalDensity provides callerDensity) {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(name, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (actions.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    actions.forEachIndexed { index, action ->
                        FolderActionRow(action, RoundedCornerShape(
                            topStart = if (index == 0) 20.dp else 4.dp,
                            topEnd = if (index == 0) 20.dp else 4.dp,
                            bottomStart = if (index == actions.lastIndex) 20.dp else 4.dp,
                            bottomEnd = if (index == actions.lastIndex) 20.dp else 4.dp,
                        ))
                    }
                }
                if (onDelete != null) FolderActionRow(
                    FolderDialogAction(stringResource(R.string.delete), Icons.Default.Delete, onDelete),
                    RoundedCornerShape(20.dp), destructive = true)
            }
        } },
        confirmButton = { CompositionLocalProvider(LocalDensity provides callerDensity) {
            TextButton(onClick = hapticClick(onDismiss)) { Text(stringResource(R.string.cancel)) }
        } },
    )
}

private data class FolderDialogAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
private fun FolderActionRow(action: FolderDialogAction, shape: RoundedCornerShape, destructive: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (destructive) colors.error else colors.onSurface
    Surface(onClick = hapticClick(action.onClick), shape = shape,
        color = colors.surfaceContainerHighest,
        contentColor = contentColor, modifier = Modifier.fillMaxWidth().semantics { role = Role.Button }) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(10.dp),
                color = if (destructive) colors.errorContainer else colors.secondaryContainer,
                contentColor = if (destructive) colors.onErrorContainer else colors.onSecondaryContainer) {
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    Icon(action.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
            Text(action.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
}
