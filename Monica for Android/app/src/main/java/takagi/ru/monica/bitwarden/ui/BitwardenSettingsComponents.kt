package takagi.ru.monica.bitwarden.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable

internal val BitwardenGroupOuterRadius = 24.dp
internal val BitwardenGroupInnerRadius = 6.dp
internal val BitwardenGroupGap = 2.dp
internal val BitwardenPressedRadius = 14.dp

@Composable
internal fun bitwardenMotionEnabled(): Boolean =
    !LocalReduceAnimations.current && LocalExpansionAnimationsEnabled.current

@Immutable
internal data class BitwardenCornerRadii(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
) {
    companion object {
        fun uniform(radius: Dp) = BitwardenCornerRadii(radius, radius, radius, radius)

        fun vertical(
            first: Boolean = true,
            last: Boolean = true,
            outer: Dp = BitwardenGroupOuterRadius,
            inner: Dp = BitwardenGroupInnerRadius,
        ): BitwardenCornerRadii {
            val top = if (first) outer else inner
            val bottom = if (last) outer else inner
            return BitwardenCornerRadii(top, top, bottom, bottom)
        }
    }
}

internal fun bitwardenGroupShape(first: Boolean = true, last: Boolean = true) = RoundedCornerShape(
    topStart = if (first) BitwardenGroupOuterRadius else BitwardenGroupInnerRadius,
    topEnd = if (first) BitwardenGroupOuterRadius else BitwardenGroupInnerRadius,
    bottomStart = if (last) BitwardenGroupOuterRadius else BitwardenGroupInnerRadius,
    bottomEnd = if (last) BitwardenGroupOuterRadius else BitwardenGroupInnerRadius,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberBitwardenInteractiveShape(
    radii: BitwardenCornerRadii,
    pressed: Boolean = false,
    pressedRadius: Dp = BitwardenPressedRadius,
): RoundedCornerShape {
    val motion = bitwardenMotionEnabled()
    val targetTopStart = if (pressed) pressedRadius else radii.topStart
    val targetTopEnd = if (pressed) pressedRadius else radii.topEnd
    val targetBottomStart = if (pressed) pressedRadius else radii.bottomStart
    val targetBottomEnd = if (pressed) pressedRadius else radii.bottomEnd

    if (!motion) {
        return RoundedCornerShape(
            topStart = targetTopStart,
            topEnd = targetTopEnd,
            bottomEnd = targetBottomEnd,
            bottomStart = targetBottomStart,
        )
    }

    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val topStart by animateDpAsState(targetTopStart, spec, label = "bwTopStart")
    val topEnd by animateDpAsState(targetTopEnd, spec, label = "bwTopEnd")
    val bottomStart by animateDpAsState(targetBottomStart, spec, label = "bwBottomStart")
    val bottomEnd by animateDpAsState(targetBottomEnd, spec, label = "bwBottomEnd")
    HighRefreshDuringMotion(
        topStart != targetTopStart ||
            topEnd != targetTopEnd ||
            bottomStart != targetBottomStart ||
            bottomEnd != targetBottomEnd
    )

    return RoundedCornerShape(
        topStart = topStart.coerceAtLeast(0.dp),
        topEnd = topEnd.coerceAtLeast(0.dp),
        bottomEnd = bottomEnd.coerceAtLeast(0.dp),
        bottomStart = bottomStart.coerceAtLeast(0.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenExpandableSection(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val motion = bitwardenMotionEnabled()
    val visibility = remember(motion) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    HighRefreshDuringMotion(motion && !visibility.isIdle)

    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    AnimatedVisibility(
        visibleState = visibility,
        modifier = modifier,
        enter = if (motion) {
            expandVertically(animationSpec = spatialSpec, expandFrom = Alignment.Top) +
                fadeIn(animationSpec = effectsSpec)
        } else {
            EnterTransition.None
        },
        exit = if (motion) {
            shrinkVertically(animationSpec = spatialSpec, shrinkTowards = Alignment.Top) +
                fadeOut(animationSpec = effectsSpec)
        } else {
            ExitTransition.None
        },
        label = "bwExpandableSection",
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenTonalIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    restingRadius: Dp = 21.dp,
    pressedRadius: Dp = 12.dp,
    visualSize: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    iconContent: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = bitwardenMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val shape = rememberBitwardenInteractiveShape(
        radii = BitwardenCornerRadii.uniform(restingRadius),
        pressed = pressed && enabled,
        pressedRadius = pressedRadius,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "bwIconActionScale",
    )
    val animatedContainer by animateColorAsState(
        targetValue = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = colorSpec,
        label = "bwIconActionContainer",
    )
    val animatedContent by animateColorAsState(
        targetValue = if (enabled) contentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "bwIconActionContent",
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .size(visualSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(color = MaterialTheme.colorScheme.primary),
                ),
            shape = shape,
            color = animatedContainer,
            contentColor = animatedContent,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (iconContent != null) {
                    iconContent()
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = animatedContent,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BitwardenSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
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
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        trailing?.invoke()
    }
}

/** Clean M3E grouped setting row with calm tonal surface, crisp icon, spring press feedback, and full large-font wrapping. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenSettingRow(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    first: Boolean = true,
    last: Boolean = true,
    enabled: Boolean = true,
    destructive: Boolean = false,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    containerColor: Color = Color.Unspecified,
    iconTint: Color = Color.Unspecified,
    trailingBadge: String? = null,
    trailingBadgeContainerColor: Color = Color.Unspecified,
    trailingBadgeContentColor: Color = Color.Unspecified,
) {
    val colorScheme = MaterialTheme.colorScheme
    val motion = bitwardenMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val interactive = enabled && ((checked != null && onCheckedChange != null) || onClick != null)

    val shape = rememberBitwardenInteractiveShape(
        radii = BitwardenCornerRadii.vertical(first = first, last = last),
        pressed = pressed && interactive,
    )
    val rippleColor = if (destructive) colorScheme.error else colorScheme.primary
    val actionModifier = when {
        checked != null && onCheckedChange != null -> Modifier.hapticSwitchToggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            interactionSource = interactionSource,
            indication = ripple(color = rippleColor),
            onValueChange = onCheckedChange,
        )
        onClick != null -> Modifier.clickable(
            enabled = enabled,
            role = Role.Button,
            interactionSource = interactionSource,
            indication = ripple(color = rippleColor),
            onClick = onClick,
        )
        else -> Modifier
    }

    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val resolvedContainer = containerColor.takeOrElse { colorScheme.surfaceContainer }
    val resolvedTitleColor = if (destructive) colorScheme.error else colorScheme.onSurface
    val resolvedIconTint = iconTint.takeOrElse {
        when {
            destructive -> colorScheme.error
            checked == false -> colorScheme.onSurfaceVariant
            else -> colorScheme.primary
        }
    }
    val animatedContainer by animateColorAsState(resolvedContainer, colorSpec, label = "bwRowContainer")
    val animatedIconTint by animateColorAsState(
        targetValue = resolvedIconTint.copy(alpha = if (enabled) 1f else 0.38f),
        animationSpec = colorSpec,
        label = "bwRowIconTint",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(actionModifier),
        shape = shape,
        color = animatedContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = animatedIconTint,
                modifier = Modifier.size(22.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (destructive) FontWeight.Medium else FontWeight.Normal,
                    color = resolvedTitleColor.copy(alpha = if (enabled) 1f else 0.38f),
                )
                supporting?.takeIf { it.isNotBlank() }?.let { caption ->
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
                    )
                }
            }

            if (!trailingBadge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = trailingBadgeContainerColor.takeOrElse { colorScheme.secondaryContainer },
                    contentColor = trailingBadgeContentColor.takeOrElse { colorScheme.onSecondaryContainer },
                ) {
                    Text(
                        text = trailingBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }

            if (checked != null) {
                Switch(
                    checked = checked,
                    onCheckedChange = null,
                    enabled = enabled,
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
            } else if (onClick != null && enabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenConnectedIconButton(
    icon: ImageVector,
    contentDescription: String,
    radii: BitwardenCornerRadii,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    rippleColor: Color = MaterialTheme.colorScheme.primary,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberBitwardenInteractiveShape(
        radii = radii,
        pressed = pressed && enabled,
        pressedRadius = 14.dp,
    )
    val motion = bitwardenMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val animatedBg by animateColorAsState(
        targetValue = if (enabled) containerColor else containerColor.copy(alpha = 0.52f),
        animationSpec = colorSpec,
        label = "bwConnectedIconBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "bwConnectedIconFg",
    )

    Surface(
        modifier = modifier
            .height(48.dp)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = rippleColor),
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        shape = shape,
        color = animatedBg,
        contentColor = animatedFg,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = animatedFg,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animatedFg,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}
