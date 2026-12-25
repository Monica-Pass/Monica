package takagi.ru.monica.ui.screens

import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.AuthenticatorCardDisplayField
import takagi.ru.monica.data.AuthenticatorLayoutMode
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.ui.components.TotpCodeCard
import takagi.ru.monica.ui.password.PasswordEntryCard as PasswordEntryCardV2
import takagi.ru.monica.ui.quicksetup.InlineSwitchRow
import takagi.ru.monica.utils.BiometricAuthHelper

@Composable
internal fun QuickSetupBiometricChoice(biometricEnabled: Boolean, onBiometricChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val activity = context as? FragmentActivity
    val biometricHelper = remember(context) { BiometricAuthHelper(context) }
    val onBiometricChangeLatest by rememberUpdatedState(onBiometricChange)
    var biometricAuthPending by remember { mutableStateOf(false) }
    var biometricAvailable by remember(biometricHelper) {
        mutableStateOf(biometricHelper.isBiometricAvailable())
    }
    var biometricStatusMessage by remember(biometricHelper) {
        mutableStateOf(biometricHelper.getBiometricStatusMessage())
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        biometricAvailable = biometricHelper.isBiometricAvailable()
        biometricStatusMessage = biometricHelper.getBiometricStatusMessage()
    }
    DisposableEffect(biometricHelper) {
        onDispose {
            if (biometricAuthPending) {
                biometricAuthPending = false
                biometricHelper.cancelAuthentication()
            }
        }
    }

    InlineSwitchRow(
        icon = Icons.Default.Fingerprint,
        title = stringResource(R.string.qs_biometric),
        subtitle = if (biometricAvailable) {
            stringResource(R.string.qs_biometric_desc)
        } else {
            biometricStatusMessage
        },
        checked = biometricEnabled,
        modifier = Modifier.testTag("quick_setup_route_BIOMETRIC"),
        enabled = !biometricAuthPending &&
            (biometricEnabled || (biometricAvailable && activity != null)),
        onCheckedChange = biometricChange@{ enabled ->
            if (biometricAuthPending) return@biometricChange
            if (!enabled) {
                onBiometricChangeLatest(false)
                return@biometricChange
            }
            if (activity == null || !biometricHelper.isBiometricAvailable()) {
                biometricAvailable = biometricHelper.isBiometricAvailable()
                biometricStatusMessage = biometricHelper.getBiometricStatusMessage()
                return@biometricChange
            }

            // Persist the opt-in only after Android confirms the user's identity.
            biometricAuthPending = true
            try {
                biometricHelper.authenticate(
                    activity = activity,
                    title = screenStrings.get(R.string.biometric_unlock),
                    subtitle = screenStrings.get(R.string.biometric_login_subtitle),
                    description = screenStrings.get(R.string.qs_biometric_desc),
                    negativeButtonText = screenStrings.get(R.string.cancel),
                    onSuccess = {
                        if (biometricAuthPending) {
                            biometricAuthPending = false
                            onBiometricChangeLatest(true)
                        }
                    },
                    onError = { _, message ->
                        if (biometricAuthPending) {
                            biometricAuthPending = false
                            Toast.makeText(
                                context,
                                screenStrings.get(R.string.biometric_auth_error, message),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onCancel = { biometricAuthPending = false }
                )
            } catch (_: Exception) {
                biometricAuthPending = false
                biometricHelper.cancelAuthentication()
                Toast.makeText(context, R.string.biometric_cannot_enable, Toast.LENGTH_SHORT).show()
            }
        }
    )
}

@Composable
internal fun PasswordCardLivePreview(
    settings: AppSettings,
    selectedFields: List<PasswordCardDisplayField>
) {
    val previewEntry = remember {
        PasswordEntry(
            title = "GitHub",
            website = "github.com",
            username = "alex",
            password = "******",
            appName = "GitHub",
            authenticatorKey = "JBSWY3DPEHPK3PXP"
        )
    }
    PasswordEntryCardV2(
        entry = previewEntry,
        onClick = {},
        isSingleCard = true,
        iconCardsEnabled = settings.iconCardsEnabled && settings.passwordPageIconEnabled,
        unmatchedIconHandlingStrategy = settings.unmatchedIconHandlingStrategy,
        passwordCardDisplayMode = settings.passwordCardDisplayMode,
        passwordCardDisplayFields = selectedFields,
        showAuthenticator = settings.passwordCardShowAuthenticator,
        hideOtherContentWhenAuthenticator = settings.passwordCardHideOtherContentWhenAuthenticator,
        totpTimeOffsetSeconds = settings.totpTimeOffset,
        smoothAuthenticatorProgress = settings.validatorSmoothProgress,
        enableSharedBounds = false
    )
}

@Composable
internal fun AuthenticatorCardLivePreview(
    settings: AppSettings,
    selectedFields: List<AuthenticatorCardDisplayField>
) {
    val previewItem = remember {
        SecureItem(
            itemType = ItemType.TOTP,
            title = "GitHub",
            itemData = Json.encodeToString(
                TotpData(
                    secret = "JBSWY3DPEHPK3PXP",
                    issuer = "GitHub",
                    accountName = "alex@example.com",
                    link = "github.com"
                )
            )
        )
    }
    TotpCodeCard(
        item = previewItem,
        onCopyCode = {},
        compactTile = settings.authenticatorLayoutMode == AuthenticatorLayoutMode.TILE,
        uniformAuthenticatorLayout = true,
        appSettings = settings.copy(
            authenticatorCardDisplayFields = selectedFields,
            iconCardsEnabled = settings.iconCardsEnabled && settings.authenticatorPageIconEnabled
        )
    )
}
