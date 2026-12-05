package takagi.ru.monica.data

/** Matching metadata only. Full credentials are reloaded after the user chooses an update. */
data class AutofillSaveMatchRow(
    val id: Long,
    val title: String,
    val website: String,
    val username: String,
    val appPackageName: String,
    val loginType: String,
    val keepassDatabaseId: Long?,
    val keepassGroupPath: String?,
    val keepassEntryUuid: String?,
    val keepassGroupUuid: String?,
    val bitwardenVaultId: Long?,
    val bitwardenCipherId: String?,
    val bitwardenFolderId: String?,
    val bitwardenRevisionDate: String?,
    val bitwardenLocalModified: Boolean,
) {
    internal fun toMatchEntry() = PasswordEntry(
        id = id, title = title, website = website, username = username, password = "",
        appPackageName = appPackageName, loginType = loginType,
        keepassDatabaseId = keepassDatabaseId, keepassGroupPath = keepassGroupPath,
        keepassEntryUuid = keepassEntryUuid, keepassGroupUuid = keepassGroupUuid,
        bitwardenVaultId = bitwardenVaultId, bitwardenCipherId = bitwardenCipherId,
        bitwardenFolderId = bitwardenFolderId, bitwardenRevisionDate = bitwardenRevisionDate,
        bitwardenLocalModified = bitwardenLocalModified,
    )
}
