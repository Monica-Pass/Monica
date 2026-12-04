package takagi.ru.monica.ui.password

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

/** Size and opacity have separate timing; only one animation controls the stack height. */
@Composable
internal fun Transition<Boolean>.PasswordStackContent(content: @Composable (Boolean) -> Unit) {
    // MainActivity disables shared transitions independently of local expansion.
    if (!LocalExpansionAnimationsEnabled.current) {
        content(targetState)
        return
    }
    AnimatedContent(
        transitionSpec = {
            (fadeIn(tween(200)) togetherWith fadeOut(tween(200)))
                .using(SizeTransform(clip = true) { _, _ ->
                    // No bounce in a scrolling list; springs preserve velocity on reversal.
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f)
                })
        }
    ) { open ->
        Box(if (open != targetState) Modifier.clearAndSetSemantics {} else Modifier) {
            content(open)
        }
    }
}
