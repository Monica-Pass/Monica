package takagi.ru.monica.autofill_ng

import android.app.assist.AssistStructure
import android.os.Build

/** maxlength counts UTF-16 code units, just like String.length. -1 means unspecified. */
data class AutofillTextRule(val limit: Int = -1, val part: Int = -1) {
    fun fits(value: String): Boolean = limit < 0 || value.length <= limit

    companion object {
        fun limit(node: AssistStructure.ViewNode, attributes: List<Pair<String, String>> = node.htmlInfo.validAttributes()): Int {
            val native = if (Build.VERSION.SDK_INT >= 28) node.maxTextLength else -1
            val type = attributes.firstOrNull { it.first.equals("type", true) }?.second
            val html = if (type.equals("number", true)) null else attributes.asSequence()
                .filter { it.first.equals("maxlength", true) }.mapNotNull { (_, raw) ->
                    raw.trim().takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }?.toIntOrNull()
                }.minOrNull()
            return listOfNotNull(native.takeIf { it >= 0 }, html).minOrNull() ?: -1
        }

        // A fixed pair per authorized ID. Use framework primitives across PendingIntents.
        fun pack(rules: List<AutofillTextRule>): ArrayList<Int>? =
            if (rules.none { it.limit >= 0 || it.part >= 0 }) null
            else rules.flatMapTo(ArrayList(rules.size * 2)) { listOf(it.limit, it.part) }

        /** Prepare one selection atomically; never return a prefix of a password, PAN or OTP. */
        fun <T> prepare(ids: List<T>, hints: List<String>, packed: List<Int>?, values: Map<T, String>,
                        nodes: Map<T, AssistStructure.ViewNode> = emptyMap()): Map<T, String> {
            if (packed != null && packed.size != 2 * ids.size || ids.toSet().size != ids.size) return emptyMap()
            val out = linkedMapOf<T, String>()
            val parts = mutableListOf<Pair<Int, T>>()
            ids.forEachIndexed { i, id ->
                val position = packed?.get(i * 2 + 1) ?: -1
                if (position >= 0) parts += i to id
            }
            if (parts.any { it.second in values }) {
                val role = AutofillProfileValues.canonical(hints.getOrNull(parts.first().first))
                val (count, width) = when (role) {
                    "one-time-code", "otp-code" -> 6 to 1
                    "cc-number" -> 4 to 4
                    else -> return emptyMap()
                }
                val source = values[parts.first().second] ?: return emptyMap()
                val digits = if (role == "cc-number") source.filterNot { it == ' ' || it == '-' } else source
                if (digits.length != count * width || !digits.all { it in '0'..'9' } ||
                    parts.size != count || parts.map { packed!![it.first * 2 + 1] }.toSet() != (0 until count).toSet()) return emptyMap()
                for ((i, id) in parts) {
                    if (values[id] != source || AutofillProfileValues.canonical(hints.getOrNull(i)) != role ||
                        packed!![i * 2] != width) return emptyMap()
                    val offset = packed[i * 2 + 1] * width
                    out[id] = digits.substring(offset, offset + width)
                }
            }
            ids.forEachIndexed { i, id ->
                val value = values[id] ?: return@forEachIndexed
                val text = out[id] ?: value
                val originalLimit = packed?.get(i * 2) ?: -1
                val node = nodes[id]
                if (originalLimit >= 0 && text.length > originalLimit ||
                    node != null && (node.isReadOnlyOrDisabledAutofillTarget() ||
                        limit(node).let { it >= 0 && text.length > it })) return emptyMap()
                out[id] = text
            }
            return out
        }
    }
}
