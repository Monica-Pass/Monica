package takagi.ru.monica.lansync

import kotlinx.serialization.json.*
import org.json.JSONArray
import org.json.JSONObject

/** org.json accessors for the wire schema, with exact opaque JSON numbers on every copy. */
internal object ExactJson {
    private class ObjectValue : JSONObject() {
        override fun toString(): String = element(this).toString()
        override fun toString(indentSpaces: Int): String = toString()
    }
    private class ArrayValue : JSONArray() {
        override fun toString(): String = element(this).toString()
        override fun toString(indentSpaces: Int): String = toString()
    }
    // JSONObject only rejects Float/Double infinities on insertion. Keep the original
    // numeric token, including exponents outside Double, until a known numeric accessor is used.
    private class ExactNumber(val token: String) : Number() {
        override fun toByte() = toInt().toByte()
        override fun toShort() = toInt().toShort()
        override fun toInt() = token.toBigDecimal().intValueExact()
        override fun toLong() = token.toBigDecimal().longValueExact()
        override fun toFloat() = token.toFloat()
        override fun toDouble() = token.toDouble().let { if(it.isFinite()) it else if(it<0) -Double.MAX_VALUE else Double.MAX_VALUE }
        override fun toString() = token
    }
    fun objectValue(): JSONObject = ObjectValue()
    fun objectValue(text: String): JSONObject = decode(Json.parseToJsonElement(text)) as? JSONObject
        ?: error("Expected JSON object")
    fun arrayValue(): JSONArray = ArrayValue()
    fun arrayValue(text: String): JSONArray = decode(Json.parseToJsonElement(text)) as? JSONArray
        ?: error("Expected JSON array")
    fun arrayValue(values: Collection<*>): JSONArray = ArrayValue().apply { values.forEach { put(it) } }
    fun arrayValue(values: Any): JSONArray = when(values) {
        is String -> arrayValue(values)
        is Collection<*> -> arrayValue(values)
        is Array<*> -> arrayValue(values.toList())
        else -> arrayValue(JSONArray(values).toString())
    }
    private fun decode(value: JsonElement): Any = when(value) {
        JsonNull -> JSONObject.NULL
        is JsonObject -> ObjectValue().apply { value.forEach { (key,item) -> put(key,decode(item)) } }
        is JsonArray -> ArrayValue().apply { value.forEach { put(decode(it)) } }
        is JsonPrimitive -> if(value.isString) value.content else value.booleanOrNull ?: ExactNumber(value.content)
    }
    private fun element(value: Any?): JsonElement = when(value) {
        null, JSONObject.NULL -> JsonNull
        is JSONObject -> JsonObject(value.keys().asSequence().associateWith { element(value.get(it)) })
        is JSONArray -> JsonArray((0 until value.length()).map { element(value.get(it)) })
        is ExactNumber -> Json.parseToJsonElement(value.token)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        else -> error("Unsupported JSON value")
    }
}
