package takagi.ru.monica.ui.screens

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.PasswordViewModel

internal class PasswordEditorAccess(
    private val generation: Long,
    private val vaultSession: StateFlow<Long>? = null,
    private val vaultUnlocked: () -> Boolean = { true },
) {
    private val vaultGeneration = vaultSession?.value
    fun current() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
        vaultSession?.value == vaultGeneration && vaultUnlocked()

    suspend fun awaitRevocation() {
        combine(SessionManager.lockGeneration, SessionManager.isUnlocked, vaultSession ?: flowOf(0L)) { _, _, _ -> current() }
            .first { !it }
    }

    @Composable
    fun currentInEditor() = SessionManager.isUnlocked.collectAsState().value &&
        SessionManager.lockGeneration.collectAsState().value == generation &&
        vaultSession?.collectAsState()?.value == vaultGeneration && current()
}

/** One tap, one editor in the same foreground navigation host. Never saved or used to authorize a write. */
internal class PasswordEditorOpening(val source: PasswordEditorSource, val settings: AppSettings, val access: PasswordEditorAccess)

internal class PasswordEditorOpenings {
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Pair<PasswordViewModel, PasswordEditorOpening>? = null
    private val expire = Runnable { pending = null }

    fun offer(model: PasswordViewModel, opening: PasswordEditorOpening?) {
        clear()
        if (opening?.access?.current() != true) return
        pending = model to opening
        // Only bounds retention if a navigation request is discarded; taking it never waits.
        handler.postDelayed(expire, 3_000)
    }

    fun take(model: PasswordViewModel, id: Long?): PasswordEditorOpening? {
        val candidate = pending
        clear()
        return candidate?.second?.takeIf { candidate.first === model && it.source.entry.id == id && it.access.current() }
    }

    fun clear() { handler.removeCallbacks(expire); pending = null }
}

internal val LocalPasswordEditorOpenings = staticCompositionLocalOf<PasswordEditorOpenings?> { null }

@Composable
internal fun rememberPasswordEditorOpenings(): PasswordEditorOpenings {
    val slot = remember { PasswordEditorOpenings() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(slot, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) slot.clear() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); slot.clear() }
    }
    LaunchedEffect(slot) { SessionManager.lockGeneration.collect { slot.clear() } }
    return slot
}
