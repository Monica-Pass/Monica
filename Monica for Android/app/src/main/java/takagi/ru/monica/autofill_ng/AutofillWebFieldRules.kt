package takagi.ru.monica.autofill_ng

import android.view.autofill.AutofillId
import java.util.Locale
import takagi.ru.monica.autofill_ng.EnhancedAutofillStructureParserV2.FieldHint
import takagi.ru.monica.autofill_ng.EnhancedAutofillStructureParserV2.ParsedItem

/** Metadata from the current document only. Never inspect an editable value to infer its role. */
internal data class AutofillWebControl(val type: String, val name: String, val id: String, val declared: String?, val passwordPlaceholder: Boolean) {
    val namedRole: String? get() = listOfNotNull(exactNames[name], exactNames[id]).distinct().singleOrNull()
    // Weak inference may change the guessed role. Contradictory markup still excludes the ID.
    val conflictsWithDeclaration: Boolean get() =
        (type == "password" && declared != null && declared !in setOf("password", "new-password", "one-time-code", "cc-csc")) ||
        (declared in setOf("password", "new-password") && type in setOf("email", "tel", "url", "number", "search", "textarea")) ||
        (type == "text" && declared == null && passwordPlaceholder) ||
        (exactNames[name] != null && exactNames[id] != null && exactNames[name] != exactNames[id])

    fun rejects(role: FieldHint, semantic: String?): Boolean {
        val password = role == FieldHint.PASSWORD || role == FieldHint.NEW_PASSWORD
        if (password && type in setOf("email", "tel", "url", "number", "search", "textarea")) return true
        if (password && type == "text" && declared !in setOf("password", "new-password") && semantic !in setOf("password", "new-password")) return true
        if (type == "password" && !password && role != FieldHint.OTP_CODE && role != FieldHint.CREDIT_CARD_SECURITY_CODE) return true
        if (role == FieldHint.CREDIT_CARD_SECURITY_CODE && declared == null && semantic == null && namedRole != "cc-csc") return true
        return namedRole != null && semantic != null && namedRole != semantic
    }

    companion object {
        private val exactNames = mapOf("card_number" to "cc-number", "cc_number" to "cc-number",
            "cvv" to "cc-csc", "cvc" to "cc-csc", "csc" to "cc-csc", "card_security_code" to "cc-csc",
            "passport_number" to "passport-number", "license_number" to "license-number", "ssn" to "ssn")
        fun read(attributes: List<Pair<String, String>>, tag: String?): AutofillWebControl {
            fun attr(name: String) = attributes.firstOrNull { it.first.equals(name, true) }?.second
                ?.take(128)?.lowercase(Locale.ROOT).orEmpty()
            val type = attr("type").ifEmpty { if (tag.equals("textarea", true)) "textarea" else "" }
            return AutofillWebControl(type, attr("name"), attr("id"), AutofillHtmlHintTokens.detail(attr("autocomplete"))?.field,
                attr("placeholder").trim() in setOf("password", "密码", "密碼"))
        }
    }
}

internal object AutofillWebFieldRules {
    private val numbered = Regex("([a-z][a-z0-9_-]{0,47}?)([0-9]{1,2})")
    // Null means the attribute has no shared numbering. False means the numbering disagrees.
    private fun ordered(names: List<String>): Boolean? {
        val matches = names.map { numbered.matchEntire(it) ?: return null }
        if (matches.map { it.groupValues[1] }.distinct().size != 1) return null
        return matches.withIndex().all { (index, match) -> match.groupValues[2] == (index + 1).toString() }
    }

    /** Input is already scoped to one window, web document, form owner and autocomplete section. */
    fun select(items: MutableList<ParsedItem>, scope: MutableSet<AutofillId>, focused: AutofillId?,
               hasForm: Boolean, controls: Map<AutofillId, AutofillWebControl>) {
        fun reject(ids: Set<AutofillId>) {
            if (focused in ids) { items.clear(); scope.clear() }
            else { items.removeAll { it.id in ids }; scope.removeAll(ids) }
        }
        reject(controls.filter { (id, control) -> id in scope && control.conflictsWithDeclaration }.keys +
            items.filter { controls[it.id]?.rejects(it.hint, it.semanticHint) == true }.map { it.id })
        if (items.isEmpty()) return
        val accounts = items.filter { it.semanticHint == "username" && it.isVisible }
        if (accounts.size > 1 && items.any { it.hint == FieldHint.PASSWORD }) {
            reject(items.filter { it.hint in setOf(FieldHint.PASSWORD, FieldHint.USERNAME, FieldHint.EMAIL_ADDRESS,
                FieldHint.PHONE_NUMBER) }.mapTo(mutableSetOf()) { it.id })
        }
        val passwordCells = items.filter { it.hint == FieldHint.PASSWORD && it.textRule.limit == 1 }
        if (passwordCells.size > 1) {
            // A saved password is one value. These cells have no declared per-character mapping.
            reject(passwordCells.mapTo(mutableSetOf()) { it.id })
        }
        for ((role, width, count) in listOf(Triple(FieldHint.OTP_CODE, 1, 6), Triple(FieldHint.CREDIT_CARD_NUMBER, 4, 4))) {
            val orderedItems = items.sortedBy { it.traversalIndex }
            val group = orderedItems.filter { it.hint == role }
            if (group.isEmpty()) continue
            if (group.none { it.textRule.limit == width } && (role != FieldHint.OTP_CODE || group.size == 1)) continue
            val fields = group.mapNotNull { controls[it.id] }
            val positions = group.map { orderedItems.indexOf(it) }
            val orders = listOf(ordered(fields.map { it.name }), ordered(fields.map { it.id }))
            if (!hasForm || group.size != count || fields.size != count || positions.last() - positions.first() + 1 != count ||
                fields.any { it.type !in setOf("tel", "text", "") && !(role == FieldHint.OTP_CODE && it.type == "password") } ||
                group.any { !it.isVisible || it.textRule.limit != width ||
                    it.semanticHint != if (role == FieldHint.OTP_CODE) "one-time-code" else "cc-number" } ||
                true !in orders || false in orders) {
                reject(group.mapTo(mutableSetOf()) { it.id })
            } else {
                group.forEachIndexed { index, field ->
                    items[items.indexOf(field)] = field.copy(textRule = field.textRule.copy(part = index))
                }
            }
        }
    }
}
