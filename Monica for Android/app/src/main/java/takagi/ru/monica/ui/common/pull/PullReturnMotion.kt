package takagi.ru.monica.ui.common.pull

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class PullReturnMotion(private val focusDistance: Float) {
    private var pendingSearch: (() -> Unit)? = null

    fun queueSearch(open: () -> Unit) {
        pendingSearch = open
    }

    fun cancelSearch() {
        pendingSearch = null
    }

    private fun openPendingSearch() {
        val open = pendingSearch ?: return
        pendingSearch = null
        open()
    }

    private var job: Job? = null
    var running by mutableStateOf(false)
        private set

    fun interrupt() {
        cancelSearch()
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
            openPendingSearch()
            return
        }
        // Bound the release speed so the spring stays inside the available travel.
        val room = (1f - offset / limit.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val speed = if (velocity > 0f) velocity * room * room else velocity
        val initial = speed.coerceIn(-5f * offset, minOf(offset * 3f, (limit - offset).coerceAtLeast(0f) * 8f))
        running = true
        job = scope.launch {
            animate(offset, 0f, initialVelocity = initial,
                animationSpec = spring(dampingRatio = 1f, stiffness = 169f, visibilityThreshold = 0.45f),
            ) { value, _ ->
                update(value.coerceAtLeast(0f))
                if (value <= focusDistance) openPendingSearch()
            }
            // A new drag cancels this job and takes over at the last rendered offset.
            update(0f)
            running = false
            openPendingSearch()
        }
    }
}
