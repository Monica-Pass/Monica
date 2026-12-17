package takagi.ru.monica.bitwarden.service

import android.content.Context
import kotlinx.serialization.json.*
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.BitwardenWireTime
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.bitwarden.mapper.BitwardenSshKeyMapper
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.bitwarden.BitwardenConflictSummary
import takagi.ru.monica.data.model.PasswordUrlRules
import takagi.ru.monica.data.model.SshKeyDataCodec
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_EMOJI
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE
import takagi.ru.monica.utils.AppLocaleStringResolver

internal class BitwardenConflictField(val label: String, val local: String, val server: String, val sensitive: Boolean)

internal class BitwardenConflictComparison(
    val fields: List<BitwardenConflictField>,
    val canKeepLocal: Boolean,
    val serverDeleted: Boolean,
    val localUpdatedAt: Long?,
    val serverUpdatedAt: Long?,
    val canReveal: Boolean,
)

/** An immutable pair of snapshots, opened only for the selected item in an unlocked vault. */
internal class BitwardenConflictReader(private val context: Context, private val repository: BitwardenRepository) {
    private val database = PasswordDatabase.getDatabase(context)
    private val store = BitwardenConflictStore(context)
    private val strings = AppLocaleStringResolver(context)
    private val security = SecurityManager(context)

    suspend fun read(summary: BitwardenConflictSummary): BitwardenConflictComparison? {
        val conflict = database.bitwardenConflictBackupDao().latestUnresolved(summary.vaultId, summary.bitwardenCipherId)
            ?.takeIf { it.id == summary.id } ?: return null
        val source = store.server(conflict)
        require(BitwardenCipherDocument.canProject(source))
        val key = repository.getConflictCipherKey(summary.vaultId, source) ?: return null
        try {
            val remote = BitwardenCipherDocument.project(source, key)
            BitwardenCipherFieldValidator.validate(remote, key)
            val snapshot = store.local(conflict)
            val entry = snapshot.getValue("entry").jsonObject
            require(entry.text("bitwardenVaultId") == summary.vaultId.toString() && entry.text("bitwardenCipherId") == source.id)
            val folders = database.bitwardenFolderDao().getFoldersByVault(summary.vaultId).associate { it.bitwardenFolderId to it.name }
            val fields = compare(snapshot, entry, remote, key, folders)
            val writable = runCatching { BitwardenCipherOwnership.requireWritable(remote, summary.bitwardenCipherId) }.isSuccess
            return BitwardenConflictComparison(fields, writable, remote.deletedDate != null,
                entry.text("updatedAt").toLongOrNull(), runCatching { BitwardenWireTime.parse(remote.revisionDate).toEpochMilli() }.getOrNull(),
                canReveal = remote.viewPassword != false && remote.reprompt == 0)
        } finally {
            key.clear()
        }
    }

    private fun JsonObject.text(name: String) = get(name)?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun compare(snapshot: JsonObject, entry: JsonObject, remote: CipherApiResponse,
                        key: SymmetricCryptoKey, folders: Map<String, String>): List<BitwardenConflictField> = buildList {
        fun plain(value: String?) = if (value.isNullOrEmpty()) "" else BitwardenCrypto.decryptToString(value, key)
        fun boolean(value: Boolean) = strings.get(if (value) R.string.yes else R.string.no)
        fun field(label: Int, local: String, server: String, sensitive: Boolean = false) {
            if (local != server) add(BitwardenConflictField(strings.get(label), local, server, sensitive))
        }
        fun folder(id: String) = folders[id]?.let { "$it · ${id.take(8)}" } ?: id
        field(R.string.deleted, boolean(entry.text("isDeleted").toBoolean()), boolean(remote.deletedDate != null))
        field(R.string.title, entry.text("title"), plain(remote.name))
        field(R.string.favorite, boolean(entry.text("isFavorite").toBoolean()), boolean(remote.favorite == true))
        field(R.string.archive_page_title, boolean(entry.text("isArchived").toBoolean()), boolean(remote.archivedDate != null))
        field(R.string.bitwarden_sync_issue_kind_folder, folder(entry.text("bitwardenFolderId")), folder(remote.folderId.orEmpty()))
        if (snapshot.text("kind") == "secure") {
            val wallet = requireNotNull(CipherSyncProcessor(context).readWallet(ItemType.valueOf(entry.text("itemType")), remote, key))
            field(R.string.notes, entry.text("notes"), wallet.notes, true)
            val local = Json.parseToJsonElement(security.decryptDataIfMonicaCiphertext(entry.text("itemData"))).jsonObject
            val server = Json.parseToJsonElement(wallet.json).jsonObject
            for (name in local.keys + server.keys) {
                if (local[name] == server[name]) continue
                fun value(row: JsonObject) = when (val item = row[name]) {
                    null, JsonNull -> ""
                    is JsonPrimitive -> item.content
                    else -> item.toString()
                }
                add(BitwardenConflictField("${strings.get(R.string.content)} · $name", value(local), value(server), true))
            }
            return@buildList
        }
        field(R.string.notes, entry.text("notes"), plain(remote.notes), true)
        remote.login?.let { login ->
            field(R.string.username, entry.text("username"), plain(login.username), true)
            field(R.string.password, security.decryptDataIfMonicaCiphertext(entry.text("password")), plain(login.password), true)
            field(R.string.authenticator, security.decryptDataIfMonicaCiphertext(entry.text("authenticatorKey")), plain(login.totp), true)
            val rules = snapshot.getValue("customFields").jsonArray.firstOrNull { it.jsonObject.text("title") == PasswordUrlRules.FIELD }
            val local = BitwardenLoginUriRules.forUpload(entry.text("website"), entry.text("appPackageName"), rules?.jsonObject?.text("value"))
            val server = login.uris.orEmpty().map { PasswordUrlRules.Rule(plain(it.uri), BitwardenLoginUriRules.mode(it.match)) }
            fun urls(values: List<PasswordUrlRules.Rule>) = values.joinToString("\n") {
                if (it.mode == PasswordUrlRules.Mode.DEFAULT) it.url else "${it.url} · ${it.mode}"
            }
            field(R.string.website, urls(local), urls(server), true)
            val localHistory = snapshot.getValue("passwordHistory").jsonArray.map { security.decryptData(it.jsonObject.text("password")) }
            val serverHistory = BitwardenPasswordHistory.decode(remote.passwordHistory, key).mapNotNull { it.password }
            field(R.string.password_history_title, localHistory.joinToString("\n"), serverHistory.joinToString("\n"), true)
        }
        remote.sshKey?.let { ssh ->
            val server = SshKeyDataCodec.encode(BitwardenSshKeyMapper.decodeNative(ssh, remote.fields, key))
            field(R.string.entry_type_ssh_key, entry.text("sshKeyData"), server, true)
        }
        val localFields = snapshot.getValue("customFields").jsonArray.map { it.jsonObject }
            .filterNot { it.text("title") == PasswordUrlRules.FIELD }
            .map { it.text("title") to it.text("value") }
        val decoded = remote.fields.orEmpty().map {
            BitwardenPlainCustomField(BitwardenCustomFieldRecovery.readableValue(it.name, key),
                BitwardenCustomFieldRecovery.readableValue(it.value, key), it.type, it.linkedId)
        }
        val icon = BitwardenEmojiIcon.read(decoded)
        val iconType = entry.text("customIconType")
        if (iconType == PASSWORD_ICON_TYPE_EMOJI || iconType == PASSWORD_ICON_TYPE_NONE) {
            val local = entry.text("customIconValue").takeIf { iconType == PASSWORD_ICON_TYPE_EMOJI }.orEmpty()
            field(R.string.custom_icon_button, local, icon?.takeIf { it.enabled }?.glyph.orEmpty())
        }
        val serverFields = decoded.filterNot { it.name == PasswordUrlRules.FIELD || BitwardenEmojiIcon.fromField(it) != null }
            .map { requireNotNull(it.name) to requireNotNull(it.value) }
        val systemNames = mutableSetOf<String>()
        if (remote.login != null) {
            val values = serverFields.toMap()
            fun contact(label: Int, property: String, primary: String, vararg aliases: String) {
                val names = listOf(primary, property) + aliases
                systemNames += names
                field(label, entry.text(property), names.firstNotNullOfOrNull(values::get).orEmpty(), true)
            }
            contact(R.string.email, "email", "monica_email")
            contact(R.string.phone, "phone", "monica_phone")
            contact(R.string.address_line, "addressLine", "monica_address_line", "address")
            contact(R.string.city, "city", "monica_city")
            contact(R.string.state, "state", "monica_state")
            contact(R.string.zip_code, "zipCode", "monica_zip_code")
            contact(R.string.country, "country", "monica_country")
            contact(R.string.app_package_name, "appPackageName", "monica_app_package")
        }
        for (name in (localFields + serverFields).map { it.first }.distinct() - systemNames) {
            val local = localFields.filter { it.first == name }.map { it.second }
            val server = serverFields.filter { it.first == name }.map { it.second }
            if (local != server) add(BitwardenConflictField(name.ifBlank { strings.get(R.string.custom_fields) },
                local.joinToString("\n"), server.joinToString("\n"), true))
        }
    }
}
