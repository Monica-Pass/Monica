package design.monica.details.approvaldesign

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.launch
import takagi.ru.monica.data.ColorScheme as MonicaColorScheme
import takagi.ru.monica.ui.theme.MonicaTheme

internal val LocalApprovalMotionEnabled = staticCompositionLocalOf { true }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val LocalApprovalMotion = staticCompositionLocalOf { MotionScheme.expressive() }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalDesignTheme(
    darkTheme: Boolean,
    colorScheme: MonicaColorScheme = MonicaColorScheme.DEFAULT,
    motionEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val motion = remember { MotionScheme.expressive() }
    MonicaTheme(
        darkTheme = darkTheme,
        colorScheme = colorScheme,
        animateThemeChanges = false,
    ) {
        CompositionLocalProvider(
            LocalApprovalMotionEnabled provides motionEnabled,
            LocalApprovalMotion provides motion,
            content = content,
        )
    }
}

/** Pure solid tonal palette helpers inside the bottom sheet (zero hairline borders). */
@Composable
internal fun approvalSheetContainerColor(): Color = MaterialTheme.colorScheme.surfaceContainerLow

@Composable
internal fun approvalRaisedCardColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() > 0.5f) {
        scheme.surfaceContainerLowest
    } else {
        scheme.surfaceContainer
    }
}

@Composable
internal fun approvalInsetTileColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

@Composable
internal fun approvalMutedCardColor(): Color = MaterialTheme.colorScheme.surfaceContainer

/** Expressive M3E grouped corner shape with spring-driven press feedback. */
@Composable
internal fun rememberExpressiveGroupedShape(
    index: Int,
    count: Int,
    pressed: Boolean,
    outer: Dp = 22.dp,
    inner: Dp = 6.dp,
    pressedRadius: Dp = 13.dp,
): Shape {
    val motionEnabled = LocalApprovalMotionEnabled.current
    val baseTop = if (count <= 1 || index == 0) outer else inner
    val baseBottom = if (count <= 1 || index == count - 1) outer else inner
    val spec = if (motionEnabled) {
        spring<Dp>(dampingRatio = 0.80f, stiffness = 620f)
    } else {
        snap()
    }
    val top by animateDpAsState(
        targetValue = if (pressed) pressedRadius else baseTop,
        animationSpec = spec,
        label = "approvalCardTop",
    )
    val bottom by animateDpAsState(
        targetValue = if (pressed) pressedRadius else baseBottom,
        animationSpec = spec,
        label = "approvalCardBottom",
    )
    return RoundedCornerShape(
        topStart = top,
        topEnd = top,
        bottomStart = bottom,
        bottomEnd = bottom,
    )
}

internal fun staticGroupedShape(
    index: Int,
    count: Int,
    outer: Dp = 20.dp,
    inner: Dp = 6.dp,
): RoundedCornerShape = when {
    count <= 1 -> RoundedCornerShape(outer)
    index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    else -> RoundedCornerShape(inner)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal class ApprovalMorphingPolygonShape(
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
        val bounds = path.getBounds()
        path.translate(size.center - bounds.center)
        return Outline.Generic(path)
    }
}

/**
 * State-triggered M3E morphing badge: morphs polygon geometry, rotates gently on state change
 * (with upright counter-rotated icon), and cross-scales icon cleanly. Snaps cleanly under reduceMotion.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalMorphingBadge(
    icon: ImageVector,
    active: Boolean,
    inactivePolygon: RoundedPolygon,
    activePolygon: RoundedPolygon,
    activeContainer: Color,
    activeContent: Color,
    inactiveContainer: Color,
    inactiveContent: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 21.dp,
) {
    val motionEnabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val progress = remember { Animatable(if (active) 1f else 0f) }
    val rotation = remember { Animatable(if (active) 18f else 0f) }

    LaunchedEffect(active, motionEnabled) {
        val targetProgress = if (active) 1f else 0f
        val targetRotation = if (active) 18f else 0f
        if (motionEnabled) {
            launch { progress.animateTo(targetProgress, animationSpec = motion.defaultSpatialSpec()) }
            launch { rotation.animateTo(targetRotation, animationSpec = motion.defaultSpatialSpec()) }
        } else {
            progress.snapTo(targetProgress)
            rotation.snapTo(0f)
        }
    }

    val morph = remember(inactivePolygon, activePolygon) {
        Morph(inactivePolygon, activePolygon)
    }
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()
    val container by animateColorAsState(
        targetValue = if (active) activeContainer else inactiveContainer,
        animationSpec = colorSpec,
        label = "approvalBadgeBg",
    )
    val content by animateColorAsState(
        targetValue = if (active) activeContent else inactiveContent,
        animationSpec = colorSpec,
        label = "approvalBadgeFg",
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationZ = rotation.value
                shape = ApprovalMorphingPolygonShape(morph, progress.value)
                clip = true
            }
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = {
                if (!motionEnabled) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (scaleIn(motion.fastSpatialSpec(), initialScale = 0.68f) + fadeIn(motion.fastEffectsSpec()))
                        .togetherWith(
                            scaleOut(motion.fastSpatialSpec(), targetScale = 0.72f) + fadeOut(motion.fastEffectsSpec()),
                        )
                }
            },
            label = "approvalBadgeIconSwap",
        ) { targetIcon ->
            Icon(
                imageVector = targetIcon,
                contentDescription = null,
                tint = content,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer { rotationZ = -rotation.value },
            )
        }
    }
}

/**
 * Scroll-driven M3E morphing badge: continuously interpolates polygon shape & subtle rotation
 * directly from [progress] (`0f..1f`), ideal for scroll-coordinated header transitions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalProgressMorphBadge(
    icon: ImageVector,
    fromPolygon: RoundedPolygon,
    toPolygon: RoundedPolygon,
    progress: Float,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    maxRotationDeg: Float = 20f,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val morph = remember(fromPolygon, toPolygon) { Morph(fromPolygon, toPolygon) }
    val angle = maxRotationDeg * clamped

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationZ = angle
                shape = ApprovalMorphingPolygonShape(morph, clamped)
                clip = true
            }
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer { rotationZ = -angle },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalShapedBadge(
    icon: ImageVector,
    polygon: RoundedPolygon,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalExpressiveSpinner(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = LocalApprovalMotionEnabled.current
    val clean = modifier.clearAndSetSemantics {}
    if (motionEnabled) {
        LoadingIndicator(modifier = clean, color = color)
    } else {
        LoadingIndicator(
            progress = { 0.35f },
            modifier = clean,
            color = color,
            polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons,
        )
    }
}

/** Material Symbols gamepad icon matching Monica's Steam dock emblem (zero emoji). */
internal val ApprovalSteamIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ApprovalSteamIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 960f,
        viewportHeight = 960f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Miter,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.NonZero,
        ) {
            moveTo(189f, 800f)
            quadTo(129f, 800f, 86.5f, 757f)
            reflectiveQuadTo(42f, 653f)
            quadTo(42f, 644f, 43f, 635f)
            reflectiveQuadTo(46f, 617f)
            lineTo(130f, 281f)
            quadTo(144f, 227f, 187f, 193.5f)
            reflectiveQuadTo(285f, 160f)
            horizontalLineTo(675f)
            quadTo(730f, 160f, 773f, 193.5f)
            reflectiveQuadTo(830f, 281f)
            lineTo(914f, 617f)
            quadTo(916f, 626f, 917.5f, 635.5f)
            reflectiveQuadTo(919f, 654f)
            quadTo(919f, 715f, 875.5f, 757.5f)
            reflectiveQuadTo(771f, 800f)
            quadTo(729f, 800f, 693f, 778f)
            reflectiveQuadTo(639f, 718f)
            lineTo(611f, 660f)
            quadTo(606f, 650f, 596f, 645f)
            reflectiveQuadTo(575f, 640f)
            horizontalLineTo(385f)
            quadTo(374f, 640f, 364f, 645f)
            reflectiveQuadTo(349f, 660f)
            lineTo(321f, 718f)
            quadTo(303f, 756f, 267f, 778f)
            reflectiveQuadTo(189f, 800f)
            close()
            moveTo(192f, 720f)
            quadTo(211f, 720f, 226.5f, 710f)
            reflectiveQuadTo(250f, 683f)
            lineTo(278f, 626f)
            quadTo(293f, 595f, 322f, 577.5f)
            reflectiveQuadTo(385f, 560f)
            horizontalLineTo(575f)
            quadTo(609f, 560f, 638f, 578f)
            reflectiveQuadTo(683f, 626f)
            lineTo(711f, 683f)
            quadTo(719f, 700f, 734.5f, 710f)
            reflectiveQuadTo(769f, 720f)
            quadTo(797f, 720f, 817f, 701.5f)
            reflectiveQuadTo(838f, 655f)
            quadTo(838f, 656f, 836f, 636f)
            lineTo(752f, 301f)
            quadTo(745f, 274f, 724f, 257f)
            reflectiveQuadTo(675f, 240f)
            horizontalLineTo(285f)
            quadTo(257f, 240f, 235.5f, 257f)
            reflectiveQuadTo(208f, 301f)
            lineTo(124f, 636f)
            quadTo(122f, 642f, 122f, 654f)
            quadTo(122f, 682f, 142.5f, 701f)
            reflectiveQuadTo(192f, 720f)
            close()
            moveTo(568.5f, 428.5f)
            quadTo(580f, 417f, 580f, 400f)
            reflectiveQuadTo(568.5f, 371.5f)
            quadTo(557f, 360f, 540f, 360f)
            reflectiveQuadTo(511.5f, 371.5f)
            quadTo(500f, 383f, 500f, 400f)
            reflectiveQuadTo(511.5f, 428.5f)
            quadTo(523f, 440f, 540f, 440f)
            reflectiveQuadTo(568.5f, 428.5f)
            close()
            moveTo(648.5f, 348.5f)
            quadTo(660f, 337f, 660f, 320f)
            reflectiveQuadTo(648.5f, 291.5f)
            quadTo(637f, 280f, 620f, 280f)
            reflectiveQuadTo(591.5f, 291.5f)
            quadTo(580f, 303f, 580f, 320f)
            reflectiveQuadTo(591.5f, 348.5f)
            quadTo(603f, 360f, 620f, 360f)
            reflectiveQuadTo(648.5f, 348.5f)
            close()
            moveTo(648.5f, 508.5f)
            quadTo(660f, 497f, 660f, 480f)
            reflectiveQuadTo(648.5f, 451.5f)
            quadTo(637f, 440f, 620f, 440f)
            reflectiveQuadTo(591.5f, 451.5f)
            quadTo(580f, 463f, 580f, 480f)
            reflectiveQuadTo(591.5f, 508.5f)
            quadTo(603f, 520f, 620f, 520f)
            reflectiveQuadTo(648.5f, 508.5f)
            close()
            moveTo(728.5f, 428.5f)
            quadTo(740f, 417f, 740f, 400f)
            reflectiveQuadTo(728.5f, 371.5f)
            quadTo(717f, 360f, 700f, 360f)
            reflectiveQuadTo(671.5f, 371.5f)
            quadTo(660f, 383f, 660f, 400f)
            reflectiveQuadTo(671.5f, 428.5f)
            quadTo(683f, 440f, 700f, 440f)
            reflectiveQuadTo(728.5f, 428.5f)
            close()
            moveTo(361.5f, 491f)
            quadTo(370f, 483f, 370f, 470f)
            verticalLineTo(430f)
            horizontalLineTo(410f)
            quadTo(423f, 430f, 431.5f, 421.5f)
            reflectiveQuadTo(440f, 400f)
            quadTo(440f, 387f, 431.5f, 378.5f)
            reflectiveQuadTo(410f, 370f)
            horizontalLineTo(370f)
            verticalLineTo(330f)
            quadTo(370f, 317f, 361.5f, 308.5f)
            reflectiveQuadTo(340f, 300f)
            quadTo(327f, 300f, 318.5f, 308.5f)
            reflectiveQuadTo(310f, 330f)
            verticalLineTo(370f)
            horizontalLineTo(270f)
            quadTo(257f, 370f, 248.5f, 378.5f)
            reflectiveQuadTo(240f, 400f)
            quadTo(240f, 413f, 248.5f, 421.5f)
            reflectiveQuadTo(270f, 430f)
            horizontalLineTo(310f)
            verticalLineTo(470f)
            quadTo(310f, 483f, 318.5f, 491.5f)
            reflectiveQuadTo(340f, 500f)
            quadTo(353f, 500f, 361.5f, 491f)
            close()
        }
    }.build()
}
