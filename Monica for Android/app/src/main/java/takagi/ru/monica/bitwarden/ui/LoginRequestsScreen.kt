package takagi.ru.monica.bitwarden.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.service.LoginRequest
import takagi.ru.monica.bitwarden.service.LoginRequestChanged
import takagi.ru.monica.bitwarden.service.LoginAnswerUnconfirmed
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog

internal class LoginRequestItem(
    val id: String, val device: String, val ip: String, val createdAt: Long, val expiresAt: Long, val phrase: String,
) {
    override fun toString() = "LoginRequestItem(redacted)"
}

private fun LoginRequest.item() = LoginRequestItem(id, device, ip, createdAt, expiresAt, phrase)

@Composable
internal fun LoginRequestsScreen(
    repository: BitwardenRepository, vaultId: Long, email: String, server: String,
    isCurrent: () -> Boolean, onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val foreground = remember { AtomicBoolean(true) }
    val scope = rememberCoroutineScope()
    var requests by remember { mutableStateOf(emptyList<LoginRequest>()) }
    var busy by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<LoginRequest?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var initialized by remember { mutableStateOf(false) }
    var epoch by remember { mutableIntStateOf(0) }
    fun close() {
        foreground.set(false)
        onBack()
    }
    BackHandler { close() }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) close()
        }
        lifecycle.addObserver(observer)
        onDispose { foreground.set(false); lifecycle.removeObserver(observer) }
    }
    fun active() = foreground.get() && isCurrent()
    suspend fun load(silent: Boolean) {
        if (!active() || busy || confirmation != null) return
        if (!silent) busy = true
        val expected = ++epoch
        try {
            val result = repository.loginRequests(vaultId, foreground::get)
            if (active() && epoch == expected) {
                if (requests != result) confirmation = null
                requests = result
                error = null
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            if (active() && epoch == expected) {
                requests = emptyList()
                confirmation = null
                error = R.string.bitwarden_account_operation_failed
            }
        } finally {
            if (epoch == expected) { busy = false; initialized = true }
        }
    }
    LaunchedEffect(Unit) {
        load(false)
        while (active()) {
            delay(10_000)
            if (error == null) load(true)
        }
    }
    fun respond(request: LoginRequest, approved: Boolean) {
        if (!active() || busy || request !in requests) return
        ++epoch
        busy = true
        confirmation = null
        scope.launch {
            try {
                repository.loginRequests(vaultId, foreground::get, request to approved)
                if (active()) {
                    requests = requests - request
                    android.widget.Toast.makeText(context, if (approved) R.string.bw_login_approved
                        else R.string.bw_login_denied, android.widget.Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (active()) {
                    requests = emptyList()
                    error = when (e) {
                        is LoginRequestChanged -> R.string.bw_login_changed
                        is LoginAnswerUnconfirmed -> R.string.bw_login_uncertain
                        else -> R.string.bitwarden_account_operation_failed
                    }
                }
            } finally { busy = false }
        }
    }
    // Bind callbacks to the rendered snapshot, even if a refresh reuses the ID.
    val snapshot = requests
    val items = remember(snapshot) { snapshot.map { it.item() } }
    LoginRequestsContent(email, server, items, busy || !initialized, error?.let { stringResource(it) },
        onRefresh = { scope.launch { load(false) } }, onBack = ::close,
        onRespond = { item, approve ->
            val shown = snapshot.getOrNull(items.indexOfFirst { it === item })
            if (shown != null && shown in requests && !busy && active() && confirmation == null) {
                if (approve) confirmation = shown else respond(shown, false)
            }
        })
    confirmation?.let { shown ->
        val manager = remember { SecurityManager(context) }
        LaunchedEffect(shown) {
            delay((shown.expiresAt - System.currentTimeMillis()).coerceAtLeast(0))
            confirmation = null
            requests = requests - shown
        }
        SecondaryPasswordVerificationDialog(manager, onDismiss = { confirmation = null },
            onSuccess = { if (confirmation == shown) respond(shown, true) },
            message = stringResource(R.string.bw_login_verify, email),
            isRequestCurrent = { active() && confirmation == shown && shown in requests &&
                System.currentTimeMillis() < shown.expiresAt })
    }
}
