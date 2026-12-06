package takagi.ru.monica.autofill_ng

/** Keep explicit card focus separate from mixed checkout fields; repeated roles delimit further blocks. */
internal object AutofillRepeatedFieldScope {
    fun <T> select(fields: List<Pair<T, String>>, focused: T): Set<T>? {
        val focusHint = fields.firstOrNull { it.first == focused }?.second ?: return null
        fun category(raw: String): Int {
            val hint = AutofillProfileValues.canonical(raw)
            return when {
                hint.startsWith("cc-") -> 1
                hint in setOf("username", "password", "new-password", "one-time-code") -> 0
                else -> 2
            }
        }
        val focusCategory = category(focusHint)
        if (focusCategory == 0) return null
        val seen = mutableSetOf<String>()
        val groups = mutableListOf<MutableSet<T>>(linkedSetOf())
        fields.filter { category(it.second) == focusCategory }.forEach { (id, hint) ->
            if (!seen.add(AutofillProfileValues.canonical(hint))) {
                groups.add(linkedSetOf())
                seen.clear()
                seen.add(AutofillProfileValues.canonical(hint))
            }
            groups.last().add(id)
        }
        // A single card block can share its HTML form with shipping and registration.
        // Mixing those roles makes the picker classify card focus as a billing address.
        return if (groups.size > 1 || focusCategory == 1) groups.firstOrNull { focused in it } else null
    }
}
