package design.monica.details.sheetlab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import design.monica.details.R
import takagi.ru.monica.ui.components.animateMonicaContentSize

@Composable
internal fun PasswordPath(
    labels: List<String>,
    onNavigate: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxWidth().animateMonicaContentSize()) {
        val compact = maxWidth / LocalDensity.current.fontScale < 260.dp
        val rootWidth = if (labels.size == 2) maxWidth * .46f else maxWidth * .3f
        val parentWidth = maxWidth * .25f
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (labels.size > 1) {
                if (compact && labels.size > 2) {
                    IconButton(onClick = { onNavigate(0) }) {
                        Icon(Icons.Rounded.Storage, labels.first(), Modifier.size(20.dp))
                    }
                } else {
                    PathLink(labels.first(), rootWidth, showStorage = !compact && labels.size < 4) { onNavigate(0) }
                }
                PathSeparator()
            }
            if (labels.size > 2) {
                if (labels.size == 3) {
                    PathLink(labels[1], parentWidth) { onNavigate(1) }
                } else {
                    PathParents(labels, onNavigate)
                }
                PathSeparator()
            }
            CurrentFolder(labels.last(), atRoot = labels.size == 1)
        }
    }
}

@Composable
private fun PathLink(label: String, maxWidth: Dp, showStorage: Boolean = false, onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.widthIn(min = 48.dp, max = maxWidth).heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (showStorage) Icon(Icons.Rounded.Storage, null, Modifier.size(18.dp), tint = tint)
        Text(label, color = tint, style = MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CurrentFolder(label: String, atRoot: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(start = if (atRoot) 0.dp else 8.dp)
            .semantics(mergeDescendants = true) { selected = true }
            .background(colors.primaryContainer, RoundedCornerShape(10.dp, 20.dp, 20.dp, 10.dp))
            .heightIn(min = 34.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (atRoot) Icons.Rounded.Storage else Icons.Rounded.FolderOpen,
            null, Modifier.size(18.dp), tint = colors.onPrimaryContainer)
        Text(label, style = MaterialTheme.typography.titleSmall, color = colors.onPrimaryContainer,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PathSeparator() {
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(16.dp),
        tint = MaterialTheme.colorScheme.outline)
}

@Composable
private fun PathParents(labels: List<String>, onNavigate: (Int) -> Unit) {
    var expanded by remember(labels) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.lab_folders), Modifier.size(20.dp))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for (index in 1 until labels.lastIndex) {
                DropdownMenuItem(
                    text = { Text(labels[index]) },
                    leadingIcon = { Icon(Icons.Rounded.Folder, null) },
                    onClick = {
                        expanded = false
                        onNavigate(index)
                    },
                )
            }
        }
    }
}
