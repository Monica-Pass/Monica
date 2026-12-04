package takagi.ru.monica.ui.animation

import android.animation.ValueAnimator
import android.os.PowerManager
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import takagi.ru.monica.ui.LocalReduceAnimations

/**
 * A temporary preference for the fastest mode at the window's current resolution.
 * Local animations can supply their own policy independently of shared-transition safe mode.
 */
@Composable
internal fun HighRefreshDuringMotion(
    active: Boolean,
    enabled: Boolean = !LocalReduceAnimations.current,
) {
    if (!active || !enabled) return
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: LocalActivity.current?.window ?: return
    DisposableEffect(view, window) {
        val display = view.display
        val power = view.context.getSystemService(PowerManager::class.java)
        val release = if (display != null && ValueAnimator.areAnimatorsEnabled() && !power.isPowerSaveMode) {
            val current = display.mode
            val rate = display.supportedModes.asSequence()
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxOfOrNull { it.refreshRate } ?: 0f
            MotionRefreshRequests.acquire(window, rate)
        } else null
        onDispose { release?.invoke() }
    }
}

/** All acquisitions and disposals are Compose UI-thread effects. */
internal object MotionRefreshRequests {
    private data class Request(val rate: Float, var users: Int = 1)
    private val active = mutableMapOf<Window, Request>()

    fun acquire(window: Window, rate: Float): (() -> Unit)? {
        val params = window.attributes
        val existing = active[window]
        if (existing != null) {
            existing.users++
        } else {
            if (rate <= 61f || params.preferredDisplayModeId != 0 || params.preferredRefreshRate != 0f) return null
            params.preferredRefreshRate = rate
            window.attributes = params
            active[window] = Request(rate)
        }
        return { release(window) }
    }

    private fun release(window: Window) {
        val request = active.getValue(window)
        if (--request.users > 0) return
        active.remove(window)
        val params = window.attributes
        if (params.preferredRefreshRate == request.rate) {
            params.preferredRefreshRate = 0f
            window.attributes = params
        }
    }
}
