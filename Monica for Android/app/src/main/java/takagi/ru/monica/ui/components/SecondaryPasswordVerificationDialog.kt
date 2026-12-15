package takagi.ru.monica.ui.components

import android.app.KeyguardManager
import android.os.PowerManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.security.BoundedSecureDataRead
import takagi.ru.monica.security.SecurityManager

/** Password confirmation never grants a late result to a dismissed or replaced request. */
@Composable
internal fun SecondaryPasswordVerificationDialog(
    manager: SecurityManager,
    onDismiss: () -> Unit,
    onSuccess: (Long) -> Unit,
    title: String = stringResource(R.string.verify_identity),
    message: String = stringResource(R.string.verify_master_password_desc),
    requirePassword: Boolean = true,
    confirmEnabled: Boolean = true,
    confirmText: String = stringResource(R.string.confirm),
    icon: ImageVector = Icons.Default.Lock,
    destructiveConfirm: Boolean = false,
    biometricHintText: String? = null,
    deleteTarget: String? = null,
    isRequestCurrent: () -> Boolean = { true },
    onBiometricClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val generation by SecurityManager.dataReadGeneration.collectAsState()
    val entryGeneration = remember(manager) { generation }
    val active = remember(manager) { AtomicBoolean(true) }
    val requestCurrent = rememberUpdatedState(isRequestCurrent)
    val canConfirm = rememberUpdatedState(confirmEnabled)
    val passwordRequired = rememberUpdatedState(requirePassword)
    val currentTarget = rememberUpdatedState(deleteTarget)
    val dismiss = rememberUpdatedState(onDismiss)
    val success = rememberUpdatedState(onSuccess)
    var password by remember(manager) { mutableStateOf("") }
    var busy by remember(manager) { mutableStateOf(false) }
    var failureText by remember(manager) { mutableStateOf<Int?>(null) }
    var ended by remember(manager) { mutableStateOf(false) }
    var pending by remember(manager) { mutableStateOf<SecurityManager.PasswordVerificationAttempt?>(null) }
    var work by remember(manager) { mutableStateOf<Job?>(null) }

    var afterExit by remember(manager) { mutableStateOf<(() -> Unit)?>(null) }

    fun current() = active.get() && manager.isDataReadCurrent(entryGeneration)
    fun foreground() = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
        context.getSystemService(PowerManager::class.java)?.isInteractive == true &&
        context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
    fun validConfirmation() = current() && foreground() && requestCurrent.value() &&
        canConfirm.value && passwordRequired.value == requirePassword && currentTarget.value == deleteTarget
    fun revoke() {
        afterExit = null
        active.set(false)
        pending?.cancel()
        pending = null
        work?.cancel()
        work = null
        password = ""
        busy = false
        ended = true
        keyboard?.hide()
    }
    fun close() {
        if (!active.get() && afterExit == null) return
        revoke()
        dismiss.value()
    }
    DisposableEffect(manager, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) close()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); revoke() }
    }
    LaunchedEffect(generation) {
        if (generation != entryGeneration || !current()) close()
    }
    if ((ended && afterExit == null) || generation != entryGeneration) return

    val confirm: () -> Unit = {
        if (afterExit == null && confirmEnabled && !busy && (!requirePassword || password.isNotEmpty()) && current() && foreground() && requestCurrent.value()) {
            if (!requirePassword) {
                // Only the caller's existing explicit no-password policy may select this path.
                fun completeConfirmation() {
                    if (!validConfirmation()) {
                        close()
                        return
                    }
                    afterExit = null
                    active.set(false)
                    ended = true
                    success.value(entryGeneration)
                }
                password = ""
                keyboard?.hide()
                if (deleteTarget == null) completeConfirmation() else afterExit = ::completeConfirmation
            } else {
                val submitted = password
                val attempt = SecurityManager.PasswordVerificationAttempt()
                pending = attempt
                password = ""
                busy = true
                failureText = null
                keyboard?.hide()
                work = scope.launch {
                    try {
                        val verified = BoundedSecureDataRead.readChecked(isCurrent = {
                            current() && attempt.isCurrent()
                        }) {
                            manager.verifyMasterPassword(submitted, attempt) { ensureActive() }
                        }
                        if (!current() || pending !== attempt) return@launch
                        if (!foreground() || !requestCurrent.value()) { close(); return@launch }
                        if (verified == true && deleteTarget != null) {
                            if (!validConfirmation()) { close(); return@launch }
                            val closed = CompletableDeferred<Unit>()
                            afterExit = { closed.complete(Unit) }
                            closed.await()
                            if (pending !== attempt || !validConfirmation()) { close(); return@launch }
                        }
                        if (verified == true && attempt.commit()) {
                            afterExit = null
                            // No suspension between the final gate and the caller's action.
                            pending = null
                            active.set(false)
                            ended = true
                            success.value(entryGeneration)
                        } else failureText = when {
                            afterExit != null -> { close(); return@launch }
                            verified == false -> R.string.current_password_incorrect
                            else -> R.string.secure_startup_title
                        }
                    } finally {
                        attempt.cancel()
                        if (pending === attempt) pending = null
                        busy = false
                    }
                }
            }
        }
    }
    if (deleteTarget != null) {
        takagi.ru.monica.ui.common.dialog.DeleteConfirmationDialog(
            title = title, target = deleteTarget, message = message,
            requirePassword = requirePassword, password = password,
            error = failureText?.let { stringResource(it) }, busy = busy || !confirmEnabled,
            biometricAvailable = onBiometricClick != null,
            motionEnabled = localExpressiveMotionEnabled(),
            closing = afterExit != null,
            onClosed = { afterExit?.invoke() },
            onPasswordChange = {
                if (afterExit == null && active.get()) {
                    password = it
                    failureText = null
                }
            },
            onBiometric = { if (afterExit == null && !busy && validConfirmation()) onBiometricClick?.invoke() },
            onDismiss = {
                if (afterExit == null && active.get()) {
                    revoke()
                    afterExit = ::close
                }
            },
            onConfirm = confirm,
        )
        return
    }
    M3IdentityVerifyDialog(
        title = title,
        message = if (busy) stringResource(R.string.loading) else message,
        passwordValue = password,
        onPasswordChange = { password = it; failureText = null },
        onDismiss = ::close,
        onConfirm = confirm,
        confirmText = confirmText,
        icon = icon,
        confirmEnabled = confirmEnabled && !busy && (!requirePassword || password.isNotEmpty()),
        requireIdentityVerification = requirePassword && !busy,
        destructiveConfirm = destructiveConfirm,
        isPasswordError = failureText != null,
        passwordErrorText = failureText?.let { stringResource(it) },
        showBiometricSlot = onBiometricClick != null,
        onBiometricClick = if (!busy) onBiometricClick else null,
        biometricHintText = biometricHintText,
        savePasswordTextState = false,
    )
}
