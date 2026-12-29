package takagi.ru.monica.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.utils.KEEPASS_DISPLAY_PATH_SEPARATOR
import takagi.ru.monica.utils.KeePassGroupInfo
import takagi.ru.monica.utils.decodeKeePassPathSegments

@Composable
internal fun StoragePickerBrowserBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // The modal has its own dispatcher; the Activity owner can be inherited through locals.
    val owner = LocalView.current.findViewTreeOnBackPressedDispatcherOwner()
    if (owner != null) {
        CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides owner) {
            BackHandler(enabled = enabled, onBack = onBack)
        }
    } else {
        BackHandler(enabled = enabled, onBack = onBack)
    }
}

/** Switch between searchable database choices and folders inside the same sheet. */
@Composable
internal fun StoragePickerBrowserBar(
    sourceLabel: String,
    sourceIcon: ImageVector,
    browsingSources: Boolean,
    onBrowseSources: (Boolean) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    revealProgress: () -> Float,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    StoragePickerDatabaseButton(
        sourceLabel = sourceLabel,
        sourceIcon = sourceIcon,
        browsingSources = browsingSources,
        revealProgress = revealProgress,
        onClick = { onBrowseSources(!browsingSources) },
    )
    TextField(
        value = query, onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().testTag("storage_picker_search"),
        placeholder = { Text(stringResource(R.string.search)) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = if (query.isEmpty()) null else ({
            IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Default.Close, stringResource(R.string.clear_search))
            }
        }),
        singleLine = true, shape = RoundedCornerShape(20.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun StoragePickerDatabaseButton(
    sourceLabel: String,
    sourceIcon: ImageVector,
    browsingSources: Boolean,
    revealProgress: () -> Float,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(if (browsingSources) {
                    R.string.category_selection_menu_folders
                } else R.string.category_selection_menu_databases),
                onClick = onClick,
            )
            .testTag(if (browsingSources) "storage_picker_folders" else "storage_picker_sources")
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(sourceIcon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.category_selection_menu_databases),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(sourceLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Icon(
            Icons.Default.ExpandMore, null,
            modifier = Modifier.graphicsLayer { rotationZ = revealProgress() * 180f },
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/** Shared display metadata only: callers keep their own target IDs and eligibility rules. */
internal data class StoragePickerFolderDisplay(
    val title: String,
    val parentPathLabel: String? = null,
    val depth: Int = 0,
)

internal data class StoragePickerMdbxFolderNode(
    val folder: MdbxStoredFolderEntry,
    val display: StoragePickerFolderDisplay,
)

internal fun matchesStoragePickerFolderQuery(
    title: String,
    parentPathLabel: String?,
    query: String,
): Boolean {
    val normalized = query.trim()
    if (normalized.isEmpty()) return true
    if (title.contains(normalized, ignoreCase = true)) return true
    val parent = parentPathLabel.orEmpty()
    if (parent.isBlank()) return false
    if (parent.contains(normalized, ignoreCase = true)) return true
    val segments = parent.split(" / ", KEEPASS_DISPLAY_PATH_SEPARATOR) + title
    return listOf("/", " / ", KEEPASS_DISPLAY_PATH_SEPARATOR).any { separator ->
        segments.joinToString(separator).contains(normalized, ignoreCase = true)
    }
}

internal fun buildLocalCategoryFolderDisplay(path: String): StoragePickerFolderDisplay {
    val segments = splitStoragePickerPathSegments(path)
    if (segments.isEmpty()) {
        return StoragePickerFolderDisplay(title = path)
    }
    return StoragePickerFolderDisplay(
        title = segments.last(),
        parentPathLabel = segments.dropLast(1)
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" / "),
        depth = (segments.size - 1).coerceAtLeast(0),
    )
}

internal fun buildKeePassGroupFolderDisplay(group: KeePassGroupInfo): StoragePickerFolderDisplay {
    val pathSegments = decodeKeePassPathSegments(group.path)
    val display = pathSegments.lastOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: group.name.ifBlank { group.displayPath }
    val parentPath = pathSegments
        .dropLast(1)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(KEEPASS_DISPLAY_PATH_SEPARATOR)
    val pathDepth = (pathSegments.size - 1).coerceAtLeast(0)
    return StoragePickerFolderDisplay(
        title = display.ifBlank { group.path },
        parentPathLabel = parentPath,
        depth = maxOf(group.depth.coerceAtLeast(0), pathDepth),
    )
}

internal fun buildMdbxFolderDisplayNodes(
    folders: List<MdbxStoredFolderEntry>,
): List<StoragePickerMdbxFolderNode> {
    val validFolders = folders
        .filter { it.folderId.isNotBlank() }
        .distinctBy { it.folderId }
    if (validFolders.isEmpty()) return emptyList()

    val folderById = validFolders.associateBy { it.folderId }
    val childrenByParent = validFolders.groupBy { it.parentFolderId.normalizedMdbxParentIdForPicker() }
    val result = mutableListOf<StoragePickerMdbxFolderNode>()
    val addedIds = mutableSetOf<String>()

    fun appendChildren(parentId: String?, parentNames: List<String>, depth: Int, seen: Set<String>) {
        childrenByParent[parentId]
            .orEmpty()
            .sortedWith(compareBy<MdbxStoredFolderEntry>({ it.name.lowercase() }, { it.folderId }))
            .forEach { folder ->
                if (folder.folderId in seen) return@forEach
                val name = folder.name.ifBlank { "Folder ${folder.folderId.take(8)}" }
                addedIds += folder.folderId
                result += StoragePickerMdbxFolderNode(
                    folder = folder,
                    display = StoragePickerFolderDisplay(
                        title = name,
                        parentPathLabel = parentNames.takeIf { it.isNotEmpty() }?.joinToString(" / "),
                        depth = depth,
                    ),
                )
                appendChildren(
                    parentId = folder.folderId,
                    parentNames = parentNames + name,
                    depth = depth + 1,
                    seen = seen + folder.folderId,
                )
            }
    }

    appendChildren(parentId = null, parentNames = emptyList(), depth = 0, seen = emptySet())
    validFolders
        .filterNot { it.folderId in addedIds }
        .sortedWith(compareBy<MdbxStoredFolderEntry>({ it.name.lowercase() }, { it.folderId }))
        .forEach { folder ->
            val visited = mutableSetOf(folder.folderId)
            val parentNames = mutableListOf<String>()
            var parentId = folder.parentFolderId.normalizedMdbxParentIdForPicker()
            var depth = 0
            while (parentId != null && depth < 16 && visited.add(parentId)) {
                val parent = folderById[parentId] ?: break
                parent.name.takeIf { it.isNotBlank() }?.let(parentNames::add)
                parentId = parent.parentFolderId.normalizedMdbxParentIdForPicker()
                depth++
            }
            parentNames.reverse()
            result += StoragePickerMdbxFolderNode(
                folder = folder,
                display = StoragePickerFolderDisplay(
                    title = folder.name.ifBlank { "Folder ${folder.folderId.take(8)}" },
                    parentPathLabel = parentNames.takeIf { it.isNotEmpty() }?.joinToString(" / "),
                    depth = parentNames.size,
                ),
            )
        }
    return result
}

private fun String?.normalizedMdbxParentIdForPicker(): String? {
    val value = this?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return if (value.equals("root", ignoreCase = true)) null else value
}

private fun splitStoragePickerPathSegments(path: String): List<String> {
    return path
        .split('/')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map(::decodeStoragePickerPathSegment)
}

private fun decodeStoragePickerPathSegment(segment: String): String {
    val decoded = runCatching { Uri.decode(segment).trim() }
        .getOrNull()
        .orEmpty()
    return decoded.ifBlank { segment }
}

/** Shared presentation only: each caller retains its selection and capability checks. */
@Composable
internal fun StoragePickerRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    position: Int,
    lastIndex: Int,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    multiSelect: Boolean = false,
    statusDotColor: Color? = null,
    depth: Int = 0,
) {
    val shape = RoundedCornerShape(
        topStart = if (position == 0) 22.dp else 4.dp,
        topEnd = if (position == 0) 22.dp else 4.dp,
        bottomStart = if (position == lastIndex) 22.dp else 4.dp,
        bottomEnd = if (position == lastIndex) 22.dp else 4.dp,
    )
    val colors = MaterialTheme.colorScheme
    val selectionModifier = if (multiSelect) {
        Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
    } else {
        Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    }
    Row(
        modifier = modifier.fillMaxWidth().clip(shape)
            .background(if (selected) colors.secondaryContainer else colors.surfaceContainerHigh)
            .then(selectionModifier).heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Keep deep paths readable on narrow screens. The complete parent path is text below.
        if (depth > 0) {
            Box(Modifier.padding(start = (depth.coerceAtMost(3) * 4).dp)
                .width(2.dp).height(24.dp).background(colors.outlineVariant, CircleShape))
        }
        Box(Modifier.size(36.dp).background(
            if (selected) colors.secondary else colors.surfaceContainerHighest, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp),
                tint = if (selected) colors.onSecondary else colors.onSurfaceVariant)
            if (statusDotColor != null) {
                Box(Modifier.align(Alignment.BottomEnd).size(10.dp)
                    .background(colors.surface, CircleShape).padding(2.dp)
                    .background(statusDotColor, CircleShape))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) colors.onSecondaryContainer else colors.onSurface)
            if (!supportingText.isNullOrBlank()) {
                Text(supportingText, style = MaterialTheme.typography.bodySmall,
                    color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
            }
        }
        if (multiSelect) {
            Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.size(24.dp))
        } else {
            RadioButton(selected = selected, onClick = null, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
internal fun StoragePickerSectionTitle(text: String, icon: ImageVector? = null) {
    Row(Modifier.padding(start = 6.dp, end = 6.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StoragePickerModeButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    position: Int,
    lastIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ToggleButton(
        checked = selected, onCheckedChange = { onClick() }, enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp).sizeIn(minWidth = 80.dp)
            .semantics { role = Role.RadioButton },
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        shapes = when {
            lastIndex == 0 -> ToggleButtonDefaults.shapesFor(48.dp)
            position == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            position == lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
    ) {
        Text(label, modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelLarge.copy(
                lineBreak = androidx.compose.ui.text.style.LineBreak.Heading,
                hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
