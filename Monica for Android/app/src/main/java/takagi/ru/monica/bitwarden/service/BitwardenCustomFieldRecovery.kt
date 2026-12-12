package takagi.ru.monica.bitwarden.service

import kotlinx.coroutines.CancellationException
import takagi.ru.monica.bitwarden.api.CipherFieldApiData
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.data.model.ApiKeyEntryFields
import takagi.ru.monica.data.model.GpgEntryFields
import takagi.ru.monica.steam.data.SteamExternalMaFileContract

/** Optional fields may be opaque even when the authenticated login itself is readable.
 * This is a projection only: the source store must always receive the original wire document.
 */
internal object BitwardenCustomFieldRecovery {
    data class Projection(
        val readableFields: List<CipherFieldApiData>,
        val unreadableIndexes: Set<Int>,
        val hasSpecializedMetadata: Boolean,
    )

    fun inspect(fields: List<CipherFieldApiData>?, key: SymmetricCryptoKey): Projection {
        val unreadable = linkedSetOf<Int>()
        var specialized = false
        val readable = fields.orEmpty().filterIndexed { index, field ->
            val name = readableValue(field.name, key)
            // Even an opaque value can have a readable credential marker. Do not lose that
            // evidence when filtering the pair, especially on the first download.
            if (name != null && ownsCompoundMetadata(name)) {
                specialized = true
            }
            val value = readableValue(field.value, key)
            val valid = name != null && value != null
            if (!valid) unreadable.add(index)
            valid
        }
        return Projection(readable, unreadable, specialized)
    }

    /** Never serialize a partial local projection over a damaged server record.
     * Recheck the fetched revision on each upload, including after restart or a fresh login.
     */
    fun requireReadableForUpdate(fields: List<CipherFieldApiData>?, key: SymmetricCryptoKey) {
        check(inspect(fields, key).unreadableIndexes.isEmpty()) {
            "Unreadable custom fields; original ciphertext retained; upload deferred"
        }
    }

    /** Type-1 custom fields also carry complete SSH/API/GPG/Steam credentials. Partial
     * projection is only supported for ordinary passwords; never replace a compound credential
     * with its surviving pieces or schedule automatic reconstruction from incomplete metadata.
     */
    fun requireOrdinaryLogin(localType: String?, remoteType: String) {
        fun ordinary(type: String?) = type == null || type.equals("PASSWORD", ignoreCase = true)
        check(ordinary(localType) && ordinary(remoteType)) {
            "Cannot decrypt complete specialized login metadata"
        }
    }

    internal fun ownsCompoundMetadata(name: String): Boolean =
        ApiKeyEntryFields.owns(name) || GpgEntryFields.owns(name) ||
            name in setOf("monica_login_type", "monica_wifi_data", "monica_sso_provider") || name.startsWith("monica_ssh_") ||
            name.startsWith("monica.content.") || name == "monica_passkey_bindings" ||
            name == takagi.ru.monica.data.model.PasswordUrlRules.FIELD ||
            name.trim().equals(SteamExternalMaFileContract.MARKER_FIELD, ignoreCase = true)

    internal fun readableValue(value: String?, key: SymmetricCryptoKey): String? {
        if (value.isNullOrEmpty()) return ""
        val separator = value.indexOf('.')
        // Keep compatibility with historical plaintext extension metadata.
        if (separator <= 0 || !value.substring(0, separator).all(Char::isDigit)) return value
        if (value.substring(0, separator) == "7") {
            // Typed COSE must authenticate its content type as text. An unsupported or corrupt
            // envelope cannot become a successful partial download with missing metadata.
            return try { BitwardenCrypto.decryptToString(value, key) }
            catch (error: CancellationException) { throw error }
            catch (_: Exception) { throw IllegalArgumentException("Unsupported or unreadable Bitwarden field encryption format") }
        }
        // A new/unauthenticated format is not a damaged optional field. Do not turn a
        // client compatibility gap into a successful partial download.
        require(value.substring(0, separator) == "2") { "Unsupported Bitwarden field encryption format" }
        return try {
            BitwardenCrypto.decryptToString(value, key)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }
}
