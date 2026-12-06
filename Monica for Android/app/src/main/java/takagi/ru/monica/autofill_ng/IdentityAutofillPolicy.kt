package takagi.ru.monica.autofill_ng

/** Opt-in exceptions apply only to explicit platform / HTML identity semantics. */
internal object IdentityAutofillPolicy {
    private val identityHints = setOf(
        "name", "given-name", "additional-name", "family-name", "organization",
        "street-address", "postal-address", "address-line1", "address-line2", "address-line3",
        "address-level1", "address-level2", "address-level3", "postal-code", "country", "country-name",
    )

    fun acceptsSingle(enabled: Boolean, targets: List<EnhancedAutofillStructureParserV2.ParsedItem>): Boolean {
        val field = targets.singleOrNull() ?: return false
        return enabled && field.isFocused && field.isVisible &&
            (field.accuracy == EnhancedAutofillStructureParserV2.Accuracy.HIGHEST || field.explicitIdentityHint) &&
            AutofillProfileValues.canonical(field.semanticHint ?: field.hint.name) in identityHints
    }
}
