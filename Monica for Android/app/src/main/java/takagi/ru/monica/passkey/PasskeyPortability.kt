package takagi.ru.monica.passkey

import android.content.Context
import kotlinx.coroutines.CancellationException
import takagi.ru.monica.data.PasskeyEntry

internal sealed interface PasskeyPortability {
    data object PORTABLE : PasskeyPortability
    data object DEVICE_ONLY : PasskeyPortability
    data object KEY_UNAVAILABLE : PasskeyPortability
    data object BACKUP_RESTRICTED : PasskeyPortability
    data object COUNTER_HISTORY : PasskeyPortability
    data object ALGORITHM_RESTRICTED : PasskeyPortability
    data object INVALID_FLAGS : PasskeyPortability
    data object UNKNOWN : PasskeyPortability
    data object REQUIRES_EXTENSIONS : PasskeyPortability

    /** Keep PRF separate from the signing key's own restrictions (flags, algorithm, etc.). */
    data class WithPrf(val signingKeyStatus: PasskeyPortability) : PasskeyPortability

    companion object {
        fun classify(entry: PasskeyEntry, usable: Boolean, exportable: Boolean): PasskeyPortability = classify(
            entry.backupEligible, entry.backupState, entry.signCount, entry.publicKeyAlgorithm, usable, exportable)

        fun classify(backupEligible: Boolean?, backupState: Boolean?, signCount: Long, algorithm: Int,
            usable: Boolean, exportable: Boolean): PasskeyPortability = when {
            !usable -> KEY_UNAVAILABLE
            !exportable -> DEVICE_ONLY
            backupEligible == false && backupState == true -> INVALID_FLAGS
            backupEligible == false -> BACKUP_RESTRICTED
            signCount > 0 -> COUNTER_HISTORY
            algorithm != PasskeyEntry.ALGORITHM_ES256 -> ALGORITHM_RESTRICTED
            else -> PORTABLE
        }

        fun inspect(context: Context, entry: PasskeyEntry): PasskeyPortability = try {
            val resolved = PasskeyPrivateKeyStore.resolve(context, entry.privateKeyAlias)
            val bundle = PasskeyBlobMaterial.unpack(resolved)
            val signingKey = bundle?.key ?: resolved
            val status = classify(entry, PasskeyPrivateKeySupport.hasUsablePrivateKey(signingKey),
                PasskeyPrivateKeySupport.normalizeForBitwardenUpload(signingKey) != null)
            when {
                bundle == null -> status
                "hmacCredentials" in bundle.blobs.fields -> WithPrf(status)
                status == PORTABLE -> REQUIRES_EXTENSIONS
                else -> status
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            UNKNOWN
        }
    }
}
