package takagi.ru.monica.ui.password

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

/**
 * Single-layer height transition for [StackedPasswordGroup]: keeps one persistent header mounted
 * and smoothly reveals/hides the optional expanded body from the shared [PasswordStackMotion] clock.
 *
 * The body is only composed while expanded or animating out, so collapsed stacks keep no hidden
 * credential subtrees mounted. Because the body receives identical constraints on each frame,
 * Compose reuses its cached measurement instead of re-measuring every password card per frame.
 */
@Composable
internal fun PasswordStackCardLayout(
    motion: PasswordStackMotion,
    header: @Composable () -> Unit,
    body: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            header()
            if (body != null) {
                body()
            }
        }
    ) { measurables, constraints ->
        val p = motion.spatialProgress().coerceIn(0f, 1f)
        val childConstraints = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val headerPlaceable = measurables[0].measure(childConstraints)
        val bodyPlaceable = measurables.getOrNull(1)?.measure(childConstraints)

        val revealedBodyHeight = if (bodyPlaceable != null) {
            (bodyPlaceable.height * p).roundToInt()
        } else {
            0
        }
        val width = maxOf(headerPlaceable.width, bodyPlaceable?.width ?: 0)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val totalHeight = (headerPlaceable.height + revealedBodyHeight)
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(width = width, height = totalHeight) {
            headerPlaceable.placeRelative(0, 0)
            bodyPlaceable?.placeRelative(0, headerPlaceable.height)
        }
    }
}

/**
 * Retained for manual stack groups ([PasswordManualStackGroup]) that swap collapsed/expanded cards.
 * Uses the same critically damped spatial spring and a brief non-ghosting fade-through.
 */
@Composable
internal fun Transition<Boolean>.PasswordStackContent(content: @Composable (Boolean) -> Unit) {
    // MainActivity disables shared transitions independently of local expansion.
    if (!LocalExpansionAnimationsEnabled.current) {
        content(targetState)
        return
    }
    AnimatedContent(
        transitionSpec = {
            (fadeIn(tween(durationMillis = 150, delayMillis = 50, easing = LinearOutSlowInEasing)) togetherWith
                fadeOut(tween(durationMillis = 90, easing = FastOutLinearInEasing)))
                .using(SizeTransform(clip = true) { _, _ ->
                    // No bounce in a scrolling list; springs preserve velocity on reversal.
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = PasswordStackSpatialStiffness,
                    )
                })
        }
    ) { open ->
        Box(if (open != targetState) Modifier.clearAndSetSemantics {} else Modifier) {
            content(open)
        }
    }
}
