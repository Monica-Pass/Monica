package takagi.ru.monica.ui.scale

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.roundToInt
import takagi.ru.monica.data.InterfaceScale
import takagi.ru.monica.ui.animation.AnimationUtils
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

internal val LocalInterfaceScalePreview = compositionLocalOf<MutableState<Int?>?> { null }

internal val LocalInterfaceScaleMoving = compositionLocalOf { false }

@Composable
fun ProvideMonicaInterfaceScale(
    scalePercent: Int,
    animationsEnabled: Boolean = LocalExpansionAnimationsEnabled.current,
    displayPercent: Int? = null,
    content: @Composable () -> Unit
) {
    val baseDensity = LocalDensity.current
    val preview = remember { mutableStateOf<Int?>(null) }
    val targetDensity = InterfaceScale.calculateDensity(baseDensity.density,
        InterfaceScale.resolveSystemPercent(scalePercent, displayPercent))
    val visualTarget = InterfaceScale.calculateDensity(baseDensity.density,
        InterfaceScale.resolveSystemPercent(scalePercent, preview.value ?: displayPercent))
    val density = if (animationsEnabled) {
        animateFloatAsState(
            targetValue = visualTarget,
            animationSpec = if (preview.value != null) snap() else
                tween(AnimationUtils.DURATION_MEDIUM, easing = AnimationUtils.standardEasing),
            label = "monicaInterfaceDensity"
        )
    } else rememberUpdatedState(visualTarget)
    val moving by remember(density, targetDensity) { derivedStateOf { density.value != targetDensity } }
    HighRefreshDuringMotion(moving)
    val appDensity = remember(targetDensity, baseDensity.fontScale) {
        Density(density = targetDensity, fontScale = baseDensity.fontScale)
    }
    // Publish density once per setting change. Keep text wrapping and the visible viewport
    // in sync by reading the animation in layout, without invalidating the whole composition.
    Box(Modifier.layout { measurable, constraints ->
        val scale = density.value / targetDensity
        fun logical(px: Int) = if (px == Constraints.Infinity) px else (px / scale).roundToInt()
        val logicalConstraints = if (scale == 1f) constraints else Constraints.fitPrioritizingWidth(
            minWidth = logical(constraints.minWidth), maxWidth = logical(constraints.maxWidth),
            minHeight = logical(constraints.minHeight), maxHeight = logical(constraints.maxHeight)
        )
        val child = measurable.measure(logicalConstraints)
        layout(constraints.constrainWidth((child.width * scale).roundToInt()),
            constraints.constrainHeight((child.height * scale).roundToInt())) {
            if (scale == 1f) child.place(0, 0) else child.placeWithLayer(0, 0) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = scale
                scaleY = scale
            }
        }
    }, propagateMinConstraints = true) {
        CompositionLocalProvider(LocalDensity provides appDensity, LocalInterfaceScaleMoving provides moving, LocalInterfaceScalePreview provides preview) {
            content()
        }
    }
}
