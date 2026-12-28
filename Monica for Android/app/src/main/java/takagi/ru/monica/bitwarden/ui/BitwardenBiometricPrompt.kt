package takagi.ru.monica.bitwarden.ui

import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import javax.crypto.Cipher
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import takagi.ru.monica.R
import takagi.ru.monica.utils.BiometricAuthHelper

internal suspend fun authenticateBitwarden(
    activity: FragmentActivity,
    email: String,
    cipher: Cipher,
) = withContext(Dispatchers.Main.immediate) {
    val helper = BiometricAuthHelper(activity)
    check(activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && helper.isStrongBiometricAvailable())
    try {
        checkNotNull(withTimeoutOrNull(60_000L) {
            suspendCancellableCoroutine<Unit> { result ->
                helper.startAuthentication(
                    activity, activity.getString(R.string.biometric_unlock), email, null,
                    activity.getString(R.string.use_password),
                    onSuccess = { result.resume(Unit) },
                    onError = { _, _ -> result.resumeWithException(IllegalStateException()) },
                    onCancel = { result.cancel() },
                    onNegativeButton = null,
                    cipher = cipher,
                )
            }
        })
    } finally {
        helper.cancelAuthentication()
    }
}
