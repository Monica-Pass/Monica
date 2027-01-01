package takagi.ru.monica.keepass

import java.util.Date
import java.util.UUID
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.utils.KeePassEntryData

internal fun KeePassEntryData.presentationRow(
    id: Long,
    databaseId: Long,
    record: KeePassNativeEntryRecord,
) = PasswordEntry(
    id = id, title = title, username = username, password = password, website = url, notes = notes,
    appPackageName = appPackageName, appName = appName, email = email, phone = phone,
    addressLine = addressLine, city = city, state = state, zipCode = zipCode, country = country,
    creditCardNumber = creditCardNumber, creditCardHolder = creditCardHolder, creditCardExpiry = creditCardExpiry, creditCardCVV = creditCardCVV,
    sshKeyData = sshKeyData, authenticatorKey = authenticatorKey, loginType = loginType, ssoProvider = ssoProvider,
    ssoRefEntryId = ssoRefEntryId, wifiMetadata = wifiMetadata,
    keepassDatabaseId = databaseId, keepassEntryUuid = entryUuid, keepassGroupPath = groupPath, keepassGroupUuid = groupUuid,
    createdAt = Date(createdAtMillis ?: 0L), updatedAt = Date(updatedAtMillis ?: 0L),
    isFavorite = record.field("MonicaIsFavorite")?.displayValue.equals("true", true),
    passwordGroupId = record.field("MonicaPasswordGroupId")?.displayValue?.takeIf(String::isNotBlank),
    replicaGroupId = record.field("MonicaReplicaGroupId")?.displayValue?.takeIf(String::isNotBlank),
    customIconType = record.field("MonicaCustomIconType")?.displayValue ?: "NONE",
    customIconValue = record.field("MonicaCustomIconValue")?.displayValue?.takeIf(String::isNotBlank),
    isArchived = record.field("MonicaIsArchived")?.displayValue.equals("true", true),
    sortOrder = record.field("MonicaSortOrder")?.displayValue?.toIntOrNull() ?: 0,
    isGroupCover = record.field("MonicaIsGroupCover")?.displayValue.equals("true", true),
    boundNoteId = record.field("MonicaBoundNoteId")?.displayValue?.toLongOrNull(),
    categoryId = record.field("MonicaCategoryId")?.displayValue?.toLongOrNull(),
    passkeyBindings = record.field("MonicaPasskeyBindings")?.displayValue.orEmpty(),
)

internal fun KeePassEntryData.presentationFields(id: Long, fieldId: (String) -> Long): List<CustomField> {
    val occurrences = mutableMapOf<String, Int>()
    return customFields.filterNot { !it.fromPortableField && it.title in KeePassMonicaPasswordStore.UI_FIELDS }.mapIndexed { index, field ->
        val count = occurrences.getOrDefault(field.title, 0)
        occurrences[field.title] = count + 1
        val slot = if (count == 0) "field:${field.title}" else "repeat-field:$count:${field.title}"
        CustomField(id = fieldId(slot), entryId = id, title = field.title,
            value = field.value, isProtected = field.isProtected, sortOrder = index)
    }
}

/** Legacy local IDs can collide. Only a unique match may become a native link. */
internal fun resolveKeePassRowLinks(
    browser: KeePassNativeBrowserSnapshot,
    passwords: List<KeePassEntryData>,
    rows: List<PasswordEntry>,
    secureRows: List<SecureItem>,
    previous: Map<Long, PasswordEntry>,
): List<PasswordEntry> {
    val byLegacyId by lazy(LazyThreadSafetyMode.NONE) { passwords.groupBy { it.monicaLocalId } }
    val byUuid by lazy(LazyThreadSafetyMode.NONE) { rows.groupBy { it.keepassEntryUuid } }
    val notes by lazy(LazyThreadSafetyMode.NONE) {
        secureRows.filter { it.itemType == ItemType.NOTE }.groupBy { it.keepassEntryUuid }
    }
    return rows.map { row ->
        val prior = previous[row.id]
        if (row === prior) return@map row
        val identity = KeePassNativeEntryIdentity(browser.databaseId, UUID.fromString(row.keepassEntryUuid))
        val record = requireNotNull(browser.entriesByIdentity[identity]?.singleOrNull())
        val ssoUuid = record.field("MonicaSsoRefEntryUuid")?.displayValue?.takeIf(String::isNotBlank)
            ?: row.ssoRefEntryId?.let { byLegacyId[it]?.singleOrNull()?.entryUuid }
        val noteUuid = record.field("MonicaBoundNoteUuid")?.displayValue?.takeIf(String::isNotBlank)
        val resolved = if (ssoUuid == null && noteUuid == null) row else row.copy(
            ssoRefEntryId = ssoUuid?.let { byUuid[it]?.singleOrNull()?.id } ?: row.ssoRefEntryId,
            boundNoteId = noteUuid?.let { notes[it]?.singleOrNull()?.id } ?: row.boundNoteId,
        )
        prior?.takeIf { it == resolved } ?: resolved
    }
}
