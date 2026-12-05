package takagi.ru.monica.ui.scanner

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import takagi.ru.monica.R
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import kotlin.math.abs

internal object QrScannerTestTags {
    const val FRAME = "scanner_frame"
    const val OVERLAY_ROOT = "scanner_overlay_root"
    const val TOP_HEADER = "scanner_top_header"
    const val BACK_BUTTON = "scanner_back_button"
    const val HINT_PILL = "scanner_hint_pill"
    const val WARNING_BANNER = "scanner_warning_banner"
    const val BOTTOM_DOCK = "scanner_bottom_dock"
    const val GALLERY_BUTTON = "scanner_gallery_button"
    const val PERMISSION_VIEW = "scanner_permission_view"
    const val PERMISSION_GRANT_BUTTON = "scanner_permission_grant_button"
    const val PERMISSION_BACK_BUTTON = "scanner_permission_back_button"
}

@Immutable
internal data class ScannerCornerRadii(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
) {
    companion object {
        fun uniform(radius: Dp) = ScannerCornerRadii(radius, radius, radius, radius)

        fun horizontalStart(outer: Dp = 26.dp, inner: Dp = 10.dp) = ScannerCornerRadii(
            topStart = outer,
            topEnd = inner,
            bottomStart = outer,
            bottomEnd = inner,
        )

        fun horizontalEnd(outer: Dp = 26.dp, inner: Dp = 10.dp) = ScannerCornerRadii(
            topStart = inner,
            topEnd = outer,
            bottomStart = inner,
            bottomEnd = outer,
        )

        fun vertical(
            index: Int,
            count: Int,
            outer: Dp = 22.dp,
            inner: Dp = 6.dp,
        ): ScannerCornerRadii {
            val top = if (count <= 1 || index <= 0) outer else inner
            val bottom = if (count <= 1 || index >= count - 1) outer else inner
            return ScannerCornerRadii(
                topStart = top,
                topEnd = top,
                bottomStart = bottom,
                bottomEnd = bottom,
            )
        }
    }
}

private data class ScannerReticleMetrics(
    val insetPx: Float,
    val armPx: Float,
    val cornerRadiusPx: Float,
)

private fun Density.computeScannerReticleMetrics(
    widthPx: Float,
    heightPx: Float,
): ScannerReticleMetrics {
    val minDim = minOf(widthPx, heightPx)
    val insetPx = (minDim * 0.055f).coerceIn(8.dp.toPx(), 14.dp.toPx())
    val armPx = (minDim * 0.165f).coerceIn(22.dp.toPx(), 44.dp.toPx())
    val cornerRadiusPx = (armPx * 0.56f).coerceIn(12.dp.toPx(), 24.dp.toPx())
    return ScannerReticleMetrics(
        insetPx = insetPx,
        armPx = armPx,
        cornerRadiusPx = cornerRadiusPx,
    )
}

@Composable
internal fun scannerExpressiveMotionEnabled(): Boolean =
    LocalExpansionAnimationsEnabled.current &&
        ValueAnimator.areAnimatorsEnabled()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberScannerInteractiveShape(
    radii: ScannerCornerRadii,
    pressed: Boolean,
    pressedRadius: Dp = 14.dp,
): RoundedCornerShape {
    val motion = scannerExpressiveMotionEnabled()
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
    val topStart by animateDpAsState(targetTopStart, spec, label = "scannerCornerTopStart")
    val topEnd by animateDpAsState(targetTopEnd, spec, label = "scannerCornerTopEnd")
    val bottomStart by animateDpAsState(targetBottomStart, spec, label = "scannerCornerBottomStart")
    val bottomEnd by animateDpAsState(targetBottomEnd, spec, label = "scannerCornerBottomEnd")
    val animating = topStart != targetTopStart || topEnd != targetTopEnd ||
        bottomStart != targetBottomStart || bottomEnd != targetBottomEnd
    HighRefreshDuringMotion(active = animating, enabled = motion)

    return RoundedCornerShape(
        topStart = topStart.coerceAtLeast(0.dp),
        topEnd = topEnd.coerceAtLeast(0.dp),
        bottomEnd = bottomEnd.coerceAtLeast(0.dp),
        bottomStart = bottomStart.coerceAtLeast(0.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun animateScannerPressScale(
    pressed: Boolean,
    pressedScale: Float = 0.95f,
): Float {
    val motion = scannerExpressiveMotionEnabled()
    if (!motion) return 1f
    val target = if (pressed) pressedScale else 1f
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>(),
        label = "scannerPressScale",
    )
    HighRefreshDuringMotion(active = abs(scale - target) > 0.001f, enabled = motion)
    return scale
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun animateScannerColor(
    targetValue: Color,
    label: String,
): Color {
    val motion = scannerExpressiveMotionEnabled()
    val color by animateColorAsState(
        targetValue = targetValue,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = label,
    )
    return color
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class ScannerMorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberScannerPolygonShape(
    from: RoundedPolygon,
    to: RoundedPolygon = from,
    morphed: Boolean = false,
): Shape {
    if (from === to) return from.toShape()
    val motion = scannerExpressiveMotionEnabled()
    if (!motion) {
        return (if (morphed) to else from).toShape()
    }
    val morph = remember(from, to) { Morph(from, to) }
    val target = if (morphed) 1f else 0f
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>(),
        label = "scannerPolygonMorph",
    )
    HighRefreshDuringMotion(active = abs(progress - target) > 0.001f, enabled = motion)
    return remember(morph, progress) { ScannerMorphShape(morph, progress) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ScannerPolygonBadge(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    polygon: RoundedPolygon = MaterialShapes.Cookie6Sided,
    morphedPolygon: RoundedPolygon = polygon,
    morphed: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null,
) {
    val animatedContainer = animateScannerColor(containerColor, label = "scannerBadgeContainer")
    val animatedContent = animateScannerColor(contentColor, label = "scannerBadgeContent")
    val shape = rememberScannerPolygonShape(from = polygon, to = morphedPolygon, morphed = morphed)

    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = animatedContainer,
        contentColor = animatedContent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = animatedContent,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Material 3 Expressive overlay rendered over the live camera preview.
 * Frames the camera with a sculpted clear optical aperture; portrait keeps floating
 * top/bottom pills while landscape switches to a clean floating HUD with top-start back,
 * an unobstructed viewfinder stage, and a vertically centered borderless control cluster.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QrScannerOverlay(
    title: String,
    subtitle: String,
    warningMessage: String?,
    showOverlay: Boolean,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    bottomContent: @Composable () -> Unit,
) {
    val motion = scannerExpressiveMotionEnabled()
    val layoutDirection = LocalLayoutDirection.current
    val hasWarning = !warningMessage.isNullOrBlank()
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var frameCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var apertureRect by remember { mutableStateOf<Rect?>(null) }
    val syncAperture = {
        val root = rootCoords
        val frame = frameCoords
        if (root != null && frame != null && root.isAttached && frame.isAttached) {
            val next = root.localBoundingBoxOf(frame, clipBounds = false)
            if (next != apertureRect) {
                apertureRect = next
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootCoords = coords
                syncAperture()
            }
            .testTag(QrScannerTestTags.OVERLAY_ROOT),
    ) {
        val useSidePanelLayout =
            (maxWidth >= 560.dp && maxWidth > maxHeight) ||
                (maxHeight < 460.dp && maxWidth > maxHeight)

        // Sculpted optical surround: keeps the interior of the viewfinder 100% raw,
        // unobstructed camera feed while softly dimming the perimeter. In landscape the
        // control side gets a slightly deeper gradient outside the aperture so direct
        // typography needs no clunky background pill boxes.
        val surroundPath = remember { Path() }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rect = apertureRect
            if (rect != null && rect.width > 1f && rect.height > 1f) {
                val metrics = computeScannerReticleMetrics(rect.width, rect.height)
                val innerRect = Rect(
                    left = (rect.left + metrics.insetPx).coerceIn(0f, size.width),
                    top = (rect.top + metrics.insetPx).coerceIn(0f, size.height),
                    right = (rect.right - metrics.insetPx).coerceIn(0f, size.width),
                    bottom = (rect.bottom - metrics.insetPx).coerceIn(0f, size.height),
                )
                surroundPath.reset()
                surroundPath.fillType = PathFillType.EvenOdd
                surroundPath.addRect(Rect(0f, 0f, size.width, size.height))
                if (innerRect.width > 1f && innerRect.height > 1f) {
                    surroundPath.addRoundRect(
                        RoundRect(
                            rect = innerRect,
                            cornerRadius = CornerRadius(metrics.cornerRadiusPx, metrics.cornerRadiusPx),
                        )
                    )
                }
                if (useSidePanelLayout) {
                    val baseScrim = Color.Black.copy(alpha = 0.36f)
                    val panelScrim = Color.Black.copy(alpha = 0.62f)
                    val sideBrush = if (layoutDirection == LayoutDirection.Rtl) {
                        Brush.horizontalGradient(
                            0.0f to panelScrim,
                            0.42f to panelScrim,
                            0.62f to baseScrim,
                            1.0f to baseScrim,
                        )
                    } else {
                        Brush.horizontalGradient(
                            0.0f to baseScrim,
                            0.38f to baseScrim,
                            0.58f to panelScrim,
                            1.0f to panelScrim,
                        )
                    }
                    drawPath(path = surroundPath, brush = sideBrush)
                } else {
                    drawPath(
                        path = surroundPath,
                        color = Color.Black.copy(alpha = 0.38f),
                    )
                }
            } else {
                val fallbackBrush = if (useSidePanelLayout) {
                    val edgeScrim = Color.Black.copy(alpha = 0.56f)
                    if (layoutDirection == LayoutDirection.Rtl) {
                        Brush.horizontalGradient(
                            0.0f to edgeScrim,
                            0.46f to Color.Transparent,
                            1.0f to Color.Transparent,
                        )
                    } else {
                        Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.54f to Color.Transparent,
                            1.0f to edgeScrim,
                        )
                    }
                } else {
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.42f),
                        0.24f to Color.Transparent,
                        0.74f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.50f),
                    )
                }
                drawRect(brush = fallbackBrush)
            }
        }

        if (useSidePanelLayout) {
            val sidePanelWidth = (maxWidth * 0.42f).coerceIn(252.dp, 356.dp)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    QrScannerBackButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.go_back),
                        modifier = Modifier.align(Alignment.TopStart),
                    )

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 52.dp, end = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val frameSize = minOf(maxWidth, maxHeight)
                            .times(0.88f)
                            .coerceIn(116.dp, 268.dp)
                        QrScannerViewfinderFrame(
                            size = frameSize,
                            hasWarning = hasWarning,
                            revealed = showOverlay,
                            modifier = Modifier.onGloballyPositioned { child ->
                                frameCoords = child
                                syncAperture()
                            },
                        )
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .width(sidePanelWidth)
                        .fillMaxHeight(),
                ) {
                    val minPanelHeight = maxHeight
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showOverlay,
                        enter = if (motion) {
                            fadeIn(MaterialTheme.motionScheme.fastEffectsSpec())
                        } else {
                            EnterTransition.None
                        },
                        exit = ExitTransition.None,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .heightIn(min = minPanelHeight)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(QrScannerTestTags.TOP_HEADER),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.semantics { heading() },
                                )
                                QrScannerLandscapeStatus(
                                    subtitle = subtitle,
                                    warningMessage = warningMessage,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(QrScannerTestTags.BOTTOM_DOCK),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                bottomContent()
                            }
                        }
                    }
                }
            }
        } else {
            val maxHeaderHeight = (maxHeight * 0.22f).coerceAtLeast(64.dp)
            val maxBottomHeight = (maxHeight * 0.44f).coerceAtLeast(112.dp)
            val contentMaxWidth = 440.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(
                    visible = showOverlay,
                    enter = if (motion) {
                        fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            slideInVertically(
                                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>(),
                                initialOffsetY = { -it / 4 },
                            )
                    } else {
                        EnterTransition.None
                    },
                    exit = ExitTransition.None,
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .heightIn(max = maxHeaderHeight),
                ) {
                    QrScannerTopHeader(
                        title = title,
                        onNavigateBack = onNavigateBack,
                        fillTitleWidth = false,
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val frameSize = minOf(maxWidth - 16.dp, maxHeight - 8.dp)
                        .coerceIn(112.dp, 268.dp)
                    QrScannerViewfinderFrame(
                        size = frameSize,
                        hasWarning = hasWarning,
                        revealed = showOverlay,
                        modifier = Modifier.onGloballyPositioned { child ->
                            frameCoords = child
                            syncAperture()
                        },
                    )
                }

                AnimatedVisibility(
                    visible = showOverlay,
                    enter = if (motion) {
                        fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            slideInVertically(
                                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>(),
                                initialOffsetY = { it / 4 },
                            )
                    } else {
                        EnterTransition.None
                    },
                    exit = ExitTransition.None,
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .heightIn(max = maxBottomHeight),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QrScannerStatusPill(
                            subtitle = subtitle,
                            warningMessage = warningMessage,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(QrScannerTestTags.BOTTOM_DOCK),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            bottomContent()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QrScannerLandscapeStatus(
    subtitle: String,
    warningMessage: String?,
    modifier: Modifier = Modifier,
) {
    val hasWarning = !warningMessage.isNullOrBlank()
    val displayText = if (hasWarning) warningMessage.orEmpty() else subtitle
    if (displayText.isBlank()) return

    val motion = scannerExpressiveMotionEnabled()
    val statusEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = hasWarning to displayText,
        transitionSpec = {
            if (motion) {
                fadeIn(statusEffects) togetherWith fadeOut(statusEffects)
            } else {
                EnterTransition.None togetherWith ExitTransition.None
            }
        },
        modifier = modifier,
        label = "scannerLandscapeStatusSwap",
    ) { (warning, text) ->
        if (warning) {
            Surface(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .testTag(QrScannerTestTags.WARNING_BANNER),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.96f),
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(QrScannerTestTags.HINT_PILL),
            )
        }
    }
}

@Composable
internal fun QrScannerTopHeader(
    title: String,
    onNavigateBack: () -> Unit,
    fillTitleWidth: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag(QrScannerTestTags.TOP_HEADER),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        QrScannerBackButton(
            onClick = onNavigateBack,
            contentDescription = stringResource(R.string.go_back),
        )

        Surface(
            modifier = (if (fillTitleWidth) {
                Modifier.weight(1f)
            } else {
                Modifier.weight(1f, fill = false)
            }).heightIn(min = 48.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
    }
}

@Composable
internal fun QrScannerBackButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.90f),
    pressedContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    pressedContentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberScannerInteractiveShape(
        radii = ScannerCornerRadii.uniform(24.dp),
        pressed = pressed,
        pressedRadius = 14.dp,
    )
    val scale = animateScannerPressScale(pressed = pressed, pressedScale = 0.92f)
    val animatedContainer = animateScannerColor(
        targetValue = if (pressed) pressedContainerColor else containerColor,
        label = "scannerBackContainer",
    )
    val animatedContent = animateScannerColor(
        targetValue = if (pressed) pressedContentColor else contentColor,
        label = "scannerBackContent",
    )

    Surface(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            }
            .testTag(QrScannerTestTags.BACK_BUTTON),
        shape = shape,
        color = animatedContainer,
        contentColor = animatedContent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * Single expressive status slot right below the viewfinder: shows the contextual scanning hint
 * in a calm tonal pill and morphs directly into an errorContainer pill on invalid/multiple codes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QrScannerStatusPill(
    subtitle: String,
    warningMessage: String?,
    modifier: Modifier = Modifier,
) {
    val hasWarning = !warningMessage.isNullOrBlank()
    val displayText = if (hasWarning) warningMessage.orEmpty() else subtitle
    if (displayText.isBlank()) return

    val motion = scannerExpressiveMotionEnabled()
    val containerColor = animateScannerColor(
        targetValue = if (hasWarning) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.96f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f)
        },
        label = "scannerStatusContainer",
    )
    val contentColor = animateScannerColor(
        targetValue = if (hasWarning) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "scannerStatusContent",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (hasWarning) 16.dp else 20.dp,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap(),
        label = "scannerStatusCorner",
    )

    val statusEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    Surface(
        modifier = modifier.testTag(
            if (hasWarning) QrScannerTestTags.WARNING_BANNER else QrScannerTestTags.HINT_PILL,
        ),
        shape = RoundedCornerShape(cornerRadius.coerceAtLeast(0.dp)),
        color = containerColor,
        contentColor = contentColor,
    ) {
        AnimatedContent(
            targetState = hasWarning to displayText,
            transitionSpec = {
                if (motion) {
                    fadeIn(statusEffects) togetherWith
                        fadeOut(statusEffects)
                } else {
                    EnterTransition.None togetherWith ExitTransition.None
                }
            },
            label = "scannerStatusContentSwap",
        ) { (warning, text) ->
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                if (warning) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (warning) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Tactile Material 3 Expressive primary action pill for launching the gallery picker.
 * Pairs a bold primaryContainer pill with an embedded Clover4Leaf icon medallion and
 * spring corner/scale press feedback.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QrScannerGalleryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.PhotoLibrary,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberScannerInteractiveShape(
        radii = ScannerCornerRadii.uniform(26.dp),
        pressed = pressed,
        pressedRadius = 16.dp,
    )
    val scale = animateScannerPressScale(pressed = pressed, pressedScale = 0.96f)
    val animatedContainer = animateScannerColor(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        label = "scannerGalleryContainer",
    )
    val animatedContent = animateScannerColor(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        label = "scannerGalleryContent",
    )

    Surface(
        modifier = modifier
            .heightIn(min = 52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick,
            )
            .testTag(QrScannerTestTags.GALLERY_BUTTON),
        shape = shape,
        color = animatedContainer,
        contentColor = animatedContent,
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            ScannerPolygonBadge(
                icon = icon,
                containerColor = if (pressed) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
                contentColor = if (pressed) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onPrimary
                },
                polygon = MaterialShapes.Clover4Leaf,
                morphedPolygon = MaterialShapes.Circle,
                morphed = pressed,
                size = 34.dp,
                iconSize = 18.dp,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Transparent Material 3 Expressive viewfinder reticle with four sculpted rounded-arc corners.
 * Leaves the entire interior and all four edge midpoints completely transparent while hugging
 * the aperture corners with spring-driven state feedback.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QrScannerViewfinderFrame(
    modifier: Modifier = Modifier,
    size: Dp = 268.dp,
    hasWarning: Boolean = false,
    revealed: Boolean = true,
) {
    val motion = scannerExpressiveMotionEnabled()
    val accentTarget = if (hasWarning) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primaryFixed
    }
    val cornerColor = animateScannerColor(
        targetValue = accentTarget,
        label = "scannerReticleColor",
    )
    val scaleTarget = when {
        !revealed -> 0.94f
        hasWarning -> 0.965f
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = scaleTarget,
        animationSpec = if (motion) {
            if (hasWarning) {
                MaterialTheme.motionScheme.fastSpatialSpec<Float>()
            } else {
                MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
            }
        } else {
            snap()
        },
        label = "scannerReticleScale",
    )
    HighRefreshDuringMotion(active = motion && abs(scale - scaleTarget) > 0.001f, enabled = motion)

    val cornerPath = remember { Path() }
    val shadowColor = Color.Black.copy(alpha = 0.28f)

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag(QrScannerTestTags.FRAME),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = minOf(this.size.width, this.size.height)
            if (minDim <= 0f) return@Canvas

            val metrics = computeScannerReticleMetrics(this.size.width, this.size.height)
            val inset = metrics.insetPx
            val arm = metrics.armPx
            val radius = metrics.cornerRadiusPx
            val strokePx = 5.5.dp.toPx()
            val shadowStrokePx = 8.5.dp.toPx()
            val w = this.size.width
            val h = this.size.height

            cornerPath.reset()
            // Top-start corner
            cornerPath.moveTo(inset, inset + arm)
            cornerPath.lineTo(inset, inset + radius)
            cornerPath.arcTo(
                rect = Rect(inset, inset, inset + radius * 2f, inset + radius * 2f),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            cornerPath.lineTo(inset + arm, inset)

            // Top-end corner
            cornerPath.moveTo(w - inset - arm, inset)
            cornerPath.lineTo(w - inset - radius, inset)
            cornerPath.arcTo(
                rect = Rect(w - inset - radius * 2f, inset, w - inset, inset + radius * 2f),
                startAngleDegrees = 270f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            cornerPath.lineTo(w - inset, inset + arm)

            // Bottom-end corner
            cornerPath.moveTo(w - inset, h - inset - arm)
            cornerPath.lineTo(w - inset, h - inset - radius)
            cornerPath.arcTo(
                rect = Rect(w - inset - radius * 2f, h - inset - radius * 2f, w - inset, h - inset),
                startAngleDegrees = 0f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            cornerPath.lineTo(w - inset - arm, h - inset)

            // Bottom-start corner
            cornerPath.moveTo(inset + arm, h - inset)
            cornerPath.lineTo(inset + radius, h - inset)
            cornerPath.arcTo(
                rect = Rect(inset, h - inset - radius * 2f, inset + radius * 2f, h - inset),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            cornerPath.lineTo(inset, h - inset - arm)

            drawPath(
                path = cornerPath,
                color = shadowColor,
                style = Stroke(
                    width = shadowStrokePx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
            drawPath(
                path = cornerPath,
                color = cornerColor,
                style = Stroke(
                    width = strokePx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/**
 * Pure Compose Material 3 Expressive camera permission view.
 * Scrollable in short/landscape heights and large accessibility font scales, with clear
 * safe-area spacing and sculptural M3E medallion + tactile pill actions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QrScannerPermissionView(
    onRequestPermission: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val grantInteraction = remember { MutableInteractionSource() }
    val grantPressed by grantInteraction.collectIsPressedAsState()
    val grantShape = rememberScannerInteractiveShape(
        radii = ScannerCornerRadii.uniform(28.dp),
        pressed = grantPressed,
        pressedRadius = 16.dp,
    )
    val grantScale = animateScannerPressScale(pressed = grantPressed, pressedScale = 0.96f)

    val backInteraction = remember { MutableInteractionSource() }
    val backPressed by backInteraction.collectIsPressedAsState()
    val backShape = rememberScannerInteractiveShape(
        radii = ScannerCornerRadii.uniform(26.dp),
        pressed = backPressed,
        pressedRadius = 14.dp,
    )
    val backScale = animateScannerPressScale(pressed = backPressed, pressedScale = 0.96f)

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag(QrScannerTestTags.PERMISSION_VIEW),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val availableHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = availableHeight)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QrScannerBackButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.go_back),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                }

                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ScannerPolygonBadge(
                        icon = Icons.Rounded.PhotoCamera,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        polygon = MaterialShapes.Cookie9Sided,
                        size = 92.dp,
                        iconSize = 40.dp,
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = stringResource(R.string.qr_camera_permission_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = stringResource(R.string.camera_permission_required),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .graphicsLayer {
                                scaleX = grantScale
                                scaleY = grantScale
                            }
                            .clip(grantShape)
                            .clickable(
                                interactionSource = grantInteraction,
                                indication = ripple(bounded = true),
                                role = Role.Button,
                                onClick = onRequestPermission,
                            )
                            .testTag(QrScannerTestTags.PERMISSION_GRANT_BUTTON),
                        shape = grantShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.grant_permission),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .graphicsLayer {
                                scaleX = backScale
                                scaleY = backScale
                            }
                            .clip(backShape)
                            .clickable(
                                interactionSource = backInteraction,
                                indication = ripple(bounded = true),
                                role = Role.Button,
                                onClick = onNavigateBack,
                            )
                            .testTag(QrScannerTestTags.PERMISSION_BACK_BUTTON),
                        shape = backShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.go_back),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
