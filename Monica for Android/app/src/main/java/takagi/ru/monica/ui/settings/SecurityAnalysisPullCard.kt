package takagi.ru.monica.ui.settings

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.lerp
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

internal val SecurityAnalysisPullTriggerDistance = 72.dp
internal val SecurityAnalysisPullMaxDistance = 112.dp

private const val SecurityAnalysisPullEmblemTag = "settings_analysis_pull_emblem"
private const val SecurityAnalysisPullTitleTag = "settings_analysis_pull_title"

// Material 3 Expressive arc & spatial curves for reversible pull choreography.
private val EmblemSizeEasing = CubicBezierEasing(0.40f, 0.0f, 0.30f, 1.0f)
private val TitleArcXEasing = CubicBezierEasing(0.36f, 0.0f, 0.20f, 1.0f)
private val TitleArcYEasing = CubicBezierEasing(0.27f, 0.38f, 0.30f, 1.0f)

private const val SlotBackdrop = 0
private const val SlotEmblem = 1
private const val SlotTitle = 2
private const val SlotCompactDescription = 3
private const val SlotCompactChevron = 4
private const val SlotExpandedHint = 5

internal fun calculateSecurityAnalysisPullProgress(
    currentOffset: Float,
    triggerDistance: Float
): Float {
    if (triggerDistance <= 0f) return 0f
    return (currentOffset / triggerDistance).coerceIn(0f, 1f)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SecurityAnalysisPullCard(
    pullOffset: Float,
    triggerDistance: Float,
    isArmed: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val compactLayout = LocalDensity.current.fontScale >= 1.35f
    val motionEnabled = localExpressiveMotionEnabled()

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val progress = calculateSecurityAnalysisPullProgress(
        currentOffset = pullOffset,
        triggerDistance = triggerDistance
    )
    val compactIconSize = if (compactLayout) 22.dp else 25.dp

    // Pure stateless functions of progress guarantee an identical reversible path on pull-up.
    // Start moving immediately, but let the title leave the row before the shield crosses it.
    val emblemXProgress = 0.08f * progress + 0.92f * smoothstep(0.25f, 1f, progress)
    val emblemSizeProgress = if (motionEnabled) EmblemSizeEasing.transform(progress) else progress
    val titleXProgress = if (motionEnabled) TitleArcXEasing.transform(progress) else progress
    val titleYProgress = TitleArcYEasing.transform(progress)

    val compactDescExit = smoothstep(0.0f, 0.24f, progress)
    val compactDescAlpha = (1f - compactDescExit).coerceIn(0f, 1f)
    val compactChevronExit = smoothstep(0.0f, 0.28f, progress)
    val compactChevronAlpha = (1f - compactChevronExit).coerceIn(0f, 1f)

    val restingCornerRadius by animateDpAsState(
        targetValue = if (isPressed && motionEnabled) 22.dp else 28.dp,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.72f, stiffness = 550f) else snap(),
        label = "analysisCardCorner",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && motionEnabled && progress <= 0.001f) 0.985f else 1f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.75f, stiffness = 600f) else snap(),
        label = "analysisCardScale",
    )
    val emblemPressRotation by animateFloatAsState(
        targetValue = if (isPressed && motionEnabled && progress <= 0.001f) 8f else 0f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.70f, stiffness = 520f) else snap(),
        label = "analysisEmblemRotation",
    )

    val cornerRadius = restingCornerRadius + 16.dp * progress
    val startContainer = lerp(
        colors.surfaceContainerHigh,
        colors.primaryContainer,
        progress
    )
    val restingEndContainer = lerp(
        colors.surfaceContainerHigh,
        colors.primaryContainer,
        if (isDark) 0.36f else 0.56f
    )
    val endContainer = lerp(restingEndContainer, colors.primaryContainer, progress)
    val gradientColors = if (isRtl) listOf(endContainer, startContainer) else listOf(startContainer, endContainer)
    val foregroundColor = lerp(
        colors.onSurface,
        colors.onPrimaryContainer,
        progress
    )
    val emblemContainerColor = lerp(
        colors.primaryContainer,
        colors.primary.copy(alpha = 0.14f),
        emblemSizeProgress
    )

    val compactTitleStyle = MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        textAlign = TextAlign.Center,
    )
    val expandedTitleStyle = MaterialTheme.typography.headlineSmall.copy(
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
    val currentIconSize = lerp(compactIconSize, 40.dp, emblemSizeProgress)

    val emblemShape = MaterialShapes.Sunny.toShape()
    val primaryBackdropShape = MaterialShapes.Clover4Leaf.toShape()
    val secondaryBackdropShape = MaterialShapes.Sunny.toShape()
    val rtlSign = if (isRtl) -1f else 1f

    val securityTitle = stringResource(R.string.security_analysis)
    val securityDescription = stringResource(R.string.security_analysis_description)
    val pullHint = stringResource(R.string.security_analysis_pull_hint)
    val releaseHint = stringResource(R.string.security_analysis_pull_release)
    val hintText = if (isArmed) releaseHint else pullHint

    Card(
        onClick = onOpen,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clearAndSetSemantics {
                contentDescription = "$securityTitle. $securityDescription. $hintText"
                role = Role.Button
                onClick(label = securityTitle) {
                    onOpen()
                    true
                }
            },
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = startContainer,
            contentColor = foregroundColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        interactionSource = interactionSource
    ) {
        SecurityAnalysisPullLayout(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(gradientColors)),
            progress = progress,
            emblemXProgress = emblemXProgress,
            emblemSizeProgress = emblemSizeProgress,
            titleXProgress = titleXProgress,
            titleYProgress = titleYProgress,
            compactLayout = compactLayout,
            titleText = securityTitle,
            compactTitleStyle = compactTitleStyle,
            expandedTitleStyle = expandedTitleStyle,
            showCompactDescription = compactDescAlpha > 0.005f,
            showCompactChevron = compactChevronAlpha > 0.005f,
            backdrop = {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .graphicsLayer {
                                val drift = if (motionEnabled) progress else 0f
                                translationX = rtlSign * (24.dp.toPx() - 4.dp.toPx() * drift)
                                translationY = 14.dp.toPx() + 6.dp.toPx() * drift
                                rotationZ = (14f + 12f * drift) * rtlSign
                                val scale = 1f + 0.08f * drift
                                scaleX = scale
                                scaleY = scale
                            }
                            .size(116.dp)
                            .background(
                                color = colors.primary.copy(alpha = if (isDark) 0.14f else 0.08f),
                                shape = primaryBackdropShape,
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .graphicsLayer {
                                val drift = if (motionEnabled) progress else 0f
                                translationX = rtlSign * ((-46).dp.toPx() + 6.dp.toPx() * drift)
                                translationY = (-18).dp.toPx() + 8.dp.toPx() * drift
                                rotationZ = (-12f - 18f * drift) * rtlSign
                            }
                            .size(46.dp)
                            .background(
                                color = colors.secondary.copy(alpha = if (isDark) 0.12f else 0.07f),
                                shape = secondaryBackdropShape,
                            ),
                    )
                }
            },
            emblem = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(SecurityAnalysisPullEmblemTag),
                    contentAlignment = Alignment.Center,
                ) {
                    // Rotating the 12-petal Sunny halo by one 30-degree pitch keeps endpoint orientation identical.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val pullSpin = if (motionEnabled) 30f * emblemXProgress else 0f
                                rotationZ = (emblemPressRotation + pullSpin) * rtlSign
                            }
                            .background(
                                color = emblemContainerColor,
                                shape = emblemShape,
                            ),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier
                            .size(currentIconSize)
                            .graphicsLayer { rotationZ = emblemPressRotation * rtlSign },
                    )
                }
            },
            title = {
                Text(
                    text = securityTitle,
                    style = lerp(compactTitleStyle, expandedTitleStyle, emblemSizeProgress),
                    color = foregroundColor,
                    modifier = Modifier.testTag(SecurityAnalysisPullTitleTag),
                )
            },
            compactDescription = {
                Text(
                    text = securityDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        alpha = compactDescAlpha
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                )
            },
            compactChevron = {
                Surface(
                    modifier = Modifier
                        .size(if (compactLayout) 30.dp else 34.dp)
                        .graphicsLayer {
                            alpha = compactChevronAlpha
                            if (motionEnabled) {
                                val scale = lerpFloat(1f, 0.82f, compactChevronExit)
                                scaleX = scale
                                scaleY = scale
                                translationX = rtlSign * 8.dp.toPx() * compactChevronExit
                            }
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                    shape = CircleShape,
                    color = colors.onSurface.copy(alpha = if (isDark) 0.10f else 0.07f),
                    contentColor = colors.onSurfaceVariant,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            },
            expandedHint = {
                SecurityAnalysisPullHint(
                    pullHint = pullHint,
                    releaseHint = releaseHint,
                    isArmed = isArmed,
                    color = foregroundColor.copy(alpha = 0.78f),
                )
            },
        )
    }
}

/**
 * Measures both endpoints before laying out the current height, while driving a single shared
 * emblem and single shared title continuously between their compact and expanded coordinates.
 */
@Composable
private fun SecurityAnalysisPullLayout(
    progress: Float,
    emblemXProgress: Float,
    emblemSizeProgress: Float,
    titleXProgress: Float,
    titleYProgress: Float,
    compactLayout: Boolean,
    titleText: String,
    compactTitleStyle: TextStyle,
    expandedTitleStyle: TextStyle,
    showCompactDescription: Boolean,
    showCompactChevron: Boolean,
    modifier: Modifier,
    backdrop: @Composable () -> Unit,
    emblem: @Composable () -> Unit,
    title: @Composable () -> Unit,
    compactDescription: @Composable () -> Unit,
    compactChevron: @Composable () -> Unit,
    expandedHint: @Composable () -> Unit,
) {
    val textMeasurer = rememberTextMeasurer()
    Layout(
        contents = listOf(
            backdrop,
            emblem,
            title,
            compactDescription,
            compactChevron,
            expandedHint,
        ),
        modifier = modifier.clipToBounds(),
    ) { measurables, constraints ->
        val hasBoundedWidth = constraints.hasBoundedWidth
        val availableWidth = if (hasBoundedWidth) constraints.maxWidth else Constraints.Infinity

        val compactHorizontalPaddingPx = (if (compactLayout) 14.dp else 18.dp).roundToPx()
        val compactVerticalPaddingPx = (if (compactLayout) 16.dp else 18.dp).roundToPx()
        val compactEmblemSizePx = (if (compactLayout) 46.dp else 52.dp).roundToPx()
        val expandedEmblemSizePx = 72.dp.roundToPx()
        val compactEmblemTextGapPx = (if (compactLayout) 12.dp else 14.dp).roundToPx()
        val compactTitleDescGapPx = 3.dp.roundToPx()
        val compactChevronGapPx = 10.dp.roundToPx()
        val expandedHorizontalPaddingPx = 20.dp.roundToPx()
        val expandedVerticalPaddingPx = 16.dp.roundToPx()
        val expandedEmblemTitleGapPx = 16.dp.roundToPx()
        val expandedTitleHintGapPx = 8.dp.roundToPx()

        val chevronPlaceable = measurables[SlotCompactChevron].single().measure(
            Constraints(
                minWidth = 0,
                maxWidth = availableWidth,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            )
        )

        val rowTextMaxWidth = if (hasBoundedWidth) {
            (
                constraints.maxWidth -
                    compactHorizontalPaddingPx * 2 -
                    compactEmblemSizePx -
                    compactEmblemTextGapPx -
                    compactChevronGapPx -
                    chevronPlaceable.width
                ).coerceAtLeast(1)
        } else {
            Constraints.Infinity
        }
        val expandedContentMaxWidth = if (hasBoundedWidth) {
            (constraints.maxWidth - expandedHorizontalPaddingPx * 2).coerceAtLeast(1)
        } else {
            Constraints.Infinity
        }
        // Give long titles more width when a narrow row would split them across several lines.
        val rowTitle = textMeasurer.measure(
            text = titleText,
            style = compactTitleStyle,
            constraints = Constraints(maxWidth = rowTextMaxWidth),
        )
        // At large type, even a two-line row title can cross the shield as its width changes.
        // Start with the title below the shield so both can travel to the centered stack.
        val stackedCompact = hasBoundedWidth && rowTitle.lineCount > (if (compactLayout) 1 else 2)
        val compactTextColumnMaxWidth = if (stackedCompact) {
            (constraints.maxWidth - compactHorizontalPaddingPx * 2).coerceAtLeast(1)
        } else {
            rowTextMaxWidth
        }
        val compactTitleSize = if (stackedCompact) {
            textMeasurer.measure(
                text = titleText,
                style = compactTitleStyle,
                constraints = Constraints(maxWidth = compactTextColumnMaxWidth),
            ).size
        } else {
            rowTitle.size
        }
        // These endpoint measurements do not render another title. The shared node reflows
        // into the expanded width without making the card's height depend on an intermediate wrap.
        val expandedTitleSize = textMeasurer.measure(
            text = titleText,
            style = expandedTitleStyle,
            constraints = Constraints(maxWidth = expandedContentMaxWidth),
        ).size
        val descriptionPlaceable = measurables[SlotCompactDescription].single().measure(
            Constraints(
                minWidth = 0,
                maxWidth = compactTextColumnMaxWidth,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            )
        )
        val hintPlaceable = measurables[SlotExpandedHint].single().measure(
            Constraints(
                minWidth = 0,
                maxWidth = expandedContentMaxWidth,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            )
        )

        val currentEmblemSizePx = lerpFloat(
            compactEmblemSizePx.toFloat(),
            expandedEmblemSizePx.toFloat(),
            emblemSizeProgress
        ).roundToInt().coerceAtLeast(1)
        val emblemPlaceable = measurables[SlotEmblem].single().measure(
            Constraints.fixed(currentEmblemSizePx, currentEmblemSizePx)
        )

        val compactTextBlockWidth = maxOf(compactTitleSize.width, descriptionPlaceable.width)
        val compactNaturalWidth = compactHorizontalPaddingPx * 2 + compactEmblemSizePx +
            compactEmblemTextGapPx + compactTextBlockWidth + compactChevronGapPx + chevronPlaceable.width
        val expandedNaturalWidth = expandedHorizontalPaddingPx * 2 +
            maxOf(expandedEmblemSizePx, expandedTitleSize.width, hintPlaceable.width)
        val width = constraints.constrainWidth(
            if (hasBoundedWidth) constraints.maxWidth else maxOf(compactNaturalWidth, expandedNaturalWidth)
        )

        val compactTextColumnHeight = compactTitleSize.height +
            compactTitleDescGapPx +
            descriptionPlaceable.height
        val compactHeaderHeight = maxOf(compactEmblemSizePx, chevronPlaceable.height)
        val compactStackGap = 8.dp.roundToPx()
        val compactContentHeight = if (stackedCompact) {
            compactHeaderHeight + compactStackGap + compactTextColumnHeight
        } else {
            maxOf(compactHeaderHeight, compactTextColumnHeight)
        }
        val compactNaturalHeight = compactContentHeight + compactVerticalPaddingPx * 2

        val expandedStackHeight = expandedEmblemSizePx +
            expandedEmblemTitleGapPx +
            expandedTitleSize.height +
            expandedTitleHintGapPx +
            hintPlaceable.height
        val expandedNaturalHeight = expandedStackHeight + expandedVerticalPaddingPx * 2

        val collapsed = constraints.constrainHeight(maxOf(88.dp.roundToPx(), compactNaturalHeight))
        val fullyExpanded = constraints.constrainHeight(
            maxOf(collapsed, 236.dp.roundToPx(), expandedNaturalHeight)
        )
        val height = collapsed + ((fullyExpanded - collapsed) * progress).roundToInt()
        val backdropPlaceable = measurables[SlotBackdrop].single().measure(Constraints.fixed(width, height))
        val titleMaxWidth = if (hasBoundedWidth) {
            lerpFloat(compactTextColumnMaxWidth.toFloat(), expandedContentMaxWidth.toFloat(), progress).roundToInt()
        } else {
            Constraints.Infinity
        }
        val titlePlaceable = measurables[SlotTitle].single().measure(Constraints(maxWidth = titleMaxWidth))

        // Compact endpoint coordinates (Start-relative; placeRelative handles RTL automatically).
        val compactEmblemCenterX = compactHorizontalPaddingPx + compactEmblemSizePx / 2f
        val compactContentTop = (collapsed - compactContentHeight) / 2f
        val compactEmblemCenterY = if (stackedCompact) compactContentTop + compactHeaderHeight / 2f else collapsed / 2f
        val compactTextStartX = if (stackedCompact) {
            compactHorizontalPaddingPx
        } else {
            compactHorizontalPaddingPx + compactEmblemSizePx + compactEmblemTextGapPx
        }
        val compactTextColumnTop = if (stackedCompact) {
            compactContentTop + compactHeaderHeight + compactStackGap
        } else {
            (collapsed - compactTextColumnHeight) / 2f
        }
        val compactTitleCenterX = compactTextStartX + compactTitleSize.width / 2f
        val compactTitleCenterY = compactTextColumnTop + compactTitleSize.height / 2f
        val compactChevronX = width - compactHorizontalPaddingPx - chevronPlaceable.width
        val compactChevronY = (compactEmblemCenterY - chevronPlaceable.height / 2f).roundToInt()

        // Expanded endpoint coordinates.
        val expandedStackTop = (fullyExpanded - expandedStackHeight) / 2f
        val expandedEmblemCenterX = width / 2f
        val expandedEmblemCenterY = expandedStackTop + expandedEmblemSizePx / 2f
        val expandedTitleTop = expandedStackTop + expandedEmblemSizePx + expandedEmblemTitleGapPx
        val expandedTitleCenterX = width / 2f
        val expandedTitleCenterY = expandedTitleTop + expandedTitleSize.height / 2f
        val expandedHintX = ((width - hintPlaceable.width) / 2f).roundToInt()

        // Shared emblem trajectory: when large fonts place compact emblem lower than expanded, lift early.
        val emblemYProgress = if (expandedEmblemCenterY < compactEmblemCenterY) {
            titleYProgress
        } else {
            progress
        }
        val emblemCenterX = lerpFloat(compactEmblemCenterX, expandedEmblemCenterX, emblemXProgress)
        // A shallow lift keeps the shield clear of the title as the compact row becomes a stack.
        val emblemLift = if (stackedCompact) 0f else 4f * progress * (1f - progress) * 8.dp.toPx()
        val emblemCenterY = (lerpFloat(compactEmblemCenterY, expandedEmblemCenterY, emblemYProgress) - emblemLift)
            .coerceAtLeast(emblemPlaceable.height / 2f)

        // The measured box can change at a word wrap, but its center stays on the same path.
        val titleHalfWidth = titlePlaceable.width / 2f
        val titleHalfHeight = titlePlaceable.height / 2f
        val titleCenterX = lerpFloat(compactTitleCenterX, expandedTitleCenterX, titleXProgress)
            .coerceIn(titleHalfWidth, (width - titleHalfWidth).coerceAtLeast(titleHalfWidth))
        val rawTitleCenterY = lerpFloat(compactTitleCenterY, expandedTitleCenterY, titleYProgress)
        val titleCenterY = rawTitleCenterY.coerceIn(
            titleHalfHeight, (height - titleHalfHeight).coerceAtLeast(titleHalfHeight),
        )
        val titleBottom = (titleCenterY + titleHalfHeight).roundToInt()
        val hintY = titleBottom + expandedTitleHintGapPx
        val hintRoom = height - hintY - hintPlaceable.height
        val hintAlpha = smoothstep(0.42f, 0.92f, progress) *
            smoothstep(0f, 12.dp.toPx(), hintRoom.toFloat())

        layout(width, height) {
            backdropPlaceable.placeRelative(0, 0)

            if (showCompactDescription) {
                descriptionPlaceable.placeRelative(compactTextStartX, titleBottom + compactTitleDescGapPx)
            }
            if (showCompactChevron) {
                chevronPlaceable.placeRelative(compactChevronX, compactChevronY)
            }
            if (hintAlpha > 0f) {
                hintPlaceable.placeRelativeWithLayer(expandedHintX, hintY) { alpha = hintAlpha }
            }

            // Place the single shared emblem and shared title on top of auxiliary copy.
            emblemPlaceable.placeRelative(
                (emblemCenterX - emblemPlaceable.width / 2f).roundToInt(),
                (emblemCenterY - emblemPlaceable.height / 2f).roundToInt(),
            )
            titlePlaceable.placeRelative(
                (titleCenterX - titlePlaceable.width / 2f).roundToInt(),
                (titleCenterY - titlePlaceable.height / 2f).roundToInt(),
            )
        }
    }
}

/** Keep the measured height steady when the release hint wraps differently. */
@Composable
private fun SecurityAnalysisPullHint(
    pullHint: String,
    releaseHint: String,
    isArmed: Boolean,
    color: Color,
) {
    val style = MaterialTheme.typography.bodyLarge.copy(letterSpacing = 0.1.sp)
    Layout(
        content = {
            Text(pullHint, style = style, color = color, textAlign = TextAlign.Center)
            Text(releaseHint, style = style, color = color, textAlign = TextAlign.Center)
        },
    ) { measurables, constraints ->
        val pull = measurables[0].measure(constraints)
        val release = measurables[1].measure(constraints)
        val width = maxOf(pull.width, release.width)
        val height = maxOf(pull.height, release.height)
        val visible = if (isArmed) release else pull
        layout(width, height) { visible.placeRelative((width - visible.width) / 2, 0) }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
