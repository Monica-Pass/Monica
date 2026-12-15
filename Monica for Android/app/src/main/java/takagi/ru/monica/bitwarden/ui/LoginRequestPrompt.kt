package takagi.ru.monica.bitwarden.ui

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.sync.LoginRequestEvents
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.notifications.LoginRequestNotifications
import takagi.ru.monica.notifications.LoginService
import takagi.ru.monica.ui.components.LoginApprovalSheet

@Composable
internal fun LoginRequestPrompt(autoOpen: Boolean) {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    if (!unlocked) return
    val context = LocalContext.current
    val repo = remember(context) { BitwardenRepository.getInstance(context) }
    val preferences by remember(repo) { repo.observeNotificationPreferences() }
        .collectAsState(initial = false to true)
    val vaults by remember(repo) { repo.getAllVaultsFlow() }.collectAsState(initial = emptyList())
    for (vault in vaults) {
        if (vault.isLocked) continue
        val id = vault.id
        val vaultGeneration by remember(repo, id) { repo.getVaultSessionGenerationFlow(id) }.collectAsState()
        if (repo.isVaultUnlocked(id)) {
            key(id, vault.accountKey, generation, vaultGeneration) {
                VaultLoginPrompt(repo, vault, generation, vaultGeneration, autoOpen, preferences)
            }
        }
    }
}

@Composable
private fun VaultLoginPrompt(
    repo: BitwardenRepository,
    vault: takagi.ru.monica.data.bitwarden.BitwardenVault,
    generation: Long,
    expected: Long,
    autoOpen: Boolean,
    preferences: Pair<Boolean, Boolean>,
) {
    val context = LocalContext.current.applicationContext
    val id = vault.id
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    fun current() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
        repo.isVaultUnlocked(id) && repo.getVaultSessionGeneration(id) == expected
    var notice by remember { mutableStateOf<LoginPreview?>(null) }
    val wake = remember { Channel<Unit>(Channel.CONFLATED) }
    LaunchedEffect(wake) {
        LoginRequestEvents.hints.collect { hint ->
            if (hint.vaultId == id && hint.generation == expected && hint.appGeneration == generation && current()) {
                wake.trySend(Unit)
                if (hint.pending && notice == null && lifecycle.currentState != Lifecycle.State.RESUMED) {
                    notice = LoginPreview(null, "", 1, System.currentTimeMillis() + 300_000L)
                }
            }
        }
    }
    if (state == Lifecycle.State.RESUMED && preferences.first && vault.syncEnabled) {
        val foreground = remember { AtomicBoolean(true) }
        DisposableEffect(foreground) { onDispose { foreground.set(false) } }
        LaunchedEffect(wake, foreground, preferences) {
            while (current() && lifecycle.currentState == Lifecycle.State.RESUMED) {
                val before = notice
                val network = notificationNetwork(context, preferences.second)
                if (network != null) try {
                    val pending = repo.loginRequests(id, foreground = {
                        foreground.get() && current() && repo.isAutoSyncEnabled &&
                            notificationNetwork(context, repo.isSyncOnWifiOnly) == network
                    })
                    if (current() && lifecycle.currentState == Lifecycle.State.RESUMED && notice === before) {
                        notice = pending.firstOrNull()?.let {
                            LoginPreview(it.id, it.device, pending.size, it.expiresAt)
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // A failed read cannot confirm that an outstanding request disappeared.
                }
                withTimeoutOrNull(15_000L) { wake.receive() }
            }
        }
    }
    val request = notice ?: return
    LaunchedEffect(request) {
        kotlinx.coroutines.delay((request.expiresAt - System.currentTimeMillis()).coerceAtLeast(0))
        if (notice == request) notice = null
        wake.trySend(Unit)
    }
    val summary = remember(request, vault.email) {
        LoginRequestNotifications.Pending(LoginService.Bitwarden, request.device, vault.email, request.count)
    }
    LoginRequestNotifications.Observe(summary, autoOpen && state == Lifecycle.State.RESUMED, request.id) { dismiss ->
            if (state == Lifecycle.State.RESUMED && current()) {
                LoginApprovalSheet(LoginService.Bitwarden, dismiss) {
                    LoginRequestsScreen(repo, id, vault.email, vault.serverUrl,
                        { current() && lifecycle.currentState == Lifecycle.State.RESUMED }, dismiss,
                        onEmpty = { notice = null },
                        onPending = { item, count -> notice = LoginPreview(item.id, item.device, count, item.expiresAt) })
                }
            }
    }
}

private data class LoginPreview(val id: String?, val device: String, val count: Int, val expiresAt: Long)
