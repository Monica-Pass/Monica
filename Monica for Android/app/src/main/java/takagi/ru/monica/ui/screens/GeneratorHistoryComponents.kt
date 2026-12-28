package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.HistoryFilterSettings
import takagi.ru.monica.data.PasswordGenerationHistory
import takagi.ru.monica.ui.haptic.hapticClick

internal data class HistoryUsageOption(
    val key: String,
    val labelRes: Int,
)

internal data class HistoryTypeOption(
    val key: String?,
    val labelRes: Int,
    val icon: ImageVector,
    val tagSuffix: String,
)

internal val HistoryUsageOptions: List<HistoryUsageOption> = listOf(
    HistoryUsageOption("ALL", R.string.generator_history_all),
    HistoryUsageOption("GENERATED", R.string.generator_history_usage_generated),
    HistoryUsageOption("COPIED", R.string.generator_history_usage_copied),
    HistoryUsageOption("USED", R.string.generator_history_usage_used),
)

internal val HistoryTypeOptions: List<HistoryTypeOption> = listOf(
    HistoryTypeOption(null, R.string.generator_history_type_all, Icons.Rounded.Check, "all"),
    HistoryTypeOption("AUTOFILL", R.string.history_type_autofill, Icons.Rounded.AutoFixHigh, "AUTOFILL"),
    HistoryTypeOption("SYMBOL", R.string.history_type_symbol, Icons.Rounded.Tag, "SYMBOL"),
    HistoryTypeOption("PASSWORD", R.string.history_type_password, Icons.Rounded.Password, "PASSWORD"),
    HistoryTypeOption("PASSPHRASE", R.string.history_type_passphrase, Icons.Rounded.TextFields, "PASSPHRASE"),
    HistoryTypeOption("PIN", R.string.history_type_pin, Icons.Rounded.Pin, "PIN"),
)

internal fun buildKeyedHistoryRecords(
    historyList: List<PasswordGenerationHistory>,
): List<Pair<String, PasswordGenerationHistory>> {
    val occurrences = mutableMapOf<String, Int>()
    return historyList.map { record ->
        // Imported records may share a timestamp. Their menu/saved state must not transfer
        // to a sibling after deletion or promotion. Never put the plain secret in a UI key.
        val identity = if (record.id.isNotBlank()) "id:${record.id}" else {
            val legacy = kotlinx.serialization.json.Json.encodeToString(
                PasswordGenerationHistory.serializer(), record.copy(usage = "LEGACY"))
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(legacy.toByteArray(Charsets.UTF_8))
            "legacy:" + digest.joinToString("") { "%02x".format(it) }
        }
        val occurrence = occurrences.getOrDefault(identity, 0)
        occurrences[identity] = occurrence + 1
        "$identity:$occurrence" to record
    }
}

internal fun singleLinePreviewText(password: String): String =
    password.replace('\r', ' ').replace('\n', ' ')

@Composable
internal fun historyOriginLabel(record: PasswordGenerationHistory): String =
    if (record.packageName == "generator") {
        stringResource(historyTypeLabelRes(record.type))
    } else {
        record.domain.ifBlank { record.packageName }.ifBlank {
            stringResource(R.string.history_type_autofill)
        }
    }

internal fun historyTypeLabelRes(type: String): Int = when (type) {
    "SYMBOL" -> R.string.history_type_symbol
    "PASSWORD" -> R.string.history_type_password
    "PASSPHRASE" -> R.string.history_type_passphrase
    "PIN" -> R.string.history_type_pin
    else -> R.string.history_type_autofill
}

internal fun historyTypeIcon(type: String): ImageVector = when (type) {
    "SYMBOL" -> Icons.Rounded.Tag
    "PASSWORD" -> Icons.Rounded.Password
    "PASSPHRASE" -> Icons.Rounded.TextFields
    "PIN" -> Icons.Rounded.Pin
    else -> Icons.Rounded.AutoFixHigh
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HistoryUsageFilterRow(
    selectedUsage: String,
    onUsageSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .selectableGroup()
            .testTag("generator-history-usage-filters"),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HistoryUsageOptions.forEachIndexed { index, option ->
            val selected = selectedUsage == option.key
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                HistoryUsageOptions.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = selected,
                onCheckedChange = {
                    if (!selected) onUsageSelected(option.key)
                },
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .semantics { role = Role.RadioButton }
                    .testTag("history-usage-${option.key}"),
                shapes = shapes,
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                if (selected && fontScale < 1.35f) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = stringResource(option.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HistoryTypeFilterRow(
    filterSettings: HistoryFilterSettings,
    onFilterChange: (HistoryFilterSettings) -> Unit,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("generator-history-filters"),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HistoryTypeOptions.forEach { option ->
            item(key = option.tagSuffix) {
                val selected = if (option.key == null) {
                    filterSettings.isAll
                } else {
                    !filterSettings.isAll && filterSettings.shouldShow(option.key)
                }
                val radius by animateDpAsState(
                    targetValue = if (selected) 12.dp else 20.dp,
                    animationSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                    label = "historyTypeChipRadius",
                )
                FilterChip(
                    selected = selected,
                    onClick = {
                        val next = when {
                            option.key == null -> HistoryFilterSettings(usage = filterSettings.usage)
                            selected -> HistoryFilterSettings(usage = filterSettings.usage)
                            else -> HistoryFilterSettings.only(option.key).copy(usage = filterSettings.usage)
                        }
                        onFilterChange(next)
                    },
                    label = {
                        Text(
                            text = stringResource(option.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (selected) Icons.Rounded.Check else option.icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .testTag("history-filter-${option.tagSuffix}"),
                    shape = RoundedCornerShape(radius),
                    border = if (selected) null else BorderStroke(
                        width = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    ),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun HistoryRecordCard(
    record: PasswordGenerationHistory,
    origin: String,
    formattedTime: String,
    index: Int,
    totalCount: Int,
    menuExpanded: Boolean,
    recentlyCopied: Boolean,
    saved: Boolean,
    saving: Boolean,
    animate: Boolean,
    onOpenMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onCopy: () -> Unit,
    onViewFull: () -> Unit,
    onSaveToVault: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()
    val colorSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val isSingle = totalCount <= 1
    val isFirst = index == 0
    val isLast = index == totalCount - 1
    val outerCorner = if (pressed || menuExpanded) 14.dp else 20.dp
    val innerCorner = if (pressed || menuExpanded) 8.dp else 4.dp

    val topCorner by animateDpAsState(
        targetValue = if (isSingle || isFirst) outerCorner else innerCorner,
        animationSpec = cornerSpec,
        label = "historyCardTopCorner",
    )
    val bottomCorner by animateDpAsState(
        targetValue = if (isSingle || isLast) outerCorner else innerCorner,
        animationSpec = cornerSpec,
        label = "historyCardBottomCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (menuExpanded) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = colorSpec,
        label = "historyCardColor",
    )

    // Reserve the same three text areas for every record, including legacy records.
    // Text metrics scale with accessibility settings, never with password length or usage.
    val density = LocalDensity.current
    val titleHeight = with(density) { MaterialTheme.typography.titleMedium.lineHeight.toDp() }.coerceAtLeast(24.dp)
    val metadataHeight = with(density) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }
    val labelHeight = with(density) { MaterialTheme.typography.labelSmall.lineHeight.toDp() }
    val badgeHeight = labelHeight.coerceAtLeast(13.dp) + 6.dp
    val footerHeight = if (fontScale < 1.35f) badgeHeight else badgeHeight + 4.dp + labelHeight
    val cardHeight = 28.dp + 16.dp + titleHeight + metadataHeight + footerHeight

    val actionClickLabel = stringResource(R.string.generator_history_item_actions)
    val metadataLine = remember(origin, record.username) {
        listOf(origin, record.username).filter { it.isNotBlank() }.joinToString(" · ")
    }
    val previewValue = remember(record.password) { singleLinePreviewText(record.password) }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            onClick = onOpenMenu,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(
                topStart = topCorner,
                topEnd = topCorner,
                bottomStart = bottomCorner,
                bottomEnd = bottomCorner,
            ),
            color = containerColor,
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .semantics {
                    onClick(label = actionClickLabel, action = null)
                }
                .testTag("generator-history-row-${record.timestamp}"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(titleHeight),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = previewValue,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (recentlyCopied) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Done,
                                contentDescription = stringResource(R.string.copied_to_clipboard),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(16.dp),
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Text(
                    text = metadataLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                val showUsagePill = record.usage in setOf("GENERATED", "COPIED", "USED")
                if (fontScale < 1.35f) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(footerHeight),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showUsagePill) HistoryUsageBadge(usage = record.usage)
                        else Spacer(Modifier.width(1.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formattedTime,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().height(footerHeight),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(Modifier.height(badgeHeight)) {
                            if (showUsagePill) HistoryUsageBadge(usage = record.usage)
                        }
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        HistoryRecordActionMenu(
            expanded = menuExpanded,
            onDismiss = onDismissMenu,
            saved = saved,
            saving = saving,
            onCopy = onCopy,
            onViewFull = onViewFull,
            onSaveToVault = onSaveToVault,
            onDelete = onDelete,
        )
    }
}

@Composable
internal fun HistoryUsageBadge(
    usage: String,
    modifier: Modifier = Modifier,
) {
    val (labelRes, icon, containerColor, contentColor) = when (usage) {
        "GENERATED" -> Quad(
            R.string.generator_history_usage_generated,
            Icons.Rounded.AutoAwesome,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        "COPIED" -> Quad(
            R.string.generator_history_usage_copied,
            Icons.Rounded.ContentCopy,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        "USED" -> Quad(
            R.string.generator_history_usage_used,
            Icons.Rounded.CheckCircle,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        else -> return
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HistoryRecordActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    saved: Boolean,
    saving: Boolean,
    onCopy: () -> Unit,
    onViewFull: () -> Unit,
    onSaveToVault: () -> Unit,
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val menuWidth = (configuration.screenWidthDp * 0.78f).dp.coerceIn(244.dp, 320.dp)
    val positionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
        dropdownMenuAnchorPosition = MenuAnchorPosition.Below,
        offset = DpOffset(0.dp, 4.dp),
    )

    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismiss,
        popupPositionProvider = positionProvider,
    ) {
        val popupDensity = LocalDensity.current
        val maxHeight = with(density) {
            with(popupDensity) {
                (LocalConfiguration.current.screenHeightDp.dp - 96.dp).coerceAtLeast(120.dp).toPx()
            }.toDp()
        }
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalContext provides context,
            LocalConfiguration provides configuration,
        ) {
            Column(
                modifier = Modifier
                    .width(menuWidth)
                    .heightIn(max = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("history-record-menu"),
            ) {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(index = 0, count = 2),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tonalElevation = 0.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DropdownMenuItem(
                        onClick = {
                            onDismiss()
                            onCopy()
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.copy),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        shape = MenuDefaults.leadingItemShape,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history-menu-copy"),
                    )
                    DropdownMenuItem(
                        onClick = {
                            onDismiss()
                            onViewFull()
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.generator_history_view_full),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        shape = MenuDefaults.middleItemShape,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history-menu-view"),
                    )
                    DropdownMenuItem(
                        onClick = {
                            onDismiss()
                            onSaveToVault()
                        },
                        text = {
                            Text(
                                text = stringResource(
                                    if (saved) R.string.saved_to_vault else R.string.save_to_vault
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        shape = MenuDefaults.trailingItemShape,
                        leadingIcon = {
                            Icon(
                                imageVector = if (saved) Icons.Rounded.CheckCircle else Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        enabled = !saved && !saving,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history-menu-save"),
                    )
                }

                Spacer(Modifier.height(6.dp))

                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(index = 1, count = 2),
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    tonalElevation = 0.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DropdownMenuItem(
                        onClick = {
                            onDismiss()
                            onDelete()
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.delete),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        shape = MenuDefaults.standaloneItemShape,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.onErrorContainer,
                            leadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history-menu-delete"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HistoryHeaderOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val menuWidth = (configuration.screenWidthDp * 0.64f).dp.coerceIn(200.dp, 268.dp)

    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        val popupDensity = LocalDensity.current
        val maxHeight = with(density) {
            with(popupDensity) {
                (LocalConfiguration.current.screenHeightDp.dp - 96.dp).coerceAtLeast(120.dp).toPx()
            }.toDp()
        }
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalContext provides context,
            LocalConfiguration provides configuration,
        ) {
            Column(
                modifier = Modifier
                    .width(menuWidth)
                    .heightIn(max = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(index = 0, count = 1),
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    tonalElevation = 0.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DropdownMenuItem(
                        onClick = hapticClick {
                            onDismiss()
                            onClearHistory()
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.clear_history),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        shape = MenuDefaults.standaloneItemShape,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.onErrorContainer,
                            leadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history-header-clear"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HistoryFullValueDialog(
    record: PasswordGenerationHistory,
    origin: String,
    formattedTime: String,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val charCountText = stringResource(R.string.generator_history_char_count, record.password.codePointCount(0, record.password.length))
    val metadataLine = remember(origin, record.username) {
        listOf(origin, record.username).filter { it.isNotBlank() }.joinToString(" · ")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("history-full-value-dialog"),
        shape = RoundedCornerShape(28.dp),
        icon = {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    imageVector = historyTypeIcon(record.type),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(24.dp),
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.generator_history_full_value_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .testTag("history-full-value-text"),
                    ) {
                        Text(
                            text = record.password,
                            style = MaterialTheme.typography.bodyLarge,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (record.usage in setOf("GENERATED", "COPIED", "USED")) {
                        HistoryUsageBadge(usage = record.usage)
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = charCountText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = metadataLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = onCopy,
                modifier = Modifier.testTag("history-full-value-copy"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.copy))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("history-full-value-close"),
            ) {
                Text(stringResource(R.string.close))
            }
        },
    )
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
