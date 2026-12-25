package takagi.ru.monica.ui.screens

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.*
import androidx.compose.material3.toPath
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.ui.LocalHapticFeedbackEnabled
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.MonicaSliderTrackThickness
import takagi.ru.monica.ui.components.MonicaSliderWheelDiameter
import takagi.ru.monica.ui.components.MonicaSliderWheelPathCache
import takagi.ru.monica.ui.components.SliderTickGate
import takagi.ru.monica.ui.components.drawMonicaSliderWheel
import takagi.ru.monica.ui.components.monicaSliderWheelRotation
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

private const val TIGA_PALETTE_DURATION_MS = 360
private const val TIGA_TWINKLE_CYCLE_MS = 4200
private const val TIGA_DRAG_HYSTERESIS = 0.025f
private const val TIGA_SETTLE_DAMPING = 0.92f
private const val TIGA_SETTLE_STIFFNESS = 460f
private const val TIGA_SETTLE_THRESHOLD = 0.001f

@Immutable
private data class TigaCardPalette(
    val accentStart: Color,
    val accentEnd: Color,
    val inkColor: Color,
    val badgeContainer: Color,
    val cardGradientStart: Color,
    val cardGradientEnd: Color,
    val cardGlow: Color,
    val pillSelectedBg: Color,
    val pillSelectedFg: Color,
)

private fun tigaContrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}

private fun tigaReadableInk(candidate: Color, against: Color, dark: Boolean): Color {
    if (tigaContrastRatio(candidate, against) >= 4.5f) return candidate
    val pole = if (dark) Color(0xFFFFFBFF) else Color(0xFF141218)
    var adjusted = candidate
    for (step in 1..10) {
        adjusted = lerp(candidate, pole, step * 0.08f)
        if (tigaContrastRatio(adjusted, against) >= 4.5f) return adjusted
    }
    return pole
}

private fun tigaPaletteFor(mode: MdbxTigaMode, dark: Boolean): TigaCardPalette {
    val tintBase = if (dark) Color(0xFF141218) else Color(0xFFFFFBFF)
    val accentStart = when (mode) {
        MdbxTigaMode.GLITTER -> error("Unsupported Android mode")
        MdbxTigaMode.SKY -> if (dark) Color(0xFFBE9AFF) else Color(0xFF7140C5)
        MdbxTigaMode.MULTI -> if (dark) Color(0xFFBE9AFF) else Color(0xFF7140C5)
        MdbxTigaMode.POWER -> if (dark) Color(0xFFFF8690) else Color(0xFFAD2343)
    }
    val accentEnd = when (mode) {
        MdbxTigaMode.GLITTER -> error("Unsupported Android mode")
        MdbxTigaMode.SKY -> if (dark) Color(0xFFBE9AFF) else Color(0xFF7140C5)
        MdbxTigaMode.MULTI -> Color(0xFFF25372)
        MdbxTigaMode.POWER -> Color(0xFFFF687D)
    }
    val cardTintStart = when (mode) {
        MdbxTigaMode.GLITTER -> error("Unsupported Android mode")
        MdbxTigaMode.SKY -> if (dark) 0.14f else 0.09f
        MdbxTigaMode.MULTI -> if (dark) 0.14f else 0.09f
        MdbxTigaMode.POWER -> if (dark) 0.17f else 0.11f
    }
    val cardTintEnd = when (mode) {
        MdbxTigaMode.GLITTER -> error("Unsupported Android mode")
        MdbxTigaMode.SKY -> if (dark) 0.14f else 0.09f
        MdbxTigaMode.MULTI -> if (dark) 0.16f else 0.11f
        MdbxTigaMode.POWER -> if (dark) 0.19f else 0.12f
    }
    val cardStart = lerp(tintBase, accentStart, cardTintStart)
    val cardEnd = lerp(tintBase, accentEnd, cardTintEnd)
    val ink = tigaReadableInk(accentStart, cardStart, dark)
    val pillBg = accentStart
    val pillFg = if (tigaContrastRatio(tintBase, pillBg) >= 4.5f) {
        tintBase
    } else {
        if (pillBg.luminance() > 0.4f) Color(0xFF141218) else Color(0xFFFFFBFF)
    }
    return TigaCardPalette(
        accentStart = accentStart,
        accentEnd = accentEnd,
        inkColor = ink,
        badgeContainer = accentStart.copy(alpha = if (dark) 0.22f else 0.14f),
        cardGradientStart = cardStart,
        cardGradientEnd = cardEnd,
        cardGlow = accentEnd.copy(alpha = if (dark) 0.18f else 0.12f),
        pillSelectedBg = pillBg,
        pillSelectedFg = pillFg,
    )
}

private fun tigaPaletteFrame(from: TigaCardPalette, to: TigaCardPalette, fraction: Float): TigaCardPalette {
    val f = fraction.coerceIn(0f, 1f)
    if (f <= 0f) return from
    if (f >= 1f) return to
    return TigaCardPalette(
        accentStart = lerp(from.accentStart, to.accentStart, f),
        accentEnd = lerp(from.accentEnd, to.accentEnd, f),
        inkColor = lerp(from.inkColor, to.inkColor, f),
        badgeContainer = lerp(from.badgeContainer, to.badgeContainer, f),
        cardGradientStart = lerp(from.cardGradientStart, to.cardGradientStart, f),
        cardGradientEnd = lerp(from.cardGradientEnd, to.cardGradientEnd, f),
        cardGlow = lerp(from.cardGlow, to.cardGlow, f),
        pillSelectedBg = lerp(from.pillSelectedBg, to.pillSelectedBg, f),
        pillSelectedFg = lerp(from.pillSelectedFg, to.pillSelectedFg, f),
    )
}

@Stable
private class AnimatedTigaPaletteState(
    initial: TigaCardPalette,
) {
    var from by mutableStateOf(initial)
    var to by mutableStateOf(initial)
    val progress = Animatable(1f)

    val current: TigaCardPalette
        get() = tigaPaletteFrame(from, to, progress.value)

    val isTransitioning: Boolean
        get() = progress.isRunning || progress.value < 0.999f
}

@Composable
private fun rememberAnimatedTigaPalette(
    target: TigaCardPalette,
    motionEnabled: Boolean,
): AnimatedTigaPaletteState {
    val state = remember { AnimatedTigaPaletteState(target) }
    LaunchedEffect(target, motionEnabled) {
        if (!motionEnabled) {
            state.from = target
            state.to = target
            state.progress.snapTo(1f)
            return@LaunchedEffect
        }
        if (target == state.to && state.progress.value >= 1f) return@LaunchedEffect
        val live = state.current
        state.from = live
        state.to = target
        state.progress.snapTo(0f)
        state.progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = TIGA_PALETTE_DURATION_MS,
                easing = FastOutSlowInEasing,
            ),
        )
    }
    return state
}

private enum class TigaStarTier { HERO_4POINT, MICRO_GLINT, DUST }

@Immutable
private data class TigaStarSpec(
    val xFraction: Float,
    val yOffsetFactor: Float,
    val phaseOffset: Float,
    val speedMultiplier: Float,
    val baseSizeDp: Float,
    val tier: TigaStarTier,
)

private val TigaStarField: List<TigaStarSpec> = List(28) { i ->
    val xFrac = ((i * 37 + 13) % 97) / 96f
    val ySigned = (((i * 29 + 7) % 31) - 15) / 19f
    val phase = (i * 2.39996f) % (2f * PI.toFloat())
    val tier = when {
        i % 7 == 0 -> TigaStarTier.HERO_4POINT
        i % 3 == 0 -> TigaStarTier.MICRO_GLINT
        else -> TigaStarTier.DUST
    }
    val speed = when (tier) {
        TigaStarTier.HERO_4POINT -> 1.0f
        TigaStarTier.MICRO_GLINT -> 2.0f
        TigaStarTier.DUST -> if (i % 2 == 0) 1.0f else 2.0f
    }
    val baseSize = when (tier) {
        TigaStarTier.HERO_4POINT -> 2.6f + (i % 3) * 0.45f
        TigaStarTier.MICRO_GLINT -> 1.35f + (i % 2) * 0.35f
        TigaStarTier.DUST -> 0.65f + (i % 3) * 0.2f
    }
    TigaStarSpec(
        xFraction = xFrac,
        yOffsetFactor = ySigned,
        phaseOffset = phase,
        speedMultiplier = speed,
        baseSizeDp = baseSize,
        tier = tier,
    )
}

private fun DrawScope.drawFourPointStar(
    path: Path,
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color,
) {
    path.reset()
    path.moveTo(center.x, center.y - outerRadius)
    path.quadraticTo(center.x + innerRadius * 0.35f, center.y - innerRadius * 0.35f, center.x + outerRadius, center.y)
    path.quadraticTo(center.x + innerRadius * 0.35f, center.y + innerRadius * 0.35f, center.x, center.y + outerRadius)
    path.quadraticTo(center.x - innerRadius * 0.35f, center.y + innerRadius * 0.35f, center.x - outerRadius, center.y)
    path.quadraticTo(center.x - innerRadius * 0.35f, center.y - innerRadius * 0.35f, center.x, center.y - outerRadius)
    path.close()
    drawPath(path = path, color = color)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class TigaContinuousMorphShape(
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
private fun MdbxTigaMorphBadge(
    mode: MdbxTigaMode,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    motionEnabled: Boolean,
    onMorphActiveChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 22.dp,
) {
    val targetStage = when (mode) {
        MdbxTigaMode.GLITTER -> error("Unsupported Android mode")
        MdbxTigaMode.SKY -> 0f
        MdbxTigaMode.MULTI -> 1f
        MdbxTigaMode.POWER -> 2f
    }
    val stage = remember { Animatable(targetStage) }
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    LaunchedEffect(targetStage, motionEnabled) {
        if (!motionEnabled) {
            stage.snapTo(targetStage)
        } else if (stage.value != targetStage) {
            stage.animateTo(
                targetValue = targetStage,
                animationSpec = spring(
                    dampingRatio = ManagementExpressiveDamping,
                    stiffness = ManagementExpressiveStiffness,
                    visibilityThreshold = 0.002f,
                ),
            )
        }
    }

    val morphActive by remember(motionEnabled, targetStage) {
        derivedStateOf {
            motionEnabled && (stage.isRunning || abs(stage.value - targetStage) > 0.005f)
        }
    }
    LaunchedEffect(morphActive) { onMorphActiveChanged(morphActive) }

    val skyToMulti = remember { Morph(MaterialShapes.Circle, MaterialShapes.Clover4Leaf) }
    val multiToPower = remember { Morph(MaterialShapes.Clover4Leaf, MaterialShapes.Sunny) }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val s = stage.value.coerceIn(0f, 2f)
                val activeMorph: Morph
                val localP: Float
                if (s <= 1f) {
                    activeMorph = skyToMulti
                    localP = s
                } else {
                    activeMorph = multiToPower
                    localP = s - 1f
                }
                val midPulse = 1f + 0.045f * sin(localP * PI.toFloat())
                scaleX = midPulse
                scaleY = midPulse
                rotationZ = s * 14f * dirSign
                shape = TigaContinuousMorphShape(activeMorph, localP)
                clip = true
            }
            .background(containerColor),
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

/** Presentation only: enum values and KDF profiles are never inferred from colors or positions. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MdbxTigaModeSelector(
    selectedMode: MdbxTigaMode,
    onModeChange: (MdbxTigaMode) -> Unit,
    onDetent: (() -> Unit)? = null,
) {
    requireMdbxTigaCreationMode(selectedMode)
    val modes = remember { mdbxTigaModesForCreation() }
    val motionEnabled = databaseManagementMotionEnabled()
    val isForeground = rememberDatabaseManagementForeground()
    val haptics = rememberUpdatedState(rememberHapticFeedback())
    val feedbackEnabled = rememberUpdatedState(LocalHapticFeedbackEnabled.current)
    val detentCallback = rememberUpdatedState(onDetent)
    val modeCallback = rememberUpdatedState(onModeChange)
    val selectedIndex = modes.indexOf(selectedMode).coerceIn(0, modes.lastIndex)
    var lastMode by remember(modes) { mutableStateOf(selectedMode) }
    val ticks = remember(modes) {
        SliderTickGate(
            initialValue = selectedIndex.toFloat(),
            range = 0f..modes.lastIndex.toFloat(),
            steps = (modes.size - 2).coerceAtLeast(0),
        )
    }
    SideEffect {
        lastMode = selectedMode
        ticks.synchronize(selectedIndex.toFloat())
    }

    // Keep callback identity stable while always reading the live settings and owner.
    val select: (MdbxTigaMode) -> Unit = remember(modes) {
        { mode ->
            require(mode in modes)
            if (mode != lastMode) {
                val nextIndex = modes.indexOf(mode).toFloat()
                lastMode = mode
                if (feedbackEnabled.value) {
                    val customDetent = detentCallback.value
                    if (customDetent != null) {
                        ticks.synchronize(nextIndex)
                        customDetent.invoke()
                    } else if (ticks.onUserValue(nextIndex, SystemClock.uptimeMillis())) {
                        haptics.value.performSliderTick()
                    }
                } else {
                    ticks.synchronize(nextIndex)
                }
                modeCallback.value(mode)
            }
        }
    }

    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val targetPalette = remember(selectedMode, dark) { tigaPaletteFor(selectedMode, dark) }
    val paletteState = rememberAnimatedTigaPalette(target = targetPalette, motionEnabled = motionEnabled)
    val palette = paletteState.current

    var sliderMotionActive by remember { mutableStateOf(false) }
    var badgeMorphActive by remember { mutableStateOf(false) }
    // High refresh ONLY during active slider drag/settle, palette transition, or badge morph — never idle starlight.
    HighRefreshDuringMotion(
        active = sliderMotionActive || paletteState.isTransitioning || badgeMorphActive,
        enabled = motionEnabled,
    )

    val tierIcon = when (selectedMode) {
        MdbxTigaMode.GLITTER -> error("Unsupported Android mode")
        MdbxTigaMode.SKY -> Icons.Rounded.CloudQueue
        MdbxTigaMode.MULTI -> Icons.Rounded.Shield
        MdbxTigaMode.POWER -> Icons.Rounded.Bolt
    }
    val title = stringResource(R.string.mdbx_tiga_section)

    MdbxCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tiga_selector"),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(palette.cardGradientStart, palette.cardGradientEnd),
                        ),
                    )
                    val glowCenter = Offset(
                        x = if (rtl) size.width * 0.14f else size.width * 0.86f,
                        y = size.height * 0.18f,
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(palette.cardGlow, Color.Transparent),
                            center = glowCenter,
                            radius = size.maxDimension * 0.72f,
                        ),
                    )
                }
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MdbxTigaMorphBadge(
                    mode = selectedMode,
                    icon = tierIcon,
                    containerColor = palette.badgeContainer,
                    contentColor = palette.inkColor,
                    motionEnabled = motionEnabled,
                    onMorphActiveChanged = { badgeMorphActive = it },
                    size = 46.dp,
                    iconSize = 22.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = selectedMode.label,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.inkColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("tiga_selected_mode"),
                    )
                }
            }

            MdbxTigaSlider(
                modes = modes,
                selectedMode = selectedMode,
                onModeChange = select,
                title = title,
                accent = palette.accentStart,
                endColor = palette.accentEnd,
                motionEnabled = motionEnabled,
                isForeground = isForeground,
                onMotionActiveChanged = { sliderMotionActive = it },
            )

            // Connected M3E mode pills with press-morphing corners synchronized with the live palette.
            val fontScale = LocalDensity.current.fontScale
            val modeRows = if (fontScale > 1.3f) modes.chunked(2) else listOf(modes)
            val unselectedBg = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.42f else 0.74f)
            val unselectedFg = MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                modeRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        row.forEachIndexed { idx, mode ->
                            val isSelected = mode == selectedMode
                            val pillInteraction = remember(mode) { MutableInteractionSource() }
                            val pillPressed by pillInteraction.collectIsPressedAsState()
                            val pillRadii = if (isSelected) {
                                DatabaseManagementCornerRadii.uniform(20.dp)
                            } else {
                                DatabaseManagementCornerRadii.horizontalConnected(
                                    first = idx == 0,
                                    last = idx == row.lastIndex,
                                    outer = 20.dp,
                                    inner = 8.dp,
                                )
                            }
                            val pillShape = rememberDatabaseManagementInteractiveShape(
                                radii = pillRadii,
                                pressed = pillPressed,
                                pressedRadius = 11.dp,
                            )
                            val pillScale by animateFloatAsState(
                                targetValue = if (pillPressed) 0.95f else 1f,
                                animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                                label = "tigaPillScale_${mode.name}",
                            )
                            val selectProgress by animateFloatAsState(
                                targetValue = if (isSelected) 1f else 0f,
                                animationSpec = if (motionEnabled) {
                                    tween(durationMillis = 240, easing = FastOutSlowInEasing)
                                } else {
                                    snap()
                                },
                                label = "tigaPillSelect_${mode.name}",
                            )
                            val pillBg = lerp(unselectedBg, palette.pillSelectedBg, selectProgress)
                            val pillFg = lerp(unselectedFg, palette.pillSelectedFg, selectProgress)

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .graphicsLayer {
                                        scaleX = pillScale
                                        scaleY = pillScale
                                    },
                                shape = pillShape,
                                color = pillBg,
                                contentColor = pillFg,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 42.dp)
                                        .clip(pillShape)
                                        .semantics { selected = isSelected }
                                        .clickable(
                                            role = Role.RadioButton,
                                            interactionSource = pillInteraction,
                                            indication = ripple(
                                                color = if (isSelected) palette.pillSelectedFg else palette.accentStart,
                                            ),
                                            onClick = { select(mode) },
                                        )
                                        .testTag("tiga_mode_${mode.name}")
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = pillFg,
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

/**
 * Single-source-of-truth continuous Tiga slider:
 * - One [Animatable] owns visual thumb position during drag, release settle, pill click, and
 *   keyboard/accessibility changes, eliminating release snap-back.
 * - Multi-tier twinkling starlight is clipped strictly inside the active filled track and pauses
 *   in background or reduced motion.
 */
@Composable
private fun MdbxTigaSlider(
    modes: List<MdbxTigaMode>,
    selectedMode: MdbxTigaMode,
    onModeChange: (MdbxTigaMode) -> Unit,
    title: String,
    accent: Color,
    endColor: Color,
    motionEnabled: Boolean,
    isForeground: Boolean,
    onMotionActiveChanged: (Boolean) -> Unit,
) {
    val selectedIndex = modes.indexOf(selectedMode).coerceIn(0, modes.lastIndex)
    val targetFraction = selectedIndex.toFloat() / modes.lastIndex.coerceAtLeast(1)
    val currentSelect by rememberUpdatedState(onModeChange)
    val currentMotionEnabled by rememberUpdatedState(motionEnabled)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()

    val sliderFraction = remember(modes) { Animatable(targetFraction) }
    var isDragging by remember(modes) { mutableStateOf(false) }

    LaunchedEffect(selectedIndex, motionEnabled, modes) {
        if (!isDragging) {
            if (!motionEnabled) {
                sliderFraction.snapTo(targetFraction)
            } else if (abs(sliderFraction.value - targetFraction) > TIGA_SETTLE_THRESHOLD) {
                sliderFraction.animateTo(
                    targetValue = targetFraction,
                    animationSpec = spring(
                        dampingRatio = TIGA_SETTLE_DAMPING,
                        stiffness = TIGA_SETTLE_STIFFNESS,
                        visibilityThreshold = TIGA_SETTLE_THRESHOLD,
                    ),
                )
            }
        }
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = if (motionEnabled) tween(140, easing = FastOutSlowInEasing) else snap(),
        label = "tigaThumbPress",
    )

    val sliderMotionActive by remember(motionEnabled, targetFraction) {
        derivedStateOf {
            motionEnabled && (
                isDragging ||
                    sliderFraction.isRunning ||
                    abs(sliderFraction.value - targetFraction) > TIGA_SETTLE_THRESHOLD
                )
        }
    }
    LaunchedEffect(sliderMotionActive) { onMotionActiveChanged(sliderMotionActive) }

    val stillPhase = remember { mutableFloatStateOf(0.8f) }
    val starlightPhase: State<Float> = if (!motionEnabled || !isForeground) {
        stillPhase
    } else {
        rememberInfiniteTransition(label = "tigaStarlight").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(TIGA_TWINKLE_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "tigaStarlightPhase",
        )
    }

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val trackClipPath = remember { Path() }
    val starPath = remember { Path() }
    val wheelPathCache = remember { MonicaSliderWheelPathCache() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("tiga_track"),
        ) {
            val fraction = sliderFraction.value.coerceIn(0f, 1f)
            val radius = MonicaSliderTrackThickness.toPx() / 2f
            val travel = (size.width - radius * 2f).coerceAtLeast(0f)
            val centerY = size.height / 2f
            val thumbX = radius + travel * if (rtl) 1f - fraction else fraction
            val top = centerY - radius

            // Unfilled track
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, top),
                size = Size(size.width, radius * 2f),
                cornerRadius = CornerRadius(radius, radius),
            )

            // Active filled track gradient
            val fillWidth = radius * 2f + travel * fraction
            val fillStart = if (rtl) size.width - fillWidth else 0f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = if (rtl) listOf(endColor, accent) else listOf(accent, endColor),
                    startX = fillStart,
                    endX = fillStart + fillWidth,
                ),
                topLeft = Offset(fillStart, top),
                size = Size(fillWidth, radius * 2f),
                cornerRadius = CornerRadius(radius, radius),
            )

            // Layered starlight strictly clipped inside the active filled track
            trackClipPath.reset()
            trackClipPath.addRoundRect(
                RoundRect(0f, top, size.width, top + radius * 2f, CornerRadius(radius, radius)),
            )
            clipPath(trackClipPath) {
                val activeLeft = if (rtl) thumbX else 0f
                val activeRight = if (rtl) size.width else thumbX
                if (activeRight > activeLeft + 1f) {
                    clipRect(left = activeLeft, right = activeRight) {
                        val phase = starlightPhase.value
                        val padX = 7.dp.toPx()
                        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                        TigaStarField.forEach { star ->
                            val x = padX + usableW * star.xFraction
                            val y = centerY + star.yOffsetFactor * (radius * 0.72f)
                            val wave = (sin(phase * star.speedMultiplier + star.phaseOffset) + 1f) * 0.5f
                            val shaped = wave.pow(1.45f)
                            val center = Offset(x, y)
                            when (star.tier) {
                                TigaStarTier.HERO_4POINT -> {
                                    val outer = (star.baseSizeDp + shaped * 1.6f).dp.toPx()
                                    val inner = outer * 0.34f
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.08f + shaped * 0.22f),
                                        radius = outer * 1.35f,
                                        center = center,
                                    )
                                    drawFourPointStar(
                                        path = starPath,
                                        center = center,
                                        outerRadius = outer,
                                        innerRadius = inner,
                                        color = Color.White.copy(alpha = 0.32f + shaped * 0.68f),
                                    )
                                }
                                TigaStarTier.MICRO_GLINT -> {
                                    val arm = (star.baseSizeDp + shaped * 1.15f).dp.toPx()
                                    val alpha = 0.22f + shaped * 0.68f
                                    val stroke = 0.75.dp.toPx()
                                    val c = Color.White.copy(alpha = alpha)
                                    drawLine(c, center - Offset(arm, 0f), center + Offset(arm, 0f), stroke, StrokeCap.Round)
                                    drawLine(c, center - Offset(0f, arm), center + Offset(0f, arm), stroke, StrokeCap.Round)
                                    drawCircle(c, (0.55f + shaped * 0.35f).dp.toPx(), center)
                                }
                                TigaStarTier.DUST -> {
                                    val dotR = (star.baseSizeDp + shaped * 0.45f).dp.toPx()
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.14f + shaped * 0.56f),
                                        radius = dotR,
                                        center = center,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Detent dots
            val lastIdx = modes.lastIndex.coerceAtLeast(1)
            repeat(modes.size) { i ->
                val detentFrac = i.toFloat() / lastIdx
                val detentX = radius + travel * if (rtl) 1f - detentFrac else detentFrac
                val isBehindThumb = detentFrac <= fraction + 0.01f
                drawCircle(
                    color = if (isBehindThumb) Color.White.copy(alpha = 0.72f) else inactiveTickColor.copy(alpha = 0.45f),
                    radius = if (i == selectedIndex) 3.2.dp.toPx() else 2.4.dp.toPx(),
                    center = Offset(detentX, centerY),
                )
            }

            // Generator-style rolling scalloped wheel thumb + press halo
            val baseWheelDiameter = MonicaSliderWheelDiameter.toPx()
            val wheelDiameter = baseWheelDiameter + pressScale * 2.dp.toPx()
            val thumbCenter = Offset(thumbX, centerY)
            val rollDegrees = if (motionEnabled) {
                monicaSliderWheelRotation(
                    fraction = fraction,
                    travelPx = travel,
                    wheelDiameterPx = baseWheelDiameter,
                    reverseDirection = rtl,
                )
            } else {
                0f
            }
            drawMonicaSliderWheel(
                center = thumbCenter,
                diameterPx = wheelDiameter,
                rotationDegrees = rollDegrees,
                color = Color.White,
                pathCache = wheelPathCache,
                shadowColor = Color.Black.copy(alpha = if (dark) 0.24f else 0.16f),
                shadowOffsetY = 1.2.dp.toPx(),
                haloColor = if (pressScale > 0.01f) accent.copy(alpha = pressScale * 0.22f) else Color.Transparent,
                haloRadiusPx = wheelDiameter / 2f + 4.dp.toPx(),
            )
        }

        // Unified gesture, keyboard, and accessibility interaction surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("tiga_slider")
                .semantics {
                    contentDescription = title
                    stateDescription = selectedMode.label
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = selectedIndex.toFloat(),
                        range = 0f..modes.lastIndex.toFloat(),
                        steps = (modes.size - 2).coerceAtLeast(0),
                    )
                    setProgress { value ->
                        if (!value.isFinite()) {
                            false
                        } else {
                            val idx = value.roundToInt().coerceIn(0, modes.lastIndex)
                            currentSelect(modes[idx])
                            true
                        }
                    }
                }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) {
                        false
                    } else {
                        when (event.key) {
                            Key.DirectionRight -> {
                                val delta = if (rtl) -1 else 1
                                currentSelect(modes[(currentSelectedIndex + delta).coerceIn(0, modes.lastIndex)])
                                true
                            }
                            Key.DirectionLeft -> {
                                val delta = if (rtl) 1 else -1
                                currentSelect(modes[(currentSelectedIndex + delta).coerceIn(0, modes.lastIndex)])
                                true
                            }
                            Key.MoveHome -> {
                                currentSelect(modes.first())
                                true
                            }
                            Key.MoveEnd -> {
                                currentSelect(modes.last())
                                true
                            }
                            else -> false
                        }
                    }
                }
                .focusable()
                .pointerInput(rtl, modes) {
                    val lastIdx = modes.lastIndex.coerceAtLeast(1)
                    fun fractionAt(x: Float): Float {
                        val r = MonicaSliderTrackThickness.toPx() / 2f
                        val travel = (size.width - r * 2f).coerceAtLeast(1f)
                        val raw = ((x - r) / travel).coerceIn(0f, 1f)
                        return if (rtl) 1f - raw else raw
                    }

                    fun modeIndexWithHysteresis(fraction: Float, currentIdx: Int): Int {
                        val candidate = (fraction * lastIdx).roundToInt().coerceIn(0, lastIdx)
                        if (candidate == currentIdx) return currentIdx
                        val boundary = (candidate + currentIdx) * 0.5f / lastIdx
                        val crossed = if (candidate > currentIdx) {
                            fraction >= boundary + TIGA_DRAG_HYSTERESIS
                        } else {
                            fraction <= boundary - TIGA_DRAG_HYSTERESIS
                        }
                        return if (crossed) candidate else currentIdx
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlop = viewConfiguration.touchSlop
                        var dragStarted = false
                        var cancelledByVerticalScroll = false
                        var activeIndex = currentSelectedIndex
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                        var lastX = down.position.x
                        var upPoint: Offset? = null
                        var pointerCancelled = false

                        while (true) {
                            val event = awaitPointerEvent()
                            // Compose sends cancellation as a consumed release. Track the
                            // original finger so a second pointer cannot select a detent.
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                pointerCancelled = true
                                break
                            }

                            if (!change.pressed) {
                                if (change.isConsumed) {
                                    pointerCancelled = true
                                } else {
                                    upPoint = change.position
                                }
                                break
                            }

                            if (!dragStarted) {
                                val dx = change.position.x - down.position.x
                                val dy = change.position.y - down.position.y
                                if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                                    // Yield cleanly to parent verticalScroll.
                                    cancelledByVerticalScroll = true
                                    break
                                }
                                if (abs(dx) > touchSlop) {
                                    dragStarted = true
                                    isDragging = true
                                    change.consume()
                                    val f = fractionAt(change.position.x)
                                    lastX = change.position.x
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        sliderFraction.snapTo(f)
                                    }
                                    val nextIdx = modeIndexWithHysteresis(f, activeIndex)
                                    if (nextIdx != activeIndex) {
                                        activeIndex = nextIdx
                                        currentSelect(modes[nextIdx])
                                    }
                                }
                            } else {
                                if (change.positionChanged()) {
                                    change.consume()
                                    val f = fractionAt(change.position.x)
                                    lastX = change.position.x
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        sliderFraction.snapTo(f)
                                    }
                                    val nextIdx = modeIndexWithHysteresis(f, activeIndex)
                                    if (nextIdx != activeIndex) {
                                        activeIndex = nextIdx
                                        currentSelect(modes[nextIdx])
                                    }
                                }
                            }
                        }

                        if (dragStarted) {
                            isDragging = false
                            val settleIdx = if (pointerCancelled) {
                                currentSelectedIndex
                            } else {
                                val f = fractionAt(upPoint?.x ?: lastX)
                                (f * lastIdx).roundToInt().coerceIn(0, lastIdx)
                            }
                            if (!pointerCancelled && settleIdx != currentSelectedIndex) {
                                currentSelect(modes[settleIdx])
                            }
                            val settleTarget = settleIdx.toFloat() / lastIdx
                            val travelPx = (size.width - 40.dp.toPx()).coerceAtLeast(1f)
                            val rawVelocityPx = velocityTracker.calculateVelocity().x
                            val signedVel = if (rtl) -rawVelocityPx else rawVelocityPx
                            val rawVelocityFraction = (signedVel / travelPx).coerceIn(-4f, 4f)
                            val deltaToTarget = settleTarget - sliderFraction.value
                            val alignedVelocity = if (deltaToTarget * rawVelocityFraction > 0f) {
                                rawVelocityFraction
                            } else {
                                0f
                            }
                            scope.launch {
                                if (!currentMotionEnabled) {
                                    sliderFraction.snapTo(settleTarget)
                                } else {
                                    sliderFraction.animateTo(
                                        targetValue = settleTarget,
                                        initialVelocity = alignedVelocity,
                                        animationSpec = spring(
                                            dampingRatio = TIGA_SETTLE_DAMPING,
                                            stiffness = TIGA_SETTLE_STIFFNESS,
                                            visibilityThreshold = TIGA_SETTLE_THRESHOLD,
                                        ),
                                    )
                                }
                            }
                        } else if (!cancelledByVerticalScroll && !pointerCancelled && upPoint != null) {
                            // Clean tap without exceeding touch slop.
                            val f = fractionAt(upPoint.x)
                            val nearest = (f * lastIdx).roundToInt().coerceIn(0, lastIdx)
                            currentSelect(modes[nearest])
                        }
                    }
                },
        )
    }
}
