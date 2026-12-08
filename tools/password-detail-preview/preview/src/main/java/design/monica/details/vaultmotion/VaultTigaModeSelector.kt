package design.monica.details.vaultmotion

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import design.monica.details.expansion.DB_CARD_EXPRESSIVE_DAMPING
import design.monica.details.expansion.DB_CARD_EXPRESSIVE_STIFFNESS
import design.monica.details.expansion.rememberScaledInteractiveShape
import design.monica.details.motion.MotionCard
import design.monica.details.motion.MotionCornerRadii
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TIGA_PALETTE_DURATION_MS = 360
private const val TIGA_SLIDER_SETTLE_STIFFNESS = 460f
private const val TIGA_SLIDER_SETTLE_DAMPING = 0.92f
private const val TIGA_DRAG_HYSTERESIS = 0.025f
private const val TIGA_TWINKLE_CYCLE_MS = 4200

/**
 * Android creation tiers only (Sky / Multi / Power). Glitter is intentionally absent.
 */
enum class PreviewTigaMode(
    val key: String,
    val label: String,
    val testTag: String,
    val index: Int,
) {
    SKY("sky", "Sky", VaultFormTestTags.TIGA_MODE_SKY, 0),
    MULTI("multi", "Multi", VaultFormTestTags.TIGA_MODE_MULTI, 1),
    POWER("power", "Power", VaultFormTestTags.TIGA_MODE_POWER, 2);

    val fraction: Float
        get() = index.toFloat() / (entries.size - 1).toFloat()

    companion object {
        val creationModes: List<PreviewTigaMode> = listOf(SKY, MULTI, POWER)
    }
}

@Immutable
private data class TigaCardPalette(
    val accent: Color,
    val trackEnd: Color,
    val cardBgStart: Color,
    val cardBgEnd: Color,
    val cardAmbientGlow: Color,
    val badgeBg: Color,
    val badgeFg: Color,
    val headlineColor: Color,
    val activePillBg: Color,
    val activePillFg: Color,
    val inactivePillBg: Color,
    val inactivePillFg: Color,
    val starAccentTint: Color,
)

private fun readableInk(ink: Color, fill: Color): Color {
    val bg = fill.luminance()
    val fg = ink.luminance()
    if (maxOf(bg, fg) + 0.05f >= 4.5f * (minOf(bg, fg) + 0.05f)) return ink
    return if (bg > 0.179f) Color(0xFF141218) else Color(0xFFFFFBFF)
}

private fun tigaPaletteFor(
    mode: PreviewTigaMode,
    dark: Boolean,
    surface: Color,
    onSurfaceVariant: Color,
): TigaCardPalette {
    // Preserves Monica's signature Tiga Sky / Multi / Power palette from MdbxTigaModeSelector.kt
    val accent = when (mode) {
        PreviewTigaMode.SKY -> if (dark) Color(0xFFBE9AFF) else Color(0xFF7140C5)
        PreviewTigaMode.MULTI -> if (dark) Color(0xFFBE9AFF) else Color(0xFF7140C5)
        PreviewTigaMode.POWER -> if (dark) Color(0xFFFF8690) else Color(0xFFAD2343)
    }
    val trackEnd = when (mode) {
        PreviewTigaMode.SKY -> if (dark) Color(0xFFBE9AFF) else Color(0xFF7140C5)
        PreviewTigaMode.MULTI -> Color(0xFFF25372)
        PreviewTigaMode.POWER -> Color(0xFFFF687D)
    }
    val tintBase = if (dark) Color(0xFF141218) else Color(0xFFFFFBFF)
    val startAmount = if (dark) 0.14f else 0.085f
    val endAmount = if (dark) 0.18f else 0.115f
    val bgStart = lerp(tintBase, accent, startAmount)
    val bgEnd = lerp(tintBase, trackEnd, endAmount)
    val glowColor = trackEnd.copy(alpha = if (dark) 0.16f else 0.10f)
    val badgeBg = lerp(bgStart, accent, if (dark) 0.24f else 0.16f)
    val activePillFg = readableInk(tintBase, accent)
    val inactivePillBg = lerp(bgStart, surface, if (dark) 0.45f else 0.72f)
    val starAccentTint = when (mode) {
        PreviewTigaMode.SKY -> Color(0xFFEAE3FF)
        PreviewTigaMode.MULTI -> Color(0xFFFFE5EE)
        PreviewTigaMode.POWER -> Color(0xFFFFE8EA)
    }
    return TigaCardPalette(
        accent = accent,
        trackEnd = trackEnd,
        cardBgStart = bgStart,
        cardBgEnd = bgEnd,
        cardAmbientGlow = glowColor,
        badgeBg = badgeBg,
        badgeFg = readableInk(accent, badgeBg),
        headlineColor = readableInk(accent, bgStart),
        activePillBg = accent,
        activePillFg = activePillFg,
        inactivePillBg = inactivePillBg,
        inactivePillFg = readableInk(onSurfaceVariant, inactivePillBg),
        starAccentTint = starAccentTint,
    )
}

private fun tigaPaletteFrame(
    start: TigaCardPalette,
    end: TigaCardPalette,
    t: Float,
): TigaCardPalette {
    if (t <= 0f) return start
    if (t >= 1f) return end
    val accent = lerp(start.accent, end.accent, t)
    val bgStart = lerp(start.cardBgStart, end.cardBgStart, t)
    val bgEnd = lerp(start.cardBgEnd, end.cardBgEnd, t)
    val badgeBg = lerp(start.badgeBg, end.badgeBg, t)
    val activePillBg = lerp(start.activePillBg, end.activePillBg, t)
    val inactivePillBg = lerp(start.inactivePillBg, end.inactivePillBg, t)
    return TigaCardPalette(
        accent = accent,
        trackEnd = lerp(start.trackEnd, end.trackEnd, t),
        cardBgStart = bgStart,
        cardBgEnd = bgEnd,
        cardAmbientGlow = lerp(start.cardAmbientGlow, end.cardAmbientGlow, t),
        badgeBg = badgeBg,
        badgeFg = readableInk(lerp(start.badgeFg, end.badgeFg, t), badgeBg),
        headlineColor = readableInk(lerp(start.headlineColor, end.headlineColor, t), bgStart),
        activePillBg = activePillBg,
        activePillFg = readableInk(lerp(start.activePillFg, end.activePillFg, t), activePillBg),
        inactivePillBg = inactivePillBg,
        inactivePillFg = readableInk(lerp(start.inactivePillFg, end.inactivePillFg, t), inactivePillBg),
        starAccentTint = lerp(start.starAccentTint, end.starAccentTint, t),
    )
}

@Stable
private class AnimatedTigaPaletteState(
    val palette: TigaCardPalette,
    val isTransitioning: Boolean,
    val progress: Float,
)

/**
 * Smoothly redirects the entire Tiga card palette from its live displayed frame over 360ms,
 * directly following Monica's `PaletteMotion.kt` pattern so rapid tier changes never jump.
 */
@Composable
private fun rememberAnimatedTigaPalette(
    target: TigaCardPalette,
    motionEnabled: Boolean,
    timeScale: Float,
): AnimatedTigaPaletteState {
    var displayed by remember { mutableStateOf(target) }
    var transitioning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(target, motionEnabled, timeScale) {
        if (!motionEnabled) {
            displayed = target
            transitioning = false
            progress = 1f
            return@LaunchedEffect
        }
        val start = displayed
        if (start == target) {
            transitioning = false
            progress = 1f
            return@LaunchedEffect
        }
        transitioning = true
        progress = 0f
        val durationMs = (TIGA_PALETTE_DURATION_MS * timeScale.coerceAtLeast(0.5f)).roundToInt()
        try {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
            ) { value, _ ->
                progress = value
                displayed = tigaPaletteFrame(start, target, value)
            }
            displayed = target
            progress = 1f
        } finally {
            transitioning = false
        }
    }

    return AnimatedTigaPaletteState(
        palette = if (motionEnabled) displayed else target,
        isTransitioning = motionEnabled && transitioning,
        progress = if (motionEnabled) progress else 1f,
    )
}

/**
 * Redesigned Tiga security-tier selector for the MDBX Create Local Vault preview:
 * - Removes the explanatory sentence below the tier buttons.
 * - Single-source-of-truth `Animatable` slider eliminates drag-release 1-frame snap-back.
 * - Full-card 360ms palette redirection (`PaletteMotion` style) keeps all surfaces in lockstep.
 * - Layered twinkling starlight clipped inside the active track, paused in background / reduced motion.
 * - User-only detent haptics with anti-duplicate and 32ms gating.
 * - High refresh rate requested strictly during active motion, never held for idle starlight.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VaultTigaModeSelector(
    selectedMode: PreviewTigaMode,
    onModeChange: (PreviewTigaMode) -> Unit,
    motionEnabled: Boolean,
    haptics: VaultFormHaptics,
    timeScale: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val modes = PreviewTigaMode.creationModes
    val modeCallback = rememberUpdatedState(onModeChange)
    val hapticsRef = rememberUpdatedState(haptics)

    var lastCommittedMode by remember { mutableStateOf(selectedMode) }
    SideEffect { lastCommittedMode = selectedMode }

    // Only fires a detent haptic when a user interaction actually crosses into a different mode.
    val selectByUser: (PreviewTigaMode) -> Unit = remember {
        { nextMode ->
            if (nextMode != lastCommittedMode) {
                lastCommittedMode = nextMode
                hapticsRef.value.performDetentTick()
                modeCallback.value(nextMode)
            }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val dark = colorScheme.surface.luminance() < 0.5f
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val targetPalette = remember(selectedMode, dark, colorScheme.surface, colorScheme.onSurfaceVariant) {
        tigaPaletteFor(
            mode = selectedMode,
            dark = dark,
            surface = colorScheme.surface,
            onSurfaceVariant = colorScheme.onSurfaceVariant,
        )
    }
    val paletteState = rememberAnimatedTigaPalette(
        target = targetPalette,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
    )
    val palette = paletteState.palette

    var sliderMotionActive by remember { mutableStateOf(false) }
    var badgeMorphActive by remember { mutableStateOf(false) }
    val isForeground = rememberVaultFormForeground()
    val starsTwinkling = motionEnabled && isForeground

    // High refresh rate ONLY while an interactive transition is active — never locked for idle stars.
    VaultFormHighRefreshDuringMotion(
        active = sliderMotionActive || paletteState.isTransitioning || badgeMorphActive,
        enabled = motionEnabled,
    )

    val tierPolygon = when (selectedMode) {
        PreviewTigaMode.SKY -> MaterialShapes.Circle
        PreviewTigaMode.MULTI -> MaterialShapes.Clover4Leaf
        PreviewTigaMode.POWER -> MaterialShapes.Sunny
    }
    val tierIcon = when (selectedMode) {
        PreviewTigaMode.SKY -> Icons.Rounded.CloudQueue
        PreviewTigaMode.MULTI -> Icons.Rounded.Shield
        PreviewTigaMode.POWER -> Icons.Rounded.Bolt
    }
    val title = "Tiga 安全模式"

    MotionCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(VaultFormTestTags.TIGA_CARD)
            .semantics {
                stateDescription =
                    "mode=${selectedMode.key};palette=${String.format(Locale.US, "%.3f", paletteState.progress)};" +
                        "stars=${if (starsTwinkling) "active" else "paused"};haptics=${haptics.dispatchCount}"
            },
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = palette.cardBgStart),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val gradientColors = if (rtl) {
                        listOf(palette.cardBgEnd, palette.cardBgStart)
                    } else {
                        listOf(palette.cardBgStart, palette.cardBgEnd)
                    }
                    drawRect(brush = Brush.horizontalGradient(gradientColors))
                    val glowCenter = Offset(
                        x = if (rtl) size.width * 0.14f else size.width * 0.86f,
                        y = size.height * 0.16f,
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(palette.cardAmbientGlow, Color.Transparent),
                            center = glowCenter,
                            radius = size.maxDimension * 0.85f,
                        ),
                    )
                }
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VaultTigaMorphBadge(
                    icon = tierIcon,
                    targetPolygon = tierPolygon,
                    containerColor = palette.badgeBg,
                    contentColor = palette.badgeFg,
                    motionEnabled = motionEnabled,
                    timeScale = timeScale,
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
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = selectedMode.label,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.headlineColor,
                    )
                }
            }

            VaultTigaStarlightSlider(
                modes = modes,
                selectedMode = selectedMode,
                onModeChange = selectByUser,
                title = title,
                palette = palette,
                motionEnabled = motionEnabled,
                starsTwinkling = starsTwinkling,
                timeScale = timeScale,
                hapticCount = haptics.dispatchCount,
                onSliderMotionActiveChanged = { sliderMotionActive = it },
            )

            // Expressive connected M3E tier buttons — description sentence below intentionally removed.
            val fontScale = LocalDensity.current.fontScale
            val modeRows = if (fontScale > 1.3f) modes.chunked(2) else listOf(modes)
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
                            val pillInteraction = remember { MutableInteractionSource() }
                            val pillPressed by pillInteraction.collectIsPressedAsState()
                            val pillRadii = if (isSelected) {
                                MotionCornerRadii.uniform(20.dp)
                            } else {
                                MotionCornerRadii.horizontalConnected(
                                    first = idx == 0,
                                    last = idx == row.lastIndex,
                                    outer = 20.dp,
                                    inner = 8.dp,
                                )
                            }
                            val pillShape = rememberScaledInteractiveShape(
                                radii = pillRadii,
                                pressed = pillPressed,
                                motionEnabled = motionEnabled,
                                timeScale = timeScale,
                                pressedRadius = 11.dp,
                            )
                            val pillScale by animateFloatAsState(
                                targetValue = if (pillPressed) 0.95f else 1f,
                                animationSpec = if (motionEnabled) {
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 1400f / (timeScale * timeScale),
                                    )
                                } else {
                                    snap()
                                },
                                label = "tigaPillScale_${mode.key}",
                            )
                            val pillBg by animateColorAsState(
                                targetValue = if (isSelected) palette.activePillBg else palette.inactivePillBg,
                                animationSpec = if (motionEnabled) {
                                    tween(durationMillis = (200 * timeScale).roundToInt(), easing = FastOutSlowInEasing)
                                } else {
                                    snap()
                                },
                                label = "tigaPillBg_${mode.key}",
                            )
                            val pillFg by animateColorAsState(
                                targetValue = if (isSelected) palette.activePillFg else palette.inactivePillFg,
                                animationSpec = if (motionEnabled) {
                                    tween(durationMillis = (200 * timeScale).roundToInt(), easing = FastOutSlowInEasing)
                                } else {
                                    snap()
                                },
                                label = "tigaPillFg_${mode.key}",
                            )

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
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
                                        .heightIn(min = 44.dp)
                                        .testTag(mode.testTag)
                                        .semantics {
                                            selected = isSelected
                                        }
                                        .clip(pillShape)
                                        .clickable(
                                            role = Role.RadioButton,
                                            interactionSource = pillInteraction,
                                            indication = ripple(
                                                color = if (isSelected) palette.activePillFg else palette.accent,
                                            ),
                                            onClick = { selectByUser(mode) },
                                        )
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        color = pillFg,
                                        maxLines = 1,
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

private enum class StarTier { HERO_4POINT, MICRO_GLINT, DUST }

@Immutable
private data class TigaStarSpec(
    val xFrac: Float,
    val yOffsetFrac: Float,
    val tier: StarTier,
    val harmonic: Int,
    val phaseOffset: Float,
    val baseRadiusDp: Float,
)

private val TigaStarField: List<TigaStarSpec> = List(28) { i ->
    val xFrac = 0.035f + 0.93f * (((i * 37 + 11) % 101) / 100f)
    val yOffsetFrac = (((i * 23 + 7) % 31) - 15) / 21f
    val tier = when {
        i % 4 == 0 -> StarTier.HERO_4POINT
        i % 3 == 0 -> StarTier.MICRO_GLINT
        else -> StarTier.DUST
    }
    val harmonic = when (tier) {
        StarTier.HERO_4POINT -> 1 + (i % 2)
        StarTier.MICRO_GLINT -> 2
        StarTier.DUST -> 3
    }
    val phaseOffset = i * 2.399963f // Golden angle distribution for organic async twinkle
    val baseRadiusDp = when (tier) {
        StarTier.HERO_4POINT -> 3.0f + (i % 3) * 0.55f
        StarTier.MICRO_GLINT -> 1.15f + (i % 2) * 0.35f
        StarTier.DUST -> 0.75f + (i % 2) * 0.25f
    }
    TigaStarSpec(
        xFrac = xFrac,
        yOffsetFrac = yOffsetFrac,
        tier = tier,
        harmonic = harmonic,
        phaseOffset = phaseOffset,
        baseRadiusDp = baseRadiusDp,
    )
}

/**
 * Single-source-of-truth continuous Tiga slider:
 * - One `Animatable<Float>` (`sliderFraction`) owns the visual position at all times.
 * - Drag updates `sliderFraction` synchronously (`CoroutineStart.UNDISPATCHED`) and hands off
 *   directly to a velocity-carrying settle spring on release, eliminating 1-frame snap-back.
 * - Vertical drags yield cleanly to the parent scrollable form (`form_scroll`).
 */
@Composable
private fun VaultTigaStarlightSlider(
    modes: List<PreviewTigaMode>,
    selectedMode: PreviewTigaMode,
    onModeChange: (PreviewTigaMode) -> Unit,
    title: String,
    palette: TigaCardPalette,
    motionEnabled: Boolean,
    starsTwinkling: Boolean,
    timeScale: Float,
    hapticCount: Int,
    onSliderMotionActiveChanged: (Boolean) -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentSelect by rememberUpdatedState(onModeChange)
    val currentSelectedMode by rememberUpdatedState(selectedMode)
    val currentMotionEnabled by rememberUpdatedState(motionEnabled)
    val currentTimeScale by rememberUpdatedState(timeScale)
    val scope = rememberCoroutineScope()

    val sliderFraction = remember { Animatable(selectedMode.fraction) }
    var isPressed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var isSettling by remember { mutableStateOf(false) }
    var settlingTarget by remember { mutableFloatStateOf(selectedMode.fraction) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    fun launchSettle(target: Float, initialVelocity: Float = 0f) {
        if (isSettling && abs(settlingTarget - target) < 0.0001f && initialVelocity == 0f) {
            return
        }
        if (!isSettling && abs(sliderFraction.value - target) < 0.0001f && initialVelocity == 0f) {
            return
        }
        settlingTarget = target
        settleJob?.cancel()
        settleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (!currentMotionEnabled) {
                isSettling = false
                sliderFraction.snapTo(target)
                return@launch
            }
            isSettling = true
            val safeScale = currentTimeScale.coerceAtLeast(0.5f)
            try {
                sliderFraction.animateTo(
                    targetValue = target,
                    initialVelocity = initialVelocity,
                    animationSpec = spring(
                        dampingRatio = TIGA_SLIDER_SETTLE_DAMPING,
                        stiffness = TIGA_SLIDER_SETTLE_STIFFNESS / (safeScale * safeScale),
                        visibilityThreshold = 0.001f,
                    ),
                )
            } finally {
                isSettling = false
            }
        }
    }

    // Respond to pill taps, keyboard arrows, and TalkBack progress actions when not dragging.
    LaunchedEffect(selectedMode, motionEnabled) {
        if (!isDragging) {
            launchSettle(selectedMode.fraction)
        }
    }

    val motionActive = isDragging || isSettling
    LaunchedEffect(motionActive) {
        onSliderMotionActiveChanged(motionActive)
    }

    val thumbPress by animateFloatAsState(
        targetValue = if (isPressed || isDragging) 1f else 0f,
        animationSpec = if (motionEnabled) {
            tween(durationMillis = (130 * timeScale).roundToInt(), easing = FastOutSlowInEasing)
        } else {
            snap()
        },
        label = "tigaThumbPress",
    )

    val staticStarPhase = remember { mutableFloatStateOf(0.65f) }
    val sparklePhase: State<Float> = if (!starsTwinkling) {
        staticStarPhase
    } else {
        val cycleMs = (TIGA_TWINKLE_CYCLE_MS * timeScale.coerceAtLeast(0.5f)).roundToInt()
        rememberInfiniteTransition(label = "tigaStarlight").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = cycleMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "tigaStarPhase",
        )
    }

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val starPath = remember { Path() }
    val compassPath = remember { Path() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val fraction = sliderFraction.value.coerceIn(0f, 1f)
            val trackRadius = 21.dp.toPx()
            val travel = (size.width - trackRadius * 2f).coerceAtLeast(0f)
            val centerY = size.height * 0.5f
            val visualFraction = if (rtl) 1f - fraction else fraction
            val thumbX = trackRadius + travel * visualFraction
            val trackTop = centerY - trackRadius
            val trackHeight = trackRadius * 2f

            // Inactive track capsule
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, trackTop),
                size = Size(size.width, trackHeight),
                cornerRadius = CornerRadius(trackRadius, trackRadius),
            )

            // Active luminous gradient capsule
            val fillWidth = (trackRadius * 2f + travel * fraction).coerceAtMost(size.width)
            val fillStart = if (rtl) size.width - fillWidth else 0f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = if (rtl) {
                        listOf(palette.trackEnd, palette.accent)
                    } else {
                        listOf(palette.accent, palette.trackEnd)
                    },
                    startX = fillStart,
                    endX = fillStart + fillWidth,
                ),
                topLeft = Offset(fillStart, trackTop),
                size = Size(fillWidth, trackHeight),
                cornerRadius = CornerRadius(trackRadius, trackRadius),
            )

            // Twinkling multi-layered starfield strictly clipped to the active filled track
            val trackClip = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = trackTop,
                        right = size.width,
                        bottom = trackTop + trackHeight,
                        cornerRadius = CornerRadius(trackRadius, trackRadius),
                    ),
                )
            }
            val phase = sparklePhase.value
            val sparkleEnergy = when (selectedMode) {
                PreviewTigaMode.SKY -> 0.88f
                PreviewTigaMode.MULTI -> 0.96f
                PreviewTigaMode.POWER -> 1.06f
            }
            clipPath(trackClip) {
                clipRect(
                    left = if (rtl) thumbX else 0f,
                    right = if (rtl) size.width else thumbX,
                ) {
                    val horizontalSpan = (size.width - 14.dp.toPx()).coerceAtLeast(1f)
                    val marginX = 7.dp.toPx()
                    for (star in TigaStarField) {
                        val x = marginX + horizontalSpan * (if (rtl) 1f - star.xFrac else star.xFrac)
                        val y = centerY + star.yOffsetFrac * trackRadius * 0.84f
                        val wave = (sin(phase * star.harmonic + star.phaseOffset) + 1f) * 0.5f
                        // Shaped sparkle curve: gentle ember baseline + bright crystalline flash
                        val twinkle = wave * wave * (0.35f + 0.65f * wave)
                        val center = Offset(x, y)
                        when (star.tier) {
                            StarTier.HERO_4POINT -> {
                                val alpha = (0.20f + 0.78f * twinkle * sparkleEnergy).coerceIn(0f, 1f)
                                val radiusPx = star.baseRadiusDp.dp.toPx() * (0.58f + 0.68f * twinkle)
                                // Soft halo behind flaring hero stars
                                drawCircle(
                                    color = palette.starAccentTint.copy(alpha = alpha * 0.28f),
                                    radius = radiusPx * 1.45f,
                                    center = center,
                                )
                                drawFourPointStar(
                                    path = starPath,
                                    center = center,
                                    outerRadius = radiusPx,
                                    innerRadius = radiusPx * 0.24f,
                                    color = Color.White.copy(alpha = alpha),
                                )
                            }
                            StarTier.MICRO_GLINT -> {
                                val alpha = (0.16f + 0.74f * twinkle).coerceIn(0f, 1f)
                                val r = star.baseRadiusDp.dp.toPx() * (0.65f + 0.55f * twinkle)
                                val ray = r * 1.85f
                                val tint = palette.starAccentTint.copy(alpha = alpha * 0.85f)
                                drawLine(tint, center - Offset(ray, 0f), center + Offset(ray, 0f), 0.7.dp.toPx())
                                drawLine(tint, center - Offset(0f, ray), center + Offset(0f, ray), 0.7.dp.toPx())
                                drawCircle(Color.White.copy(alpha = alpha), r * 0.75f, center)
                            }
                            StarTier.DUST -> {
                                val alpha = (0.14f + 0.56f * twinkle).coerceIn(0f, 1f)
                                val r = star.baseRadiusDp.dp.toPx() * (0.72f + 0.45f * twinkle)
                                drawCircle(Color.White.copy(alpha = alpha), r, center)
                            }
                        }
                    }
                }
            }

            // Detent beads along track
            for (i in modes.indices) {
                val detentFrac = i.toFloat() / modes.lastIndex.toFloat()
                val detentVisual = if (rtl) 1f - detentFrac else detentFrac
                val detentX = trackRadius + travel * detentVisual
                val isPassed = detentFrac <= fraction + 0.01f
                drawCircle(
                    color = if (isPassed) {
                        Color.White.copy(alpha = 0.58f)
                    } else {
                        palette.accent.copy(alpha = 0.26f)
                    },
                    radius = 3.dp.toPx(),
                    center = Offset(detentX, centerY),
                )
            }

            // Expressive circular thumb with soft press halo & subtle distance-rotated gleam
            val thumbRadius = trackRadius - 2.dp.toPx() + thumbPress * 1.8.dp.toPx()
            val thumbCenter = Offset(thumbX, centerY)
            if (thumbPress > 0.01f) {
                drawCircle(
                    color = palette.accent.copy(alpha = thumbPress * 0.24f),
                    radius = thumbRadius + 6.dp.toPx(),
                    center = thumbCenter,
                )
            }
            drawCircle(
                color = Color.Black.copy(alpha = 0.13f),
                radius = thumbRadius + 1.2.dp.toPx(),
                center = Offset(thumbX, centerY + 1.2.dp.toPx()),
            )
            drawCircle(
                color = palette.accent.copy(alpha = 0.30f),
                radius = thumbRadius + 0.75.dp.toPx(),
                center = thumbCenter,
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = thumbCenter,
            )

            // Subtle rolling 4-point compass gleam inside the thumb (inspired by MonicaSlider)
            val rollDegrees = if (motionEnabled) {
                val dir = if (rtl) -1f else 1f
                dir * fraction * 180f
            } else {
                0f
            }
            rotate(degrees = rollDegrees, pivot = thumbCenter) {
                drawFourPointStar(
                    path = compassPath,
                    center = thumbCenter,
                    outerRadius = 5.4.dp.toPx() + thumbPress * 0.8.dp.toPx(),
                    innerRadius = 1.65.dp.toPx(),
                    color = palette.accent.copy(alpha = 0.72f + thumbPress * 0.22f),
                )
            }
        }

        // Unified touch, keyboard, and accessibility interaction surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(VaultFormTestTags.TIGA_SLIDER)
                .semantics {
                    contentDescription = title
                    val liveFraction = sliderFraction.value.coerceIn(0f, 1f)
                    stateDescription =
                        "${selectedMode.label} (${String.format(Locale.US, "%.3f", liveFraction)}, haptics=$hapticCount)"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = selectedMode.index.toFloat(),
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
                        val delta = when (event.key) {
                            Key.DirectionRight -> if (rtl) -1 else 1
                            Key.DirectionLeft -> if (rtl) 1 else -1
                            else -> 0
                        }
                        if (delta == 0) {
                            false
                        } else {
                            val nextIdx = (currentSelectedMode.index + delta).coerceIn(0, modes.lastIndex)
                            currentSelect(modes[nextIdx])
                            true
                        }
                    }
                }
                .focusable()
                .pointerInput(rtl, modes) {
                    val touchSlop = viewConfiguration.touchSlop
                    val trackRadiusPx = 21.dp.toPx()

                    fun fractionAt(x: Float): Float {
                        val travel = (size.width - trackRadiusPx * 2f).coerceAtLeast(1f)
                        val raw = ((x - trackRadiusPx) / travel).coerceIn(0f, 1f)
                        return if (rtl) 1f - raw else raw
                    }

                    fun resolveDragMode(fraction: Float, current: PreviewTigaMode): PreviewTigaMode {
                        return when (current) {
                            PreviewTigaMode.SKY -> when {
                                fraction >= 0.75f + TIGA_DRAG_HYSTERESIS -> PreviewTigaMode.POWER
                                fraction >= 0.25f + TIGA_DRAG_HYSTERESIS -> PreviewTigaMode.MULTI
                                else -> PreviewTigaMode.SKY
                            }
                            PreviewTigaMode.MULTI -> when {
                                fraction <= 0.25f - TIGA_DRAG_HYSTERESIS -> PreviewTigaMode.SKY
                                fraction >= 0.75f + TIGA_DRAG_HYSTERESIS -> PreviewTigaMode.POWER
                                else -> PreviewTigaMode.MULTI
                            }
                            PreviewTigaMode.POWER -> when {
                                fraction <= 0.25f - TIGA_DRAG_HYSTERESIS -> PreviewTigaMode.SKY
                                fraction <= 0.75f - TIGA_DRAG_HYSTERESIS -> PreviewTigaMode.MULTI
                                else -> PreviewTigaMode.POWER
                            }
                        }
                    }

                    fun snapImmediate(fraction: Float) {
                        settleJob?.cancel()
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            sliderFraction.snapTo(fraction)
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isPressed = true
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                        var capturedHorizontal = false
                        var activeMode = currentSelectedMode

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) {
                                    break
                                }
                                if (!capturedHorizontal) {
                                    if (change.isConsumed) {
                                        break
                                    }
                                    if (!change.pressed) {
                                        // Clean tap before exceeding touch slop
                                        val dx = abs(change.position.x - down.position.x)
                                        val dy = abs(change.position.y - down.position.y)
                                        if (dx <= touchSlop && dy <= touchSlop) {
                                            change.consume()
                                            val tapFraction = fractionAt(change.position.x)
                                            val tappedMode = modes[(tapFraction * modes.lastIndex).roundToInt()]
                                            currentSelect(tappedMode)
                                            launchSettle(tappedMode.fraction)
                                        }
                                        break
                                    }
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                                        // Yield vertical gestures to parent ScrollState
                                        break
                                    }
                                    if (abs(dx) > touchSlop) {
                                        capturedHorizontal = true
                                        isDragging = true
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        val f = fractionAt(change.position.x)
                                        snapImmediate(f)
                                        val nextMode = resolveDragMode(f, activeMode)
                                        if (nextMode != activeMode) {
                                            activeMode = nextMode
                                            currentSelect(nextMode)
                                        }
                                    }
                                } else {
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    val f = fractionAt(change.position.x)
                                    snapImmediate(f)
                                    val nextMode = resolveDragMode(f, activeMode)
                                    if (nextMode != activeMode) {
                                        activeMode = nextMode
                                        currentSelect(nextMode)
                                    }
                                }
                            }
                        } finally {
                            isPressed = false
                            if (capturedHorizontal) {
                                isDragging = false
                                val travel = (size.width - trackRadiusPx * 2f).coerceAtLeast(1f)
                                val rawVx = velocityTracker.calculateVelocity().x
                                val logicalVx = if (rtl) -rawVx else rawVx
                                val normalizedVelocity = (logicalVx / travel).coerceIn(-4f, 4f)
                                val finalTarget = activeMode.fraction
                                launchSettle(target = finalTarget, initialVelocity = normalizedVelocity)
                            }
                        }
                    }
                },
        )
    }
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
    path.quadraticTo(center.x + innerRadius * 0.45f, center.y - innerRadius * 0.45f, center.x + outerRadius, center.y)
    path.quadraticTo(center.x + innerRadius * 0.45f, center.y + innerRadius * 0.45f, center.x, center.y + outerRadius)
    path.quadraticTo(center.x - innerRadius * 0.45f, center.y + innerRadius * 0.45f, center.x - outerRadius, center.y)
    path.quadraticTo(center.x - innerRadius * 0.45f, center.y - innerRadius * 0.45f, center.x, center.y - outerRadius)
    path.close()
    drawPath(path = path, color = color)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class TigaMorphOutlineShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: androidx.compose.ui.unit.Density,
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
private fun VaultTigaMorphBadge(
    icon: ImageVector,
    targetPolygon: RoundedPolygon,
    containerColor: Color,
    contentColor: Color,
    motionEnabled: Boolean,
    timeScale: Float,
    onMorphActiveChanged: (Boolean) -> Unit,
    size: Dp = 46.dp,
    iconSize: Dp = 22.dp,
) {
    val index = when (targetPolygon) {
        MaterialShapes.Circle -> 0f
        MaterialShapes.Clover4Leaf -> 1f
        else -> 2f
    }
    // One continuous shape axis also retains the live polygon on rapid reversals.
    val position = remember { Animatable(index) }
    val morphs = remember {
        listOf(Morph(MaterialShapes.Circle, MaterialShapes.Clover4Leaf),
            Morph(MaterialShapes.Clover4Leaf, MaterialShapes.Sunny))
    }
    LaunchedEffect(index, motionEnabled, timeScale) {
        onMorphActiveChanged(motionEnabled && position.value != index)
        try {
            if (!motionEnabled) position.snapTo(index)
            else position.animateTo(index, spring(
                dampingRatio = DB_CARD_EXPRESSIVE_DAMPING,
                stiffness = DB_CARD_EXPRESSIVE_STIFFNESS / (timeScale * timeScale),
            ))
        } finally { onMorphActiveChanged(false) }
    }

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                val p = position.value.coerceIn(0f, 2f)
                val segment = if (p < 1f) 0 else 1
                val fraction = p - segment
                shape = TigaMorphOutlineShape(morphs[segment], fraction)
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
