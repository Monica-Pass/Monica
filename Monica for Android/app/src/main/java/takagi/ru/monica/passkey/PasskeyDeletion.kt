package takagi.ru.monica.passkey

import android.content.Context
import kotlinx.coroutines.CancellationException
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.canTrashLocally
import takagi.ru.monica.data.checkTrashAccess

internal enum class PrfState { PRESENT, ABSENT, UNKNOWN }

internal fun passkeyPrfState(context: Context, row: PasskeyEntry): PrfState = try {
    val material = PasskeyPrivateKeyStore.resolve(context, row.privateKeyAlias)
    val bundle = PasskeyBlobMaterial.unpack(material)
    when {
        bundle?.blobs?.fields?.containsKey("hmacCredentials") == true -> PrfState.PRESENT
        PasskeyPrivateKeySupport.hasUsablePrivateKey(bundle?.key ?: material) -> PrfState.ABSENT
        else -> PrfState.UNKNOWN
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    PrfState.UNKNOWN
}

internal enum class PasskeyRemoval { DETACH, TRASH, REMOTE, PERMANENT }

internal data class PasskeyImpact(
    val actions: Set<PasskeyRemoval> = emptySet(),
    val prf: Int = 0,
    val unknown: Int = 0,
    val incomplete: Boolean = false,
) {
    val needsReview get() = prf > 0 || unknown > 0 || incomplete
}

/** Count records, not accounts: two keys for one user need not decrypt the same data. */
internal suspend fun passkeyImpact(context: Context, rows: List<PasskeyEntry>, generation: Long,
    permanent: Boolean = false, unknown: Int = 0): PasskeyImpact {
    var prf = 0
    var uncertain = unknown
    val actions = mutableSetOf<PasskeyRemoval>()
    if (unknown > 0) actions.add(PasskeyRemoval.PERMANENT)
    for (row in rows) {
        checkTrashAccess(generation)
        val action = when {
            permanent -> PasskeyRemoval.PERMANENT
            row.syncStatus == "REFERENCE" -> PasskeyRemoval.DETACH
            row.canTrashLocally() -> PasskeyRemoval.TRASH
            row.bitwardenVaultId != null || row.bitwardenCipherId != null -> PasskeyRemoval.REMOTE
            row.mdbxDatabaseId != null -> PasskeyRemoval.TRASH
            else -> PasskeyRemoval.PERMANENT
        }
        actions.add(action)
        if (action != PasskeyRemoval.DETACH) when (passkeyPrfState(context, row)) {
            PrfState.PRESENT -> prf++
            PrfState.UNKNOWN -> uncertain++
            PrfState.ABSENT -> Unit
        }
    }
    checkTrashAccess(generation)
    return PasskeyImpact(actions, prf, uncertain)
}
