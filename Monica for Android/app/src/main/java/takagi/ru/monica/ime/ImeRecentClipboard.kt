package takagi.ru.monica.ime

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One transient suggestion from the system clipboard. Never writes clipboard content or history. */
internal class ImeRecentClipboard(
    private val context: Context,
    private val scope: CoroutineScope,
    private val canPaste: () -> Boolean,
    private val onSuggestion: (ImeClipboardSuggestion?) -> Unit,
) {
    private val clipboard = context.getSystemService(ClipboardManager::class.java)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private var active = false
    private var shown: ImeClipboardToken? = null
    private var dismissed: ImeClipboardToken? = null
    private var timedToken: ImeClipboardToken? = null
    private var deadline = 0L
    private var expiry: Job? = null
    private val listener = ClipboardManager.OnPrimaryClipChangedListener { refresh() }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = clearPresentation()
    }

    fun start() {
        if (!active) {
            active = true
            clipboard.addPrimaryClipChangedListener(listener)
            ContextCompat.registerReceiver(context, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        refresh()
    }

    fun stop() {
        if (active) {
            active = false
            clipboard.removePrimaryClipChangedListener(listener)
            context.unregisterReceiver(screenOff)
        }
        clearPresentation()
    }

    private fun available() = active && canPaste() && power.isInteractive && !keyguard.isDeviceLocked

    private data class CurrentClip(val suggestion: ImeClipboardSuggestion, val text: String)

    private fun readCurrent(): CurrentClip? {
        if (!available()) return null
        return runCatching {
            val clip = clipboard.primaryClip ?: return null
            // No URI coercion or multi-item clipboard history.
            if (clip.itemCount != 1) return null
            val text = clip.getItemAt(0).text ?: return null
            if (text.length > ImeRecentClipboardPolicy.MaxTextLength) return null
            val plain = text.toString()
            val suggestion = ImeRecentClipboardPolicy.suggestion(
                plain, clip.description.timestamp, System.currentTimeMillis(),
                clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true
            ) ?: return null
            CurrentClip(suggestion, plain)
        }.getOrNull()
    }

    private fun remaining(token: ImeClipboardToken): Long {
        val wallRemaining = ImeRecentClipboardPolicy.remainingMillis(token.copiedAt, System.currentTimeMillis())
        val now = SystemClock.elapsedRealtime()
        if (timedToken != token) {
            timedToken = token
            deadline = now + wallRemaining
        }
        return minOf(wallRemaining, (deadline - now).coerceAtLeast(0))
    }

    fun refresh() {
        clearPresentation()
        val clip = readCurrent() ?: return
        val token = clip.suggestion.token
        val remaining = remaining(token)
        if (token == dismissed || remaining == 0L) return
        shown = token
        onSuggestion(clip.suggestion)
        expiry = scope.launch {
            delay(remaining)
            clearPresentation()
        }
    }

    fun dismiss(token: ImeClipboardToken) {
        if (shown != token) return
        dismissed = token
        clearPresentation()
    }

    fun paste(token: ImeClipboardToken, commit: (String) -> Boolean) {
        if (shown != token) return
        val current = readCurrent()
        if (current?.suggestion?.token != token || remaining(token) == 0L) {
            refresh()
            return
        }
        if (commit(current.text)) dismiss(token)
    }

    private fun clearPresentation() {
        expiry?.cancel()
        expiry = null
        shown = null
        onSuggestion(null)
    }
}
