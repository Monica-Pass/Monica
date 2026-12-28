package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.GroupedItemDefaults
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.MonicaExpansionChevron
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.ui.haptic.MonicaSwitch
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable
import takagi.ru.monica.viewmodel.GeneratorType

internal sealed interface GeneratorRowGlyph {
    data class Vector(val icon: ImageVector) : GeneratorRowGlyph
    data class Monogram(val text: String) : GeneratorRowGlyph
}

internal data class GeneratorMenuLockState(
    val lockGeneration: Long,
    val locked: Boolean,
)

/** Menus follow the real session; previews and tests must establish their own session. */
@Composable
internal fun rememberGeneratorMenuLockState(): GeneratorMenuLockState {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val lockGeneration by SessionManager.lockGeneration.collectAsState()
    return GeneratorMenuLockState(lockGeneration = lockGeneration, locked = !unlocked)
}

internal fun GeneratorMenuLockState.dispatchIfCurrent(action: () -> Unit) {
    if (!locked && SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == lockGeneration) {
        action()
    }
}

@Composable
internal fun generatorExpressiveAnimationsEnabled(): Boolean =
    !LocalReduceAnimations.current && LocalExpansionAnimationsEnabled.current

@Composable
internal fun GeneratorSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 6.dp)
            .semantics { heading() },
    )
}

/**
 * Expressive tonal card container for generator controls (including verbatim sliders).
 * Uses standalone 24dp rounding when [count] == 1 and connected grouped rounding otherwise.
 */
@Composable
internal fun GeneratorControlCard(
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = if (count <= 1) {
        RoundedCornerShape(24.dp)
    } else {
        GroupedItemDefaults.shape(index, count)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GeneratorRowLeadingBadge(
    glyph: GeneratorRowGlyph,
    active: Boolean,
    enabled: Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val cornerSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()
    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
            active -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = colorSpec,
        label = "generatorBadgeContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            active -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = colorSpec,
        label = "generatorBadgeContent",
    )
    val corner by animateDpAsState(
        targetValue = if (active) 14.dp else 10.dp,
        animationSpec = cornerSpec,
        label = "generatorBadgeCorner",
    )
    Surface(
        modifier = modifier
            .size(38.dp)
            .clearAndSetSemantics {},
        shape = RoundedCornerShape(corner),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            when (glyph) {
                is GeneratorRowGlyph.Vector -> Icon(
                    imageVector = glyph.icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                is GeneratorRowGlyph.Monogram -> Text(
                    text = glyph.text,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * Connected Material 3 Expressive toggle row with morphing corners, tonal icon/monogram badge,
 * full-row haptic switch interaction, large-font adaptive stacking, and optional single-layer
 * expandable body content.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GeneratorToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    glyph: GeneratorRowGlyph,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    enabled: Boolean = true,
    expandableContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val animate = generatorExpressiveAnimationsEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()
    val colorSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val isSingle = count <= 1
    val isFirst = index == 0
    val isLast = index == count - 1
    val outerCorner = if (pressed) 14.dp else 20.dp
    val innerCorner = if (pressed) 8.dp else 4.dp

    val topCorner by animateDpAsState(
        targetValue = if (isSingle || isFirst) outerCorner else innerCorner,
        animationSpec = cornerSpec,
        label = "generatorToggleTopCorner",
    )
    val bottomCorner by animateDpAsState(
        targetValue = if (isSingle || isLast) outerCorner else innerCorner,
        animationSpec = cornerSpec,
        label = "generatorToggleBottomCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (checked && enabled) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = colorSpec,
        label = "generatorToggleContainer",
    )

    val fontScale = LocalDensity.current.fontScale
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(
            topStart = topCorner,
            topEnd = topCorner,
            bottomStart = bottomCorner,
            bottomEnd = bottomCorner,
        ),
        color = containerColor,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .hapticSwitchToggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Switch,
                        interactionSource = interactionSource,
                        onValueChange = onCheckedChange,
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                val stackSwitch = fontScale > 1.3f || maxWidth < 260.dp
                val textAlpha = if (enabled) 1f else 0.38f
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GeneratorRowLeadingBadge(
                        glyph = glyph,
                        active = checked,
                        enabled = enabled,
                        animate = animate,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .alpha(textAlpha),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!supportingText.isNullOrBlank()) {
                            Text(
                                text = supportingText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (stackSwitch) {
                            Spacer(Modifier.height(6.dp))
                            MonicaSwitch(
                                checked = checked,
                                onCheckedChange = null,
                                enabled = enabled,
                                thumbContent = if (checked) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier.align(Alignment.End),
                            )
                        }
                    }
                    if (!stackSwitch) {
                        Spacer(Modifier.width(12.dp))
                        MonicaSwitch(
                            checked = checked,
                            onCheckedChange = null,
                            enabled = enabled,
                            thumbContent = if (checked) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            if (expandableContent != null) {
                MonicaExpandableContent(expanded = checked && enabled) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        content = expandableContent,
                    )
                }
            }
        }
    }
}

/**
 * Official Material 3 Expressive connected ToggleButton selector.
 * Adapts to large font scales with horizontal scrolling so option text never clips.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> GeneratorConnectedToggleGroup(
    options: List<T>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val fontScale = LocalDensity.current.fontScale
    val useHorizontalScroll = fontScale >= 1.3f || options.size > 3
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (useHorizontalScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            val selected = option == selectedValue
            val shapes = when {
                options.size <= 1 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = selected,
                onCheckedChange = {
                    if (enabled && !selected) onSelect(option)
                },
                enabled = enabled,
                shapes = shapes,
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .then(if (useHorizontalScroll) Modifier else Modifier.weight(1f))
                    .heightIn(min = 44.dp)
                    .semantics { role = Role.RadioButton },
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
                    text = label(option),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Expandable M3 Expressive Symbol Rules row connected to the Character Types group.
 * Uses a single-layer [MonicaExpandableContent] so collapse/expand stays smooth and honors
 * reduced-motion preferences.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun GeneratorSymbolRulesCard(
    includeSymbols: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    useSymbolExclusionMode: Boolean,
    onUseSymbolExclusionModeChange: (Boolean) -> Unit,
    defaultSymbols: String,
    excludedSymbolsSet: Set<Char>,
    filteredAllowedSymbols: String,
    customSymbols: String,
    onToggleExcludedSymbol: (Char) -> Unit,
    onClearExcludedSymbols: () -> Unit,
    onExcludeAmpBang: () -> Unit,
    onCustomSymbolsChange: (String) -> Unit,
    onResetCustomSymbols: () -> Unit,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val animate = generatorExpressiveAnimationsEnabled()
    val colorSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val hasEmptyError = includeSymbols && filteredAllowedSymbols.isEmpty()
    val effectiveExpanded = expanded && includeSymbols
    val containerColor by animateColorAsState(
        targetValue = if (effectiveExpanded) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = colorSpec,
        label = "symbolRulesContainer",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = GroupedItemDefaults.shape(index, count),
        color = containerColor,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        enabled = includeSymbols,
                        role = Role.Button,
                        onClick = onToggleExpanded,
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GeneratorRowLeadingBadge(
                    glyph = GeneratorRowGlyph.Vector(Icons.Rounded.Tune),
                    active = effectiveExpanded,
                    enabled = includeSymbols,
                    animate = animate,
                )
                Spacer(Modifier.width(14.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (includeSymbols) 1f else 0.38f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.generator_symbols_setup),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            R.string.generator_effective_symbols,
                            filteredAllowedSymbols.ifEmpty { "-" },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = if (hasEmptyError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Spacer(Modifier.width(8.dp))
                MonicaExpansionChevron(
                    expanded = effectiveExpanded,
                    contentDescription = stringResource(
                        if (effectiveExpanded) R.string.collapse else R.string.expand
                    ),
                    tint = if (includeSymbols) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
                )
            }

            MonicaExpandableContent(expanded = effectiveExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GeneratorConnectedToggleGroup(
                        options = listOf(true, false),
                        selectedValue = useSymbolExclusionMode,
                        onSelect = onUseSymbolExclusionModeChange,
                        label = { excludeMode ->
                            stringResource(
                                if (excludeMode) R.string.generator_symbols_mode_exclude
                                else R.string.generator_symbols_mode_whitelist
                            )
                        },
                        enabled = includeSymbols,
                    )

                    if (useSymbolExclusionMode) {
                        Text(
                            text = stringResource(R.string.generator_symbols_exclude_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = onClearExcludedSymbols,
                                enabled = includeSymbols,
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.generator_custom_symbols_reset),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            FilledTonalButton(
                                onClick = onExcludeAmpBang,
                                enabled = includeSymbols,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Block,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.generator_exclude_amp_bang),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            defaultSymbols.forEach { symbol ->
                                val excluded = symbol in excludedSymbolsSet
                                val chipRadius by animateDpAsState(
                                    targetValue = if (excluded) 10.dp else 18.dp,
                                    animationSpec = if (animate) {
                                        MaterialTheme.motionScheme.fastSpatialSpec()
                                    } else {
                                        snap()
                                    },
                                    label = "symbolChipRadius",
                                )
                                FilterChip(
                                    selected = excluded,
                                    onClick = { onToggleExcludedSymbol(symbol) },
                                    enabled = includeSymbols,
                                    shape = RoundedCornerShape(chipRadius),
                                    border = if (excluded) null else BorderStroke(
                                        width = 0.75.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                                    ),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                                    ),
                                    label = {
                                        Text(
                                            text = symbol.toString(),
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = if (excluded) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = customSymbols,
                            onValueChange = onCustomSymbolsChange,
                            label = { Text(stringResource(R.string.generator_custom_symbols_label)) },
                            placeholder = { Text(stringResource(R.string.generator_custom_symbols_placeholder)) },
                            singleLine = true,
                            enabled = includeSymbols,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            FilledTonalButton(
                                onClick = onResetCustomSymbols,
                                enabled = includeSymbols,
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(text = stringResource(R.string.generator_custom_symbols_reset))
                            }
                        }
                    }

                    if (hasEmptyError) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.generator_custom_symbols_empty_error),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Expressive two-group anchored popup menu for generated text results.
 * Action names and icons are self-sufficient; never repeats the generated secret inside labels.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GeneratorResultActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onCreateUsername: (() -> Unit)?,
    onCreatePassword: (() -> Unit)?,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val menuWidth = (configuration.screenWidthDp * 0.78f).dp.coerceIn(244.dp, 324.dp)
    val hasCreateActions = onCreateUsername != null || onCreatePassword != null
    val groupCount = if (hasCreateActions) 2 else 1
    val positionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
        dropdownMenuAnchorPosition = MenuAnchorPosition.Below,
        offset = DpOffset(0.dp, 6.dp),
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
                    .testTag("generator_result_menu"),
            ) {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(index = 0, count = groupCount),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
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
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        shape = MenuDefaults.standaloneItemShape,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            leadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generator_result_menu_copy"),
                    )
                }

                if (hasCreateActions) {
                    Spacer(Modifier.height(6.dp))
                    val hasBoth = onCreateUsername != null && onCreatePassword != null
                    DropdownMenuGroup(
                        shapes = MenuDefaults.groupShape(index = 1, count = 2),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        tonalElevation = 0.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        onCreateUsername?.let { create ->
                            DropdownMenuItem(
                                onClick = {
                                    onDismiss()
                                    create()
                                },
                                text = {
                                    Text(
                                        text = stringResource(R.string.generator_create_username),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                },
                                shape = if (hasBoth) {
                                    MenuDefaults.leadingItemShape
                                } else {
                                    MenuDefaults.standaloneItemShape
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("generator_result_menu_create_username"),
                            )
                        }
                        onCreatePassword?.let { create ->
                            DropdownMenuItem(
                                onClick = {
                                    onDismiss()
                                    create()
                                },
                                text = {
                                    Text(
                                        text = stringResource(R.string.generator_create_password),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                },
                                shape = if (hasBoth) {
                                    MenuDefaults.trailingItemShape
                                } else {
                                    MenuDefaults.standaloneItemShape
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Password,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("generator_result_menu_create_password"),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun generatorModeIcon(type: GeneratorType): ImageVector = when (type) {
    GeneratorType.SYMBOL -> Icons.Rounded.Tag
    GeneratorType.PASSWORD -> Icons.Rounded.Password
    GeneratorType.PASSPHRASE -> Icons.Rounded.TextFields
    GeneratorType.PIN -> Icons.Rounded.Pin
    GeneratorType.GPG_KEY -> Icons.Rounded.VpnKey
    GeneratorType.SSH_KEY -> Icons.Rounded.Key
}

/**
 * Two-group M3 Expressive mode menu for the Generator split button:
 * Group 0: text credential generators (Symbol, Word, Phrase, PIN)
 * Group 1: cryptographic key generators (GPG, SSH)
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GeneratorTypeDropdownMenu(
    expanded: Boolean,
    selectedGenerator: GeneratorType,
    labelFor: (GeneratorType) -> String,
    onDismiss: () -> Unit,
    onSelectType: (GeneratorType) -> Unit,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val menuWidth = (configuration.screenWidthDp * 0.68f).dp.coerceIn(228.dp, 296.dp)
    val textModes = remember {
        listOf(
            GeneratorType.SYMBOL,
            GeneratorType.PASSWORD,
            GeneratorType.PASSPHRASE,
            GeneratorType.PIN,
        )
    }
    val keyModes = remember {
        listOf(
            GeneratorType.GPG_KEY,
            GeneratorType.SSH_KEY,
        )
    }
    val positionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
        dropdownMenuAnchorPosition = MenuAnchorPosition.Below,
        offset = DpOffset(0.dp, 8.dp),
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
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                GeneratorModeMenuGroup(
                    groupIndex = 0,
                    groupCount = 2,
                    modes = textModes,
                    selectedGenerator = selectedGenerator,
                    labelFor = labelFor,
                    onSelectType = onSelectType,
                )
                Spacer(Modifier.height(2.dp))
                GeneratorModeMenuGroup(
                    groupIndex = 1,
                    groupCount = 2,
                    modes = keyModes,
                    selectedGenerator = selectedGenerator,
                    labelFor = labelFor,
                    onSelectType = onSelectType,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GeneratorModeMenuGroup(
    groupIndex: Int,
    groupCount: Int,
    modes: List<GeneratorType>,
    selectedGenerator: GeneratorType,
    labelFor: (GeneratorType) -> String,
    onSelectType: (GeneratorType) -> Unit,
) {
    DropdownMenuGroup(
        shapes = MenuDefaults.groupShape(index = groupIndex, count = groupCount),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        modes.forEachIndexed { index, type ->
            val selected = type == selectedGenerator
            val itemShape = when {
                modes.size <= 1 -> MenuDefaults.standaloneItemShape
                index == 0 -> MenuDefaults.leadingItemShape
                index == modes.lastIndex -> MenuDefaults.trailingItemShape
                else -> MenuDefaults.middleItemShape
            }
            DropdownMenuItem(
                onClick = { onSelectType(type) },
                text = {
                    Text(
                        text = labelFor(type),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                },
                shape = itemShape,
                leadingIcon = {
                    Icon(
                        imageVector = generatorModeIcon(type),
                        contentDescription = null,
                        modifier = Modifier.size(21.dp),
                    )
                },
                trailingContent = if (selected) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    null
                },
                colors = if (selected) {
                    MenuDefaults.itemColors(
                        textColor = MaterialTheme.colorScheme.primary,
                        leadingIconColor = MaterialTheme.colorScheme.primary,
                        trailingIconColor = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    MenuDefaults.itemColors()
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GeneratorOverflowActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val menuWidth = (configuration.screenWidthDp * 0.62f).dp.coerceIn(196.dp, 260.dp)
    val positionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
        dropdownMenuAnchorPosition = MenuAnchorPosition.Below,
        offset = DpOffset(0.dp, 6.dp),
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
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(index = 0, count = 1),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tonalElevation = 0.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DropdownMenuItem(
                        onClick = hapticClick {
                            onDismiss()
                            onOpenSettings()
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.nav_settings),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        shape = MenuDefaults.standaloneItemShape,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
