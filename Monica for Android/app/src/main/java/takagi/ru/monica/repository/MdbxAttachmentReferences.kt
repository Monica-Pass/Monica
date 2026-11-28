package takagi.ru.monica.repository

import kotlinx.serialization.json.*

/** Only Monica's published attachment reference slots are remapped. Opaque values stay exact. */
internal fun remapMdbxAttachmentReferences(payload: String, type: String, version: UInt, ids: Map<String,String>): String {
    if(ids.isEmpty() || ids.all { it.key==it.value }) return payload
    val original=Json.parseToJsonElement(payload) as? JsonObject ?: return payload
    val slots=setOf("storagePath","storage_path","localPath","local_path","imagePath","image_paths","imagePaths","photoPaths","custom_icon_value","customIconValue")
    val known=setOf("login","ssh-key","note","totp","card","document-ref","identity","billing-address","payment-account","passkey","api-token","steam-mafile")
    fun hasReferences(objectValue: JsonObject): Boolean = objectValue.any { (name,value) ->
        (name in slots || name in setOf("item_data","device_sync_assets") || (name=="content" && type=="note")) &&
            (value.toString().contains("mdbx:") || (name=="device_sync_assets" && value is JsonArray && value.isNotEmpty())) ||
            (name=="data" && value is JsonObject && (value["item"] as? JsonObject)?.let(::hasReferences)==true)
    }
    val hasKnownSlots=hasReferences(original)
    require(!hasKnownSlots || (version==1u && type in known)) { "Attachment references in this schema cannot be safely copied" }
    if(version!=1u || type !in known) return payload
    fun path(value: JsonElement): JsonElement {
        if(value is JsonArray) return JsonArray(value.map(::path))
        if(value !is JsonPrimitive || !value.isString) return value
        val text=value.content
        if(text.startsWith("[")) return JsonPrimitive(path(Json.parseToJsonElement(text)).toString())
        if(!text.startsWith("mdbx:")) return value
        val id=text.removePrefix("mdbx:")
        return JsonPrimitive("mdbx:"+requireNotNull(ids[id]) { "Attachment reference does not belong to this object" })
    }
    fun owned(value: JsonObject): JsonObject = JsonObject(value.mapValues { (name,item) -> when {
        name in slots -> path(item)
        name=="device_sync_assets" && item is JsonArray -> JsonArray(item.map { record ->
            val asset=record as? JsonObject ?: error("Invalid attachment reference")
            val old=asset["local_id"]?.jsonPrimitive?.contentOrNull
            if(old==null) asset else JsonObject(asset+("local_id" to JsonPrimitive(requireNotNull(ids[old]) { "Attachment reference is missing" })))
        })
        name=="item_data" && item is JsonPrimitive && item.isString && item.content.startsWith("{") ->
            JsonPrimitive(owned(Json.parseToJsonElement(item.content).jsonObject).toString())
        name=="data" && item is JsonObject && item["item"] is JsonObject ->
            JsonObject(item+("item" to owned(item.getValue("item").jsonObject)))
        name=="content" && type=="note" && item is JsonPrimitive && item.isString ->
            JsonPrimitive(Regex("(!\\[[^\\]]*\\]\\()([^\\s)]+)(\\))").replace(item.content) { match ->
                match.groupValues[1]+path(JsonPrimitive(match.groupValues[2])).jsonPrimitive.content+match.groupValues[3]
            })
        else -> item
    } })
    return owned(original).toString()
}
