package design.monica.details.motion

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ExpansionSpatialStiffness = 410f
private const val ExpansionExpressiveStiffness = 420f
private const val ExpansionExpressiveDamping = 0.78f
private const val ExpansionVisibilityThreshold = 0.001f

internal val MotionPanelShape = RoundedCornerShape(24.dp)
internal val MotionFieldShape = RoundedCornerShape(16.dp)

@Composable
internal fun motionPageBackgroundColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        scheme.surface
    } else {
        scheme.surfaceContainerLow
    }
}

@Composable
internal fun motionScrolledBarColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        scheme.surfaceContainerLow
    } else {
        scheme.surfaceContainer
    }
}

@Composable
internal fun motionCardSurfaceColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        scheme.surfaceContainerLow
    } else {
        scheme.surfaceContainerLowest
    }
}

@Composable
internal fun motionInnerTileColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        lerp(scheme.surfaceContainer, scheme.surfaceContainerHigh, 0.45f)
    } else {
        scheme.surfaceContainerLow
    }
}

@Composable
internal fun motionTintedCardSurfaceColor(
    emphasized: Boolean = false,
    expanded: Boolean = false,
): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val base = motionCardSurfaceColor()
    return when {
        emphasized -> lerp(
            base,
            scheme.primaryContainer,
            if (dark) {
                if (expanded) 0.26f else 0.18f
            } else {
                if (expanded) 0.24f else 0.16f
            },
        )
        expanded -> if (dark) {
            lerp(scheme.surfaceContainerLow, scheme.surfaceContainer, 0.85f)
        } else {
            lerp(base, scheme.primaryContainer, 0.08f)
        }
        else -> base
    }
}

@Immutable
internal data class MotionCornerRadii(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
) {
    companion object {
        fun uniform(radius: Dp) = MotionCornerRadii(radius, radius, radius, radius)

        fun vertical(
            first: Boolean = true,
            last: Boolean = true,
            outer: Dp = 24.dp,
            inner: Dp = 6.dp,
        ): MotionCornerRadii {
            val top = if (first) outer else inner
            val bottom = if (last) outer else inner
            return MotionCornerRadii(top, top, bottom, bottom)
        }

        fun horizontalConnected(
            first: Boolean = true,
            last: Boolean = true,
            outer: Dp = 24.dp,
            inner: Dp = 8.dp,
        ): MotionCornerRadii {
            val start = if (first) outer else inner
            val end = if (last) outer else inner
            return MotionCornerRadii(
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
internal fun rememberMotionInteractiveShape(
    radii: MotionCornerRadii,
    pressed: Boolean,
    motionEnabled: Boolean,
    pressedRadius: Dp = 14.dp,
): RoundedCornerShape {
    val targetTopStart = if (pressed) pressedRadius else radii.topStart
    val targetTopEnd = if (pressed) pressedRadius else radii.topEnd
    val targetBottomStart = if (pressed) pressedRadius else radii.bottomStart
    val targetBottomEnd = if (pressed) pressedRadius else radii.bottomEnd

    if (!motionEnabled) {
        return RoundedCornerShape(
            topStart = targetTopStart,
            topEnd = targetTopEnd,
            bottomEnd = targetBottomEnd,
            bottomStart = targetBottomStart,
        )
    }

    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val topStart by animateDpAsState(targetTopStart, spec, label = "motionTopStart")
    val topEnd by animateDpAsState(targetTopEnd, spec, label = "motionTopEnd")
    val bottomStart by animateDpAsState(targetBottomStart, spec, label = "motionBottomStart")
    val bottomEnd by animateDpAsState(targetBottomEnd, spec, label = "motionBottomEnd")

    return RoundedCornerShape(
        topStart = topStart.coerceAtLeast(0.dp),
        topEnd = topEnd.coerceAtLeast(0.dp),
        bottomEnd = bottomEnd.coerceAtLeast(0.dp),
        bottomStart = bottomStart.coerceAtLeast(0.dp),
    )
}

@Composable
internal fun MotionCard(
    modifier: Modifier = Modifier,
    shape: Shape = MotionPanelShape,
    colors: CardColors = CardDefaults.cardColors(containerColor = motionCardSurfaceColor()),
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = modifier, shape = shape, colors = colors, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MotionTopAppBar(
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
                content = title,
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
            containerColor = motionPageBackgroundColor(),
            scrolledContainerColor = motionScrolledBarColor(),
        ),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MotionTonalIconButton(
    icon: ImageVector,
    contentDescription: String,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = motionCardSurfaceColor(),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    visualSize: Dp = 42.dp,
    iconSize: Dp = 20.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberMotionInteractiveShape(
        radii = MotionCornerRadii.uniform(visualSize / 2),
        pressed = pressed,
        motionEnabled = motionEnabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "motionTonalIconScale",
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .clickable(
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
                },
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
        ) {
            Box(
                modifier = Modifier
                    .size(visualSize)
                    .indication(
                        interactionSource = interactionSource,
                        indication = ripple(color = MaterialTheme.colorScheme.primary),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MotionExpressiveFab(
    icon: ImageVector,
    contentDescription: String,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberMotionInteractiveShape(
        radii = MotionCornerRadii.uniform(18.dp),
        pressed = pressed,
        motionEnabled = motionEnabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "motionFabScale",
    )

    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = shape,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        interactionSource = interactionSource,
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 3.dp,
            pressedElevation = 6.dp,
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(26.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MotionConnectedActionButton(
    label: String,
    icon: ImageVector?,
    radii: MotionCornerRadii,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = 48.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    rippleColor: Color = MaterialTheme.colorScheme.primary,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberMotionInteractiveShape(
        radii = radii,
        pressed = pressed && enabled,
        motionEnabled = motionEnabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "motionConnectedActionScale",
    )
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedBg by animateColorAsState(
        targetValue = if (enabled) containerColor else containerColor.copy(alpha = 0.45f),
        animationSpec = colorSpec,
        label = "motionConnectedActionBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "motionConnectedActionFg",
    )

    Surface(
        modifier = modifier
            .heightIn(min = minHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                contentDescription = label
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = rippleColor),
                onClickLabel = label,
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
            if (icon != null) {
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
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MotionSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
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
    }
}

@Composable
internal fun MotionIconBadge(
    icon: ImageVector,
    tint: Color,
    containerColor: Color,
    expressiveShape: Shape = RoundedCornerShape(14.dp),
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
) {
    Surface(
        shape = expressiveShape,
        color = containerColor,
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class MotionPolygonMorphShape(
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
internal fun MotionStateMorphBadge(
    icon: ImageVector,
    targetPolygon: RoundedPolygon,
    containerColor: Color,
    contentColor: Color,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    iconSize: Dp = 20.dp,
) {
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedBg by animateColorAsState(containerColor, colorSpec, label = "motionBadgeBg")
    val animatedFg by animateColorAsState(contentColor, colorSpec, label = "motionBadgeFg")
    var previousPolygon by remember { mutableStateOf(targetPolygon) }
    var activePolygon by remember { mutableStateOf(targetPolygon) }
    val progress = remember { Animatable(1f) }
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    LaunchedEffect(targetPolygon, motionEnabled) {
        if (targetPolygon !== activePolygon) {
            previousPolygon = activePolygon
            activePolygon = targetPolygon
            if (motionEnabled) {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = ExpansionExpressiveDamping,
                        stiffness = ExpansionExpressiveStiffness,
                    ),
                )
            } else {
                progress.snapTo(1f)
            }
        }
    }

    val morph = remember(previousPolygon, activePolygon) {
        if (previousPolygon === activePolygon) null else Morph(previousPolygon, activePolygon)
    }
    val staticShape = activePolygon.toShape()

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val p = progress.value
                val clamped = p.coerceIn(0f, 1f)
                rotationZ = if (morph != null) 18f * (1f - p) * dirSign else 0f
                val pulse = 1f + 0.05f * (1f - abs(2f * clamped - 1f))
                scaleX = if (morph != null) pulse else 1f
                scaleY = if (morph != null) pulse else 1f
                shape = if (morph != null && clamped < 0.999f) {
                    MotionPolygonMorphShape(morph, clamped)
                } else {
                    staticShape
                }
                clip = true
            }
            .background(animatedBg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = animatedFg,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Stable
internal class MotionExpansionClock(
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
internal fun rememberMotionExpansionClock(
    expanded: Boolean,
    motionEnabled: Boolean,
): MotionExpansionClock {
    val visibility = remember(motionEnabled) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val transition = updateTransition(visibility, label = "motionSectionExpand")

    val spatial = transition.animateFloat(
        transitionSpec = {
            if (!motionEnabled) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = ExpansionSpatialStiffness,
                    visibilityThreshold = ExpansionVisibilityThreshold,
                )
            }
        },
        label = "motionSectionSpatial",
    ) { open -> if (open) 1f else 0f }

    val expressive = transition.animateFloat(
        transitionSpec = {
            if (!motionEnabled) {
                snap()
            } else {
                spring(
                    dampingRatio = ExpansionExpressiveDamping,
                    stiffness = ExpansionExpressiveStiffness,
                    visibilityThreshold = ExpansionVisibilityThreshold,
                )
            }
        },
        label = "motionSectionExpressive",
    ) { open -> if (open) 1f else 0f }

    return remember(motionEnabled, expanded, spatial, expressive, visibility) {
        MotionExpansionClock(
            enabled = motionEnabled,
            targetExpanded = expanded,
            spatialState = spatial,
            expressiveState = expressive,
            visibility = visibility,
        )
    }
}

@Composable
internal fun MotionSingleLayerExpandableBody(
    clock: MotionExpansionClock,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!clock.retainsBody) return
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
        val p = clock.spatialProgress()
        val height = constraints.constrainHeight((body.height * p).roundToInt())
        layout(constraints.constrainWidth(body.width), height) {
            body.placeRelativeWithLayer(0, (-12.dp.toPx() * (1f - p)).roundToInt()) {
                val scale = 0.97f + 0.03f * p
                scaleX = scale
                scaleY = scale
                alpha = motionSmoothstep(0.02f, 0.65f, p)
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
        }
    }
}

@Composable
internal fun MotionAnimatedReveal(
    visible: Boolean,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val clock = rememberMotionExpansionClock(expanded = visible, motionEnabled = motionEnabled)
    MotionSingleLayerExpandableBody(clock = clock, modifier = modifier, content = content)
}

@Composable
internal fun MotionTogglePill(
    clock: MotionExpansionClock,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val restContainer = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
    val expandedContainer = MaterialTheme.colorScheme.secondaryContainer
    val collapsedTint = MaterialTheme.colorScheme.onSurfaceVariant
    val expandedTint = MaterialTheme.colorScheme.onSecondaryContainer
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val chevron = remember { Path() }

    Box(
        modifier = modifier
            .size(36.dp)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    val spatial = clock.spatialProgress()
                    val spin = clock.expressiveProgress()
                    rotationZ = 360f * spin * dirSign
                    val scale = motionLerp(1f, 32f / 36f, spatial)
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            val spatial = clock.spatialProgress()
            val spin = clock.expressiveProgress().coerceIn(0f, 1f)
            val containerBlend = motionSmoothstep(0.04f, 0.72f, spatial)
            val cornerFraction = motionLerp(0.34f, 0.50f, spatial)
            val radius = size.minDimension * cornerFraction
            drawRoundRect(
                color = lerp(restContainer, expandedContainer, containerBlend),
                cornerRadius = CornerRadius(radius, radius),
            )

            val morph = motionSmoothstep(0.16f, 0.84f, spin)
            val halfWidth = motionLerp(5.6f, 5.1f, spatial).dp.toPx()
            val bend = halfWidth * 0.52f * (1f - 2f * morph)
            chevron.reset()
            chevron.moveTo(center.x - halfWidth, center.y - bend)
            chevron.lineTo(center.x, center.y + bend)
            chevron.lineTo(center.x + halfWidth, center.y - bend)
            drawPath(
                path = chevron,
                color = lerp(collapsedTint, expandedTint, spatial),
                style = Stroke(
                    width = motionLerp(2.05f, 1.95f, spatial).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MotionSwitchRow(
    title: String,
    supporting: String,
    icon: ImageVector,
    checked: Boolean,
    motionEnabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberMotionInteractiveShape(
        radii = MotionCornerRadii.vertical(first = true, last = true),
        pressed = pressed,
        motionEnabled = motionEnabled,
    )
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val resolvedContainer = containerColor.takeOrElse { motionCardSurfaceColor() }
    val animatedIconBg by animateColorAsState(
        targetValue = if (checked) colors.primaryContainer.copy(alpha = 0.88f) else colors.surfaceContainerHighest.copy(alpha = 0.58f),
        animationSpec = colorSpec,
        label = "motionSwitchIconBg",
    )
    val animatedIconTint by animateColorAsState(
        targetValue = if (checked) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "motionSwitchIconFg",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .toggleable(
                value = checked,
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
            MotionStateMorphBadge(
                icon = icon,
                targetPolygon = if (checked) MaterialShapes.Cookie6Sided else MaterialShapes.Circle,
                containerColor = animatedIconBg,
                contentColor = animatedIconTint,
                motionEnabled = motionEnabled,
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
                    color = colors.onSurface,
                )
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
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

/**
 * Borderless tonal-surface text field matching Monica's `LocalFilledEntryForm = true` style.
 * Never persists text via `rememberSaveable` so credentials stay strictly ephemeral in memory.
 */
@Composable
internal fun MotionFilledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    readOnly: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        readOnly = readOnly,
        singleLine = true,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null) } },
        trailingIcon = trailingIcon,
        supportingText = supportingText?.let { { Text(it) } },
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        shape = MotionFieldShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            errorContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
    )
}
