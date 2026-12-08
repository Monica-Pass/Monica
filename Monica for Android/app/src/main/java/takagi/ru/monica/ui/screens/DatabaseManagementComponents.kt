package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalFilledEntryForm
import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable

internal val DatabaseManagementPanelShape = RoundedCornerShape(24.dp)
internal val DatabaseManagementFieldShape = RoundedCornerShape(16.dp)
internal val DatabaseManagementGroupSpacing = 2.dp

@Composable
internal fun Modifier.databaseManagementClickable(
    shape: Shape = DatabaseManagementFieldShape,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = clip(shape).clickable(
    interactionSource = null,
    indication = ripple(color = MaterialTheme.colorScheme.primary),
    enabled = enabled,
    role = Role.Button,
    onClick = onClick
)

@Composable
internal fun DatabaseManagementCard(
    modifier: Modifier = Modifier,
    shape: Shape = DatabaseManagementPanelShape,
    colors: CardColors = CardDefaults.cardColors(containerColor = databaseManagementCardSurfaceColor()),
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(modifier = modifier, shape = shape, colors = colors, border = border, content = content)
}

@Composable
internal fun DatabaseManagementCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = DatabaseManagementPanelShape,
    colors: CardColors = CardDefaults.cardColors(containerColor = databaseManagementCardSurfaceColor()),
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val parentRipple = LocalRippleConfiguration.current
    val feedbackColor = MaterialTheme.colorScheme.primary
    CompositionLocalProvider(
        LocalRippleConfiguration provides remember(feedbackColor) { RippleConfiguration(color = feedbackColor) }
    ) {
        Card(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            border = border
        ) {
            // Keep nested buttons' feedback matched to their own container colors.
            CompositionLocalProvider(LocalRippleConfiguration provides parentRipple) { content() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatabaseManagementTopAppBar(
    title: @Composable () -> Unit,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    TopAppBar(
        modifier = modifier,
        title = {
            ProvideTextStyle(
                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                content = title
            )
        },
        navigationIcon = navigationIcon,
        actions = actions,
        expandedHeight = if (density.fontScale > 1.2f) {
            with(density) { MaterialTheme.typography.titleLarge.lineHeight.toDp() * 2 + 16.dp }
        } else {
            64.dp
        },
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = databaseManagementPageBackgroundColor(),
            scrolledContainerColor = databaseManagementScrolledBarColor(),
        )
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            if (!badgeText.isNullOrBlank()) {
                val singleChar = badgeText.length == 1
                Surface(
                    modifier = if (singleChar) Modifier.size(22.dp) else Modifier,
                    shape = if (singleChar) {
                        MaterialShapes.Cookie6Sided.toShape()
                    } else {
                        RoundedCornerShape(50)
                    },
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Box(
                        modifier = if (singleChar) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        trailing?.invoke()
    }
}

@Composable
internal fun DatabaseManagementIconBadge(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    expressiveShape: Shape? = null,
) {
    Surface(
        shape = expressiveShape ?: RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = Modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun DatabaseManagementStatusPill(
    label: String,
    icon: ImageVector? = null,
    warning: Boolean = false,
    emphasized: Boolean = false,
    busy: Boolean = false,
    subtle: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val container = when {
        warning -> colors.errorContainer
        emphasized -> colors.primaryContainer
        subtle -> colors.surfaceContainerHighest.copy(alpha = 0.62f)
        else -> colors.secondaryContainer.copy(alpha = 0.78f)
    }
    val content = when {
        warning -> colors.onErrorContainer
        emphasized -> colors.onPrimaryContainer
        subtle -> colors.onSurfaceVariant
        else -> colors.onSecondaryContainer
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (busy) {
                DatabaseManagementExpressiveSpinner(
                    color = content,
                    modifier = Modifier.size(14.dp),
                )
            } else if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementHubSummaryCard(
    icon: ImageVector,
    headline: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = databaseManagementCardSurfaceColor(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = MaterialShapes.Cookie7Sided.toShape(),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                }
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
            }
        }
    }
}

internal data class DatabaseManagementAction(
    val icon: ImageVector,
    val title: String,
    val onClick: () -> Unit,
    val subtitle: String? = null,
    val enabled: Boolean = true,
    val warning: Boolean = false,
    val showChevron: Boolean = true,
    val busy: Boolean = false,
    val trailingBadge: String? = null,
    val iconContainerColor: Color = Color.Unspecified,
)

@Composable
internal fun DatabaseManagementActionGroup(
    actions: List<DatabaseManagementAction>,
    modifier: Modifier = Modifier,
    title: String? = null,
    badgeText: String? = null,
) {
    if (actions.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DatabaseManagementGroupSpacing)) {
        if (title != null) {
            DatabaseManagementSectionHeader(
                title = title,
                badgeText = badgeText,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        actions.forEachIndexed { index, action ->
            DatabaseManagementActionRow(action, index, actions.size)
        }
    }
}

/**
 * Tactile M3 Expressive grouped action row with spring press-morphing corners,
 * matching Bitwarden's `BitwardenSettingRow`. Also usable from lazy lists.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementActionRow(
    action: DatabaseManagementAction,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val motion = databaseManagementMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.vertical(
            first = index == 0,
            last = index == count - 1,
        ),
        pressed = pressed && action.enabled,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && action.enabled) 0.988f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "dbMgmtActionRowScale",
    )
    val iconTint = when {
        !action.enabled -> colors.onSurface.copy(alpha = 0.38f)
        action.warning -> colors.onErrorContainer
        else -> colors.primary
    }
    val iconBg = action.iconContainerColor.takeOrElse {
        when {
            !action.enabled -> colors.surfaceContainerHighest.copy(alpha = 0.45f)
            action.warning -> colors.errorContainer.copy(alpha = 0.72f)
            else -> colors.secondaryContainer.copy(alpha = 0.58f)
        }
    }
    val titleColor = when {
        !action.enabled -> colors.onSurface.copy(alpha = 0.38f)
        action.warning -> colors.error
        else -> colors.onSurface
    }
    val iconShape = if (action.warning) MaterialShapes.SoftBurst.toShape() else RoundedCornerShape(12.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                enabled = action.enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = if (action.warning) colors.error else colors.primary),
                onClick = action.onClick,
            ),
        shape = shape,
        color = databaseManagementCardSurfaceColor(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(38.dp),
                shape = iconShape,
                color = iconBg,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = action.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (action.warning) FontWeight.Medium else FontWeight.Normal,
                    color = titleColor
                )
                action.subtitle?.takeIf(String::isNotBlank)?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (action.warning && action.enabled) {
                            colors.error.copy(alpha = 0.85f)
                        } else {
                            colors.onSurfaceVariant.copy(alpha = if (action.enabled) 1f else 0.38f)
                        }
                    )
                }
            }
            if (!action.trailingBadge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (action.warning) colors.errorContainer else colors.secondaryContainer,
                    contentColor = if (action.warning) colors.onErrorContainer else colors.onSecondaryContainer,
                ) {
                    Text(
                        text = action.trailingBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }
            if (action.busy) {
                DatabaseManagementExpressiveSpinner(
                    color = colors.primary,
                    modifier = Modifier.size(22.dp),
                )
            } else if (action.showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.onSurfaceVariant.copy(alpha = if (action.enabled) 0.72f else 0.32f)
                )
            }
        }
    }
}

/**
 * Elevated inner grouped menu row inside an expanded vault card, matching Bitwarden's `VaultMenuRow`.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementInnerMenuRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    trailingBadge: String? = null,
    first: Boolean = true,
    last: Boolean = true,
    enabled: Boolean = true,
    destructive: Boolean = false,
    accentIcon: Boolean = false,
    showChevron: Boolean = true,
    busy: Boolean = false,
    containerColor: Color = databaseManagementInnerTileColor(),
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.vertical(first = first, last = last, outer = 20.dp, inner = 6.dp),
        pressed = pressed && enabled,
        pressedRadius = 12.dp,
    )

    val fgColor = when {
        destructive -> colors.error
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        else -> colors.onSurface
    }
    val iconColor = when {
        destructive -> colors.error
        !enabled -> colors.onSurfaceVariant.copy(alpha = 0.38f)
        accentIcon -> colors.primary
        else -> colors.onSurfaceVariant
    }
    val iconBg = when {
        destructive -> colors.errorContainer.copy(alpha = 0.60f)
        accentIcon -> colors.primaryContainer.copy(alpha = 0.55f)
        else -> colors.secondaryContainer.copy(alpha = 0.45f)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = if (destructive) colors.error else colors.primary),
                onClick = onClick,
            ),
        shape = shape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = RoundedCornerShape(10.dp),
                color = iconBg,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = fgColor,
                )
                if (!supporting.isNullOrBlank()) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (destructive) colors.error.copy(alpha = 0.85f) else colors.onSurfaceVariant,
                    )
                }
            }
            if (!trailingBadge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (destructive) colors.errorContainer else colors.secondaryContainer,
                    contentColor = if (destructive) colors.onErrorContainer else colors.onSecondaryContainer,
                ) {
                    Text(
                        text = trailingBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            if (busy) {
                DatabaseManagementExpressiveSpinner(
                    color = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
            } else if (showChevron && enabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.68f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Attention / conflict / error banner modeled after Bitwarden's `VaultSyncIssuesBanner`,
 * featuring a `SoftBurst` badge and spring press-morphing corners.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementAlertBanner(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    icon: ImageVector = Icons.Outlined.ErrorOutline,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.uniform(20.dp),
        pressed = pressed && onClick != null,
        pressedRadius = 12.dp,
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        role = Role.Button,
                        interactionSource = interactionSource,
                        indication = ripple(color = colors.error),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(30.dp),
                shape = MaterialShapes.SoftBurst.toShape(),
                color = colors.error,
                contentColor = colors.onError,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                if (!supporting.isNullOrBlank()) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onErrorContainer.copy(alpha = 0.85f),
                    )
                }
            }
            if (onClick != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Tactile M3E switch row matching Bitwarden's `BitwardenSettingRow` with `checked != null`:
 * - Icon badge morphs smoothly into `Cookie6Sided` when enabled
 * - Spring-animated corner morphing on press
 * - Official check thumb icon inside `MonicaSwitch`
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementSwitchRow(
    title: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    enabled: Boolean = true,
    first: Boolean = true,
    last: Boolean = true,
    containerColor: Color = Color.Unspecified,
    switchModifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motion = databaseManagementMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.vertical(first = first, last = last),
        pressed = pressed && enabled,
    )
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val resolvedContainer = containerColor.takeOrElse { databaseManagementCardSurfaceColor() }
    val targetIconBg = when {
        checked -> colors.primaryContainer.copy(alpha = if (enabled) 0.88f else 0.38f)
        else -> colors.surfaceContainerHighest.copy(alpha = if (enabled) 0.58f else 0.28f)
    }
    val targetIconTint = when {
        checked -> colors.onPrimaryContainer
        else -> colors.onSurfaceVariant
    }
    val animatedIconBg by animateColorAsState(targetIconBg, colorSpec, label = "dbMgmtSwitchIconBg")
    val animatedIconTint by animateColorAsState(
        targetValue = targetIconTint.copy(alpha = if (enabled) 1f else 0.38f),
        animationSpec = colorSpec,
        label = "dbMgmtSwitchIconTint",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .hapticSwitchToggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onValueChange = onCheckedChange,
            ),
        shape = shape,
        color = resolvedContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DatabaseManagementStateMorphBadge(
                icon = icon,
                targetPolygon = if (checked) MaterialShapes.Cookie6Sided else MaterialShapes.Circle,
                containerColor = animatedIconBg,
                contentColor = animatedIconTint,
                size = 38.dp,
                iconSize = 19.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                )
                supporting?.takeIf { it.isNotBlank() }?.let { caption ->
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                modifier = switchModifier,
                thumbContent = if (checked) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

internal data class DatabaseManagementSourceFilterOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector,
    val count: Int,
    val testTag: String? = null,
)

/**
 * Connected M3 Expressive filter bar for switching between All / Local / WebDAV / OneDrive
 * directly in place with spring corner morphing, animated colors, and count badges.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> DatabaseManagementSourceFilterBar(
    options: List<DatabaseManagementSourceFilterOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val motion = databaseManagementMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option.value == selected
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val radii = if (isSelected) {
                DatabaseManagementCornerRadii.uniform(22.dp)
            } else {
                DatabaseManagementCornerRadii.horizontalConnected(
                    first = index == 0,
                    last = index == options.lastIndex,
                    outer = 22.dp,
                    inner = 8.dp,
                )
            }
            val shape = rememberDatabaseManagementInteractiveShape(
                radii = radii,
                pressed = pressed,
                pressedRadius = 12.dp,
            )
            val scale by animateFloatAsState(
                targetValue = if (pressed) 0.95f else 1f,
                animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                label = "dbMgmtFilterScale_$index",
            )
            val bg by animateColorAsState(
                targetValue = if (isSelected) colors.primary else databaseManagementCardSurfaceColor(),
                animationSpec = colorSpec,
                label = "dbMgmtFilterBg_$index",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                animationSpec = colorSpec,
                label = "dbMgmtFilterFg_$index",
            )

            Surface(
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .then(if (option.testTag != null) Modifier.testTag(option.testTag) else Modifier)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .semantics { this.selected = isSelected }
                    .clip(shape)
                    .clickable(
                        role = Role.Tab,
                        interactionSource = interactionSource,
                        indication = ripple(color = if (isSelected) colors.onPrimary else colors.primary),
                        onClick = { onSelect(option.value) },
                    ),
                shape = shape,
                color = bg,
                contentColor = fg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                    )
                    if (option.count > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) {
                                colors.onPrimary.copy(alpha = 0.22f)
                            } else {
                                colors.surfaceContainerHighest.copy(alpha = 0.72f)
                            },
                            contentColor = fg,
                        ) {
                            Text(
                                text = option.count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal data class DatabaseManagementSourceActionItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconContainerColor: Color,
    val iconContentColor: Color,
    val onOpen: () -> Unit,
    val onCreate: () -> Unit,
    val testTagPrefix: String,
)

/**
 * Expressive M3E source picker sheet shown when adding/opening a database from the unified "All" view.
 * Each supported source (Local / WebDAV / OneDrive) exposes direct connected Open & Create actions.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementSourceActionSheet(
    title: String,
    sources: List<DatabaseManagementSourceActionItem>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = databaseManagementPageBackgroundColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            sources.forEachIndexed { index, source ->
                DatabaseManagementSourceActionCard(
                    index = index,
                    source = source,
                    enabled = true,
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

/**
 * In-tree Material 3 Expressive storage-location bottom sheet overlay that lives in the same
 * composition tree as [KeePassCreateMotionHost], enabling a seamless rising-sheet handoff with
 * zero Dialog teardown flash when launching Create Database directly from the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementSourceActionSheetOverlay(
    visible: Boolean,
    interactive: Boolean,
    title: String,
    sources: List<DatabaseManagementSourceActionItem>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = databaseManagementMotionEnabled()
    val progress = remember { Animatable(if (visible) 1f else 0f) }

    LaunchedEffect(visible, motionEnabled) {
        val target = if (visible) 1f else 0f
        if (!motionEnabled) {
            progress.snapTo(target)
        } else if (progress.value != target) {
            progress.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = if (visible) 420f else 520f,
                    visibilityThreshold = 0.001f,
                ),
            )
        }
    }

    val readProgress: () -> Float = {
        if (!motionEnabled) {
            if (visible) 1f else 0f
        } else {
            progress.value.coerceIn(0f, 1f)
        }
    }

    val isMounted by remember(motionEnabled, visible) {
        derivedStateOf { visible || (motionEnabled && progress.value > 0.001f) }
    }
    val isInFlight by remember(motionEnabled, visible) {
        derivedStateOf {
            if (!motionEnabled) {
                false
            } else {
                val p = progress.value
                if (visible) p < 0.999f else p > 0.001f
            }
        }
    }
    HighRefreshDuringMotion(active = isInFlight, enabled = motionEnabled)

    if (!isMounted) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("keepass_source_sheet_overlay")
            .then(
                if (interactive) {
                    Modifier
                } else {
                    Modifier
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                }
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.34f * readProgress() }
                .background(Color.Black)
                .then(
                    if (interactive) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        )
                    } else {
                        Modifier
                    }
                ),
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .graphicsLayer {
                    val p = readProgress()
                    translationY = size.height * (1f - p)
                    alpha = dbMgmtSmoothstep(0.0f, 0.25f, p)
                },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = databaseManagementPageBackgroundColor(),
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    BottomSheetDefaults.DragHandle()
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
                sources.forEachIndexed { index, source ->
                    DatabaseManagementSourceActionCard(
                        index = index,
                        source = source,
                        enabled = interactive,
                        onDismiss = onDismiss,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DatabaseManagementSourceActionCard(
    index: Int,
    source: DatabaseManagementSourceActionItem,
    enabled: Boolean,
    onDismiss: () -> Unit,
) {
    val stackButtons = LocalDensity.current.fontScale > 1.35f
    DatabaseManagementCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DatabaseManagementIconBadge(
                    icon = source.icon,
                    tint = source.iconContentColor,
                    containerColor = source.iconContainerColor,
                    expressiveShape = when (index % 3) {
                        0 -> MaterialShapes.Clover4Leaf.toShape()
                        1 -> MaterialShapes.Cookie6Sided.toShape()
                        else -> MaterialShapes.Cookie7Sided.toShape()
                    },
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = source.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = source.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (stackButtons) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(DatabaseManagementGroupSpacing),
                ) {
                    DatabaseManagementConnectedActionButton(
                        label = stringResource(R.string.attachment_open),
                        icon = Icons.Rounded.FolderOpen,
                        radii = DatabaseManagementCornerRadii.vertical(first = true, last = false, outer = 22.dp, inner = 8.dp),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        enabled = enabled,
                        onClick = {
                            onDismiss()
                            source.onOpen()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${source.testTagPrefix}_sheet_open"),
                    )
                    DatabaseManagementConnectedActionButton(
                        label = stringResource(R.string.create_new),
                        icon = Icons.Rounded.Add,
                        radii = DatabaseManagementCornerRadii.vertical(first = false, last = true, outer = 22.dp, inner = 8.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        enabled = enabled,
                        onClick = {
                            onDismiss()
                            source.onCreate()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${source.testTagPrefix}_sheet_create"),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    DatabaseManagementConnectedActionButton(
                        label = stringResource(R.string.attachment_open),
                        icon = Icons.Rounded.FolderOpen,
                        radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        enabled = enabled,
                        onClick = {
                            onDismiss()
                            source.onOpen()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${source.testTagPrefix}_sheet_open"),
                    )
                    DatabaseManagementConnectedActionButton(
                        label = stringResource(R.string.create_new),
                        icon = Icons.Rounded.Add,
                        radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        enabled = enabled,
                        onClick = {
                            onDismiss()
                            source.onCreate()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${source.testTagPrefix}_sheet_create"),
                    )
                }
            }
        }
    }
}

internal data class DatabaseManagementVaultSecondaryAction(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val containerColor: Color,
    val contentColor: Color,
    val rippleColor: Color = Color.Unspecified,
    val enabled: Boolean = true,
    val busy: Boolean = false,
    val modifier: Modifier = Modifier,
)

/**
 * Responsive Material 3 Expressive connected toolbar for expanded vault cards:
 * - Renders a single connected horizontal bar when the full primary label fits on one line
 *   alongside the companion icon buttons, locking every control in the row to the exact same height.
 * - Transitions to a cohesive two-tier connected M3E cluster when narrow width, large text, RTL,
 *   or multiple companion buttons would otherwise wrap or truncate the primary label: full-width
 *   primary action above an evenly distributed, equal-height companion icon row.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementVaultActionBar(
    primaryLabel: String,
    primaryIcon: ImageVector?,
    onPrimaryClick: () -> Unit,
    secondaryActions: List<DatabaseManagementVaultSecondaryAction>,
    modifier: Modifier = Modifier,
    primaryEnabled: Boolean = true,
    primaryBusy: Boolean = false,
    primaryContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    primaryContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    primaryRippleColor: Color = MaterialTheme.colorScheme.primary,
    primaryModifier: Modifier = Modifier,
) {
    val defaultRipple = MaterialTheme.colorScheme.primary
    val spacing = ButtonGroupDefaults.ConnectedSpaceBetween
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val measuredPrimary = remember(textMeasurer, primaryLabel, labelStyle) {
        textMeasurer.measure(
            text = AnnotatedString(primaryLabel),
            style = labelStyle,
            maxLines = 1,
            softWrap = false,
        )
    }
    val singleLineTextWidth = with(density) { measuredPrimary.size.width.toDp() }
    val singleLineTextHeight = with(density) { measuredPrimary.size.height.toDp() }
    val singleRowHeight = maxOf(48.dp, maxOf(19.dp, singleLineTextHeight) + 22.dp)
    val iconButtonWidth = singleRowHeight
    val primaryHorizontalChrome = 28.dp + (if (primaryIcon != null || primaryBusy) 27.dp else 0.dp) + 8.dp
    val primarySingleLineWidth = singleLineTextWidth + primaryHorizontalChrome

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (secondaryActions.isEmpty()) {
            DatabaseManagementConnectedActionButton(
                label = primaryLabel,
                icon = primaryIcon,
                radii = DatabaseManagementCornerRadii.uniform(24.dp),
                onClick = onPrimaryClick,
                enabled = primaryEnabled,
                busy = primaryBusy,
                minHeight = 48.dp,
                maxLines = Int.MAX_VALUE,
                containerColor = primaryContainerColor,
                contentColor = primaryContentColor,
                rippleColor = primaryRippleColor,
                modifier = primaryModifier.fillMaxWidth(),
            )
        } else {
            val secondaryRowMinWidth = (iconButtonWidth * secondaryActions.size) + (spacing * secondaryActions.size)
            val fitsSingleRow = primarySingleLineWidth + secondaryRowMinWidth <= maxWidth

            if (fitsSingleRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DatabaseManagementConnectedActionButton(
                        label = primaryLabel,
                        icon = primaryIcon,
                        radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false),
                        onClick = onPrimaryClick,
                        enabled = primaryEnabled,
                        busy = primaryBusy,
                        minHeight = singleRowHeight,
                        maxLines = 1,
                        containerColor = primaryContainerColor,
                        contentColor = primaryContentColor,
                        rippleColor = primaryRippleColor,
                        modifier = primaryModifier
                            .weight(1f)
                            .height(singleRowHeight),
                    )
                    secondaryActions.forEachIndexed { index, action ->
                        DatabaseManagementConnectedIconButton(
                            icon = action.icon,
                            contentDescription = action.contentDescription,
                            radii = DatabaseManagementCornerRadii.horizontalConnected(
                                first = false,
                                last = index == secondaryActions.lastIndex,
                            ),
                            onClick = action.onClick,
                            enabled = action.enabled,
                            busy = action.busy,
                            minHeight = singleRowHeight,
                            containerColor = action.containerColor,
                            contentColor = action.contentColor,
                            rippleColor = action.rippleColor.takeOrElse { defaultRipple },
                            modifier = action.modifier
                                .width(iconButtonWidth)
                                .height(singleRowHeight),
                        )
                    }
                }
            } else {
                val secondaryRowHeight = 48.dp
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    DatabaseManagementConnectedActionButton(
                        label = primaryLabel,
                        icon = primaryIcon,
                        radii = DatabaseManagementCornerRadii.vertical(
                            first = true,
                            last = false,
                            outer = 24.dp,
                            inner = 8.dp,
                        ),
                        onClick = onPrimaryClick,
                        enabled = primaryEnabled,
                        busy = primaryBusy,
                        minHeight = 48.dp,
                        maxLines = Int.MAX_VALUE,
                        containerColor = primaryContainerColor,
                        contentColor = primaryContentColor,
                        rippleColor = primaryRippleColor,
                        modifier = primaryModifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        secondaryActions.forEachIndexed { index, action ->
                            Box(modifier = Modifier.weight(1f)) {
                                DatabaseManagementConnectedIconButton(
                                    icon = action.icon,
                                    contentDescription = action.contentDescription,
                                    radii = DatabaseManagementCornerRadii(
                                        topStart = 8.dp,
                                        topEnd = 8.dp,
                                        bottomStart = if (index == 0) 24.dp else 8.dp,
                                        bottomEnd = if (index == secondaryActions.lastIndex) 24.dp else 8.dp,
                                    ),
                                    onClick = action.onClick,
                                    enabled = action.enabled,
                                    busy = action.busy,
                                    minHeight = secondaryRowHeight,
                                    containerColor = action.containerColor,
                                    contentColor = action.contentColor,
                                    rippleColor = action.rippleColor.takeOrElse { defaultRipple },
                                    modifier = action.modifier
                                        .fillMaxWidth()
                                        .height(secondaryRowHeight),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A connected M3E pair stays outside the scrolling database list, including its empty state. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementCreateOpenActions(
    onCreateClick: () -> Unit,
    onOpenClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "database",
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_source_actions"),
        color = databaseManagementPageBackgroundColor(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val stacked = maxWidth / LocalDensity.current.fontScale < 260.dp
                if (stacked) {
                    Column(verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                        DatabaseManagementConnectedActionButton(
                            label = stringResource(R.string.attachment_open),
                            icon = Icons.Rounded.FolderOpen,
                            radii = DatabaseManagementCornerRadii.vertical(first = true, last = false, outer = 28.dp, inner = 8.dp),
                            enabled = enabled,
                            minHeight = 54.dp,
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                            onClick = onOpenClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("${testTagPrefix}_open_database"),
                        )
                        DatabaseManagementConnectedActionButton(
                            label = stringResource(R.string.create_new),
                            icon = Icons.Rounded.Add,
                            radii = DatabaseManagementCornerRadii.vertical(first = false, last = true, outer = 28.dp, inner = 8.dp),
                            enabled = enabled,
                            minHeight = 54.dp,
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            onClick = onCreateClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("${testTagPrefix}_create_database"),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        DatabaseManagementConnectedActionButton(
                            label = stringResource(R.string.attachment_open),
                            icon = Icons.Rounded.FolderOpen,
                            radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 28.dp, inner = 8.dp),
                            enabled = enabled,
                            minHeight = 54.dp,
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                            onClick = onOpenClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("${testTagPrefix}_open_database"),
                        )
                        DatabaseManagementConnectedActionButton(
                            label = stringResource(R.string.create_new),
                            icon = Icons.Rounded.Add,
                            radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 28.dp, inner = 8.dp),
                            enabled = enabled,
                            minHeight = 54.dp,
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            onClick = onCreateClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("${testTagPrefix}_create_database"),
                        )
                    }
                }
            }
        }
    }
}

/** Form submission remains reachable while fields scroll and while the keyboard is open. */
@Composable
internal fun DatabaseManagementFormActionBar(
    testTagPrefix: String = "database",
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        color = databaseManagementPageBackgroundColor(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("${testTagPrefix}_form_actions"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}

/**
 * A bounded, scrollable M3 Expressive form sheet with borderless filled inputs (`LocalFilledEntryForm`)
 * and its primary action docked cleanly outside the scrolling content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatabaseManagementFormSheet(
    onDismiss: () -> Unit,
    testTagPrefix: String,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = databaseManagementPageBackgroundColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        CompositionLocalProvider(LocalFilledEntryForm provides true) {
            Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.9f)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp)
                        .testTag("${testTagPrefix}_fields"),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = content
                )
                DatabaseManagementFormActionBar(testTagPrefix = testTagPrefix, content = actions)
            }
        }
    }
}

/**
 * Coherent M3 Expressive expandable card:
 * - Single shared spring clock couples polygon medallion morph, header title glide, 360-degree
 *   toggle pill rotation, subtle border accent, and measured body reveal in exact pixel lockstep.
 * - Collapsed cards keep zero hidden subtrees mounted at rest.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementExpandableSection(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector = Icons.Default.Info,
    initiallyExpanded: Boolean = false,
    toggleModifier: Modifier = Modifier,
    bodyModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val motion = rememberDatabaseManagementExpansionMotion(expanded)
    val motionEnabled = databaseManagementMotionEnabled()
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cardShape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.uniform(if (expanded) 28.dp else 24.dp),
        pressed = pressed,
        pressedRadius = 18.dp,
    )
    val cardBg by animateColorAsState(
        targetValue = databaseManagementTintedCardSurfaceColor(expanded = expanded),
        animationSpec = colorSpec,
        label = "dbMgmtExpandBg",
    )
    val toggleLabel = stringResource(
        if (expanded) R.string.mdbx_ui_collapse_details else R.string.mdbx_ui_show_details
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = cardShape,
        color = cardBg,
        contentColor = colors.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = toggleModifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .semantics {
                        this[VaultMotionProgress] = motion.spatialProgress()
                    }
                    .clickable(
                        role = Role.Button,
                        interactionSource = interactionSource,
                        indication = ripple(color = colors.primary),
                        onClickLabel = toggleLabel,
                        onClick = {
                            if (expanded) focusManager.clearFocus(force = false)
                            expanded = !expanded
                        },
                    )
                    .heightIn(min = 72.dp)
                    .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DatabaseManagementMorphingMedallion(
                    icon = icon,
                    containerColor = if (expanded) colors.primaryContainer else colors.secondaryContainer.copy(alpha = 0.62f),
                    contentColor = if (expanded) colors.onPrimaryContainer else colors.primary,
                    fromPolygon = MaterialShapes.Circle,
                    toPolygon = MaterialShapes.Cookie6Sided,
                    progress = { motion.expressiveProgress() },
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        modifier = Modifier.databaseManagementHeaderMotion(motion, title = true),
                    )
                    subtitle?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.databaseManagementHeaderMotion(motion, depth = 0),
                        )
                    }
                }
                DatabaseManagementTogglePill(
                    expanded = expanded,
                    motion = motion,
                    contentDescription = toggleLabel,
                )
            }
            DatabaseManagementExpandableBody(
                motion = motion,
                interactive = expanded,
                modifier = bodyModifier,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .databaseManagementStaggerEntrance(motion, stage = 0),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content,
                    )
                }
            }
        }
    }
}
