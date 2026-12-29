@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion

private enum class FolderMarkMode {
    CALM,
    ATTENTION,
    BUSY,
    ;

    fun polygon(): RoundedPolygon = when (this) {
        CALM -> MaterialShapes.Cookie4Sided
        ATTENTION -> MaterialShapes.Cookie7Sided
        BUSY -> MaterialShapes.Circle
    }
}

private sealed interface FolderMarkFace {
    data object LiveBusy : FolderMarkFace
    data class Glyph(val icon: ImageVector, val staticBusy: Boolean) : FolderMarkFace
}

@Composable
internal fun FolderMark(
    icon: ImageVector,
    busy: Boolean,
    attention: Boolean,
    motion: Boolean,
) {
    val ink = LocalContentColor.current
    val motionScheme = LocalApprovalMotion.current
    val mode = when {
        busy -> FolderMarkMode.BUSY
        attention -> FolderMarkMode.ATTENTION
        else -> FolderMarkMode.CALM
    }
    // Show the progress arc immediately. Short reads can finish before the loading morph is needed.
    var liveBusy by remember(busy, motion) { mutableStateOf(false) }
    if (busy && motion) {
        LaunchedEffect(Unit) {
            delay(120)
            liveBusy = true
        }
    }
    val staticBusy = busy && !liveBusy

    var fromMode by remember { mutableStateOf(mode) }
    var toMode by remember { mutableStateOf(mode) }
    val morphProgress = remember { Animatable(1f) }
    val badgeRotation = remember { Animatable(if (mode == FolderMarkMode.ATTENTION && motion) 14f else 0f) }

    LaunchedEffect(mode, motion) {
        val targetRotation = if (mode == FolderMarkMode.ATTENTION && motion) 14f else 0f
        if (!motion) {
            fromMode = mode
            toMode = mode
            morphProgress.snapTo(1f)
            badgeRotation.snapTo(0f)
            return@LaunchedEffect
        }
        if (mode != toMode) {
            val reversed = mode == fromMode && morphProgress.value < 0.99f
            val nextStart = if (reversed) (1f - morphProgress.value).coerceIn(0f, 1f) else 0f
            fromMode = toMode
            toMode = mode
            morphProgress.snapTo(nextStart)
        }
        if (morphProgress.value != 1f) {
            launch { morphProgress.animateTo(1f, animationSpec = motionScheme.defaultSpatialSpec()) }
        }
        if (badgeRotation.value != targetRotation) {
            launch { badgeRotation.animateTo(targetRotation, animationSpec = motionScheme.defaultSpatialSpec()) }
        }
    }

    val morph = remember(fromMode, toMode) {
        if (fromMode == toMode) null else Morph(fromMode.polygon(), toMode.polygon())
    }
    val staticPath = if (morph == null) toMode.polygon().toPath() else null
    val effectsSpec = if (motion) motionScheme.fastEffectsSpec<Float>() else snap()

    val fillAlpha by animateFloatAsState(
        targetValue = when {
            attention -> 0.21f
            busy -> 0.15f
            else -> 0.13f
        },
        animationSpec = effectsSpec,
        label = "folderMarkFillAlpha",
    )
    val contourAlpha by animateFloatAsState(
        targetValue = if (attention && !staticBusy) 1f else 0f,
        animationSpec = effectsSpec,
        label = "folderMarkContourAlpha",
    )
    val breath = if (attention && !busy && motion) {
        val pulse = rememberInfiniteTransition(label = "folderMarkAttention")
        pulse.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "folderMarkBreath",
        )
    } else {
        null
    }

    val face: FolderMarkFace = if (liveBusy) {
        FolderMarkFace.LiveBusy
    } else {
        FolderMarkFace.Glyph(icon = icon, staticBusy = staticBusy)
    }

    Box(
        modifier = Modifier
            .size(28.dp)
            .drawWithCache {
                val strokePx = 1.2.dp.toPx()
                val diameter = (minOf(size.width, size.height) - strokePx).coerceAtLeast(1f)
                val path = if (staticPath != null) {
                    Path().apply { addPath(staticPath) }
                } else {
                    requireNotNull(morph).toPath(morphProgress.value.coerceIn(0f, 1f))
                }
                path.transform(Matrix().apply { scale(diameter, diameter) })
                val bounds = path.getBounds()
                path.translate(size.center - bounds.center)

                onDrawBehind {
                    rotate(degrees = badgeRotation.value, pivot = center) {
                        drawPath(
                            path = path,
                            color = ink.copy(alpha = ink.alpha * fillAlpha),
                        )
                        if (contourAlpha > 0.005f) {
                            val contourStrength = if (breath != null) 0.30f + 0.26f * breath.value else 0.46f
                            drawPath(
                                path = path,
                                color = ink.copy(alpha = ink.alpha * contourAlpha * contourStrength),
                                style = Stroke(width = strokePx),
                            )
                        }
                    }

                    if (staticBusy) {
                        val arcStroke = 1.8.dp.toPx()
                        val arcInset = 1.4.dp.toPx()
                        val arcDiameter = (minOf(size.width, size.height) - arcInset * 2f).coerceAtLeast(1f)
                        val topLeft = Offset((size.width - arcDiameter) / 2f, (size.height - arcDiameter) / 2f)
                        drawCircle(
                            color = ink.copy(alpha = ink.alpha * if (attention) 0.30f else 0.22f),
                            radius = arcDiameter / 2f,
                            center = center,
                            style = Stroke(width = arcStroke),
                        )
                        drawArc(
                            color = ink,
                            startAngle = -90f,
                            sweepAngle = 245f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(arcDiameter, arcDiameter),
                            style = Stroke(width = arcStroke, cap = StrokeCap.Round),
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = face,
            transitionSpec = {
                if (!motion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (scaleIn(motionScheme.fastSpatialSpec(), initialScale = 0.62f) +
                        fadeIn(motionScheme.fastEffectsSpec()))
                        .togetherWith(
                            scaleOut(motionScheme.fastSpatialSpec(), targetScale = 0.68f) +
                                fadeOut(motionScheme.fastEffectsSpec()),
                        )
                }
            },
            label = "folderMarkFace",
        ) { target ->
            when (target) {
                FolderMarkFace.LiveBusy -> {
                    LoadingIndicator(
                        // Each pair builds a Morph on first composition, even for a brief loading state.
                        polygons = remember { listOf(MaterialShapes.Circle, MaterialShapes.Cookie4Sided) },
                        modifier = Modifier
                            .size(22.dp)
                            .clearAndSetSemantics {},
                        color = ink,
                    )
                }

                is FolderMarkFace.Glyph -> {
                    Icon(
                        imageVector = target.icon,
                        contentDescription = null,
                        tint = ink,
                        modifier = Modifier.size(if (target.staticBusy) 14.dp else 16.dp),
                    )
                }
            }
        }
    }
}
