package takagi.ru.monica.bitwarden.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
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
    // MainActivity disables shared-element transitions separately from local UI motion.
    // Only this local preference represents the user's reduced-motion setting.
    LocalExpansionAnimationsEnabled.current

/**
 * Page-level Material 3 Expressive backdrop color:
 * - Light mode uses `surfaceContainerLow` so elevated `surfaceContainerLowest` cards look crisp
 *   and luminous rather than dingy gray patches on stark white.
 * - Dark mode uses `surface` so `surfaceContainerLow` cards float calmly without heavy contrast.
 */
@Composable
internal fun bitwardenPageBackgroundColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        scheme.surface
    } else {
        scheme.surfaceContainerLow
    }
}

/**
 * Scrolled top bar tint paired with [bitwardenPageBackgroundColor].
 */
@Composable
internal fun bitwardenScrolledBarColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        scheme.surfaceContainerLow
    } else {
        scheme.surfaceContainer
    }
}

/**
 * Primary card & setting-group surface paired with [bitwardenPageBackgroundColor]:
 * pure `surfaceContainerLowest` in light mode, calm `surfaceContainerLow` in dark mode.
 */
@Composable
internal fun bitwardenCardSurfaceColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        scheme.surfaceContainerLow
    } else {
        scheme.surfaceContainerLowest
    }
}

/**
 * Default resting surface for standalone setting rows on `surface`-backed sub-screens.
 */
@Composable
internal fun bitwardenRestingSurfaceColor(): Color = MaterialTheme.colorScheme.surfaceContainerLow

/**
 * Harmonious inner tile surface inside an expanded [VaultCard]:
 * softly inset `surfaceContainerLow` against the bright `surfaceContainerLowest` card in light mode,
 * and gently lifted `surfaceContainer` / `surfaceContainerHigh` above `surfaceContainerLow` in dark mode.
 */
@Composable
internal fun bitwardenInnerTileColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        lerp(scheme.surfaceContainer, scheme.surfaceContainerHigh, 0.45f)
    } else {
        scheme.surfaceContainerLow
    }
}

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

        fun horizontalConnected(
            first: Boolean = true,
            last: Boolean = true,
            outer: Dp = 24.dp,
            inner: Dp = 8.dp,
        ): BitwardenCornerRadii {
            val start = if (first) outer else inner
            val end = if (last) outer else inner
            return BitwardenCornerRadii(
                topStart = start,
                topEnd = end,
                bottomStart = start,
                bottomEnd = end,
            )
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
            bottomEnd != targetBottomEnd,
        enabled = motion,
    )

    return RoundedCornerShape(
        topStart = topStart.coerceAtLeast(0.dp),
        topEnd = topEnd.coerceAtLeast(0.dp),
        bottomEnd = bottomEnd.coerceAtLeast(0.dp),
        bottomStart = bottomStart.coerceAtLeast(0.dp),
    )
}

/**
 * Official Material 3 Expressive morphing polygon outline centered and fitted to host bounds.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class BitwardenMorphOutlineShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/**
 * Official Material 3 Expressive loading indicator that falls back to a static polygon under
 * reduced motion so accessibility preferences are respected and test clocks settle cleanly.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenExpressiveSpinner(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val motion = bitwardenMotionEnabled()
    val cleanModifier = modifier.clearAndSetSemantics {}
    if (motion) {
        LoadingIndicator(
            modifier = cleanModifier,
            color = color,
        )
    } else {
        LoadingIndicator(
            progress = { 0f },
            modifier = cleanModifier,
            color = color,
            polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons,
        )
    }
}

/**
 * Geometric Material 3 Expressive icon medallion driven by [MaterialShapes] and [Morph].
 *
 * Reads [progress] inside `graphicsLayer` so polygon morphing, gentle scale bloom, and subtle
 * rotation run during card expansion without triggering per-frame recomposition.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenMorphingMedallion(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    fromPolygon: RoundedPolygon = MaterialShapes.Circle,
    toPolygon: RoundedPolygon = MaterialShapes.Cookie7Sided,
    progress: () -> Float = { 0f },
    busy: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 21.dp,
) {
    val motion = bitwardenMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedContainer by animateColorAsState(containerColor, colorSpec, label = "bwMedallionBg")
    val animatedContent by animateColorAsState(contentColor, colorSpec, label = "bwMedallionFg")
    val morph = remember(fromPolygon, toPolygon) {
        if (fromPolygon === toPolygon) null else Morph(fromPolygon, toPolygon)
    }
    val staticShape = fromPolygon.toShape()
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val raw = progress()
                val clamped = raw.coerceIn(0f, 1f)
                val scale = vaultLerpFloat(0.92f, 1f, clamped)
                scaleX = scale
                scaleY = scale
                rotationZ = 16f * raw * dirSign
                shape = if (morph != null) BitwardenMorphOutlineShape(morph, clamped) else staticShape
                clip = true
            }
            .background(animatedContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            BitwardenExpressiveSpinner(
                color = animatedContent,
                modifier = Modifier.size(iconSize + 5.dp),
            )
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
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
            .padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 2.dp),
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

/**
 * Light, expressive M3E grouped setting row with a responsive tonal icon badge, spring-animated
 * corner radii on press, and full multi-line wrapping at large accessibility font scales.
 */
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
    outlined: Boolean = false,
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
    val defaultResting = bitwardenRestingSurfaceColor()
    val resolvedContainer = containerColor.takeOrElse { defaultResting }
    val resolvedTitleColor = if (destructive) colorScheme.error else colorScheme.onSurface
    val resolvedIconTint = iconTint.takeOrElse {
        when {
            destructive -> colorScheme.onErrorContainer
            checked == true -> colorScheme.onPrimaryContainer
            checked == false -> colorScheme.onSurfaceVariant
            else -> colorScheme.primary
        }
    }
    val resolvedIconBadgeBg = when {
        destructive -> colorScheme.errorContainer.copy(alpha = if (enabled) 0.72f else 0.32f)
        checked == true -> colorScheme.primaryContainer.copy(alpha = if (enabled) 0.85f else 0.38f)
        checked == false -> colorScheme.surfaceContainerHighest.copy(alpha = if (enabled) 0.55f else 0.28f)
        else -> colorScheme.secondaryContainer.copy(alpha = if (enabled) 0.58f else 0.28f)
    }

    val animatedContainer by animateColorAsState(resolvedContainer, colorSpec, label = "bwRowContainer")
    val animatedIconBadgeBg by animateColorAsState(resolvedIconBadgeBg, colorSpec, label = "bwRowIconBadgeBg")
    val animatedIconTint by animateColorAsState(
        targetValue = resolvedIconTint.copy(alpha = if (enabled) 1f else 0.38f),
        animationSpec = colorSpec,
        label = "bwRowIconTint",
    )
    val iconBadgeShape = if (checked == true) {
        MaterialShapes.Cookie6Sided.toShape()
    } else {
        RoundedCornerShape(12.dp)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(actionModifier),
        shape = shape,
        color = animatedContainer,
        border = if (outlined) {
            BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f))
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = iconBadgeShape,
                color = animatedIconBadgeBg,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = animatedIconTint,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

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

/**
 * Connected Material 3 Expressive labeled capsule button used for primary vault state actions
 * (Unlock, Sync, Lock) so the action bar fills card width with zero awkward empty gaps.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenConnectedActionButton(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    radii: BitwardenCornerRadii,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    rippleColor: Color = MaterialTheme.colorScheme.primary,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = bitwardenMotionEnabled()
    val shape = rememberBitwardenInteractiveShape(
        radii = radii,
        pressed = pressed && enabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "bwConnectedActionScale",
    )
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val animatedBg by animateColorAsState(
        targetValue = if (enabled) containerColor else containerColor.copy(alpha = 0.50f),
        animationSpec = colorSpec,
        label = "bwConnectedActionBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "bwConnectedActionFg",
    )

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                BitwardenExpressiveSpinner(
                    color = animatedFg,
                    modifier = Modifier.size(19.dp),
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animatedFg,
                    modifier = Modifier.size(19.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = animatedFg,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Connected Material 3 Expressive icon button with spring-animated corner morphing on press,
 * official [TooltipBox] long-press label discovery, and [BitwardenExpressiveSpinner] busy state.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val motion = bitwardenMotionEnabled()
    val shape = rememberBitwardenInteractiveShape(
        radii = radii,
        pressed = pressed && enabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "bwConnectedIconScale",
    )
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val animatedBg by animateColorAsState(
        targetValue = if (enabled) containerColor else containerColor.copy(alpha = 0.50f),
        animationSpec = colorSpec,
        label = "bwConnectedIconBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "bwConnectedIconFg",
    )

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            TooltipAnchorPosition.Above,
        ),
        tooltip = {
            PlainTooltip {
                Text(contentDescription)
            }
        },
        state = rememberTooltipState(),
        enableUserInput = enabled,
    ) {
        Surface(
            modifier = modifier
                .heightIn(min = 48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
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
                    BitwardenExpressiveSpinner(
                        color = animatedFg,
                        modifier = Modifier.size(22.dp),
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
}
