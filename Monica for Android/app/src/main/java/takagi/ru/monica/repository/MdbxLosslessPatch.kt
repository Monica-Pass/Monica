package takagi.ru.monica.repository

import kotlinx.serialization.json.*

/** Apply changes in a typed projection to its original JSON, retaining everything it did not expose. */
internal object MdbxLosslessPatch {
    fun apply(source: JsonElement?, before: JsonElement?, after: JsonElement?): JsonElement? {
        if (before == after) return source
        if (before is JsonObject && after is JsonObject) {
            val result = (source as? JsonObject)?.toMutableMap() ?: mutableMapOf()
            (before.keys + after.keys).forEach { key ->
                if (before[key] != after[key]) {
                    val value = apply(result[key], before[key], after[key])
                    if (value == null) result.remove(key) else result[key] = value
                }
            }
            return JsonObject(result)
        }
        if (before is JsonArray && after is JsonArray && source is JsonArray) {
            if (source == before) return after
            require(source.size == before.size) { "MDBX array projection is incomplete" }
            // Arrays without stable IDs can preserve metadata only with an unambiguous
            // association. Never guess which duplicate user field owns an extension.
            val unused = before.indices.toMutableSet()
            val matches = arrayOfNulls<Int>(after.size)
            after.forEachIndexed { i, value ->
                val candidates = unused.filter { before[it] == value }
                if (candidates.size == 1) matches[i] = candidates.single().also(unused::remove)
            }
            after.forEachIndexed { i, value ->
                if (matches[i] != null) return@forEachIndexed
                val objectValue = value as? JsonObject ?: return@forEachIndexed
                val candidates = unused.filter { old ->
                    val oldValue = before[old] as? JsonObject ?: return@filter false
                    val key = listOf("id", "uuid", "label").firstOrNull {
                        objectValue[it] != null && objectValue[it] != JsonNull
                    }
                    key != null && oldValue[key] == objectValue[key]
                }
                if (candidates.size == 1) matches[i] = candidates.single().also(unused::remove)
                else require(candidates.isEmpty()) { "MDBX field identity is ambiguous" }
            }
            val pending = after.indices.filter { matches[it] == null }
            if (pending.isNotEmpty() && unused.isNotEmpty()) {
                fun identity(value: JsonElement): Pair<String, JsonElement>? {
                    val obj = value as? JsonObject ?: return null
                    val key = listOf("id", "uuid").firstOrNull { obj[it] != null && obj[it] != JsonNull } ?: return null
                    return key to obj.getValue(key)
                }
                val oldIds = before.map(::identity)
                val newIds = after.map(::identity)
                val stable = oldIds.all { it != null } && newIds.all { it != null } &&
                    oldIds.distinct().size == oldIds.size && newIds.distinct().size == newIds.size
                require(stable || unused.all { source[it] == before[it] }) { "MDBX array metadata cannot be associated with the edited fields" }
            }
            return JsonArray(after.mapIndexed { i, value ->
                matches[i]?.let { old -> requireNotNull(apply(source[old], before[old], value)) } ?: value
            })
        }
        return after
    }
}
