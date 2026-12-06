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
