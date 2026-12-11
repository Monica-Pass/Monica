package takagi.ru.monica.autofill_ng

import takagi.ru.monica.autofill_ng.EnhancedAutofillStructureParserV2.FieldHint
import takagi.ru.monica.autofill_ng.EnhancedAutofillStructureParserV2.ParsedItem
import takagi.ru.monica.autofill_ng.EnhancedAutofillStructureParserV2.ParsedStructure

internal object AutofillFormTargets {
    fun code(item: ParsedItem) = item.hint == FieldHint.OTP_CODE && item.semanticHint == "one-time-code"
    private fun isPhonePart(item: ParsedItem) = item.semanticHint?.substringAfterLast(' ')?.startsWith("tel-") == true
    fun profileFocus(items: List<ParsedItem>): Boolean = items.any { it.isFocused &&
        (isPhonePart(it) || it.hint == FieldHint.IDENTITY_NUMBER ||
            it.hint != FieldHint.USERNAME && isDocumentKeyAutofillHint(it.semanticHint ?: it.hint.name)) } &&
        items.none { it.hint == FieldHint.PASSWORD || it.hint == FieldHint.NEW_PASSWORD }

    fun forFill(parsed: ParsedStructure, manual: Boolean): List<ParsedItem> {
        val items = parsed.items
        val focus = items.firstOrNull { it.isFocused }
        if (focus?.hint == FieldHint.OTP_CODE) {
            val codes = items.filter { it.hint == FieldHint.OTP_CODE }
            return codes.takeIf { it.all(::code) && (it.size == 1 && focus.textRule.part < 0 ||
                it.size == 6 && it.map { item -> item.textRule.part }.toSet() == (0..5).toSet()) }.orEmpty()
        }
        val others = items.filterNot { it.hint == FieldHint.OTP_CODE }
        if (parsed.webView && parsed.formPurpose in setOf(AutofillFormPurpose.SIGN_UP, AutofillFormPurpose.CHANGE_PASSWORD,
                AutofillFormPurpose.RESET_PASSWORD)) {
            if (parsed.formPurpose == AutofillFormPurpose.CHANGE_PASSWORD && manual && focus?.hint == FieldHint.PASSWORD) {
                return listOf(focus)
            }
            // Creating a password is a separate user action. Do not offer a saved login on the registration account.
            return others.filter { it.hint == FieldHint.NEW_PASSWORD }
        }
        return if (profileFocus(others)) others.filterNot { isBankCardKeyAutofillHint(it.semanticHint ?: it.hint.name) }
        else others
    }
}
