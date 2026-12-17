package takagi.ru.monica.steam.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R

@Composable
internal fun SteamRiskButton(onHelp: () -> Unit) {
    FilledTonalIconButton(onClick = onHelp) {
        Icon(
            Icons.AutoMirrored.Rounded.HelpOutline,
            contentDescription = stringResource(R.string.steam_online_risk_title),
            tint = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
internal fun SteamLoginHeading(title: String, onLocal: () -> Unit) {
    var showRisk by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        SteamRiskButton { showRisk = true }
    }
    if (showRisk) {
        val close = { showRisk = false }
        SteamStepsDialog(steamRiskStep(close, onLocal), onDismiss = close)
    }
}

internal fun steamRiskStep(onBack: () -> Unit, onLocal: () -> Unit) = SteamStep(
    page = SteamPage.RISK,
    title = R.string.steam_online_risk_title,
    primary = R.string.ok,
    ready = true,
    onPrimary = onBack,
    onSecondary = onLocal,
) { SteamRiskStep() }

internal fun steamConsentStep(steamId: String, busy: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) = SteamStep(
    page = SteamPage.TRANSFER,
    title = R.string.steam_guard_consent_title,
    primary = R.string.steam_guard_consent_action,
    ready = !busy,
    onPrimary = onConfirm,
    onSecondary = onDismiss,
) { SteamTransferStep(steamId) }

@Composable
internal fun SteamAuthenticatorConsentDialog(
    steamId: String,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    SteamStepsDialog(steamConsentStep(steamId, busy, onConfirm, onDismiss), onDismiss)
}
