package takagi.ru.monica.keepass

import app.keemobile.kotpass.models.EntryValue
import takagi.ru.monica.data.model.PasswordUrlRules
import takagi.ru.monica.utils.KeePassAutofillSnapshot
import takagi.ru.monica.utils.KeePassCustomFieldData
import takagi.ru.monica.utils.KeePassEntryData

/** Labels for the system menu while the main app already has access to this KDBX.
 * Read only public, literal matching fields. The selected password is resolved by the
 * existing authenticated callback, against the original file and revision. */
internal fun openAutofillMenu(session: KeePassNativeSession, checkActive: () -> Unit): KeePassAutofillSnapshot {
    val template = KeePassTemplateEngine.templateGroupUuid(session.database)
    val templateGroups = mutableSetOf<KeePassNativeGroupIdentity>()
    // Session group nodes are in parent-before-child order.
    if (template != null) session.groupNodes.forEach { node ->
        checkActive()
        if (node.identity.groupUuid == template || node.parentGroup in templateGroups) templateGroups += node.identity
    }
    val entries = session.entryNodes.mapNotNull { node ->
        checkActive()
        if (node.isInRecycleBin || node.parentGroup in templateGroups) return@mapNotNull null
        val fields = node.entry.fields
        fun literal(vararg names: String): String? {
            for (name in names) {
                val field = fields.entries.firstOrNull { it.key.equals(name, true) } ?: continue
                val value = (field.value as? EntryValue.Plain)?.content ?: return null
                if (value.contains("{REF:", ignoreCase = true)) return null
                if (value.isNotBlank()) return value
            }
            return ""
        }
        val itemType = literal("MonicaItemType") ?: return@mapNotNull null
        val loginType = literal("MonicaLoginType") ?: return@mapNotNull null
        if (itemType.isNotEmpty() && !itemType.equals("PASSWORD", true) ||
            loginType.isNotEmpty() && !loginType.equals("PASSWORD", true) ||
            literal("MonicaIsArchived")?.let { it.isEmpty() || it.equals("false", true) } != true ||
            fields.keys.any { it.equals("_etm_template", true) || it.equals("MonicaItemData", true) } ||
            fields.none { (key, value) -> credentialKeys.any { it.equals(key, true) } && !value.isEmpty() }) return@mapNotNull null
        val rule = fields[PasswordUrlRules.FIELD]?.let {
            // An unreadable explicit rule must not fall back to a permissive default.
            val value = literal(PasswordUrlRules.FIELD) ?: return@mapNotNull null
            KeePassCustomFieldData(PasswordUrlRules.FIELD, value, false, 0)
        }
        KeePassEntryData(
            title = literal("Title", "Name").orEmpty(), username = literal("UserName", "User", "Login").orEmpty(),
            url = literal("URL", "Website", "URI").orEmpty(), password = "", notes = "",
            appPackageName = literal("App Package Name", "AppPackageName", "MonicaAppPackageName",
                "AndroidAppPackageName", "PackageName").orEmpty(),
            appName = literal("App Name", "AppName", "MonicaAppName", "Application", "Application Name").orEmpty(),
            entryUuid = node.identity.entryUuid.toString(), monicaLocalId = null, groupPath = null, groupUuid = null,
            isInRecycleBin = false, customFields = listOfNotNull(rule),
            updatedAtMillis = node.entry.times?.lastModificationTime?.toEpochMilli(),
            monicaPresentation = mapOf("MonicaIsFavorite" to literal("MonicaIsFavorite").orEmpty()),
        )
    }
    return KeePassAutofillSnapshot(session.sourceRevision, entries, emptyList())
}

// EntryValue.isEmpty() checks protected length without reading the underlying password.
private val credentialKeys = listOf("UserName", "User", "Login", "Password", "Pass", "pwd", "密码", "口令")
