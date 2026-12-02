package takagi.ru.monica.ui.cardwallet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion

/** One clock per manually toggled stack, including reversals while the rows are moving. */
@Composable
internal fun rememberWalletReveals(
    expanded: Set<String>, enabled: Boolean
): SnapshotStateMap<String, Animatable<Float, AnimationVector1D>> {
    val reveals = remember(enabled) { mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>() }
    for ((id, motion) in reveals) key(id) {
        val open = id in expanded
        LaunchedEffect(open) {
            motion.animateTo(if (open) 1f else 0f, tween(260))
            reveals.remove(id)
        }
    }
    HighRefreshDuringMotion(reveals.isNotEmpty())
    return reveals
}

internal fun Modifier.walletMemberReveal(motion: Animatable<Float, AnimationVector1D>?): Modifier =
    if (motion == null) this else this.clipToBounds().layout { measurable, constraints ->
        val row = measurable.measure(constraints)
        layout(row.width, (row.height * motion.value).roundToInt()) {
            row.placeRelativeWithLayer(0, 0) { alpha = motion.value }
        }
    }

@Composable
internal fun Modifier.walletDragLift(dragging: Boolean, enabled: Boolean, cardShape: Shape): Modifier {
    if (!enabled) return this
    val lift by animateFloatAsState(if (dragging) 1f else 0f, tween(160), label = "wallet drag lift")
    return graphicsLayer {
        scaleX = 1f + .035f * lift
        scaleY = scaleX
        shadowElevation = 8.dp.toPx() * lift
        shape = cardShape
    }
}
