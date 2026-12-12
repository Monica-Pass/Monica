package takagi.ru.monica.bitwarden.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.sync.LoginRequestEvents
import takagi.ru.monica.security.SessionManager

@Composable
internal fun LoginRequestPrompt() {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    if (!unlocked || state != Lifecycle.State.RESUMED) return
    val context = LocalContext.current
    var hint by remember(generation) { mutableStateOf<LoginRequestEvents.Hint?>(null) }
    var reviewing by remember(generation) { mutableStateOf(false) }
    LaunchedEffect(generation) {
        LoginRequestEvents.hints.collect {
            if (!reviewing && it.appGeneration == generation) {
                if (it.pending) hint = it else if (hint?.vaultId == it.vaultId) hint = null
            }
        }
    }
    val request = hint ?: return
    val repo = remember(context) { BitwardenRepository.getInstance(context) }
    val vaultGeneration by remember(request) { repo.getVaultSessionGenerationFlow(request.vaultId) }.collectAsState()
    fun current() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == request.appGeneration &&
        lifecycle.currentState == Lifecycle.State.RESUMED && repo.isVaultUnlocked(request.vaultId) &&
        repo.getVaultSessionGeneration(request.vaultId) == request.generation
    fun dismiss() { hint = null; reviewing = false }
    if (vaultGeneration != request.generation || !current()) {
        LaunchedEffect(request) { dismiss() }
        return
    }
    val vaults by remember(repo) { repo.getAllVaultsFlow() }.collectAsState(initial = emptyList())
    val vault = vaults.firstOrNull { it.id == request.vaultId && !it.isLocked } ?: return
    if (reviewing) {
        Dialog(onDismissRequest = ::dismiss, properties = DialogProperties(usePlatformDefaultWidth = false,
            securePolicy = SecureFlagPolicy.SecureOn)) {
            LoginRequestsScreen(repo, vault.id, vault.email, vault.serverUrl, ::current, ::dismiss)
        }
    } else {
        LaunchedEffect(request) { delay(30_000); dismiss() }
        AlertDialog(onDismissRequest = ::dismiss, title = { Text(stringResource(R.string.bw_login_requests_title)) },
            text = { Text(stringResource(R.string.bw_login_prompt, vault.email)) },
            confirmButton = { TextButton(onClick = { if (current()) reviewing = true }) {
                Text(stringResource(R.string.bw_login_review)) } },
            dismissButton = { TextButton(onClick = ::dismiss) { Text(stringResource(R.string.cancel)) } })
    }
}
