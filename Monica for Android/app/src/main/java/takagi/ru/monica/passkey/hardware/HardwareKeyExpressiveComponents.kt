package takagi.ru.monica.passkey.hardware

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlin.math.roundToInt
import takagi.ru.monica.R
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable
import takagi.ru.monica.ui.screens.Setting
import takagi.ru.monica.ui.screens.settingsSearchAnchor

internal val HardwareGroupOuterRadius = 24.dp
internal val HardwareGroupInnerRadius = 6.dp
internal val HardwareGroupGap = 2.dp
internal val HardwarePressedRadius = 14.dp

private const val HardwareSpatialStiffness = 410f
private const val HardwareExpressiveStiffness = 420f
private const val HardwareExpressiveDamping = 0.78f
private const val HardwareVisibilityThreshold = 0.001f

@Composable
internal fun hardwareMotionEnabled(): Boolean = LocalExpansionAnimationsEnabled.current

/**
 * Calm Material 3 Expressive surface hierarchy (zero gradients):
 * - Light mode pairs `surfaceContainerLow` backdrop with crisp `surfaceContainerLowest` cards.
 * - Dark mode pairs `surface` backdrop with soft `surfaceContainerLow` cards so nothing feels heavy.
 */
@Composable
internal fun hardwarePageBackgroundColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) scheme.surface else scheme.surfaceContainerLow
}

@Composable
internal fun hardwareScrolledBarColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) scheme.surfaceContainerLow else scheme.surfaceContainer
}

@Composable
internal fun hardwareCardSurfaceColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) scheme.surfaceContainerLow else scheme.surfaceContainerLowest
}

@Composable
internal fun hardwareInnerTileColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        lerp(scheme.surfaceContainer, scheme.surfaceContainerHigh, 0.45f)
    } else {
        scheme.surfaceContainerLow
    }
}

@Immutable
internal data class HardwareCornerRadii(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
) {
    companion object {
        fun uniform(radius: Dp) = HardwareCornerRadii(radius, radius, radius, radius)

        fun vertical(
            first: Boolean = true,
            last: Boolean = true,
            outer: Dp = HardwareGroupOuterRadius,
            inner: Dp = HardwareGroupInnerRadius,
        ): HardwareCornerRadii {
            val top = if (first) outer else inner
            val bottom = if (last) outer else inner
            return HardwareCornerRadii(top, top, bottom, bottom)
        }

        fun horizontalConnected(
            first: Boolean = true,
            last: Boolean = true,
            outer: Dp = 22.dp,
            inner: Dp = 8.dp,
        ): HardwareCornerRadii {
            val start = if (first) outer else inner
            val end = if (last) outer else inner
            return HardwareCornerRadii(
                topStart = start,
                topEnd = end,
                bottomStart = start,
                bottomEnd = end,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberHardwareInteractiveShape(
    radii: HardwareCornerRadii,
    pressed: Boolean = false,
    pressedRadius: Dp = HardwarePressedRadius,
): RoundedCornerShape {
    val motion = hardwareMotionEnabled()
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
    val topStart by animateDpAsState(targetTopStart, spec, label = "hwTopStart")
    val topEnd by animateDpAsState(targetTopEnd, spec, label = "hwTopEnd")
    val bottomStart by animateDpAsState(targetBottomStart, spec, label = "hwBottomStart")
    val bottomEnd by animateDpAsState(targetBottomEnd, spec, label = "hwBottomEnd")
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
 * Unified dual-spring Material 3 Expressive motion clock for smooth expand/collapse cards and
 * conditional sections:
 * - [spatialProgress]: critically damped (no overshoot) for height, bounds, and header glide.
 * - [expressiveProgress]: softly cushioned M3E spring for polygon morphing and 360° toggle spin.
 */
@Stable
internal class HardwareSectionMotion(
    private val enabled: Boolean,
    private val targetExpanded: Boolean,
    private val spatialState: State<Float>,
    private val expressiveState: State<Float>,
    private val visibility: MutableTransitionState<Boolean>,
) {
    fun spatialProgress(): Float =
        if (enabled) spatialState.value.coerceIn(0f, 1f) else if (targetExpanded) 1f else 0f

    fun expressiveProgress(): Float =
        if (enabled) expressiveState.value else if (targetExpanded) 1f else 0f

    val retainsBody: Boolean
        get() = if (enabled) visibility.currentState || visibility.targetState || !visibility.isIdle else targetExpanded
}

@Composable
internal fun rememberHardwareSectionMotion(expanded: Boolean): HardwareSectionMotion {
    val enabled = hardwareMotionEnabled()
    val visibility = remember(enabled) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val transition = updateTransition(visibility, label = "hwSectionMotion")

    val spatial = transition.animateFloat(
        transitionSpec = {
            if (!enabled) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = HardwareSpatialStiffness,
                    visibilityThreshold = HardwareVisibilityThreshold,
                )
            }
        },
        label = "hwSpatialProgress",
    ) { open -> if (open) 1f else 0f }

    val expressive = transition.animateFloat(
        transitionSpec = {
            if (!enabled) {
                snap()
            } else {
                spring(
                    dampingRatio = HardwareExpressiveDamping,
                    stiffness = HardwareExpressiveStiffness,
                    visibilityThreshold = HardwareVisibilityThreshold,
                )
            }
        },
        label = "hwExpressiveProgress",
    ) { open -> if (open) 1f else 0f }

    HighRefreshDuringMotion(enabled && !visibility.isIdle, enabled = enabled)
    return remember(enabled, expanded, spatial, expressive, visibility) {
        HardwareSectionMotion(
            enabled = enabled,
            targetExpanded = expanded,
            spatialState = spatial,
            expressiveState = expressive,
            visibility = visibility,
        )
    }
}

/**
 * Single-layer measured height reveal driven by [HardwareSectionMotion].
 * Sibling cards below move in exact pixel lockstep, and collapsed sections unmount cleanly.
 */
@Composable
internal fun HardwareExpandableSection(
    motion: HardwareSectionMotion,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!motion.retainsBody) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        content = { Box(Modifier.fillMaxWidth()) { content() } },
    ) { measurables, constraints ->
        val body = measurables.single().measure(
            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
        )
        val p = motion.spatialProgress()
        val height = constraints.constrainHeight((body.height * p).roundToInt())
        layout(constraints.constrainWidth(body.width), height) {
            body.placeRelativeWithLayer(0, (-10.dp.toPx() * (1f - p)).roundToInt()) {
                val scale = 0.975f + 0.025f * p
                scaleX = scale
                scaleY = scale
                alpha = hardwareSmoothstep(0.05f, 0.75f, p)
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
        }
    }
}

/**
 * Convenience single-layer smooth reveal for boolean visibility (banners, conditional cards).
 */
@Composable
internal fun HardwareRevealBlock(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val motion = rememberHardwareSectionMotion(visible)
    HardwareExpandableSection(motion = motion, modifier = modifier, content = content)
}

/**
 * Draw-phase header glide so persistent titles scale & shift cleanly without re-measuring text.
 */
@Composable
internal fun Modifier.hardwareHeaderMotion(
    motion: HardwareSectionMotion,
    title: Boolean = false,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (rtl) -1f else 1f
    return graphicsLayer {
        val remaining = 1f - motion.spatialProgress()
        val shrink = if (title) 0.08f else 0.025f
        val scale = 1f - shrink * remaining
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
        translationX = dirSign * (if (title) 2.5.dp else 1.5.dp).toPx() * remaining
        translationY = (if (title) 3.dp else 2.dp).toPx() * remaining
    }
}

/**
 * Staggered draw-phase entrance for expanded inspector blocks and action rows.
 */
@Composable
internal fun Modifier.hardwareCascadeEntrance(
    motion: HardwareSectionMotion,
    stage: Int = 0,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return graphicsLayer {
        val p = motion.spatialProgress()
        val start = (0.06f + stage * 0.08f).coerceAtMost(0.40f)
        val end = (0.72f + stage * 0.10f).coerceAtMost(0.98f)
        val eased = hardwareSmoothstep(start, end, p)
        alpha = eased
        val scale = 0.96f + 0.04f * eased
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
        translationY = -8.dp.toPx() * (1f - eased)
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class HardwareMorphOutlineShape(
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HardwareExpressiveSpinner(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val motion = hardwareMotionEnabled()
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HardwareMorphingMedallion(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    fromPolygon: RoundedPolygon = MaterialShapes.Circle,
    toPolygon: RoundedPolygon = MaterialShapes.Clover4Leaf,
    progress: () -> Float = { 0f },
    busy: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 21.dp,
) {
    val motion = hardwareMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedContainer by animateColorAsState(containerColor, colorSpec, label = "hwMedallionBg")
    val animatedContent by animateColorAsState(contentColor, colorSpec, label = "hwMedallionFg")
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
                val scale = hardwareLerpFloat(0.94f, 1f, clamped)
                scaleX = scale
                scaleY = scale
                rotationZ = 14f * raw * dirSign
                shape = if (morph != null) HardwareMorphOutlineShape(morph, clamped) else staticShape
                clip = true
            }
            .background(animatedContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            HardwareExpressiveSpinner(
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

/**
 * Persistent M3E expand/collapse toggle with 48dp accessible hit target, 360° cushioned spin,
 * rounded-square-to-circle container morph, and continuous single-path chevron morph.
 */
@Composable
internal fun HardwareExpandToggleButton(
    expanded: Boolean,
    motion: HardwareSectionMotion,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(if (expanded) R.string.collapse else R.string.expand)
    val restContainer = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
    val expandedContainer = MaterialTheme.colorScheme.secondaryContainer
    val collapsedTint = MaterialTheme.colorScheme.onSurfaceVariant
    val expandedTint = MaterialTheme.colorScheme.onSecondaryContainer
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val chevron = remember { Path() }

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                interactionSource = null,
                indication = ripple(bounded = true, color = MaterialTheme.colorScheme.primary),
                onClickLabel = description,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(34.dp)
                .graphicsLayer {
                    val spatial = motion.spatialProgress()
                    val spin = motion.expressiveProgress()
                    rotationZ = 360f * spin * dirSign
                    val scale = hardwareLerpFloat(1f, 30f / 34f, spatial)
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            val spatial = motion.spatialProgress()
            val spin = motion.expressiveProgress().coerceIn(0f, 1f)

            val containerBlend = hardwareSmoothstep(0.04f, 0.72f, spatial)
            val cornerFraction = hardwareLerpFloat(0.34f, 0.50f, spatial)
            val radius = size.minDimension * cornerFraction
            drawRoundRect(
                color = lerp(restContainer, expandedContainer, containerBlend),
                cornerRadius = CornerRadius(radius, radius),
            )

            val morph = hardwareSmoothstep(0.16f, 0.84f, spin)
            val halfWidth = hardwareLerpFloat(5.4f, 4.9f, spatial).dp.toPx()
            val bend = halfWidth * 0.52f * (1f - 2f * morph)
            chevron.reset()
            chevron.moveTo(center.x - halfWidth, center.y - bend)
            chevron.lineTo(center.x, center.y + bend)
            chevron.lineTo(center.x + halfWidth, center.y - bend)
            drawPath(
                path = chevron,
                color = lerp(collapsedTint, expandedTint, spatial),
                style = Stroke(
                    width = hardwareLerpFloat(2.0f, 1.9f, spatial).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HardwareTonalIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = hardwareCardSurfaceColor(),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    restingRadius: Dp = 20.dp,
    pressedRadius: Dp = 12.dp,
    visualSize: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = hardwareMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val shape = rememberHardwareInteractiveShape(
        radii = HardwareCornerRadii.uniform(restingRadius),
        pressed = pressed && enabled,
        pressedRadius = pressedRadius,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "hwIconActionScale",
    )
    val animatedContainer by animateColorAsState(
        targetValue = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = colorSpec,
        label = "hwIconActionContainer",
    )
    val animatedContent by animateColorAsState(
        targetValue = if (enabled) contentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "hwIconActionContent",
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HardwareSectionLabel(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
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
                    shape = if (singleChar) MaterialShapes.Cookie6Sided.toShape() else RoundedCornerShape(50),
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
 * Grouped Material 3 Expressive setting row bound to [Setting] for automatic search indexing,
 * spring corner morphing, responsive tonal badge, and graceful stacking at large font scales.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HardwareSettingRow(
    setting: Setting,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String = setting.summary(),
    first: Boolean = true,
    last: Boolean = true,
    enabled: Boolean = true,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val title = setting.title()
    val colorScheme = MaterialTheme.colorScheme
    val motion = hardwareMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val interactive = enabled && ((checked != null && onCheckedChange != null) || onClick != null)

    val shape = rememberHardwareInteractiveShape(
        radii = HardwareCornerRadii.vertical(first = first, last = last),
        pressed = pressed && interactive,
    )
    val actionModifier = when {
        checked != null && onCheckedChange != null -> Modifier.hapticSwitchToggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            interactionSource = interactionSource,
            indication = ripple(color = colorScheme.primary),
            onValueChange = onCheckedChange,
        )
        onClick != null -> Modifier.clickable(
            enabled = enabled,
            role = Role.Button,
            interactionSource = interactionSource,
            indication = ripple(color = colorScheme.primary),
            onClick = onClick,
        )
        else -> Modifier
    }

    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val iconBadgeBg = when (checked) {
        true -> colorScheme.primaryContainer.copy(alpha = if (enabled) 0.90f else 0.38f)
        false -> colorScheme.surfaceContainerHighest.copy(alpha = if (enabled) 0.65f else 0.28f)
        null -> colorScheme.secondaryContainer.copy(alpha = if (enabled) 0.68f else 0.28f)
    }
    val iconTint = when (checked) {
        true -> colorScheme.onPrimaryContainer
        false -> colorScheme.onSurfaceVariant
        null -> colorScheme.onSecondaryContainer
    }
    val animatedIconBadgeBg by animateColorAsState(iconBadgeBg, colorSpec, label = "hwSettingBadgeBg")
    val animatedIconTint by animateColorAsState(
        targetValue = iconTint.copy(alpha = if (enabled) 1f else 0.38f),
        animationSpec = colorSpec,
        label = "hwSettingIconTint",
    )
    val badgeShape = if (checked == true) MaterialShapes.Cookie6Sided.toShape() else RoundedCornerShape(12.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .settingsSearchAnchor(title)
            .clip(shape)
            .then(actionModifier),
        shape = shape,
        color = hardwareCardSurfaceColor(),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.18f)),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            val stackSwitch = checked != null &&
                (LocalDensity.current.fontScale > 1.35f || maxWidth < 260.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = badgeShape,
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
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
                        )
                    }
                    if (stackSwitch) {
                        Switch(
                            checked = checked == true,
                            onCheckedChange = null,
                            enabled = enabled,
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(top = 6.dp),
                            thumbContent = if (checked == true) {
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

                if (!stackSwitch) {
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
    }
}

/**
 * Connected Material 3 Expressive labeled capsule button with spring corner morphing on press,
 * busy [HardwareExpressiveSpinner], and full multi-line support for large accessibility font scales.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HardwareConnectedActionButton(
    label: String,
    icon: ImageVector,
    radii: HardwareCornerRadii,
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
    val motion = hardwareMotionEnabled()
    val shape = rememberHardwareInteractiveShape(
        radii = radii,
        pressed = pressed && enabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "hwConnectedActionScale",
    )
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedBg by animateColorAsState(
        targetValue = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
        animationSpec = colorSpec,
        label = "hwConnectedActionBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = if (enabled) contentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "hwConnectedActionFg",
    )

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = rippleColor),
                onClick = onClick,
            ),
        shape = shape,
        color = animatedBg,
        contentColor = animatedFg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                HardwareExpressiveSpinner(
                    color = animatedFg,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animatedFg,
                    modifier = Modifier.size(18.dp),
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
 * Compact tonal pill badge for transport, PIN state, and key capabilities.
 */
@Composable
internal fun HardwareStatusChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    busy: Boolean = false,
) {
    val padded = containerColor != Color.Transparent
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (padded) 9.dp else 4.dp,
                vertical = 4.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (busy) {
                HardwareExpressiveSpinner(
                    color = contentColor,
                    modifier = Modifier.size(14.dp),
                )
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/**
 * Inset interactive row inside cards (matches Bitwarden's lifted inner menu rows).
 */
@Composable
internal fun HardwareInnerActionRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    first: Boolean = true,
    last: Boolean = true,
    enabled: Boolean = true,
    accentIcon: Boolean = false,
    showChevron: Boolean = true,
    iconTint: Color = Color.Unspecified,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberHardwareInteractiveShape(
        radii = HardwareCornerRadii.vertical(first = first, last = last, outer = 18.dp, inner = 6.dp),
        pressed = pressed && enabled,
        pressedRadius = 12.dp,
    )

    val resolvedIconTint = iconTint.takeOrElse {
        when {
            !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            accentIcon -> colorScheme.primary
            else -> colorScheme.onSecondaryContainer
        }
    }
    val iconBg = if (accentIcon) {
        colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        colorScheme.secondaryContainer.copy(alpha = 0.55f)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.primary),
                onClick = onClick,
            ),
        shape = shape,
        color = hardwareInnerTileColor(),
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
                        tint = resolvedIconTint,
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
                    color = colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                )
                if (!supporting.isNullOrBlank()) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (showChevron && enabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.70f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

internal fun hardwareLerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun hardwareSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
