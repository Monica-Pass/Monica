package takagi.ru.monica.ui.password

import androidx.compose.runtime.*
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.security.SessionManager

private data class EditorUnlockRequest(
    val vaultId: Long,
    val targets: List<StorageTarget>,
    val appGeneration: Long,
    val accountKey: String,
)

/** Authenticate each required account before the editor starts any part of an existing-item save. */
@Composable
internal fun withBitwardenSaveUnlock(
    passwordId: Long?,
    sourceVaultId: Long?,
    repository: BitwardenRepository,
    vaults: List<BitwardenVault>,
    targets: () -> List<StorageTarget>,
    onSave: () -> Unit,
): () -> Unit {
    var pending by remember(passwordId) { mutableStateOf<EditorUnlockRequest?>(null) }
    val requestSave = {
        val selected = targets()
        val requiredIds = listOfNotNull(sourceVaultId) + selected.filterIsInstance<StorageTarget.Bitwarden>().map { it.vaultId }
        val locked = if (passwordId != null && passwordId > 0 && SessionManager.isUnlocked.value) {
            requiredIds.firstNotNullOfOrNull { id ->
                vaults.find { it.id == id && !repository.isVaultUnlocked(id) }
            }
        } else null
        if (locked == null) onSave()
        else pending = EditorUnlockRequest(locked.id, selected, SessionManager.lockGeneration.value,
            locked.accountKey)
    }
    pending?.let { request ->
        val vault = vaults.find { it.id == request.vaultId && it.accountKey == request.accountKey }
        if (vault == null) {
            LaunchedEffect(request) { pending = null }
        } else key(request) {
            BitwardenDatabaseUnlockDialog(vault, repository,
                isRequestCurrent = {
                    pending == request && targets() == request.targets && SessionManager.isUnlocked.value &&
                        SessionManager.lockGeneration.value == request.appGeneration
                },
                onDismiss = { pending = null },
                onUnlocked = {
                    pending = null
                    requestSave()
                },
            )
        }
    }
    return requestSave
}
