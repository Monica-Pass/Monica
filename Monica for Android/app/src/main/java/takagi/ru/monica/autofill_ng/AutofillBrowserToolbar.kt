package takagi.ru.monica.autofill_ng

import android.app.assist.AssistStructure
import android.os.Build

/** Native address bar evidence from one browser window in one FillRequest. */
internal class AutofillBrowserToolbar(private val browserPackage: String) {
    private var documents = 0
    private var ambiguous = false
    private var address: Address? = null

    data class Address(val host: String, val scheme: String?)

    fun observe(node: AssistStructure.ViewNode, inWebContent: Boolean, startsDocument: Boolean, htmlTag: String?) {
        if (startsDocument) documents++
        if (htmlTag.equals("iframe", true) || htmlTag.equals("frame", true)) ambiguous = true
        if (inWebContent || htmlTag != null || node.idPackage != browserPackage ||
            node.idEntry !in addressBarIds) return
        if (node.isFocused) {
            ambiguous = true // The user may be editing a destination they have not visited.
            return
        }
        // Android compatibility mode can redact both text and autofillValue
        // while setting the origin on Edge's native url_bar instead of the form.
        node.webDomain?.takeIf { it.isNotBlank() }?.let { domain ->
            val scheme = if (Build.VERSION.SDK_INT >= 28) node.webScheme?.takeIf(String::isNotBlank) else null
            val host = AutofillHostPolicy.host(domain)
            record(if (host != null && (scheme == null || scheme == "http" || scheme == "https")) Address(host, scheme) else null)
            return
        }
        val display = node.text?.toString()?.takeIf { it.isNotBlank() }
        val field = node.autofillValue?.takeIf { it.isText }?.textValue?.toString()?.takeIf { it.isNotBlank() }
        for (text in listOfNotNull(display, field)) {
            record(parseAddress(text))
        }
    }

    private fun record(candidate: Address?) {
        val previous = address
        if (candidate == null || previous != null && (previous.host != candidate.host ||
                previous.scheme != null && candidate.scheme != null && previous.scheme != candidate.scheme)) {
            ambiguous = true
        } else if (previous == null || candidate.scheme != null) {
            address = candidate
        }
    }

    fun forSingleWebDocument(): Address? = address.takeIf { documents == 1 && !ambiguous }

    private fun parseAddress(text: String): Address? {
        val value = text.trim()
        if (value.isEmpty() || value.length > 2048 || value.startsWith('/') || '\\' in value) return null
        val url = AutofillHostPolicy.address(value) ?: return null
        val host = url.host
        if (!AutofillHostPolicy.isIp(host) && ('.' !in host || host.none(Char::isLetter))) return null
        return Address(host, url.scheme.takeIf { "://" in value })
    }

    private companion object {
        val addressBarIds = setOf("url_bar", "location_bar_edit_text", "mozac_browser_toolbar_url_view", "url_bar_title")
    }
}
