package takagi.ru.monica.ui.password

import android.app.KeyguardManager
import androidx.activity.compose.LocalActivity
import androidx.fragment.app.FragmentActivity
import takagi.ru.monica.bitwarden.ui.authenticateBitwarden
import android.os.PowerManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.FolderStatusBar
import takagi.ru.monica.ui.components.FolderTone
import takagi.ru.monica.ui.components.M3IdentityVerifyDialog
import takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog
import takagi.ru.monica.viewmodel.CategoryFilter
import takagi.ru.monica.viewmodel.PasswordViewModel

/** No path, record or secret is retained in the locked status. */
internal data class DatabaseLockStatus(val onUnlock: () -> Unit)

internal fun CategoryFilter.bitwardenLockVaultId(): Long? = when (this) {
    is CategoryFilter.BitwardenVault -> vaultId
    is CategoryFilter.BitwardenFolderFilter -> vaultId
    is CategoryFilter.BitwardenVaultStarred -> vaultId
    is CategoryFilter.BitwardenVaultUncategorized -> vaultId
    else -> null
}

/** Follows real authorization, not the decoded cache or the last sync result. */
@Composable
internal fun rememberDatabaseLockStatus(
    filter: CategoryFilter,
    vaults: List<BitwardenVault>,
    keePassRead: KeePassListRead,
    security: SecurityManager,
    passwordViewModel: PasswordViewModel,
): DatabaseLockStatus? {
    val context = LocalContext.current
    val repository = remember(context) { BitwardenRepository.getInstance(context) }
    val appUnlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val foreground = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val vaultId = filter.bitwardenLockVaultId()
    val vault = vaults.firstOrNull { it.id == vaultId }
    val vaultGeneration by remember(repository, vaultId) {
        vaultId?.let(repository::getVaultSessionGenerationFlow) ?: flowOf(0L)
    }.collectAsState(initial = 0L)
    val bitwardenLocked = vault != null && (vault.isLocked || !repository.isVaultUnlocked(vault.id))
    val locked = !appUnlocked || keePassRead.locked || bitwardenLocked
    var showUnlock by remember(filter, generation, foreground, locked) { mutableStateOf(false) }
    val currentFilter by rememberUpdatedState(filter)
    val currentVault by rememberUpdatedState(vault)
    val currentGeneration by rememberUpdatedState(vaultGeneration)
    val currentAppUnlocked by rememberUpdatedState(appUnlocked)

    if (showUnlock && foreground && locked) key(filter, generation, appUnlocked) {
        if (!appUnlocked) {
            SecondaryPasswordVerificationDialog(
                manager = security,
                title = stringResource(R.string.unlock),
                message = stringResource(R.string.verify_master_password_desc),
                confirmText = stringResource(R.string.unlock),
                confirmIcon = Icons.Rounded.LockOpen,
                onDismiss = { showUnlock = false },
                isRequestCurrent = {
                    currentFilter == filter && showUnlock && !SessionManager.isUnlocked.value &&
                        SessionManager.lockGeneration.value == generation
                },
                onSuccess = {
                    security.markVaultAuthenticated()
                    passwordViewModel.restoreAuthenticatedUiState()
                    showUnlock = false
                },
            )
        } else if (bitwardenLocked && vault != null) {
            val expectedVault = remember { vault }
            val expectedVaultGeneration = remember { vaultGeneration }
            BitwardenDatabaseUnlockDialog(vault, repository,
                isRequestCurrent = {
                    showUnlock && currentFilter == filter && currentAppUnlocked &&
                        SessionManager.lockGeneration.value == generation &&
                        currentVault == expectedVault && currentGeneration == expectedVaultGeneration
                },
                onDismiss = { showUnlock = false })
        }
    }
    if (!locked) return null
    return DatabaseLockStatus {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            if (appUnlocked && keePassRead.locked) keePassRead.unlock()
            else showUnlock = true
        }
    }
}

@Composable
internal fun DatabaseLockedStatusBar(status: DatabaseLockStatus, modifier: Modifier = Modifier) {
    val unlock = stringResource(R.string.unlock)
    FolderStatusBar(
        label = stringResource(R.string.legacy_ui_database_locked),
        icon = Icons.Default.Lock,
        modifier = modifier.testTag("database-locked-status"),
        tone = FolderTone.Locked,
        action = Modifier.clickable(role = Role.Button, onClickLabel = unlock, onClick = hapticClick(status.onUnlock))
            .testTag("database-unlock"),
    ) {
        Text(unlock, Modifier.padding(end = 6.dp), style = MaterialTheme.typography.labelMedium)
    }
}

/** The dialog owns its coroutine. Dismissal/background cancels before repository publication. */
@Composable
internal fun BitwardenDatabaseUnlockDialog(
    vault: BitwardenVault,
    repository: BitwardenRepository,
    isRequestCurrent: () -> Boolean,
    onDismiss: () -> Unit,
    onUnlocked: (() -> Unit)? = null,
    enrolling: Boolean = false,
) {
    key(vault.id, enrolling) {
        BitwardenUnlockContent(vault, repository, isRequestCurrent, onDismiss, onUnlocked, enrolling)
    }
}

@Composable
private fun BitwardenUnlockContent(
    vault: BitwardenVault,
    repository: BitwardenRepository,
    isRequestCurrent: () -> Boolean,
    onDismiss: () -> Unit,
    onUnlocked: (() -> Unit)?,
    enrolling: Boolean,
) {
    val activity = LocalActivity.current as? FragmentActivity
    val offerBiometric = !enrolling && activity != null && repository.hasBiometrics(vault.id)
    val generation = remember { SessionManager.lockGeneration.value }
    val lockGeneration by SessionManager.lockGeneration.collectAsState()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(isRequestCurrent)
    val dismiss by rememberUpdatedState(onDismiss)
    val unlocked by rememberUpdatedState(onUnlocked)
    var password by remember { mutableStateOf("") }
    var failure by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf(true) }
    var work by remember { mutableStateOf<Job?>(null) }
    fun foreground() = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
        context.getSystemService(PowerManager::class.java)?.isInteractive == true &&
        context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
    fun close() {
        active = false; work?.cancel(); password = ""; keyboard?.hide(); dismiss()
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) close()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); active = false; password = ""; work?.cancel() }
    }
    LaunchedEffect(current(), lockGeneration) {
        if (!current() || generation != lockGeneration) close()
    }
    if (!active) return
    fun submit(biometric: Boolean) {
        if (busy || !active || !foreground() || !current() || generation != SessionManager.lockGeneration.value) return
        if (biometric && !offerBiometric || !biometric && password.isEmpty()) return
        val submitted = if (biometric) "" else password
        password = ""
        busy = true
        failure = null
        keyboard?.hide()
        work = scope.launch(Dispatchers.Main.immediate) {
            try {
                val prompt: suspend (javax.crypto.Cipher) -> Unit = { cipher ->
                    authenticateBitwarden(requireNotNull(activity), vault.email, cipher)
                }
                val result = when {
                    enrolling -> repository.enableBiometrics(vault.id, submitted, prompt)
                    biometric -> repository.unlockBiometric(vault.id, prompt)
                    else -> repository.unlock(vault.id, submitted)
                }
                when (result) {
                    BitwardenRepository.UnlockResult.Success -> if (active) {
                        val complete = unlocked
                        if (complete != null && current() && foreground() && (enrolling || repository.isVaultUnlocked(vault.id))) {
                            active = false
                            complete()
                        } else close()
                    }
                    is BitwardenRepository.UnlockResult.Error -> if (active && current() && foreground()) failure = result.message
                }
            } finally {
                busy = false
            }
        }
    }
    M3IdentityVerifyDialog(
        title = stringResource(if (enrolling) R.string.biometric_unlock else R.string.legacy_ui_unlock_vault),
        message = if (enrolling) vault.email else stringResource(R.string.legacy_ui_unlock_account_hint, vault.email),
        passwordValue = password,
        onPasswordChange = { if (!busy) { password = it; failure = null } },
        onDismiss = ::close,
        onConfirm = { submit(false) },
        confirmText = stringResource(if (enrolling) R.string.use_biometric else R.string.unlock),
        confirmIcon = Icons.Rounded.LockOpen,
        confirmEnabled = !busy && password.isNotEmpty(),
        busy = busy,
        destructiveConfirm = false,
        isPasswordError = failure != null,
        passwordErrorText = failure,
        icon = Icons.Default.Lock,
        showBiometricSlot = offerBiometric,
        onBiometricClick = if (offerBiometric) ({ submit(true) }) else null,
        modifier = Modifier.testTag("database-unlock-dialog"),
    )
}
