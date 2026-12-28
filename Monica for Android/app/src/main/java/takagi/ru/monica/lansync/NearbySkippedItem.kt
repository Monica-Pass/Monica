package takagi.ru.monica.lansync

import org.json.JSONObject
import takagi.ru.monica.data.PasskeyEntry

/** Screen-only metadata. Never put names into the wire, clipboard diagnostics or logs. */
internal data class NearbySkippedItem(val name: String, val reason: Reason) {
    enum class Reason { BLOB, ARCHIVE, ICON, IMAGE, ATTACHMENT }
    val requiresFileRetry get() = reason == Reason.IMAGE || reason == Reason.ICON || reason == Reason.ATTACHMENT
    override fun toString() = "NearbySkippedItem($reason)"
}

private fun String.displayLabel() = filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }.take(100)

private fun LanSyncException.skipReason(): NearbySkippedItem.Reason? = when {
    code == "invalid_passkey_material" && operation.endsWith("_blob_extensions_unsupported") -> NearbySkippedItem.Reason.BLOB
    code == "invalid_password_payload" && operation == "password_archived_at_type" -> NearbySkippedItem.Reason.ARCHIVE
    code == "asset_unavailable" && operation == "local_icon" -> NearbySkippedItem.Reason.ICON
    code == "asset_unavailable" && operation == "local_image" -> NearbySkippedItem.Reason.IMAGE
    code == "asset_unavailable" && operation == "local_attachment" -> NearbySkippedItem.Reason.ATTACHMENT
    else -> null
}

internal class NearbyScanExclusions {
    val rows = ExactJson.arrayValue()
    val notices = mutableListOf<NearbySkippedItem>()
    var firstAssetFailure: LanSyncException? = null
        private set

    suspend fun scan(address: String, global: String?, title: String, passkey: PasskeyEntry? = null,
        block: suspend () -> DevicePasswordSnapshot): DevicePasswordSnapshot? = try {
        block()
    } catch (failure: LanSyncException) {
        val reason = failure.skipReason() ?: throw failure
        val identity = ExactJson.objectValue().put("local_id", address).put("global_id", global.orEmpty())
        if (passkey != null) identity.put("credential_id", passkey.credentialId).put("rp_id", passkey.rpId)
        note(identity, title, reason, failure)
        null
    }

    fun missingSource(row: DevicePasswordSnapshot, present: Set<String>): Boolean {
        val descriptors = row.data.optJSONArray("assets") ?: return false
        for (index in 0 until descriptors.length()) {
            val asset = descriptors.getJSONObject(index)
            if (asset.getString("id") in present) continue
            val name = asset.optString("file_name").displayLabel()
            note(ExactJson.objectValue().put("local_id", row.localId).put("global_id", row.globalId),
                assetLabel(row.data, asset), assetReason(asset), LanSyncException("asset_unavailable", "local_attachment", name))
            return true
        }
        return false
    }

    private fun note(identity: JSONObject, title: String, reason: NearbySkippedItem.Reason, failure: LanSyncException) {
        rows.put(identity)
        notices += NearbySkippedItem(title.displayLabel().ifBlank { identity.getString("local_id") }, reason)
        if (firstAssetFailure == null && failure.code == "asset_unavailable") firstAssetFailure = failure
    }
}

private fun assetReason(asset: JSONObject) = when {
    asset.optBoolean("icon") -> NearbySkippedItem.Reason.ICON
    asset.optBoolean("image") -> NearbySkippedItem.Reason.IMAGE
    else -> NearbySkippedItem.Reason.ATTACHMENT
}

private fun assetLabel(data: JSONObject, asset: JSONObject) =
    listOf(data.optString("title").displayLabel().take(48), asset.optString("file_name").displayLabel().take(48))
        .filter(String::isNotBlank).joinToString(" · ")

/** Only defer known, item-local conditions before any write. Integrity and I/O failures still abort. */
internal fun nearbyIncomingIssue(data: JSONObject, local: Boolean, available: (String) -> Boolean): NearbySkippedItem? {
    try {
        DeviceVaultShape.validate(data)
    } catch (failure: LanSyncException) {
        val reason = failure.skipReason()?.takeIf { local } ?: throw failure
        return NearbySkippedItem(data.optString("title").displayLabel(), reason)
    }
    if (!local) return null
    val assets = data.optJSONArray("assets") ?: return null
    for (index in 0 until assets.length()) {
        val asset = assets.getJSONObject(index)
        if (!available(asset.getString("id"))) {
            return NearbySkippedItem(assetLabel(data, asset), assetReason(asset))
        }
    }
    return null
}
