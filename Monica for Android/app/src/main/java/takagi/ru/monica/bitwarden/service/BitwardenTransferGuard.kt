package takagi.ru.monica.bitwarden.service

import android.content.Context
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.security.SessionManager
import androidx.annotation.StringRes
import kotlinx.serialization.json.Json
import takagi.ru.monica.bitwarden.mapper.BitwardenSshKeyMapper
import takagi.ru.monica.data.model.SshKeyDataCodec

/** A localized, value-free reason that can stay visible after the vault picker closes. */
internal class VaultTransferBlocked(context: Context, @StringRes val reason: Int) :
    IllegalStateException(context.getString(reason))

/** Validate the original revision, including sealed-only members, before copying a Room projection.
 * Moving the original record between folders in the same account keeps the full document.
 */
internal object BitwardenTransferGuard {
    suspend fun requirePortable(context: Context?, entry: PasswordEntry, targetVaultId: Long? = null, copy: Boolean = true,
        singleLogin: Boolean = true) =
        requirePortable(context, entry.bitwardenVaultId, entry.bitwardenCipherId, targetVaultId, copy,
            login = entry, singleLogin = singleLogin) { _, _ -> entry.bitwardenRevisionDate }

    suspend fun requirePortable(context: Context?, item: SecureItem, targetVaultId: Long? = null, copy: Boolean = true) =
        requirePortable(context, item.bitwardenVaultId, item.bitwardenCipherId, targetVaultId, copy, wallet = item) { _, _ -> item.bitwardenRevisionDate }

    suspend fun requirePortable(context: Context?, passkey: PasskeyEntry, targetVaultId: Long? = null, copy: Boolean = true) =
        requirePortable(context, passkey.bitwardenVaultId, passkey.bitwardenCipherId, targetVaultId, copy) { app, cipherId ->
            if (!copy) throw VaultTransferBlocked(app, R.string.transfer_unsupported_records) // cannot trash the shared login
            // Passkeys carry no revision themselves. Use the owning login in this account.
            val owner = PasswordDatabase.getDatabase(app).passwordEntryDao()
                .getByBitwardenCipherIdInVault(requireNotNull(passkey.bitwardenVaultId), cipherId)
                ?: throw VaultTransferBlocked(app, R.string.transfer_unsupported_records)
            owner.bitwardenRevisionDate
        }

    private suspend fun requirePortable(context: Context?, vaultId: Long?, cipherId: String?, targetVaultId: Long?,
        copy: Boolean, login: PasswordEntry? = null, singleLogin: Boolean = false, wallet: SecureItem? = null,
        readRevision: suspend (Context, String) -> String?) {
        if (vaultId == null) return
        val app = requireNotNull(context) { "Bitwarden source unavailable" }
        val repository = BitwardenRepository.getInstance(app)
        val appGeneration = SessionManager.lockGeneration.value
        val generation = repository.getVaultSessionGeneration(vaultId)
        fun current() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == appGeneration &&
            repository.isVaultUnlocked(vaultId) && repository.getVaultSessionGeneration(vaultId) == generation
        if (!current()) throw VaultTransferBlocked(app, R.string.exchange_destination_unlock)
        if (!copy && vaultId == targetVaultId) return // a folder change retains the original cipher
        if (cipherId.isNullOrBlank()) {
            if (!copy) throw VaultTransferBlocked(app, R.string.transfer_sync_before_return) // create may be in flight
            return
        }
        // The list writer cannot acknowledge a destination upload and retire the original
        // across two independent accounts. Do not silently rebind or queue a premature delete.
        if (!copy && targetVaultId != null) throw VaultTransferBlocked(app, R.string.transfer_between_bitwarden_accounts)
        // An unavailable source cannot prove a modern projection complete.
        val revision = readRevision(app, cipherId)
        if (revision.isNullOrBlank()) throw VaultTransferBlocked(app, R.string.transfer_sync_before_return)
        val vault = requireNotNull(PasswordDatabase.getDatabase(app).bitwardenVaultDao().getVaultById(vaultId))
        val original = BitwardenCipherSourceStore(app).read(vault, cipherId, revision, ::current)
            ?: throw VaultTransferBlocked(app, R.string.transfer_sync_before_return)
        fun blocked(): Nothing = throw VaultTransferBlocked(app, R.string.transfer_unsupported_records)
        if (original.reprompt != 0 || original.viewPassword == false || !original.organizationId.isNullOrBlank()) blocked()
        val parent = repository.getCachedSymmetricKey(vaultId) ?: throw VaultTransferBlocked(app, R.string.exchange_destination_unlock)
        try {
            BitwardenCipherKeyResolver.withCipherKey(original, parent, "Transfer") { key ->
                // Unlike the editor projection, exportDocument rejects unknown inner fields and
                // settings that a portable copy cannot represent. Check the outer members too.
                val source = if (BitwardenSealedCipher.isSealed(original)) {
                    BitwardenCipherDocument.decode(BitwardenSealedCipher.exportDocument(original, key))
                } else original
                if (!BitwardenCipherDocument.hasOnlyPortableMembers(source)) blocked()
                BitwardenCipherFieldValidator.validate(source, key)
                if (wallet != null && !repository.walletRepresentsSource(wallet, source, key)) blocked()
                if (source.type == 2 && source.secureNote?.type != 0) blocked()
                if (wallet?.itemType == takagi.ru.monica.data.ItemType.TOTP) {
                    val raw = source.login ?: blocked()
                    if (source.type != 1 || raw.totp.isNullOrBlank() || !raw.password.isNullOrBlank() ||
                        !raw.fido2Credentials.isNullOrEmpty() || !source.fields.isNullOrEmpty() ||
                        BitwardenPasswordHistory.decode(source.passwordHistory, key).isNotEmpty()) blocked()
                    val projection = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString<takagi.ru.monica.data.model.TotpData>(
                        takagi.ru.monica.security.SecurityManager(app).decryptDataIfMonicaCiphertext(wallet.itemData))
                    fun decrypt(value: String) = takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.decryptToString(value, key)
                    if (raw.username?.let(::decrypt)?.let { it != projection.accountName } == true ||
                        raw.uris.orEmpty().size > 1 || raw.uris.orEmpty().any {
                            it.match != null || it.uri?.let(::decrypt) != "otpauth://totp/" + projection.issuer
                        }) blocked()
                }
                if (login != null) {
                    // A standalone login transfer cannot reconstruct a separate credential.
                    if (singleLogin && !source.login?.fido2Credentials.isNullOrEmpty()) blocked()
                    val records = BitwardenPasswordHistory.decode(source.passwordHistory, key)
                    val rows = PasswordDatabase.getDatabase(app).passwordHistoryDao().getHistoryByEntryIdSync(login.id)
                    if (records.size != rows.size) blocked()
                    if (records.isNotEmpty()) {
                        val security = takagi.ru.monica.security.SecurityManager(app)
                        fun order(x: Pair<String, Long>) = x.second
                        val raw = records.map {
                            val date = it.lastUsedAt ?: blocked()
                            if (date.nano % 1_000_000 != 0) blocked()
                            (it.password ?: blocked()) to date.toEpochMilli()
                        }
                        val local = rows.map { security.decryptDataIfMonicaCiphertext(it.password) to it.lastUsedAt.time }
                        if (raw.sortedByDescending(::order) != local.sortedByDescending(::order)) blocked()
                    }
                }
                val reservedSeen = mutableSetOf<String>()
                val projected = login?.let(::buildPasswordSystemFields)?.associateBy { it.name }
                source.fields.orEmpty().forEach { field ->
                    val name = BitwardenCustomFieldRecovery.readableValue(field.name, key)
                    val value = BitwardenCustomFieldRecovery.readableValue(field.value, key)
                    if (name.isNullOrBlank() || name.trim() != name || value == null || field.linkedId != null) blocked()
                    val plain = BitwardenPlainCustomField(name, value, field.type)
                    if (field.type !in 0..1 && !(field.type == 2 && (source.type in 2..4 || BitwardenEmojiIcon.fromField(plain) != null))) blocked()
                    if (source.type in setOf(1, 5) && BitwardenPasswordCustomFieldAdapter.isReservedName(name)) {
                        if (!reservedSeen.add(name)) blocked()
                        if (source.type == 5 && name == BitwardenSshKeyMapper.METADATA_FIELD) {
                            val ssh = SshKeyDataCodec.decode(login?.sshKeyData) ?: blocked()
                            if (field.type != 1 || Json.parseToJsonElement(value) != BitwardenSshKeyMapper.metadata(ssh)) blocked()
                        } else if (projected != null) {
                            val actual = projected[name] ?: legacyLoginName[name]?.let(projected::get)
                            if (actual == null || actual.value != value || actual.type != field.type) blocked()
                        }
                    }
                    CipherSyncProcessor.structuredWalletSlot(source.type, name)?.let { slot ->
                        if (!reservedSeen.add(slot) || field.type != (if (slot == "monica_boarding_pass") 1 else 0)) blocked()
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { blocked() }
        finally { parent.clear() }
        if (!current()) throw VaultTransferBlocked(app, R.string.exchange_destination_unlock)
    }

    // Old clients used these names for the same single-value properties. Compare each
    // original value AND protection bit with the projection before treating it as represented.
    private val legacyLoginName = mapOf("addressLine" to "monica_address_line", "city" to "monica_city",
        "state" to "monica_state", "zipCode" to "monica_zip_code", "country" to "monica_country")
}
