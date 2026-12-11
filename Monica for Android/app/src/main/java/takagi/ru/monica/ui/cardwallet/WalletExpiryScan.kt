package takagi.ru.monica.ui.cardwallet

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.take
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.MdbxNativeSecureEditor
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.repository.WalletExpirySource
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.security.WalletExpiryInventory
import takagi.ru.monica.utils.KeePassKdbxService

internal enum class WalletScanState { IDLE, READING, READY, FAILED }
internal data class WalletExpiryScan(
    val state: WalletScanState,
    val inventory: WalletExpiryInventory = WalletExpiryInventory(),
    val canOpen: () -> Boolean = { true },
)

/** The result belongs to this visible route and unlock session, including in manual mode. */
@Composable
internal fun rememberWalletExpiryScan(
    repository: SecureItemRepository, database: PasswordDatabase, security: SecurityManager,
    bitwarden: BitwardenViewModel, automatic: Boolean, refresh: Int,
): WalletExpiryScan {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    val owner = LocalLifecycleOwner.current
    val lifecycle by owner.lifecycle.currentStateFlow.collectAsState()
    if (!unlocked || !lifecycle.isAtLeast(Lifecycle.State.STARTED) || (!automatic && refresh == 0)) {
        return WalletExpiryScan(WalletScanState.IDLE)
    }
    val context = LocalContext.current.applicationContext
    val source = remember(repository, database, security) {
        val native = MdbxNativeSecureEditor(context, database, security)
        WalletExpirySource(repository, security::decryptDataIfMonicaCiphertext, native::readWalletExpiries)
    }
    val kpRecords by KeePassKdbxService.nativeRecordCounts.collectAsState()
    val kpLocks by KeePassKdbxService.nativeLockVersions.collectAsState()
    val bwVaults by bitwarden.vaults.collectAsState()
    val bwState by bitwarden.unlockStateByVault.collectAsState()
    val openKp = kpRecords.keys.filterTo(mutableSetOf()) { KeePassKdbxService.nativeRecordCountCache.count(it) != null }
    val openBw = bwVaults.filter { !it.isLocked && bitwarden.isVaultUnlocked(it.id) }.mapTo(mutableSetOf()) { it.id }

    // Drop the previous state synchronously when permissions change (also cancels any pending read).
    val expected = generation
    return key(source, expected, openKp, kpLocks, openBw, bwState, automatic, refresh) {
        val result by produceState(WalletExpiryScan(WalletScanState.READING)) {
            fun authorized() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == expected &&
                openKp.all { KeePassKdbxService.nativeRecordCountCache.count(it) != null } &&
                openBw.all(bitwarden::isVaultUnlocked)
            val snapshots = source.observe(openKp, openBw, ::authorized)
            (if (automatic) snapshots else snapshots.take(1)).catch {
                value = WalletExpiryScan(WalletScanState.FAILED)
            }.collect { inventory ->
                value = if (authorized()) WalletExpiryScan(WalletScanState.READY, inventory, ::authorized) else WalletExpiryScan(WalletScanState.IDLE)
            }
        }
        result
    }
}
