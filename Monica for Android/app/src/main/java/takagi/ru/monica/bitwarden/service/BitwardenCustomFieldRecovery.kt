package takagi.ru.monica.bitwarden.service

import kotlinx.coroutines.CancellationException
import takagi.ru.monica.bitwarden.api.CipherFieldApiData
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey

/** Optional fields may be opaque even when the authenticated login itself is readable.
 * This is a projection only: the source store must always receive the original wire document.
 */
internal object BitwardenCustomFieldRecovery {
    data class Projection(
        val readableFields: List<CipherFieldApiData>,
        val unreadableIndexes: Set<Int>,
    )

    fun inspect(fields: List<CipherFieldApiData>?, key: SymmetricCryptoKey): Projection {
        val unreadable = linkedSetOf<Int>()
        val readable = fields.orEmpty().filterIndexed { index, field ->
            val valid = authenticates(field.name, key) && authenticates(field.value, key)
            if (!valid) unreadable.add(index)
            valid
        }
        return Projection(readable, unreadable)
    }

    /** Never serialize a partial local projection over a damaged server record.
     * Recheck the fetched revision on each upload, including after restart or a fresh login.
     */
    fun requireReadableForUpdate(fields: List<CipherFieldApiData>?, key: SymmetricCryptoKey) {
        check(inspect(fields, key).unreadableIndexes.isEmpty()) {
            "Unreadable custom fields; original ciphertext retained; upload deferred"
        }
    }

    private fun authenticates(value: String?, key: SymmetricCryptoKey): Boolean {
        if (value.isNullOrEmpty()) return true
        val separator = value.indexOf('.')
        // Keep compatibility with historical plaintext extension metadata.
        if (separator <= 0 || !value.substring(0, separator).all(Char::isDigit)) return true
        return try {
            BitwardenCrypto.decryptToString(value, key)
            true
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            false
        }
    }
}
