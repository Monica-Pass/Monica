package takagi.ru.monica.ui.common.pull

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class PullReturnMotion {
    private var job: Job? = null
    var running by mutableStateOf(false)
        private set

    fun interrupt() {
        job?.cancel()
        job = null
        running = false
    }

    fun start(
        scope: CoroutineScope,
        offset: Float,
        limit: Float,
        velocity: Float,
        enabled: Boolean,
        update: (Float) -> Unit,
    ) {
        if (running) return
        if (!enabled || offset <= 0.5f) {
            update(0f)
            return
        }
        // Bound the release speed so the spring stays inside the available travel.
        val initial = velocity.coerceIn(-24f * offset, minOf(offset * 5f, (limit - offset).coerceAtLeast(0f) * 8f))
        running = true
        job = scope.launch {
            animate(offset, 0f, initialVelocity = initial,
                animationSpec = spring(dampingRatio = 1f, stiffness = 576f, visibilityThreshold = 0.45f),
            ) { value, _ -> update(value.coerceAtLeast(0f)) }
            // A new drag cancels this job and takes over at the last rendered offset.
            update(0f)
            running = false
        }
    }
}
