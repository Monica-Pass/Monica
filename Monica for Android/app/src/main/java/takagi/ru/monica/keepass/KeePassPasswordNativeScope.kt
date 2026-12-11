package takagi.ru.monica.keepass

import java.util.UUID
import takagi.ru.monica.viewmodel.CategoryFilter

/** A selected vault is read from UUID records, independently of the Room overview. */
internal data class KeePassPasswordNativeScope(
    val databaseId: Long,
    val groupPath: String? = null,
    val groupUuid: String? = null,
    val starred: Boolean = false,
    val uncategorized: Boolean = false,
    val passwordsOnly: Boolean = true,
) {
    /** A saved selection may outlive a file revision; only an unscoped database selects the root. */
    fun resolveGroup(browser: KeePassNativeBrowserSnapshot): KeePassNativeGroupRecord? {
        if (browser.databaseId != databaseId) return null
        val identity = when {
            groupUuid != null -> {
                val uuid = try { UUID.fromString(groupUuid) } catch (_: IllegalArgumentException) { return null }
                if (!uuid.toString().equals(groupUuid, ignoreCase = true)) return null
                KeePassNativeGroupIdentity(databaseId, uuid)
            }
            groupPath == null -> browser.rootGroup.identity
            groupPath.isBlank() -> return null
            else -> browser.uniqueGroupsByReadPath[groupPath]?.identity ?: return null
        }
        return browser.groupsByIdentity[identity]?.singleOrNull()
    }

    fun initialGroup(browser: KeePassNativeBrowserSnapshot): KeePassNativeGroupIdentity =
        checkNotNull(resolveGroup(browser)?.takeIf { groupUuid != null || groupPath == null || it.legacyPath == groupPath }) {
            "KeePass group is missing or ambiguous"
        }.identity

    fun entries(
        browser: KeePassNativeBrowserSnapshot,
        group: KeePassNativeGroupIdentity,
    ): List<KeePassNativeEntryRecord> {
        require(browser.databaseId == databaseId)
        val groups = browser.descendantGroupIdentities(group)
        return browser.entries.filter { entry ->
            (!passwordsOnly || (browser.passwordEntryUuids?.contains(entry.identity.entryUuid)
                ?: (entry.kind == KeePassNativeEntryKind.PASSWORD || entry.kind == KeePassNativeEntryKind.UNKNOWN))) &&
                (passwordsOnly || entry.kind != KeePassNativeEntryKind.TEMPLATE) &&
                !entry.isInRecycleBin &&
                entry.parentGroup in groups &&
                (!starred || entry.field("MonicaIsFavorite")?.displayValue.equals("true", ignoreCase = true)) &&
                (!uncategorized || entry.parentGroup == browser.rootGroup.identity)
        }
    }

    companion object {
        fun from(filter: CategoryFilter): KeePassPasswordNativeScope? = when (filter) {
            is CategoryFilter.KeePassDatabase -> KeePassPasswordNativeScope(filter.databaseId)
            is CategoryFilter.KeePassGroupFilter -> KeePassPasswordNativeScope(filter.databaseId, filter.groupPath, filter.groupUuid)
            is CategoryFilter.KeePassDatabaseStarred -> KeePassPasswordNativeScope(filter.databaseId, starred = true)
            is CategoryFilter.KeePassDatabaseUncategorized -> KeePassPasswordNativeScope(filter.databaseId, uncategorized = true)
            else -> null
        }
    }
}
