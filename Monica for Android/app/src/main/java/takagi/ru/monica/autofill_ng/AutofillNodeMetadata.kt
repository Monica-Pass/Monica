package takagi.ru.monica.autofill_ng

import android.app.assist.AssistStructure
import android.view.ViewStructure

// Browser providers can send null list entries, names, values and hints through the platform API.
internal fun ViewStructure.HtmlInfo?.validAttributes(): List<Pair<String, String>> =
    this?.attributes?.mapNotNull { entry: android.util.Pair<String, String>? ->
        validHtmlAttribute(entry?.first, entry?.second)
    }.orEmpty()

internal fun validHtmlAttribute(name: String?, value: String?): Pair<String, String>? =
    // An explicit empty value is significant for form="": it does not inherit an ancestor form.
    if (name.isNullOrBlank() || value == null) null else name to value

internal fun AssistStructure.ViewNode.validAutofillHints(): List<String> =
    autofillHints?.mapNotNull { hint: String? -> hint?.takeUnless(String::isBlank) }.orEmpty()

/** HTML boolean attributes remain true even when their literal value is "false". */
internal fun AssistStructure.ViewNode.isReadOnlyOrDisabledAutofillTarget(): Boolean =
    !isEnabled || htmlInfo.validAttributes().any { (name, value) ->
        name.equals("readonly", true) || name.equals("disabled", true) ||
            ((name.equals("aria-readonly", true) || name.equals("aria-disabled", true)) && value.equals("true", true))
    }

/** Match widget metadata only. Never inspect a form value or exclude the surrounding site. */
internal object AutofillVerificationWidget {
    fun identifier(value: String?): Boolean {
        val id = value?.trim()?.lowercase(java.util.Locale.ROOT) ?: return false
        return id == "cf-turnstile" || id.startsWith("cf-turnstile-") ||
            id == "g-recaptcha-response" || id == "h-captcha-response" || id == "cf-chl-widget" ||
            id.startsWith("cf-chl-widget-")
    }

    fun matches(host: String?, tag: String?, attributes: List<Pair<String, String>>): Boolean {
        if (host == "challenges.cloudflare.com") return true
        return attributes.any { (key, value) ->
            when {
                key.equals("id", true) || key.equals("name", true) -> identifier(value)
                key.equals("class", true) -> value.split(' ', '\t', '\n').any { it == "cf-turnstile" }
                tag.equals("iframe", true) && key.equals("src", true) ->
                    AutofillHostPolicy.host(value) == "challenges.cloudflare.com"
                else -> false
            }
        }
    }
}
