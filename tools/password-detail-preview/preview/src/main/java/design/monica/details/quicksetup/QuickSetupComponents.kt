package design.monica.details.quicksetup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import design.monica.details.R
import kotlinx.coroutines.delay
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.AuthenticatorCardDisplayField
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.ColorScheme
import takagi.ru.monica.data.Language
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.QuickSetupPreset
import takagi.ru.monica.data.UnifiedProgressBarMode
import takagi.ru.monica.data.VaultV2LayoutMode
import takagi.ru.monica.data.quickSetupVisibleTabs

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickSetupTopBar(
    step: QuickSetupStep,
    stepIndex: Int,
    totalSteps: Int,
    returnToReady: Boolean,
    enabled: Boolean,
    onSkip: () -> Unit,
    onReturnToReady: () -> Unit,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val motion = LocalQuickSetupMotion.current
    val colors = MaterialTheme.colorScheme
    val counterCd = stringResource(R.string.qs_step_counter_cd, stepIndex + 1, totalSteps)
    val largeText = LocalDensity.current.fontScale >= 1.3f

    Surface(color = colors.surface, tonalElevation = 0.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                    modifier = Modifier
                        .testTag("quick_setup_step_indicator")
                        .semantics { contentDescription = counterCd },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.qs_step_counter, stepIndex + 1, totalSteps),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.primary,
                        )
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(colors.primary.copy(alpha = 0.45f)),
                        )
                        Text(
                            text = stringResource(step.chipLabelRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (returnToReady && !largeText && step != QuickSetupStep.READY) {
                    FilledTonalButton(
                        onClick = onReturnToReady,
                        enabled = enabled,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("quick_setup_return_ready"),
                    ) {
                        Text(
                            text = stringResource(R.string.qs_return_summary),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                } else if (!returnToReady) {
                    TextButton(
                        onClick = onSkip,
                        enabled = enabled,
                        modifier = Modifier.testTag("quick_setup_skip"),
                    ) {
                        Text(
                            text = stringResource(R.string.qs_skip),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            // Expressive 7-segment step rail with morphing active pill width & height
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(totalSteps) { index ->
                    val isCurrent = index == stepIndex
                    val isCompleted = index < stepIndex
                    val weight by animateFloatAsState(
                        targetValue = if (isCurrent) 2.5f else 1f,
                        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
                        label = "stepSegmentWeight",
                    )
                    val barHeight by animateDpAsState(
                        targetValue = when {
                            isCurrent -> 6.dp
                            isCompleted -> 5.dp
                            else -> 4.dp
                        },
                        animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
                        label = "stepSegmentHeight",
                    )
                    val segmentColor by animateColorAsState(
                        targetValue = when {
                            isCurrent -> colors.primary
                            isCompleted -> colors.primary.copy(alpha = 0.55f)
                            else -> colors.surfaceContainerHighest
                        },
                        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
                        label = "stepSegmentColor",
                    )
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .height(barHeight)
                            .clip(CircleShape)
                            .background(segmentColor),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickSetupBottomBar(
    primaryText: String,
    isFinalAction: Boolean,
    enabled: Boolean,
    onBack: (() -> Unit)?,
    onNext: () -> Unit,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val motion = LocalQuickSetupMotion.current
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.3f
    val primaryInteraction = remember { MutableInteractionSource() }
    val primaryPressed by primaryInteraction.collectIsPressedAsState()
    val primaryScale by animateFloatAsState(
        targetValue = if (primaryPressed && motionEnabled) 0.975f else 1f,
        animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
        label = "primaryBtnScale",
    )

    Surface(color = colors.surface, tonalElevation = 0.dp) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    FilledTonalIconButton(
                        onClick = onBack,
                        enabled = enabled,
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("quick_setup_back"),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colors.surfaceContainerHigh,
                            contentColor = colors.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.qs_previous),
                        )
                    }
                }
                Button(
                    onClick = onNext,
                    enabled = enabled,
                    interactionSource = primaryInteraction,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .graphicsLayer {
                            scaleX = primaryScale
                            scaleY = primaryScale
                        }
                        .testTag("quick_setup_next"),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    AnimatedContent(
                        targetState = primaryText,
                        transitionSpec = {
                            if (motionEnabled) {
                                fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                            } else {
                                EnterTransition.None togetherWith ExitTransition.None
                            }
                        },
                        label = "primaryButtonLabel",
                        modifier = Modifier.weight(1f),
                    ) { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = if (largeText) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (isFinalAction) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GroupedActionCard(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    badgeEmphasized: Boolean = false,
    iconPolygon: RoundedPolygon? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    groupIndex: Int = 0,
    groupSize: Int = 1,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberInteractiveGroupedShape(groupIndex, groupSize, pressed)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val badgeBg = if (badgeEmphasized) colors.primaryContainer else colors.surfaceContainerHigh
            val badgeFg = if (badgeEmphasized) colors.onPrimaryContainer else colors.primary
            if (iconPolygon != null) {
                ShapedIconBadge(
                    icon = icon,
                    polygon = iconPolygon,
                    containerColor = badgeBg,
                    contentColor = badgeFg,
                    size = 40.dp,
                    iconSize = 19.dp,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badge != null) {
                        StatusPill(
                            text = badge,
                            emphasized = badgeEmphasized,
                        )
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun StatusPill(
    text: String,
    emphasized: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (emphasized) colors.primaryContainer else colors.surfaceContainerHighest,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (emphasized) colors.onPrimaryContainer else colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            maxLines = 1,
        )
    }
}

@Composable
internal fun InlineSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val contentAlpha = if (enabled) 1f else 0.45f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { next ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(next)
                },
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primary.copy(alpha = contentAlpha),
            modifier = Modifier.size(20.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface.copy(alpha = contentAlpha),
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant.copy(alpha = contentAlpha),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpandableSetupSection(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    iconPolygon: RoundedPolygon = MaterialShapes.Cookie6Sided,
    initialExpanded: Boolean = false,
    headerTag: String = "",
    content: @Composable ColumnScope.() -> Unit,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val motion = LocalQuickSetupMotion.current
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable(title) { mutableStateOf(initialExpanded) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
        label = "sectionChevron",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (headerTag.isNotEmpty()) Modifier.testTag(headerTag) else Modifier)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(if (expanded) R.string.qs_collapse else R.string.qs_expand),
                    ) { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveMorphIconBadge(
                    icon = icon,
                    active = expanded,
                    activePolygon = iconPolygon,
                    activeContainer = colors.primaryContainer,
                    activeContent = colors.onPrimaryContainer,
                    inactiveContainer = colors.surfaceContainerHigh,
                    inactiveContent = colors.primary,
                    size = 38.dp,
                    iconSize = 19.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = if (motionEnabled) {
                    expandVertically(
                        animationSpec = motion.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>(),
                    ) + fadeIn(animationSpec = motion.fastEffectsSpec())
                } else {
                    EnterTransition.None
                },
                exit = if (motionEnabled) {
                    shrinkVertically(
                        animationSpec = motion.fastSpatialSpec<androidx.compose.ui.unit.IntSize>(),
                    ) + fadeOut(animationSpec = motion.fastEffectsSpec())
                } else {
                    ExitTransition.None
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * Interactive Monica bottom Dock bar preview.
 * Horizontally scrollable when many tabs or large font sizes are active so labels never crush.
 */
@Composable
internal fun MonicaDockPreviewBar(
    tabs: List<BottomNavContentTab>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var selectedTabKey by remember(tabs) { mutableStateOf(tabs.firstOrNull()?.name ?: "SETTINGS") }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceContainerHigh),
    ) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val minItemWidth = 64.dp * fontScale
        val barWidth = maxOf(maxWidth, minItemWidth * (tabs.size + 1))
        key(tabs) {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                NavigationBar(
                    modifier = Modifier.width(barWidth),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = colors.surfaceContainerHigh,
                    tonalElevation = 0.dp,
                ) {
                    tabs.forEach { tab ->
                        val selected = selectedTabKey == tab.name
                        NavigationBarItem(
                            selected = selected,
                            onClick = { selectedTabKey = tab.name },
                            modifier = Modifier.testTag("quick_setup_preview_${tab.name}"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.onSecondaryContainer,
                                selectedTextColor = colors.onSurface,
                                indicatorColor = colors.secondaryContainer,
                                unselectedIconColor = colors.onSurfaceVariant,
                                unselectedTextColor = colors.onSurfaceVariant,
                            ),
                            icon = { Icon(tabIcon(tab), contentDescription = null, modifier = Modifier.size(20.dp)) },
                            label = {
                                Text(
                                    text = stringResource(tabShortLabelRes(tab)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                    NavigationBarItem(
                        selected = selectedTabKey == "SETTINGS",
                        onClick = { selectedTabKey = "SETTINGS" },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.onSecondaryContainer,
                            selectedTextColor = colors.onSurface,
                            indicatorColor = colors.secondaryContainer,
                            unselectedIconColor = colors.onSurfaceVariant,
                            unselectedTextColor = colors.onSurfaceVariant,
                        ),
                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        label = {
                            Text(
                                text = stringResource(R.string.qs_tab_settings_short),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * Live preset stage combining a crisp workspace schematic (making Bitwarden Preview vs List
 * and every other preset visually unmistakable) with the real Monica Dock preview.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PresetVisualStage(
    previewSettings: AppSettings,
    selectedPreset: QuickSetupPreset?,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val motion = LocalQuickSetupMotion.current
    val colors = MaterialTheme.colorScheme
    val visibleTabs = previewSettings.quickSetupVisibleTabs()
    val leadTab = visibleTabs.firstOrNull() ?: BottomNavContentTab.PASSWORDS
    val matched = selectedPreset ?: QuickSetupPreset.entries.firstOrNull { it.matches(previewSettings) }
    val headline = stringResource(matched?.titleRes() ?: R.string.qs_current_layout)

    val modePillText = when {
        leadTab == BottomNavContentTab.VAULT_V2 && previewSettings.vaultOverviewEnabled ->
            stringResource(R.string.qs_preset_badge_overview)
        leadTab == BottomNavContentTab.VAULT_V2 && !previewSettings.vaultOverviewEnabled ->
            stringResource(R.string.qs_preset_badge_list)
        else -> stringResource(R.string.qs_preset_tabs_count, visibleTabs.size)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShapedIconBadge(
                    icon = matched?.icon() ?: Icons.Rounded.SettingsSuggest,
                    polygon = presetPolygon(matched),
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    size = 30.dp,
                    iconSize = 16.dp,
                )
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StatusPill(text = modePillText, emphasized = true)
            }

            // Miniature workspace schematic
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = Triple(leadTab, previewSettings.vaultOverviewEnabled, visibleTabs.size),
                    transitionSpec = {
                        if (motionEnabled) {
                            fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "presetSchematic",
                ) { (firstTab, overviewOn, _) ->
                    when {
                        firstTab == BottomNavContentTab.VAULT_V2 && overviewOn -> VaultOverviewMiniSchematic()
                        firstTab == BottomNavContentTab.VAULT_V2 -> VaultListMiniSchematic(hierarchical = previewSettings.vaultV2LayoutMode == VaultV2LayoutMode.HIERARCHICAL)
                        firstTab == BottomNavContentTab.AUTHENTICATOR -> AuthenticatorMiniSchematic()
                        else -> PasswordListMiniSchematic(showChips = visibleTabs.size >= 3)
                    }
                }
            }

            MonicaDockPreviewBar(tabs = visibleTabs)
        }
    }
}

@Composable
private fun VaultOverviewMiniSchematic() {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = colors.primaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.GridView, null, Modifier.size(16.dp), tint = colors.onPrimaryContainer)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(colors.onPrimaryContainer.copy(alpha = 0.55f)),
                    )
                }
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = colors.secondaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, null, Modifier.size(16.dp), tint = colors.onSecondaryContainer)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(colors.onSecondaryContainer.copy(alpha = 0.55f)),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerHigh),
                )
            }
        }
    }
}

@Composable
private fun VaultListMiniSchematic(hierarchical: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (hierarchical) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(2) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp),
                        shape = RoundedCornerShape(9.dp),
                        color = colors.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Folder, null, Modifier.size(14.dp), tint = colors.onSecondaryContainer)
                            Box(
                                Modifier
                                    .width(40.dp)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(colors.onSecondaryContainer.copy(alpha = 0.55f)),
                            )
                        }
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                shape = CircleShape,
                color = colors.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                    Box(
                        Modifier
                            .width(72.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(colors.onSurfaceVariant.copy(alpha = 0.35f)),
                    )
                }
            }
        }
        repeat(2) { idx ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(if (idx == 0) colors.primaryContainer else colors.tertiaryContainer),
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(colors.onSurfaceVariant.copy(alpha = 0.38f)),
                )
                Box(
                    Modifier
                        .width(28.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(colors.outlineVariant),
                )
            }
        }
    }
}

@Composable
private fun AuthenticatorMiniSchematic() {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LinearProgressIndicator(
            progress = { 0.68f },
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape),
            color = colors.primary,
            trackColor = colors.surfaceContainerHighest,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("482 917", "904 135").forEachIndexed { idx, code ->
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = if (idx == 0) colors.primaryContainer else colors.surfaceContainerHigh,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            Modifier
                                .width(36.dp)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(
                                    (if (idx == 0) colors.onPrimaryContainer else colors.onSurfaceVariant)
                                        .copy(alpha = 0.45f),
                                ),
                        )
                        Text(
                            text = code,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (idx == 0) colors.onPrimaryContainer else colors.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordListMiniSchematic(showChips: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showChips) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier
                        .width(44.dp)
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer),
                )
                Box(
                    Modifier
                        .width(38.dp)
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh),
                )
                Box(
                    Modifier
                        .width(50.dp)
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh),
                )
            }
        }
        repeat(2) { idx ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (idx == 0) colors.primaryContainer else colors.secondaryContainer),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier
                            .width(if (idx == 0) 76.dp else 60.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(colors.onSurface.copy(alpha = 0.45f)),
                    )
                    Box(
                        Modifier
                            .width(48.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(colors.onSurfaceVariant.copy(alpha = 0.3f)),
                    )
                }
                if (idx == 0) {
                    Box(
                        Modifier
                            .width(34.dp)
                            .height(14.dp)
                            .clip(CircleShape)
                            .background(colors.primary.copy(alpha = 0.16f)),
                    )
                }
            }
        }
    }
}

/** Live schematic inside Step 4 Vault section reflecting Overview and Hierarchical Folders. */
@Composable
internal fun VaultPreviewSchematic(
    overviewEnabled: Boolean,
    hierarchical: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val label = when {
        overviewEnabled -> stringResource(R.string.qs_vault_preview_overview)
        hierarchical -> stringResource(R.string.qs_vault_preview_folders)
        else -> stringResource(R.string.qs_vault_preview_flat)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (overviewEnabled) Icons.Rounded.GridView else if (hierarchical) Icons.Rounded.Folder else Icons.Rounded.ViewList,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                )
                if (overviewEnabled && hierarchical) {
                    Spacer(Modifier.weight(1f))
                    StatusPill(text = stringResource(R.string.qs_section_vault_sub_hierarchy))
                }
            }
            if (overviewEnabled) {
                VaultOverviewMiniSchematic()
            } else {
                VaultListMiniSchematic(hierarchical = hierarchical)
            }
        }
    }
}

/** Live miniature inside Step 4 Password List section reacting to all 3 switches. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PasswordListHeaderPreview(
    quickAccessEnabled: Boolean,
    quickFiltersEnabled: Boolean,
    categoryFiltersEnabled: Boolean,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val colors = MaterialTheme.colorScheme
    val enter = if (motionEnabled) expandVertically(tween(180)) + fadeIn(tween(150)) else EnterTransition.None
    val exit = if (motionEnabled) shrinkVertically(tween(150)) + fadeOut(tween(100)) else ExitTransition.None

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(visible = quickAccessEnabled, enter = enter, exit = exit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Schedule, null, Modifier.size(14.dp), tint = colors.onPrimaryContainer)
                            Text(
                                text = stringResource(R.string.qs_pw_list_sample_recent),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Key, null, Modifier.size(14.dp), tint = colors.primary)
                            Text(
                                text = stringResource(R.string.qs_sample_pw_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(visible = quickFiltersEnabled, enter = enter, exit = exit) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        R.string.qs_pw_list_sample_fav,
                        R.string.qs_pw_list_sample_2fa,
                        R.string.qs_pw_list_sample_passkey,
                    ).forEachIndexed { idx, res ->
                        Surface(
                            shape = CircleShape,
                            color = if (idx == 0) colors.secondaryContainer else colors.surfaceContainerHigh,
                        ) {
                            Text(
                                text = stringResource(res),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (idx == 0) colors.onSecondaryContainer else colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(visible = categoryFiltersEnabled, enter = enter, exit = exit) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        R.string.qs_pw_list_sample_cat_all,
                        R.string.qs_pw_list_sample_cat_work,
                        R.string.qs_pw_list_sample_cat_bank,
                    ).forEachIndexed { idx, res ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (idx == 0) colors.primaryContainer else colors.surfaceContainerLow,
                            border = if (idx == 0) null else BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            Text(
                                text = stringResource(res),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (idx == 0) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
            // Anchored sample entry row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Key, null, Modifier.size(15.dp), tint = colors.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.qs_sample_pw_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.qs_sample_pw_username),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Live realistic Monica password card preview faithfully reflecting:
 * - up to 3 resolved fields from passwordCardDisplayFields (including preserved extra fields)
 * - bound inline TOTP code row
 * - hiding secondary fields when showAuthenticator && hideOtherContentWhenAuthenticator
 */
@Composable
internal fun LivePasswordCardPreview(
    selectedFields: List<PasswordCardDisplayField>,
    showAuthenticator: Boolean,
    hideOtherContentWhenAuthenticator: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val hideMetadataLines = showAuthenticator && hideOtherContentWhenAuthenticator
    val visibleFields = if (hideMetadataLines) emptyList() else selectedFields.distinct().take(3)
    val preservedExtra = selectedFields.filter {
        it != PasswordCardDisplayField.USERNAME && it != PasswordCardDisplayField.WEBSITE
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surfaceContainerLowest,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_setup_password_card_preview"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.qs_sample_pw_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    visibleFields.forEach { field ->
                        val (lineIcon, lineText) = when (field) {
                            PasswordCardDisplayField.USERNAME ->
                                Icons.Rounded.Person to stringResource(R.string.qs_sample_pw_username)
                            PasswordCardDisplayField.WEBSITE ->
                                Icons.Rounded.Language to stringResource(R.string.qs_sample_pw_website)
                            PasswordCardDisplayField.APP_NAME ->
                                Icons.Rounded.Apps to stringResource(R.string.qs_sample_pw_app)
                            PasswordCardDisplayField.NOTE_PREVIEW ->
                                Icons.Rounded.Description to stringResource(R.string.qs_sample_pw_note)
                            PasswordCardDisplayField.UPDATED_AT ->
                                Icons.Rounded.Schedule to stringResource(R.string.qs_sample_pw_updated)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = lineIcon,
                                contentDescription = null,
                                tint = colors.primary.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = lineText,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (showAuthenticator) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "482 917",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = colors.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = stringResource(R.string.qs_seconds_short, 21),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { 21f / 30f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(CircleShape),
                                color = colors.primary,
                                trackColor = colors.surfaceContainerHighest,
                            )
                        }
                    }
                }
            }
        }
        if (preservedExtra.isNotEmpty()) {
            val extraNames = preservedExtra.map { field ->
                when (field) {
                    PasswordCardDisplayField.APP_NAME -> stringResource(R.string.qs_pw_field_app_name)
                    PasswordCardDisplayField.NOTE_PREVIEW -> stringResource(R.string.qs_pw_field_note_preview)
                    PasswordCardDisplayField.UPDATED_AT -> stringResource(R.string.qs_pw_field_updated_at)
                    else -> ""
                }
            }.filter { it.isNotEmpty() }.joinToString(" · ")
            Text(
                text = stringResource(R.string.qs_pw_extra_fields_kept, extraNames),
                style = MaterialTheme.typography.labelSmall,
                color = colors.primary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Text(
            text = stringResource(R.string.qs_preview_note_3_fields),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/**
 * Live realistic Monica authenticator card preview reacting to:
 * - ISSUER & ACCOUNT_NAME display fields
 * - Unified top progress bar vs per-card progress bar
 * - Smooth continuous progress vs 1-second stepped countdown
 */
@Composable
internal fun LiveAuthenticatorCardPreview(
    selectedFields: List<AuthenticatorCardDisplayField>,
    unifiedProgressMode: UnifiedProgressBarMode,
    smoothProgress: Boolean,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val colors = MaterialTheme.colorScheme
    val unifiedEnabled = unifiedProgressMode == UnifiedProgressBarMode.ENABLED
    var remainingFraction by remember { mutableFloatStateOf(0.6f) }
    var remainingSeconds by remember { mutableIntStateOf(18) }

    LaunchedEffect(smoothProgress, motionEnabled) {
        if (!motionEnabled) {
            remainingFraction = 0.6f
            remainingSeconds = 18
            return@LaunchedEffect
        }
        while (true) {
            val nowMs = System.currentTimeMillis() % 30_000L
            val leftMs = (30_000L - nowMs).coerceIn(0L, 30_000L)
            val secs = ((leftMs + 999L) / 1000L).toInt().coerceIn(1, 30)
            remainingSeconds = secs
            remainingFraction = if (smoothProgress) {
                leftMs / 30_000f
            } else {
                secs / 30f
            }
            delay(if (smoothProgress) 60L else 250L)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (unifiedEnabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.qs_auth_unified_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.qs_seconds_short, remainingSeconds),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                }
                LinearProgressIndicator(
                    progress = { remainingFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = colors.primary,
                    trackColor = colors.surfaceContainerHighest,
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surfaceContainerLowest,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_setup_authenticator_card_preview"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(colors.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.qs_sample_auth_issuer),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        if (AuthenticatorCardDisplayField.ISSUER in selectedFields) {
                            Text(
                                text = stringResource(R.string.qs_sample_auth_issuer),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (AuthenticatorCardDisplayField.ACCOUNT_NAME in selectedFields) {
                            Text(
                                text = stringResource(R.string.qs_sample_auth_account),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = "482 917",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = colors.primary,
                    )
                }

                if (!unifiedEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LinearProgressIndicator(
                            progress = { remainingFraction },
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape),
                            color = colors.primary,
                            trackColor = colors.surfaceContainerHighest,
                        )
                        Text(
                            text = stringResource(R.string.qs_seconds_short, remainingSeconds),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.qs_authenticator_preview_note),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/**
 * 3x2 grid of the exact 6 Monica wizard color schemes.
 * Every swatch color comes live from productionQuickSetupColors(scheme, dark) — zero hardcoded hex.
 */
@Composable
internal fun ColorSchemeSwatchGrid(
    selectedScheme: ColorScheme,
    dark: Boolean,
    onSchemeSelected: (ColorScheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val columns = if (LocalDensity.current.fontScale >= 1.3f) 1 else 2
    val rows = remember(columns) { WIZARD_COLOR_SCHEMES.chunked(columns) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { rowSchemes ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowSchemes.forEach { scheme ->
                    val swatchPalette = productionQuickSetupColors(scheme = scheme, dark = dark)
                    val selected = selectedScheme == scheme
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_setup_scheme_${scheme.name}"),
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) colors.secondaryContainer else colors.surfaceContainerLowest,
                        border = if (selected) BorderStroke(2.dp, colors.primary) else null,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSchemeSelected(scheme)
                                    },
                                )
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TriTonePaletteDot(
                                primary = swatchPalette.primary,
                                container = swatchPalette.primaryContainer,
                                tertiary = swatchPalette.tertiary,
                                ringColor = colors.outlineVariant,
                                selected = selected,
                            )
                            Text(
                                text = stringResource(colorSchemeLabelRes(scheme)),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) colors.onSecondaryContainer else colors.onSurface,
                                maxLines = if (columns == 1) 2 else 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = colors.onPrimary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TriTonePaletteDot(
    primary: Color,
    container: Color,
    tertiary: Color,
    ringColor: Color,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val motion = LocalQuickSetupMotion.current
    val morphProgress = remember { Animatable(if (selected) 1f else 0f) }

    LaunchedEffect(selected, motionEnabled) {
        val target = if (selected) 1f else 0f
        if (motionEnabled) {
            morphProgress.animateTo(target, animationSpec = motion.fastSpatialSpec())
        } else {
            morphProgress.snapTo(target)
        }
    }

    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie7Sided) }

    Canvas(
        modifier = modifier
            .size(30.dp)
            .graphicsLayer {
                shape = MorphingPolygonShape(morph, morphProgress.value)
                clip = true
            },
    ) {
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        val r = size.minDimension / 2f
        val center = Offset(halfW, halfH)
        // Top half: primary (full-bleed so scalloped polygon lobes stay 100% solid)
        drawRect(
            color = primary,
            topLeft = Offset.Zero,
            size = androidx.compose.ui.geometry.Size(size.width, halfH),
        )
        // Bottom-left quarter: primaryContainer
        drawRect(
            color = container,
            topLeft = Offset(0f, halfH),
            size = androidx.compose.ui.geometry.Size(halfW, size.height - halfH),
        )
        // Bottom-right quarter: tertiary
        drawRect(
            color = tertiary,
            topLeft = Offset(halfW, halfH),
            size = androidx.compose.ui.geometry.Size(size.width - halfW, size.height - halfH),
        )
        if (!selected) {
            drawCircle(
                color = ringColor.copy(alpha = 0.55f),
                radius = r - 0.5.dp.toPx(),
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

/**
 * Production-faithful Language selection dialog matching Monica's LanguageSelectionDialog.kt:
 * Follow System, expandable Chinese variants group, and all remaining production languages.
 */
@Composable
internal fun QuickSetupLanguageDialog(
    currentLanguage: Language,
    onLanguageSelected: (Language) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val maxHeight = minOf(560.dp, configuration.screenHeightDp.dp * 0.82f)
    val currentRow = if (currentLanguage in quickSetupChineseVariants) Language.CHINESE else currentLanguage
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (quickSetupTopLevelLanguages.indexOf(currentRow) - 2).coerceAtLeast(0),
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(
            LocalContext provides context,
            LocalResources provides resources,
            LocalConfiguration provides configuration,
            LocalDensity provides density,
            LocalLayoutDirection provides direction,
        ) {
            val colors = MaterialTheme.colorScheme
            Surface(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .testTag("language_selection_dialog"),
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.qs_language_selection),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() },
                        )
                        FilledTonalIconButton(
                            onClick = onDismiss,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colors.surfaceContainerHighest,
                                contentColor = colors.onSurfaceVariant,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.qs_close),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .testTag("language_options"),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        itemsIndexed(quickSetupTopLevelLanguages, key = { _, lang -> lang.name }) { index, language ->
                            if (language == Language.CHINESE) {
                                ChineseVariantRow(
                                    currentLanguage = currentLanguage,
                                    onLanguageSelected = onLanguageSelected,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            } else {
                                val isStandalone = language == Language.SYSTEM
                                LanguageOptionRow(
                                    language = language,
                                    selected = language == currentLanguage,
                                    groupIndex = if (isStandalone) 0 else index - 2,
                                    groupSize = if (isStandalone) 1 else quickSetupTopLevelLanguages.size - 2,
                                    onClick = { onLanguageSelected(language) },
                                    modifier = if (isStandalone) Modifier.padding(bottom = 8.dp) else Modifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChineseVariantRow(
    currentLanguage: Language,
    onLanguageSelected: (Language) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val isChineseSelected = currentLanguage in quickSetupChineseVariants
    var displayedLanguage by rememberSaveable(currentLanguage) {
        mutableStateOf(if (isChineseSelected) currentLanguage else Language.CHINESE)
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (motionEnabled) tween(180) else snap(),
        label = "chineseChevron",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        LanguageOptionRow(
            language = displayedLanguage,
            selected = isChineseSelected,
            groupIndex = 0,
            groupSize = 1,
            onClick = { onLanguageSelected(displayedLanguage) },
            testTag = "language_chinese_primary",
            trailing = {
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .testTag("language_chinese_expand"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = stringResource(
                            if (expanded) R.string.qs_lang_chinese_collapse else R.string.qs_lang_chinese_expand,
                        ),
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(chevronRotation),
                    )
                }
            },
        )
        AnimatedVisibility(
            visible = expanded,
            enter = if (motionEnabled) expandVertically(tween(200)) + fadeIn(tween(150)) else EnterTransition.None,
            exit = if (motionEnabled) shrinkVertically(tween(160)) + fadeOut(tween(100)) else ExitTransition.None,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                quickSetupChineseVariants.forEachIndexed { idx, variant ->
                    LanguageOptionRow(
                        language = variant,
                        selected = variant == currentLanguage,
                        groupIndex = idx,
                        groupSize = quickSetupChineseVariants.size,
                        onClick = {
                            displayedLanguage = variant
                            expanded = false
                            onLanguageSelected(variant)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageOptionRow(
    language: Language,
    selected: Boolean,
    groupIndex: Int,
    groupSize: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "language_option_${language.name}",
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberInteractiveGroupedShape(groupIndex, groupSize, pressed, outer = 20.dp, inner = 5.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
            )
            .testTag(testTag)
            .heightIn(min = 52.dp)
            .padding(
                start = 16.dp,
                end = if (trailing == null) 14.dp else 4.dp,
                top = 10.dp,
                bottom = 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (language == Language.SYSTEM) {
            Icon(
                imageVector = Icons.Rounded.SettingsSuggest,
                contentDescription = null,
                tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = languageDisplayName(language),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.onPrimaryContainer else colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        trailing?.invoke()
    }
}

/**
 * Honest standalone preview bottom sheet.
 * Clearly identifies the real Monica route without simulating auth, sync, import, or completion.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PreviewRouteNoticeSheet(
    route: QuickSetupPreviewRoute,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        CompositionLocalProvider(
            LocalContext provides context,
            LocalResources provides resources,
            LocalConfiguration provides configuration,
            LocalDensity provides density,
            LocalLayoutDirection provides direction,
        ) {
            val colors = MaterialTheme.colorScheme
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp)
                    .testTag("quick_setup_preview_route_sheet"),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = MaterialShapes.Cookie7Sided.toShape(),
                        color = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = route.icon,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StatusPill(
                            text = stringResource(R.string.qs_preview_sheet_badge),
                            emphasized = true,
                        )
                        Text(
                            text = stringResource(route.titleRes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.qs_preview_sheet_dest_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(route.destinationRes),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurface,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.qs_preview_sheet_notice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )

                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("quick_setup_preview_route_close"),
                ) {
                    Text(
                        text = stringResource(R.string.qs_preview_sheet_ack),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
