package takagi.ru.monica.passkey

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.ui.components.UnifiedMoveAction
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget

internal class PasskeyTransferPlan(val eligible: List<PasskeyEntry>, val issues: List<PasskeyMoveIssue>)

/** Preflight never writes. The caller must obtain the user's skip decision before executing. */
internal object PasskeyTransferPolicy {
    suspend fun plan(
        entries: List<PasskeyEntry>, target: UnifiedMoveCategoryTarget, action: UnifiedMoveAction,
        inspect: suspend (PasskeyEntry) -> PasskeyPortability
    ): PasskeyTransferPlan {
        val eligible = mutableListOf<PasskeyEntry>()
        val issues = mutableListOf<PasskeyMoveIssue>()
        for (entry in entries) {
            coroutineContext.ensureActive()
            val localMove = action == UnifiedMoveAction.MOVE &&
                (target is UnifiedMoveCategoryTarget.MonicaCategory || target == UnifiedMoveCategoryTarget.Uncategorized) &&
                entry.keepassDatabaseId == null && entry.mdbxDatabaseId == null && entry.bitwardenVaultId == null
            val sameMdbxMove = action == UnifiedMoveAction.MOVE && when (target) {
                is UnifiedMoveCategoryTarget.MdbxDatabaseTarget -> entry.mdbxDatabaseId == target.databaseId
                is UnifiedMoveCategoryTarget.MdbxFolderTarget -> entry.mdbxDatabaseId == target.databaseId
                else -> false
            }
            val uniqueStoreCopy = action == UnifiedMoveAction.COPY && when (target) {
                is UnifiedMoveCategoryTarget.KeePassDatabaseTarget -> entry.keepassDatabaseId == target.databaseId
                is UnifiedMoveCategoryTarget.KeePassGroupTarget -> entry.keepassDatabaseId == target.databaseId
                is UnifiedMoveCategoryTarget.MdbxDatabaseTarget -> entry.mdbxDatabaseId == target.databaseId
                is UnifiedMoveCategoryTarget.MdbxFolderTarget -> entry.mdbxDatabaseId == target.databaseId
                else -> false
            }
            val reason = when {
                entry.syncStatus == "REFERENCE" -> PasskeyMoveIssueReason.REFERENCE_ONLY
                entry.boundPasswordId != null -> PasskeyMoveIssueReason.BOUND_PASSWORD
                uniqueStoreCopy -> PasskeyMoveIssueReason.SAME_DATABASE_COPY
                localMove || sameMdbxMove -> null
                else -> transferRestriction(entry, target, inspect(entry))
            }
            if (reason == null) eligible += entry else issues += PasskeyMoveIssue(
                entry.userName.ifBlank { entry.userDisplayName },
                listOf(entry.rpName, entry.rpId).filter(String::isNotBlank).distinct().joinToString(" · "), reason
            )
        }
        return PasskeyTransferPlan(eligible, issues)
    }

    /** Recheck the stored source at the writer. Mixed selections and bindings can bypass the list preview. */
    suspend fun requirePreservedExtensions(context: Context?, source: PasskeyEntry, requested: PasskeyEntry, copy: Boolean) {
        if (requested.bitwardenVaultId != null && (copy || source.bitwardenVaultId != requested.bitwardenVaultId)) {
            require(source.publicKeyAlgorithm == requested.publicKeyAlgorithm &&
                source.publicKeyAlgorithm in PasskeyAlgorithms.bitwardenCurves) { "Unsupported Bitwarden passkey algorithm" }
        }
        if (!PasskeyPrivateKeyStore.containsBlobs(source.privateKeyAlias) && !PasskeyPrivateKeyStore.containsBlobs(requested.privateKeyAlias)) return
        check(source.credentialId == requested.credentialId && source.privateKeyAlias == requested.privateKeyAlias) {
            "Passkey material changed; retry the transfer"
        }
        val bw = requested.bitwardenVaultId
        val kp = requested.keepassDatabaseId
        val mdbx = requested.mdbxDatabaseId
        require(listOfNotNull(bw, kp, mdbx).size <= 1) { "Ambiguous passkey destination" }
        if (!copy && source.bitwardenVaultId == bw && source.keepassDatabaseId == kp && source.mdbxDatabaseId == mdbx &&
            (kp == null || source.keepassGroupPath == requested.keepassGroupPath)) return // Metadata edit, no key export.
        val target = when {
            bw != null -> UnifiedMoveCategoryTarget.BitwardenVaultTarget(bw)
            kp != null -> UnifiedMoveCategoryTarget.KeePassDatabaseTarget(kp)
            mdbx != null -> UnifiedMoveCategoryTarget.MdbxDatabaseTarget(mdbx)
            else -> UnifiedMoveCategoryTarget.Uncategorized
        }
        val action = if (copy) UnifiedMoveAction.COPY else UnifiedMoveAction.MOVE
        val planned = plan(listOf(source), target, action) {
            withContext(Dispatchers.IO) { PasskeyPortability.inspect(requireNotNull(context), it) }
        }
        planned.issues.firstOrNull()?.let { throw PasskeyTransferBlockedException(it.reason) }
    }

    private fun transferRestriction(entry: PasskeyEntry, target: UnifiedMoveCategoryTarget, status: PasskeyPortability): PasskeyMoveIssueReason? {
        if ((target is UnifiedMoveCategoryTarget.BitwardenVaultTarget || target is UnifiedMoveCategoryTarget.BitwardenFolderTarget) &&
            entry.publicKeyAlgorithm !in PasskeyAlgorithms.bitwardenCurves) return PasskeyMoveIssueReason.TRANSFER_RESTRICTED
        val key = (status as? PasskeyPortability.WithPrf)?.signingKeyStatus ?: status
        return when (key) {
            PasskeyPortability.KEY_UNAVAILABLE -> PasskeyMoveIssueReason.KEY_UNAVAILABLE
            PasskeyPortability.PORTABLE, PasskeyPortability.REQUIRES_EXTENSIONS -> {
                if (status == PasskeyPortability.PORTABLE) return null
                // Only these source/target pairs preserve the complete extension bundle.
                val mdbx = target is UnifiedMoveCategoryTarget.MdbxDatabaseTarget || target is UnifiedMoveCategoryTarget.MdbxFolderTarget
                val keepass = target is UnifiedMoveCategoryTarget.KeePassDatabaseTarget || target is UnifiedMoveCategoryTarget.KeePassGroupTarget
                val local = entry.keepassDatabaseId == null && entry.mdbxDatabaseId == null && entry.bitwardenVaultId == null
                if ((mdbx && (local || entry.mdbxDatabaseId != null)) || (keepass && local)) null
                else if (status is PasskeyPortability.WithPrf) PasskeyMoveIssueReason.PRF_UNSUPPORTED_TARGET
                else PasskeyMoveIssueReason.TRANSFER_RESTRICTED
            }
            else -> PasskeyMoveIssueReason.TRANSFER_RESTRICTED
        }
    }
}
