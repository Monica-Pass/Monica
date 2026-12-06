package takagi.ru.monica.passkey.hardware

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.ScreenshotProtectionUtil
import takagi.ru.monica.utils.screenshotActivity

/** Dialogs have separate windows; observe the persisted setting for live changes as well. */
@Composable
internal fun hardwareDialogProperties(): DialogProperties {
    val context = LocalContext.current
    val preference = remember(context) {
        SettingsManager(context).settingsFlow.map { it.screenshotProtectionEnabled }.distinctUntilChanged()
    }
    val protected by preference.collectAsState(initial = true)
    val forced = context.screenshotActivity()?.window?.let(ScreenshotProtectionUtil::hasForcedProtection) == true
    return DialogProperties(securePolicy = if (protected || forced) SecureFlagPolicy.SecureOn else SecureFlagPolicy.SecureOff)
}
