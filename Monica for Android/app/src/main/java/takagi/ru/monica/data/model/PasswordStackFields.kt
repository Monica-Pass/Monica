package takagi.ru.monica.data.model

import takagi.ru.monica.data.CustomField

internal data class PasswordStackFields(
    val groupByEntryId: Map<Long, String>,
    val noStackEntryIds: Set<Long>,
) {
    companion object {
        fun from(fieldsByEntryId: Map<Long, List<CustomField>>): PasswordStackFields {
            val groups = mutableMapOf<Long, String>()
            val noStack = mutableSetOf<Long>()
            for ((id, fields) in fieldsByEntryId) {
                if (fields.isEmpty()) continue
                val group = fields.firstOrNull { it.title == "__monica_manual_stack_group" }?.value
                if (!group.isNullOrBlank()) groups[id] = group
                if (fields.any { it.title == "__monica_no_stack" && it.value != "0" }) noStack.add(id)
            }
            return PasswordStackFields(groups, noStack)
        }
    }
}
