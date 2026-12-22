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
            val accounts = ui.accounts.filter { it.canApproveLogins }
            Triple(ui.storageSource, accounts.map { it.id to it.steamId }, accounts.flatMap { account ->
                ui.loginsFor(account)?.requests.orEmpty().map { account to it }
            })
        }.distinctUntilChanged()
    }.collectAsState(initial = null)
    val (source, owners, logins) = pending ?: return
    LaunchedEffect(model, source, owners, state) {
        if (owners.isEmpty() || !state.isAtLeast(Lifecycle.State.STARTED)) return@LaunchedEffect
        while (true) {
            model.refreshLoginAccounts()
            kotlinx.coroutines.delay(15_000L)
        }
    }
    logins.forEach { (account, login) ->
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
                            current.storageSource == source && SessionManager.isUnlocked.value &&
                            !current.loading && login in current.loginsFor(account)?.requests.orEmpty()
                    }
                    SteamApprovalSheet(
                        account = account,
                        login = login,
                        busy = busy,
                        onRefresh = { if (isCurrent()) model.refreshPendingLogins(accountId = account.id) },
                        dismiss = dismiss,
                    ) { approve, rememberDevice ->
                        dismiss()
                        if (isCurrent()) model.respondPendingLogin(account.id, login, approve, rememberDevice)
                    }
                }
            }
        }
    }
}
