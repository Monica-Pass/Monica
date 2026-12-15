package takagi.ru.monica.bitwarden.ui

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.sync.LoginRequestEvents
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.notifications.LoginRequestNotifications
import takagi.ru.monica.notifications.LoginService
import takagi.ru.monica.ui.components.LoginApprovalSheet

@Composable
internal fun LoginRequestPrompt(autoOpen: Boolean) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    if (!unlocked) return
    val context = LocalContext.current
    val hints = remember(generation) { mutableStateMapOf<Long, LoginRequestEvents.Hint>() }
    val repo = remember(context) { BitwardenRepository.getInstance(context) }
    LaunchedEffect(generation, repo) {
        LoginRequestEvents.hints.collect { hint ->
            if (hint.appGeneration == generation && repo.getVaultSessionGeneration(hint.vaultId) == hint.generation) {
                if (hint.pending) hints[hint.vaultId] = hint else hints.remove(hint.vaultId)
            }
        }
    }
    if (hints.isEmpty()) return
    val vaults by remember(repo) { repo.getAllVaultsFlow() }.collectAsState(initial = emptyList())
    hints.values.forEach { request -> key(request) {
        val id = request.vaultId
        val vaultGeneration by remember { repo.getVaultSessionGenerationFlow(id) }.collectAsState()
        fun current() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == request.appGeneration &&
            lifecycle.currentState == Lifecycle.State.RESUMED && repo.isVaultUnlocked(id) &&
            repo.getVaultSessionGeneration(id) == request.generation
        LaunchedEffect(vaultGeneration) {
            if (vaultGeneration == request.generation) delay(300_000L)
            if (hints[id] == request) hints.remove(id)
        }
        val vault = vaults.firstOrNull { it.id == id && !it.isLocked }
        if (vault != null && vaultGeneration == request.generation && repo.isVaultUnlocked(id)) {
            var summary by remember(vault.email) {
                mutableStateOf(LoginRequestNotifications.Pending(LoginService.Bitwarden, "", vault.email))
            }
            LoginRequestNotifications.Observe(summary, autoOpen && state == Lifecycle.State.RESUMED) { dismiss ->
                if (state == Lifecycle.State.RESUMED && current()) {
                    LoginApprovalSheet(LoginService.Bitwarden, dismiss) {
                        LoginRequestsScreen(repo, id, vault.email, vault.serverUrl, ::current, dismiss,
                            onEmpty = { if (hints[id] == request) hints.remove(id) },
                            onPending = { device, count ->
                                summary = LoginRequestNotifications.Pending(LoginService.Bitwarden, device, vault.email, count)
                            })
                    }
                }
            }
        }
    } }
}
