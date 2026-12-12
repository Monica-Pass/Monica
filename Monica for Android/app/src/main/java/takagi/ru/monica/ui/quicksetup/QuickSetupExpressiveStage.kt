package takagi.ru.monica.ui.quicksetup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ColorScheme as MaterialColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.QuickSetupPreset

/**
 * Custom Compose Shape backed by androidx.graphics.shapes.Morph.
 * Renders a smooth geometric interpolation between two MaterialShapes polygons.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal class MorphingPolygonShape(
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
        val bounds = path.getBounds()
        path.translate(size.center - bounds.center)
        return Outline.Generic(path)
    }
}

/**
 * Distinct, content-matched Material 3 Expressive geometric composition for each step.
 * Uses pure solid tonal color roles from Monica's active ColorScheme.
 */
@Immutable
private data class StepSculptureSpec(
    val primaryPolygon: RoundedPolygon,
    val companionPolygon: RoundedPolygon,
    val accentPolygon: RoundedPolygon,
    val icon: ImageVector,
    val companionOffsetX: Dp,
    val companionOffsetY: Dp,
    val accentOffsetX: Dp,
    val accentOffsetY: Dp,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun sculptureSpecFor(
    step: QuickSetupStep,
    stagedPreset: QuickSetupPreset?,
): StepSculptureSpec = when (step) {
    QuickSetupStep.WELCOME -> StepSculptureSpec(
        primaryPolygon = MaterialShapes.Cookie7Sided,
        companionPolygon = MaterialShapes.Clover4Leaf,
        accentPolygon = MaterialShapes.Gem,
        icon = Icons.Rounded.Shield,
        companionOffsetX = (-24).dp,
        companionOffsetY = (-16).dp,
        accentOffsetX = 24.dp,
        accentOffsetY = 18.dp,
    )
    QuickSetupStep.PRESET -> StepSculptureSpec(
        primaryPolygon = presetPolygon(stagedPreset),
        companionPolygon = MaterialShapes.Cookie6Sided,
        accentPolygon = MaterialShapes.Circle,
        icon = stagedPreset?.icon() ?: Icons.Rounded.DashboardCustomize,
        companionOffsetX = 20.dp,
        companionOffsetY = (-14).dp,
        accentOffsetX = (-22).dp,
        accentOffsetY = 16.dp,
    )
    QuickSetupStep.BOTTOM_NAV -> StepSculptureSpec(
        primaryPolygon = MaterialShapes.Cookie9Sided,
        companionPolygon = MaterialShapes.Pentagon,
        accentPolygon = MaterialShapes.Clover4Leaf,
        icon = Icons.Rounded.Widgets,
        companionOffsetX = (-20).dp,
        companionOffsetY = 14.dp,
        accentOffsetX = 22.dp,
        accentOffsetY = (-14).dp,
    )
    QuickSetupStep.CUSTOMIZE -> StepSculptureSpec(
        primaryPolygon = MaterialShapes.SoftBurst,
        companionPolygon = MaterialShapes.Sunny,
        accentPolygon = MaterialShapes.Circle,
        icon = Icons.Rounded.Palette,
        companionOffsetX = 22.dp,
        companionOffsetY = 14.dp,
        accentOffsetX = (-20).dp,
        accentOffsetY = (-14).dp,
    )
    QuickSetupStep.SECURITY -> StepSculptureSpec(
        primaryPolygon = MaterialShapes.Pentagon,
        companionPolygon = MaterialShapes.Gem,
        accentPolygon = MaterialShapes.Cookie6Sided,
        icon = Icons.Rounded.Lock,
        companionOffsetX = (-18).dp,
        companionOffsetY = (-14).dp,
        accentOffsetX = 20.dp,
        accentOffsetY = 14.dp,
    )
    QuickSetupStep.DATA_IMPORT -> StepSculptureSpec(
        primaryPolygon = MaterialShapes.Gem,
        companionPolygon = MaterialShapes.Clover4Leaf,
        accentPolygon = MaterialShapes.Cookie6Sided,
        icon = Icons.Rounded.CloudSync,
        companionOffsetX = 20.dp,
        companionOffsetY = (-14).dp,
        accentOffsetX = (-20).dp,
        accentOffsetY = 14.dp,
    )
    QuickSetupStep.DEFAULT_DATABASE -> StepSculptureSpec(
        primaryPolygon = MaterialShapes.Pill,
        companionPolygon = MaterialShapes.Pentagon,
        accentPolygon = MaterialShapes.Circle,
        icon = Icons.Rounded.Storage,
        companionOffsetX = (-22).dp,
        companionOffsetY = 14.dp,
        accentOffsetX = 20.dp,
        accentOffsetY = (-16).dp,
    )
    QuickSetupStep.READY -> StepSculptureSpec(
        primaryPolygon = MaterialShapes.Sunny,
        companionPolygon = MaterialShapes.Cookie7Sided,
        accentPolygon = MaterialShapes.SoftBurst,
        icon = Icons.Rounded.Check,
        companionOffsetX = (-20).dp,
        companionOffsetY = (-14).dp,
        accentOffsetX = 22.dp,
        accentOffsetY = 14.dp,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun presetPolygon(preset: QuickSetupPreset?): RoundedPolygon = when (preset) {
    QuickSetupPreset.BITWARDEN_PREVIEW -> MaterialShapes.Clover4Leaf
    QuickSetupPreset.BITWARDEN_LIST -> MaterialShapes.Cookie6Sided
    QuickSetupPreset.AUTHENTICATOR -> MaterialShapes.SoftBurst
    QuickSetupPreset.PAGED -> MaterialShapes.Cookie7Sided
    QuickSetupPreset.EVERYDAY -> MaterialShapes.Sunny
    QuickSetupPreset.MINIMAL -> MaterialShapes.Pentagon
    null -> MaterialShapes.Gem
}

@Immutable
private data class StepStageColors(
    val container: Color,
    val onContainer: Color,
    val primaryFill: Color,
    val onPrimaryFill: Color,
    val companionFill: Color,
    val accentFill: Color,
)

private fun stageColorsFor(
    step: QuickSetupStep,
    colors: MaterialColorScheme,
): StepStageColors = when (step) {
    QuickSetupStep.WELCOME -> StepStageColors(
        container = colors.primaryContainer,
        onContainer = colors.onPrimaryContainer,
        primaryFill = colors.primary,
        onPrimaryFill = colors.onPrimary,
        companionFill = colors.tertiaryContainer,
        accentFill = colors.secondaryContainer,
    )
    QuickSetupStep.PRESET -> StepStageColors(
        container = colors.secondaryContainer,
        onContainer = colors.onSecondaryContainer,
        primaryFill = colors.primary,
        onPrimaryFill = colors.onPrimary,
        companionFill = colors.tertiaryContainer,
        accentFill = colors.primaryContainer,
    )
    QuickSetupStep.BOTTOM_NAV -> StepStageColors(
        container = colors.tertiaryContainer,
        onContainer = colors.onTertiaryContainer,
        primaryFill = colors.tertiary,
        onPrimaryFill = colors.onTertiary,
        companionFill = colors.primaryContainer,
        accentFill = colors.secondaryContainer,
    )
    QuickSetupStep.CUSTOMIZE -> StepStageColors(
        container = colors.primaryContainer,
        onContainer = colors.onPrimaryContainer,
        primaryFill = colors.primary,
        onPrimaryFill = colors.onPrimary,
        companionFill = colors.tertiary,
        accentFill = colors.secondaryContainer,
    )
    QuickSetupStep.SECURITY -> StepStageColors(
        container = colors.surfaceContainerHigh,
        onContainer = colors.onSurface,
        primaryFill = colors.primary,
        onPrimaryFill = colors.onPrimary,
        companionFill = colors.secondaryContainer,
        accentFill = colors.tertiaryContainer,
    )
    QuickSetupStep.DEFAULT_DATABASE, QuickSetupStep.DATA_IMPORT -> StepStageColors(
        container = colors.secondaryContainer,
        onContainer = colors.onSecondaryContainer,
        primaryFill = colors.secondary,
        onPrimaryFill = colors.onSecondary,
        companionFill = colors.primaryContainer,
        accentFill = colors.tertiaryContainer,
    )
    QuickSetupStep.READY -> StepStageColors(
        container = colors.tertiaryContainer,
        onContainer = colors.onTertiaryContainer,
        primaryFill = colors.primary,
        onPrimaryFill = colors.onPrimary,
        companionFill = colors.primaryContainer,
        accentFill = colors.secondaryContainer,
    )
}

/**
 * Persistent Material 3 Expressive stage anchored across all 7 Quick Setup steps.
 *
 * - On Welcome: blooms into a sculptural brand hero with 3 solid M3E shapes and context badge.
 * - On Steps 2–7: smoothly contracts into a dense, sculptural step stage whose polygons
 *   genuinely morph (androidx.graphics.shapes.Morph), rotate directionally (RTL-aware),
 *   and re-tint on every step transition, preset pick, or color scheme change.
 * - All animations are strictly event-triggered and settle to rest with zero idle loops.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickSetupExpressiveStage(
    step: QuickSetupStep,
    travelDirection: Int,
    revisit: Boolean,
    stagedPreset: QuickSetupPreset?,
    colorPulseKey: Int,
    onJumpToSummary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val motion = LocalQuickSetupMotion.current
    val colors = MaterialTheme.colorScheme
    val layoutDirection = LocalLayoutDirection.current
    val fontScale = LocalDensity.current.fontScale
    val largeText = fontScale >= 1.3f
    val visualDir = if (layoutDirection == LayoutDirection.Rtl) -travelDirection else travelDirection

    val spec = remember(step, stagedPreset) { sculptureSpecFor(step, stagedPreset) }
    val palette = stageColorsFor(step, colors)
    val isWelcome = step == QuickSetupStep.WELCOME
    val compactHeroPadding = if (fontScale >= 1.45f) 14.dp else 18.dp

    val containerBg by animateColorAsState(
        targetValue = palette.container,
        animationSpec = if (motionEnabled) motion.defaultEffectsSpec() else snap(),
        label = "stageContainerBg",
    )
    val onContainerFg by animateColorAsState(
        targetValue = palette.onContainer,
        animationSpec = if (motionEnabled) motion.defaultEffectsSpec() else snap(),
        label = "stageOnContainerFg",
    )
    val primaryFill by animateColorAsState(
        targetValue = palette.primaryFill,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "stagePrimaryFill",
    )
    val onPrimaryFill by animateColorAsState(
        targetValue = palette.onPrimaryFill,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "stageOnPrimaryFill",
    )
    val companionFill by animateColorAsState(
        targetValue = palette.companionFill,
        animationSpec = if (motionEnabled) motion.defaultEffectsSpec() else snap(),
        label = "stageCompanionFill",
    )
    val accentFill by animateColorAsState(
        targetValue = palette.accentFill,
        animationSpec = if (motionEnabled) motion.defaultEffectsSpec() else snap(),
        label = "stageAccentFill",
    )

    val cornerRadius by animateDpAsState(
        targetValue = if (isWelcome) 28.dp else 22.dp,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "stageCornerRadius",
    )

    val sizeSpec = if (motionEnabled) {
        motion.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
    } else {
        snap()
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("quick_setup_expressive_stage"),
        shape = RoundedCornerShape(cornerRadius),
        color = containerBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = sizeSpec)
                .padding(
                    horizontal = if (isWelcome) compactHeroPadding else 14.dp,
                    vertical = if (isWelcome) compactHeroPadding else 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(if (isWelcome) 10.dp else 0.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MorphingSculptureCluster(
                    spec = spec,
                    isHero = isWelcome,
                    visualDir = visualDir,
                    pulseKey = colorPulseKey,
                    primaryFill = primaryFill,
                    onPrimaryFill = onPrimaryFill,
                    companionFill = companionFill,
                    accentFill = accentFill,
                    motionEnabled = motionEnabled,
                    motion = motion,
                )

                // Step copy with directional expressive shared-axis cross-transition
                AnimatedContent(
                    targetState = Pair(step, revisit),
                    transitionSpec = {
                        if (!motionEnabled) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val dir = if (targetState.first.ordinal >= initialState.first.ordinal) {
                                if (layoutDirection == LayoutDirection.Rtl) -1 else 1
                            } else {
                                if (layoutDirection == LayoutDirection.Rtl) 1 else -1
                            }
                            val slideIn = slideInHorizontally(
                                animationSpec = motion.defaultSpatialSpec<IntOffset>(),
                                initialOffsetX = { (it * 0.22f * dir).toInt() },
                            )
                            val slideOut = slideOutHorizontally(
                                animationSpec = motion.fastSpatialSpec<IntOffset>(),
                                targetOffsetX = { (-it * 0.16f * dir).toInt() },
                            )
                            (slideIn + fadeIn(motion.fastEffectsSpec()))
                                .togetherWith(slideOut + fadeOut(motion.fastEffectsSpec()))
                        }
                    },
                    label = "stageHeadlineTransition",
                    modifier = Modifier.weight(1f),
                ) { (targetStep, isRevisit) ->
                    if (targetStep == QuickSetupStep.WELCOME) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            val identity: @Composable () -> Unit = {
                                Text(
                                    text = "Monica",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = onContainerFg,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = colors.surfaceContainerLowest,
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (isRevisit) R.string.re_quick_init_title else R.string.quick_init_section_title,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary,
                                        maxLines = if (largeText) 2 else 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            if (largeText) {
                                identity()
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    identity()
                                }
                            }
                            Text(
                                text = stringResource(
                                    if (isRevisit) R.string.qs_welcome_heading else R.string.qs_welcome_heading,
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = onContainerFg,
                            )
                        }
                    } else {
                        val titleRes = if (targetStep == QuickSetupStep.READY && isRevisit) {
                            R.string.qs_chip_ready
                        } else {
                            targetStep.titleRes
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = onContainerFg,
                                maxLines = if (largeText) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                            if (!largeText) {
                                Text(
                                    text = stringResource(targetStep.subtitleRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onContainerFg.copy(alpha = 0.84f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if (!isWelcome && largeText) {
                Text(
                    text = stringResource(step.subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainerFg.copy(alpha = 0.84f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            // Welcome-only description and revisit shortcut (cleanly collapses on steps 2..7)
            AnimatedVisibility(
                visible = isWelcome,
                enter = if (motionEnabled) {
                    expandVertically(motion.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()) +
                        fadeIn(motion.fastEffectsSpec())
                } else {
                    EnterTransition.None
                },
                exit = if (motionEnabled) {
                    shrinkVertically(motion.fastSpatialSpec<androidx.compose.ui.unit.IntSize>()) +
                        fadeOut(motion.fastEffectsSpec())
                } else {
                    ExitTransition.None
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(
                            if (revisit) R.string.qs_keep_layout_desc else R.string.qs_welcome_description,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onContainerFg.copy(alpha = 0.86f),
                    )
                    if (revisit) {
                        FilledTonalButton(
                            onClick = onJumpToSummary,
                            shape = CircleShape,
                            modifier = Modifier.testTag("quick_setup_jump_ready"),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.qs_chip_ready),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Multi-layer MaterialShapes morphing cluster:
 * - Primary sculptural polygon morphs smoothly via androidx.graphics.shapes.Morph,
 *   rotates directionally on step change, and pops gently on color/preset triggers.
 * - Companion & accent polygons morph independently and glide into their new relative
 *   positions so each step has a genuinely distinct geometric composition.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MorphingSculptureCluster(
    spec: StepSculptureSpec,
    isHero: Boolean,
    visualDir: Int,
    pulseKey: Int,
    primaryFill: Color,
    onPrimaryFill: Color,
    companionFill: Color,
    accentFill: Color,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    // Primary polygon morph state
    var prevPrimary by remember { mutableStateOf(spec.primaryPolygon) }
    var activePrimary by remember { mutableStateOf(spec.primaryPolygon) }
    val primaryMorphProgress = remember { Animatable(1f) }
    val primaryRotation = remember { Animatable(0f) }
    val primaryScale = remember { Animatable(1f) }

    // Companion polygon morph state
    var prevCompanion by remember { mutableStateOf(spec.companionPolygon) }
    var activeCompanion by remember { mutableStateOf(spec.companionPolygon) }
    val companionMorphProgress = remember { Animatable(1f) }
    val companionRotation = remember { Animatable(0f) }

    // Accent polygon morph state
    var prevAccent by remember { mutableStateOf(spec.accentPolygon) }
    var activeAccent by remember { mutableStateOf(spec.accentPolygon) }
    val accentMorphProgress = remember { Animatable(1f) }

    val primarySize by animateDpAsState(
        targetValue = if (isHero) 56.dp else 46.dp,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "clusterPrimarySize",
    )
    val companionSize by animateDpAsState(
        targetValue = if (isHero) 28.dp else 22.dp,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "clusterCompanionSize",
    )
    val accentSize by animateDpAsState(
        targetValue = if (isHero) 20.dp else 15.dp,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "clusterAccentSize",
    )
    val companionOffsetX by animateDpAsState(
        targetValue = spec.companionOffsetX * if (isHero) 1f else 0.78f,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "clusterCompanionX",
    )
    val companionOffsetY by animateDpAsState(
        targetValue = spec.companionOffsetY * if (isHero) 1f else 0.78f,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "clusterCompanionY",
    )
    val accentOffsetX by animateDpAsState(
        targetValue = spec.accentOffsetX * if (isHero) 1f else 0.78f,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "clusterAccentX",
    )
    val accentOffsetY by animateDpAsState(
        targetValue = spec.accentOffsetY * if (isHero) 1f else 0.78f,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "clusterAccentY",
    )

    val spatialSpec = remember(motion) { motion.defaultSpatialSpec<Float>() }
    val fastSpatialSpec = remember(motion) { motion.fastSpatialSpec<Float>() }
    val secondarySpring = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 340f) }

    LaunchedEffect(spec.primaryPolygon, spec.companionPolygon, spec.accentPolygon, motionEnabled) {
        val primaryChanged = spec.primaryPolygon != activePrimary
        val companionChanged = spec.companionPolygon != activeCompanion
        val accentChanged = spec.accentPolygon != activeAccent
        if (!primaryChanged && !companionChanged && !accentChanged) return@LaunchedEffect

        if (primaryChanged) {
            prevPrimary = activePrimary
            activePrimary = spec.primaryPolygon
        }
        if (companionChanged) {
            prevCompanion = activeCompanion
            activeCompanion = spec.companionPolygon
        }
        if (accentChanged) {
            prevAccent = activeAccent
            activeAccent = spec.accentPolygon
        }

        if (!motionEnabled) {
            primaryMorphProgress.snapTo(1f)
            companionMorphProgress.snapTo(1f)
            accentMorphProgress.snapTo(1f)
            primaryRotation.snapTo(0f)
            companionRotation.snapTo(0f)
            primaryScale.snapTo(1f)
            return@LaunchedEffect
        }

        val dir = if (visualDir == 0) 1 else visualDir
        launch {
            if (primaryChanged) {
                primaryMorphProgress.snapTo(0f)
                primaryMorphProgress.animateTo(1f, animationSpec = spatialSpec)
            }
        }
        launch {
            primaryScale.snapTo(0.84f)
            primaryScale.animateTo(1f, animationSpec = spatialSpec)
        }
        launch {
            primaryRotation.animateTo(
                targetValue = primaryRotation.targetValue + 32f * dir,
                animationSpec = spatialSpec,
            )
        }
        launch {
            if (companionChanged) {
                companionMorphProgress.snapTo(0f)
                companionMorphProgress.animateTo(1f, animationSpec = secondarySpring)
            }
        }
        launch {
            companionRotation.animateTo(
                targetValue = companionRotation.targetValue - 40f * dir,
                animationSpec = secondarySpring,
            )
        }
        launch {
            if (accentChanged) {
                accentMorphProgress.snapTo(0f)
                accentMorphProgress.animateTo(1f, animationSpec = fastSpatialSpec)
            }
        }
    }

    // Color scheme change pulse (clear trigger, settles cleanly)
    LaunchedEffect(pulseKey) {
        if (pulseKey == 0 || !motionEnabled) return@LaunchedEffect
        launch {
            primaryScale.snapTo(0.88f)
            primaryScale.animateTo(1f, animationSpec = spatialSpec)
        }
        launch {
            primaryRotation.animateTo(
                targetValue = primaryRotation.targetValue + 24f,
                animationSpec = spatialSpec,
            )
        }
    }

    val primaryMorph = remember(prevPrimary, activePrimary) {
        if (prevPrimary === activePrimary) null else Morph(prevPrimary, activePrimary)
    }
    val companionMorph = remember(prevCompanion, activeCompanion) {
        if (prevCompanion === activeCompanion) null else Morph(prevCompanion, activeCompanion)
    }
    val accentMorph = remember(prevAccent, activeAccent) {
        if (prevAccent === activeAccent) null else Morph(prevAccent, activeAccent)
    }
    val primaryRestShape = activePrimary.toShape()
    val companionRestShape = activeCompanion.toShape()
    val accentRestShape = activeAccent.toShape()

    val frameWidth by animateDpAsState(
        targetValue = if (isHero) 76.dp else 62.dp,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "clusterFrameW",
    )
    val frameHeight by animateDpAsState(
        targetValue = if (isHero) 72.dp else 56.dp,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "clusterFrameH",
    )

    Box(
        modifier = Modifier.size(width = frameWidth, height = frameHeight),
        contentAlignment = Alignment.Center,
    ) {
        // Companion geometric shape (behind primary)
        Box(
            modifier = Modifier
                .offset(x = companionOffsetX, y = companionOffsetY)
                .size(companionSize)
                .graphicsLayer {
                    rotationZ = companionRotation.value
                    shape = companionMorph?.let { MorphingPolygonShape(it, companionMorphProgress.value) }
                        ?: companionRestShape
                    clip = true
                }
                .background(companionFill),
        )

        // Secondary micro-accent geometric shape (opposing corner)
        Box(
            modifier = Modifier
                .offset(x = accentOffsetX, y = accentOffsetY)
                .size(accentSize)
                .graphicsLayer {
                    shape = accentMorph?.let { MorphingPolygonShape(it, accentMorphProgress.value) }
                        ?: accentRestShape
                    clip = true
                }
                .background(accentFill),
        )

        // Primary morphing sculptural emblem
        Box(
            modifier = Modifier
                .size(primarySize)
                .graphicsLayer {
                    scaleX = primaryScale.value
                    scaleY = primaryScale.value
                    rotationZ = primaryRotation.value
                    shape = primaryMorph?.let { MorphingPolygonShape(it, primaryMorphProgress.value) }
                        ?: primaryRestShape
                    clip = true
                }
                .background(primaryFill),
            contentAlignment = Alignment.Center,
        ) {
            // Counter-rotate icon so the symbol always stays upright and readable
            AnimatedContent(
                targetState = spec.icon,
                transitionSpec = {
                    if (!motionEnabled) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (scaleIn(motion.fastSpatialSpec(), initialScale = 0.65f) + fadeIn(motion.fastEffectsSpec()))
                            .togetherWith(
                                scaleOut(motion.fastSpatialSpec(), targetScale = 0.72f) + fadeOut(motion.fastEffectsSpec()),
                            )
                    }
                },
                label = "stageIconSwap",
            ) { icon ->
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = onPrimaryFill,
                    modifier = Modifier
                        .size(if (isHero) 26.dp else 22.dp)
                        .graphicsLayer { rotationZ = -primaryRotation.value },
                )
            }
        }
    }
}

/**
 * Choreographed M3 Expressive step content transition:
 * directional shared-axis slide + subtle spatial depth scale + crisp fade.
 * Automatically mirrors in RTL and snaps cleanly when reduced motion is enabled.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun expressiveStepContentTransition(
    forward: Boolean,
    layoutDirection: LayoutDirection,
    motionEnabled: Boolean,
    motion: MotionScheme,
): androidx.compose.animation.ContentTransform {
    if (!motionEnabled) {
        return EnterTransition.None togetherWith ExitTransition.None
    }
    val dir = (if (forward) 1 else -1) * (if (layoutDirection == LayoutDirection.Rtl) -1 else 1)
    val enterSlide = slideInHorizontally(
        animationSpec = motion.defaultSpatialSpec<IntOffset>(),
        initialOffsetX = { (it * 0.28f * dir).toInt() },
    )
    val enterScale = scaleIn(
        animationSpec = motion.defaultSpatialSpec(),
        initialScale = 0.94f,
        transformOrigin = TransformOrigin(0.5f, 0.12f),
    )
    val enterFade = fadeIn(animationSpec = motion.fastEffectsSpec())

    val exitSlide = slideOutHorizontally(
        animationSpec = motion.fastSpatialSpec<IntOffset>(),
        targetOffsetX = { (-it * 0.20f * dir).toInt() },
    )
    val exitScale = scaleOut(
        animationSpec = motion.fastSpatialSpec(),
        targetScale = 0.96f,
        transformOrigin = TransformOrigin(0.5f, 0.12f),
    )
    val exitFade = fadeOut(animationSpec = motion.fastEffectsSpec())

    return (enterSlide + enterScale + enterFade).togetherWith(exitSlide + exitScale + exitFade)
}

/** Expressive M3E icon badge that morphs cleanly between an active polygon and a calm circle. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveMorphIconBadge(
    icon: ImageVector,
    active: Boolean,
    activePolygon: RoundedPolygon,
    activeContainer: Color,
    activeContent: Color,
    inactiveContainer: Color,
    inactiveContent: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val motion = LocalQuickSetupMotion.current
    val progress = remember { Animatable(if (active) 1f else 0f) }

    LaunchedEffect(active, motionEnabled) {
        val target = if (active) 1f else 0f
        if (motionEnabled) {
            progress.animateTo(target, animationSpec = motion.fastSpatialSpec())
        } else {
            progress.snapTo(target)
        }
    }

    val morph = remember(activePolygon) { Morph(MaterialShapes.Circle, activePolygon) }
    val bg by animateColorAsState(
        targetValue = if (active) activeContainer else inactiveContainer,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "morphBadgeBg",
    )
    val fg by animateColorAsState(
        targetValue = if (active) activeContent else inactiveContent,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "morphBadgeFg",
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                shape = MorphingPolygonShape(morph, progress.value)
                clip = true
            }
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Compact shaped badge for static distinct M3E iconography across groups & tiles. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShapedIconBadge(
    icon: ImageVector,
    polygon: RoundedPolygon,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    Surface(
        modifier = modifier.size(size),
        shape = polygon.toShape(),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
