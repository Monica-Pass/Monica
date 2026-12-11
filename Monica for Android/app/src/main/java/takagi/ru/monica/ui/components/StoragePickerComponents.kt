package takagi.ru.monica.ui.components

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
    revealProgress: (() -> Float)? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    if (browsingSources && revealProgress == null) {
        TextButton(
            onClick = { keyboard?.hide(); onBrowseSources(false) },
            modifier = Modifier.testTag("storage_picker_folders").heightIn(min = 48.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.category_selection_menu_folders))
        }
    } else {
        StoragePickerDatabaseButton(
            sourceLabel = sourceLabel,
            sourceIcon = sourceIcon,
            browsingSources = browsingSources,
            revealProgress = revealProgress,
            onClick = {
                keyboard?.hide()
                onBrowseSources(!browsingSources)
            },
        )
    }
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
    revealProgress: (() -> Float)?,
    onClick: () -> Unit,
) {
    val buttonAction = if (revealProgress == null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier.clickable(
            role = Role.Button,
            onClickLabel = stringResource(if (browsingSources) {
                R.string.category_selection_menu_folders
            } else R.string.category_selection_menu_databases),
            onClick = onClick,
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .then(buttonAction)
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
            modifier = if (revealProgress == null) Modifier
                else Modifier.graphicsLayer { rotationZ = revealProgress() * 180f },
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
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
