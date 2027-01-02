package takagi.ru.monica.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/**
 * Clipboard utility for secure password copying
 */
class ClipboardUtils(private val context: Context) {
    
    /**
     * Copy text to clipboard. Sensitive fields honor the app-level clipboard
     * auto-clear setting unless [autoClearSeconds] is passed explicitly.
     */
    fun copyToClipboard(
        text: String,
        label: String = "Monica Password",
        autoClearSeconds: Int? = null,
        sensitive: Boolean = true
    ) {
        Companion.copyToClipboard(
            context = context,
            text = text,
            label = label,
            autoClearSeconds = autoClearSeconds,
            sensitive = sensitive
        )
    }

    fun cancelAutoClear() = cancelPendingAutoClear()

    companion object {
        private val clipboardScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var clearClipboardJob: Job? = null

        fun copyToClipboard(
            context: Context,
            text: String,
            label: String = "Monica Password",
            autoClearSeconds: Int? = null,
            sensitive: Boolean = true
        ) {
            val app = context.applicationContext
            val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val owner = if (sensitive) java.util.UUID.randomUUID().toString() else null
            val clip = ClipData.newPlainText(label, text)
            if (owner != null) {
                clip.description.extras = PersistableBundle().apply {
                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                    putString(OWNER, owner)
                }
            }
            clipboard.setPrimaryClip(clip)
            clearClipboardJob?.cancel()
            if (owner == null) return
            // Only retain the random copy ID during the delay, never the copied credential.
            clearClipboardJob = clipboardScope.launch {
                val seconds = autoClearSeconds ?: SettingsManager(app).settingsFlow.first().clipboardAutoClearSeconds
                if (seconds <= 0) return@launch
                delay(seconds * 1000L)
                if (!clearIfOwned(clipboard, owner)) {
                    // Android may deny clipboard access without window focus. Retry on resume.
                    withTimeoutOrNull(5 * 60_000L) {
                        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentStateFlow.first { state ->
                            if (state != androidx.lifecycle.Lifecycle.State.RESUMED) return@first false
                            delay(400)
                            clearIfOwned(clipboard, owner)
                        }
                    }
                }
            }
        }

        private const val OWNER = "takagi.ru.monica.CLIP_ID"

        fun cancelPendingAutoClear() {
            clearClipboardJob?.cancel()
        }

        // A missing description can mean access was denied. A different ID means ownership ended.
        private fun clearIfOwned(clipboard: ClipboardManager, owner: String): Boolean = try {
            val description = clipboard.primaryClipDescription
            if (description == null) false else {
                if (description.extras?.getString(OWNER) == owner) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) clipboard.clearPrimaryClip()
                    else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                }
                true
            }
        } catch (_: RuntimeException) {
            false
        }
    }
}
