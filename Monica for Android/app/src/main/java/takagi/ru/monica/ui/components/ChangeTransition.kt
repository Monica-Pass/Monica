package takagi.ru.monica.ui.components

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** Keep the initial value for the first change without starting animation jobs on every visible row. */
@Composable
internal fun <T> rememberChangeTransition(target: T, enabled: Boolean, label: String): Transition<T>? {
    if (!enabled) return null
    val state = remember { MutableTransitionState(target) }
    if (state.isIdle && state.currentState == target) return null
    state.targetState = target
    return rememberTransition(state, label = label)
}
