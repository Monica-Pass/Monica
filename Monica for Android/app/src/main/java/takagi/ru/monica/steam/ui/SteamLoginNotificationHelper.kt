package takagi.ru.monica.steam.ui

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import takagi.ru.monica.notifications.LoginRequestNotifications
import takagi.ru.monica.notifications.LoginService
import takagi.ru.monica.security.SessionManager

@Composable
internal fun SteamLoginPrompt(owner: NavBackStackEntry, autoOpen: Boolean) {
    val context = LocalContext.current
    val unlocked by SessionManager.isUnlocked.collectAsState()
    if (!unlocked) return
    val model: SteamViewModel = viewModel(owner, factory = remember(context) { SteamViewModel.factory(context) })
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val pending by remember(model) {
        model.uiState.map { ui ->
            val account = ui.accounts.firstOrNull { it.id == ui.selectedAccountId } ?: ui.accounts.firstOrNull()
            Triple(ui.storageSource, account?.takeIf { it.canApproveLogins }, ui.pendingLogins)
        }.distinctUntilChanged()
    }.collectAsState(initial = null)
    val (source, account, logins) = pending ?: return
    if (account == null) return
    logins.forEach { login ->
        key(source, account.id, login.clientId, login.version) {
            val request = remember(login.deviceName, account.displayName, account.accountName) {
                LoginRequestNotifications.Pending(LoginService.Steam, login.deviceName, account.displayName.ifBlank { account.accountName })
            }
            LoginRequestNotifications.Observe(request, autoOpen && state == Lifecycle.State.RESUMED) { dismiss ->
                if (state == Lifecycle.State.RESUMED) {
                    val busy by remember(model) {
                        model.uiState.map { it.loading }.distinctUntilChanged()
                    }.collectAsState(initial = model.uiState.value.loading)
                    fun isCurrent(): Boolean {
                        val current = model.uiState.value
                        return lifecycle.currentState == Lifecycle.State.RESUMED &&
                            current.storageSource == source && current.selectedAccountId == account.id &&
                            !current.loading && login in current.pendingLogins
                    }
                    SteamApprovalSheet(
                        account = account,
                        login = login,
                        busy = busy,
                        onRefresh = { if (isCurrent()) model.refreshPendingLogins() },
                        dismiss = dismiss,
                    ) { approve ->
                        dismiss()
                        if (isCurrent()) model.respondPendingLogin(login, approve)
                    }
                }
            }
        }
    }
}
