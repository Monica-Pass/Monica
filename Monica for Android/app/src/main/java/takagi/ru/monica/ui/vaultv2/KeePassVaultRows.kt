package takagi.ru.monica.ui.vaultv2

import takagi.ru.monica.ui.password.rememberKeePassTags
import takagi.ru.monica.ui.password.LocalKeePassTags
import androidx.compose.runtime.Composable
import java.util.UUID
import takagi.ru.monica.keepass.KeePassNativeEntryIdentity

private fun VaultV2Item.recordId(): Long? = passwordEntry?.id ?: totpItem?.id ?: secureItem?.id ?: passkeyEntry?.id

internal fun VaultV2Item.nativeTags(tagsById: Map<Long, List<String>>): List<String> {
    if (tagsById.isEmpty() || keepassDatabaseId() == null) return emptyList()
    return tagsById[recordId()].orEmpty()
}

@Composable
internal fun VaultV2Item.rememberNativeTags(): List<String> {
    val databaseId = keepassDatabaseId() ?: return emptyList()
    val id = recordId() ?: return emptyList()
    if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(id)) return LocalKeePassTags.current[id].orEmpty()
    return rememberKeePassTags(databaseId, id, keepassEntryUuid(), passkeyEntry?.credentialId)
}

internal fun VaultV2Item.hasVaultType(target: VaultV2ItemType): Boolean =
    type == target || keepassParts.any { it.type == target }

private fun VaultV2Item.entryIdentity(): KeePassNativeEntryIdentity? {
    val database = keepassDatabaseId() ?: return null
    val raw = passkeyEntryUuid ?: keepassEntryUuid() ?: return null
    if (raw.length != 36) return null
    val uuid = runCatching { UUID.fromString(raw) }.getOrNull() ?: return null
    if (!uuid.toString().equals(raw, ignoreCase = true)) return null
    return KeePassNativeEntryIdentity(database, uuid)
}

/**
 * Only the primary row participates in selection and file operations. Keep the original
 * secondary rows for navigation and for rejoining a refreshed password snapshot.
 */
internal fun combineKeePassVaultRows(items: List<VaultV2Item>): List<VaultV2Item> {
    val groups = mutableMapOf<KeePassNativeEntryIdentity, MutableList<VaultV2Item>>()
    for (item in items) {
        if (item.type != VaultV2ItemType.AUTHENTICATOR && item.type != VaultV2ItemType.PASSKEY) continue
        val identity = item.entryIdentity() ?: continue
        groups.getOrPut(identity) { mutableListOf() }.add(item)
    }
    if (groups.isEmpty()) return items
    for (item in items) {
        if (item.type != VaultV2ItemType.PASSWORD) continue
        val identity = item.entryIdentity() ?: continue
        groups[identity]?.add(item)
    }

    val replacements = mutableMapOf<String, VaultV2Item>()
    val hidden = mutableSetOf<String>()
    for (rows in groups.values) {
        if (rows.size < 2 || rows.distinctBy { it.type }.size != rows.size) continue
        val primary = rows.firstOrNull { it.type == VaultV2ItemType.PASSWORD }
            ?: rows.first { it.type == VaultV2ItemType.AUTHENTICATOR }
        val parts = rows.filter { it.type != VaultV2ItemType.PASSWORD }
        val search = primary.searchableValues.toMutableList()
        for (part in parts) {
            if (part === primary) continue
            hidden.add(part.key)
            // Never copy raw OTP payloads or key material into a password's search index.
            search.add(part.title)
            search.add(part.subtitle)
            part.passkeyEntry?.let { search.add(it.rpId) }
        }
        replacements[primary.key] = primary.copy(keepassParts = parts, searchableValues = search)
    }
    if (hidden.isEmpty()) return items
    return items.mapNotNull { if (it.key in hidden) null else replacements[it.key] ?: it }
}
