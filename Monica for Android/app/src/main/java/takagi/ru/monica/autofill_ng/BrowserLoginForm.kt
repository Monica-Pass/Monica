package takagi.ru.monica.autofill_ng

import android.app.assist.AssistStructure
import android.view.autofill.AutofillId
import takagi.ru.monica.autofill_ng.EnhancedAutofillStructureParserV2.FieldHint
import takagi.ru.monica.autofill_ng.EnhancedAutofillStructureParserV2.ParsedItem

/** Names refer to the current browser document, not Android view positions or credential values. */
internal data class BrowserLoginForm(val pkg: String, val host: String, val passwordId: String, val accountId: String?) {
    companion object {
        fun from(structure: AssistStructure, pkg: String, host: String?, scheme: String?, items: List<ParsedItem>): BrowserLoginForm? {
            if (structure.windowNodeCount != 1 || structure.activityComponent?.packageName != pkg ||
                !scheme.equals("https", true) || host == null) return null
            val origin = AutofillHostPolicy.host(host) ?: return null
            val password = items.singleOrNull { it.hint == FieldHint.PASSWORD && it.isVisible } ?: return null
            val accounts = items.filter { it.hint == FieldHint.USERNAME || it.hint == FieldHint.EMAIL_ADDRESS }
            if (accounts.size > 1 || items.any { it.hint == FieldHint.NEW_PASSWORD } ||
                !(password.isFocused || accounts.singleOrNull()?.isFocused == true)) return null
            val required = listOfNotNull(password.id, accounts.singleOrNull()?.id)
            val names = mutableMapOf<AutofillId, String>()
            val stack = ArrayDeque<Pair<AssistStructure.ViewNode, Boolean>>()
            stack.add(structure.getWindowNodeAt(0).rootViewNode to false)
            var count = 0
            while (stack.isNotEmpty()) {
                if (++count > 700) return null
                val (node, inheritedOrigin) = stack.removeLast()
                val tag = node.htmlInfo?.tag
                if (tag.equals("iframe", true) || tag.equals("frame", true) || tag.equals("webview", true)) return null
                val domain = node.webDomain
                if (domain != null && AutofillHostPolicy.host(domain) != origin) return null
                if (node.webScheme != null && !node.webScheme.equals("https", true)) return null
                val inOrigin = inheritedOrigin || domain != null
                val id = node.autofillId
                if (id != null && id in required) {
                    if (!inOrigin || !tag.equals("input", true)) return null
                    val name = node.htmlInfo?.attributes.orEmpty().singleOrNull { it.first.equals("id", true) }?.second
                        ?.takeIf { it.isNotBlank() && it.length <= 128 } ?: return null
                    if (name in names.values || names.put(id, name) != null) return null
                }
                if (node.childCount > 700 - stack.size) return null
                for (i in 0 until node.childCount) stack.add(node.getChildAt(i) to inOrigin)
            }
            if (names.size != required.size) return null
            return BrowserLoginForm(pkg, origin, names.getValue(password.id), accounts.singleOrNull()?.let { names.getValue(it.id) })
        }
    }
}
