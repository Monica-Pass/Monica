package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Validate duplicate keys before JsonObject can silently discard an earlier field. */
internal object BitwardenWireJson {
    fun parseObject(source: String, limit: Int = 8 * 1024 * 1024): JsonObject =
        parse(source, limit, null)

    /** Only the import reviewer may discard an entire element of the root items array.
     * Sync, envelope/folder keys and all JSON syntax continue to use strict validation. */
    fun parseForItemReview(source: String, limit: Int, duplicates: MutableSet<Int>): JsonObject =
        parse(source, limit, duplicates)

    private fun parse(source: String, limit: Int, duplicates: MutableSet<Int>?): JsonObject {
        require(source.length <= limit) { "Wire document exceeds limit" }
        Scanner(source, duplicates).validate()
        return Json.parseToJsonElement(source).jsonObject
    }

    private class Scanner(private val source: String, private val duplicates: MutableSet<Int>?) {
        private var offset = 0
        fun validate() {
            value(0)
            spaces()
            require(offset == source.length) { "Unexpected trailing wire data" }
        }
        private fun value(depth: Int, item: Int? = null, items: Boolean = false) {
            require(depth <= 64) { "Wire document exceeds nesting limit" }
            spaces()
            require(offset < source.length) { "Incomplete wire document" }
            when (source[offset]) {
                '{' -> objectValue(depth + 1, item)
                '[' -> arrayValue(depth + 1, item, items)
                '"' -> stringValue()
                else -> {
                    val start = offset
                    while (offset < source.length && source[offset] !in ",]} \t\r\n") offset++
                    require(offset > start) { "Invalid wire value" }
                }
            }
        }
        private fun objectValue(depth: Int, item: Int?) {
            offset++
            spaces()
            if (take('}')) return
            val keys = HashSet<String>()
            do {
                spaces()
                val key = stringValue()
                if (!keys.add(key)) {
                    require(duplicates != null && item != null) { "Duplicate wire JSON key" }
                    duplicates.add(item)
                }
                spaces()
                require(take(':')) { "Missing wire field separator" }
                value(depth, item, depth == 1 && key == "items")
                spaces()
                if (take('}')) return
                require(take(',')) { "Missing wire object separator" }
            } while (true)
        }
        private fun arrayValue(depth: Int, item: Int?, items: Boolean) {
            offset++
            spaces()
            if (take(']')) return
            var index = 0
            do {
                value(depth, if (items) index++ else item)
                spaces()
                if (take(']')) return
                require(take(',')) { "Missing wire array separator" }
            } while (true)
        }
        private fun stringValue(): String {
            require(take('"')) { "Wire field name must be a string" }
            val start = offset - 1
            var escaped = false
            while (offset < source.length) {
                val char = source[offset++]
                if (escaped) escaped = false
                else if (char == '\\') escaped = true
                else if (char == '"') return Json.decodeFromString<String>(source.substring(start, offset))
            }
            error("Incomplete wire JSON string")
        }
        private fun spaces() {
            while (offset < source.length && source[offset] in " \t\r\n") offset++
        }
        private fun take(char: Char): Boolean = if (offset < source.length && source[offset] == char) {
            offset++
            true
        } else false
    }
}
