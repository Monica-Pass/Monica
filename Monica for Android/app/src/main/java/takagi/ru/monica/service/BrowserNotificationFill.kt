package takagi.ru.monica.service

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import takagi.ru.monica.autofill_ng.AutofillHostPolicy
import takagi.ru.monica.autofill_ng.BrowserFillNotification
import takagi.ru.monica.autofill_ng.BrowserLoginForm
import takagi.ru.monica.autofill_ng.BrowserNotificationOptions
import java.util.UUID

/** Main-thread only. Never save node handles, tokens or page addresses across process death. */
internal class BrowserNotificationFill(private val context: Context, private val activeRoot: () -> AccessibilityNodeInfo?) {
    private data class Nodes(val window: Int, val address: String, val document: AccessibilityNodeInfo,
        val password: AccessibilityNodeInfo, val account: AccessibilityNodeInfo?)
    private data class Offer(val form: BrowserLoginForm, val nodes: Nodes, val token: String,
        var deadline: Long, var claimed: Boolean = false)
    private val handler = Handler(Looper.getMainLooper())
    private var offer: Offer? = null
    private val expire = Runnable { clear() }
    var options = BrowserNotificationOptions()
        set(value) { field = value; if (offer?.let { !value.allows(it.form.pkg) } == true) clear() }

    private fun snapshot(form: BrowserLoginForm, requireFocus: Boolean): Nodes? {
        val root = activeRoot() ?: return null
        if (root.packageName != form.pkg) return null
        val bars = if (form.pkg.startsWith("org.mozilla.")) listOf("mozac_browser_toolbar_url_view", "url_bar_title") else listOf("url_bar")
        val todo = ArrayDeque<Pair<AccessibilityNodeInfo, Boolean>>()
        todo.add(root to false)
        var document: AccessibilityNodeInfo? = null
        var password: AccessibilityNodeInfo? = null
        var account: AccessibilityNodeInfo? = null
        var url: String? = null
        var seen = 0
        while (todo.isNotEmpty()) {
            if (++seen > 500) return null
            val (node, inPage) = todo.removeLast()
            val id = node.viewIdResourceName
            val isDoc = node.className == "android.webkit.WebView"
            if (isDoc) {
                if (document != null) return null
                document = node
            }
            if (!inPage && !isDoc && bars.any { id == "${form.pkg}:id/$it" } && node.isVisibleToUser) {
                if (url != null || node.isFocused) return null
                val address = AutofillHostPolicy.address(node.text?.toString()) ?: return null
                if (address.scheme != "https" || address.host != form.host || address.port != 443) return null
                url = address.toString()
            }
            if (inPage && node.isEditable && node.isVisibleToUser && node.isEnabled) {
                if (node.packageName != form.pkg) return null
                val domId = id?.removePrefix("${form.pkg}:id/")
                if (node.isPassword) {
                    if (password != null || domId != form.passwordId) return null
                    password = node
                } else if (domId != null && domId == form.accountId) {
                    if (account != null) return null
                    account = node
                }
            }
            if (node.childCount > 500 - todo.size) return null
            for (i in 0 until node.childCount) node.getChild(i)?.let { todo.add(it to (inPage || isDoc)) }
        }
        val pass = password ?: return null
        if (form.accountId != null && account == null) return null
        if (requireFocus && !(pass.isFocused || account?.isFocused == true)) return null
        return Nodes(root.windowId, url ?: return null, document ?: return null, pass, account)
    }

    fun present(form: BrowserLoginForm): Boolean {
        if (!options.allows(form.pkg)) return false
        val nodes = snapshot(form, true) ?: run { clear(); return false }
        val current = offer
        if (current != null && current.form == form && current.nodes == nodes && alive(current)) {
            return if (current.claimed) BrowserFillNotification.available(context) else BrowserFillNotification.visible(context)
        }
        clear()
        val token = UUID.randomUUID().toString()
        if (!BrowserFillNotification.show(context, token)) return false
        offer = Offer(form, nodes, token, SystemClock.elapsedRealtime() + BrowserFillNotification.TIMEOUT)
        handler.postDelayed(expire, BrowserFillNotification.TIMEOUT)
        return true
    }

    fun claim(token: String): BrowserLoginForm? {
        val current = offer ?: return null
        if (current.token != token || current.claimed || !alive(current) || !BrowserFillNotification.available(context)) return null
        current.claimed = true
        current.deadline = SystemClock.elapsedRealtime() + 60_000L
        handler.removeCallbacks(expire)
        handler.postDelayed(expire, 60_000L)
        BrowserFillNotification.dismiss(context)
        return current.form
    }

    private fun alive(current: Offer) = options.allows(current.form.pkg) && SystemClock.elapsedRealtime() < current.deadline

    fun observeForeground() {
        val current = offer ?: return
        val root = activeRoot() ?: return
        if (root.window?.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) return
        when (root.packageName?.toString()) {
            "com.android.systemui" -> Unit // opening the shade is part of this flow
            // Android may deliver the picker's window event before Activity.onCreate claims the token.
            context.packageName -> Unit
            current.form.pkg -> if (snapshot(current.form, false) != current.nodes) clear()
            else -> clear()
        }
    }

    fun close(token: String?) { if (token != null && token == offer?.token) clear() }

    fun clear() {
        if (offer == null) return
        offer = null
        handler.removeCallbacks(expire)
        BrowserFillNotification.dismiss(context)
    }

    suspend fun fill(token: String, pkg: String?, username: String, password: String,
        beforeWrite: suspend () -> Boolean): Boolean {
        val current = offer ?: return false
        if (current.token != token || !current.claimed || current.form.pkg != pkg) return false
        fun valid() = offer === current && alive(current) && BrowserFillNotification.available(context) &&
            !context.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked &&
            context.getSystemService(android.os.PowerManager::class.java).isInteractive &&
            snapshot(current.form, false) == current.nodes
        suspend fun write(node: AccessibilityNodeInfo, value: String): Boolean {
            if (!beforeWrite() || !valid() || !node.refresh() || !node.isVisibleToUser || !node.isEnabled) return false
            return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
            })
        }
        if (!valid() || password.isEmpty()) return false
        // One attempt only. Never retry another control or fall back to pasting credentials.
        return try {
            (current.nodes.account == null || username.isEmpty() || write(current.nodes.account, username)) &&
                write(current.nodes.password, password)
        } finally { close(token) }
    }
}
