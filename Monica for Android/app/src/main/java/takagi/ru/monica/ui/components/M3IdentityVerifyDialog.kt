package takagi.ru.monica.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import takagi.ru.monica.security.MasterPasswordPolicy
import takagi.ru.monica.ui.common.dialog.VerificationAction
import takagi.ru.monica.ui.common.dialog.VerificationDialog

@Composable
fun M3IdentityVerifyDialog(
    title: String,
    message: String,
    passwordValue: String,
    onPasswordChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmText: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.Warning,
    requireIdentityVerification: Boolean = true,
    confirmEnabled: Boolean = !requireIdentityVerification || passwordValue.isNotBlank(),
    destructiveConfirm: Boolean = true,
    isPasswordError: Boolean = false,
    passwordErrorText: String? = null,
    showBiometricSlot: Boolean = true,
    onBiometricClick: (() -> Unit)? = null,
    biometricHintText: String? = null,
    target: String? = null,
    passwordLabel: String = stringResource(R.string.master_password),
    confirmIcon: ImageVector = if (destructiveConfirm) Icons.Rounded.DeleteOutline else Icons.Rounded.Check,
    busy: Boolean = false,
    closing: Boolean = false,
    onClosed: () -> Unit = {},
) {
    VerificationDialog(
        action = VerificationAction(icon, confirmIcon, confirmText, destructiveConfirm),
        modifier = modifier,
        title = title,
        target = target,
        message = message,
        requirePassword = requireIdentityVerification,
        password = if (requireIdentityVerification) passwordValue else "",
        passwordLabel = passwordLabel,
        error = if (isPasswordError) passwordErrorText ?: stringResource(R.string.wrong_password) else null,
        busy = busy,
        confirmEnabled = confirmEnabled,
        biometricAvailable = showBiometricSlot && onBiometricClick != null,
        biometricHint = biometricHintText.takeIf { showBiometricSlot },
        motionEnabled = localExpressiveMotionEnabled(),
        closing = closing,
        onClosed = onClosed,
        onPasswordChange = { onPasswordChange(MasterPasswordPolicy.transformInput(it).sanitized) },
        onBiometric = { onBiometricClick?.invoke() },
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}
