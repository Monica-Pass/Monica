package takagi.ru.monica.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.lansync.*
import takagi.ru.monica.ui.components.NearbyPasskeyPreflightDialog
import takagi.ru.monica.ui.components.SettingsPanelRow
import takagi.ru.monica.ui.components.SettingsPanelGroup
import takagi.ru.monica.ui.haptic.hapticClick

@Composable
internal fun RtcSyncScreen(onNavigateBack: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val coordinator = remember(context) { DeviceSyncCoordinator.get(context) }
    val state by coordinator.state.collectAsStateWithLifecycle()
    val databases by remember(context) {
        PasswordDatabase.getDatabase(context).localMdbxDatabaseDao().getAvailableDatabases()
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    DisposableEffect(coordinator) {
        coordinator.start()
        onDispose { coordinator.closeRtcPanel() }
    }
    val unlocked by SessionManager.isUnlocked.collectAsStateWithLifecycle()
    val config = state.rtcSettings.takeIf { unlocked && state.appVisible }
    val peers = state.peers.filter { it.webRtc }.map { peer ->
        when {
            config?.enabled != true -> peer.copy(status = "paused")
            config.mode == "manual" && peer.status == "offline" -> peer.copy(status = "manual")
            else -> peer
        }
    }
    var scanning by remember(config) { mutableStateOf(false) }
    var selected by remember(config) { mutableStateOf<String?>(null) }
    val target = peers.firstOrNull { it.deviceId == selected }
    val responding = state.rtcCode.startsWith("MRTC1:P:") || state.rtcCode.startsWith("MRTC1:T:")
    fun connect(code: String) {
        val input = code.trim()
        // A pairing invitation always adds a device, even after selecting a peer for manual reconnection.
        coordinator.rtcConnect(input, target?.deviceId.takeIf { input.startsWith("MRTC1:T:") })
    }
    if (scanning && config != null && state.appVisible) {
        BackHandler { scanning = false }
        QrScannerScreen(onQrCodeScanned = { scanning = false; connect(it) },
            onNavigateBack = { scanning = false }, title = stringResource(R.string.lan_scan),
            allowedFormats = listOf(BarcodeFormat.QR_CODE),
            resultValidator = { it.startsWith("MRTC1:") && it.length <= 32768 },
            invalidResultMessage = stringResource(R.string.lan_invalid_code))
        return
    }
    state.passkeyReview?.let { review ->
        NearbyPasskeyPreflightDialog(review, onCancel = coordinator::cancelPasskeySync,
            onContinue = { coordinator.confirmPasskeySync(review, it) })
    }
    NearbySyncContent(state.copy(peers = peers), NearbySyncActions(
        back = onNavigateBack, enabled = coordinator::setEnabled, mode = coordinator::setMode,
        interval = coordinator::setInterval, forget = coordinator::forget, database = coordinator::setDatabase,
        cancelSync = coordinator::cancelSync, forgetDevices = coordinator::forgetDevices,
        receivedDeletions = coordinator::confirmReceivedDeletions
    ), databases.filter { it.isUsable }, rtcPanel = {
        if (config != null) {
            val hasInvite = state.rtcCode.isNotEmpty() || state.rtcCheck.isNotEmpty()
            val canAdd = !state.pairing && !state.manualSync && (!state.rtcBusy || state.rtcStage == "rtc_idle")
            val canReply = responding && config.mode == "manual" && state.rtcCheck.isEmpty()
            var enteringCode by remember(config, state.rtcCode, canReply) { mutableStateOf(false) }
            RtcStatus(state, config, peers.isEmpty(), onSettings)
            if (config.enabled) {
                if (peers.isNotEmpty() && !state.rtcBusy) {
                    SettingsPanelGroup(stringResource(R.string.device_sync_now)) {
                        peers.forEach { peer ->
                            RtcChoice(Icons.Default.Devices, peer.name, peer == target) { selected = peer.deviceId }
                        }
                    }
                    if (target != null) Button(hapticClick { coordinator.rtcConnect(peerId = target.deviceId) }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Sync, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.device_sync_now))
                    }
                }
                if (hasInvite) {
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.rtcCheck.isNotEmpty()) {
                                Text(stringResource(R.string.rtc_verify))
                                Text(state.rtcCheck, style = MaterialTheme.typography.displaySmall)
                                Button({ coordinator.rtcConfirm(state.rtcCheck) }, Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.confirm))
                                }
                            } else {
                                key(state.rtcCode) { NearbyPairingCode(state.rtcCode) }
                                Text(stringResource(if (config.mode == "manual") R.string.rtc_response else R.string.device_sync_scan_other))
                                FilledTonalButton(hapticClick { copyNearbyText(context, state.rtcCode, true) }, Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.copy))
                                }
                            }
                        }
                    }
                }
                if (state.rtcBusy) {
                    if (state.rtcStage != "rtc_idle") LinearProgressIndicator(Modifier.fillMaxWidth())
                    FilledTonalButton(coordinator::cancelSync, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
                }
            }
            SettingsPanelGroup(stringResource(R.string.nearby_add_device)) {
                SettingsPanelRow(Icons.Default.QrCode2, Setting.DEVICE_SYNC_SHOW_QR,
                    onClick = hapticClick {
                        if (config.enabled) {
                            selected = null
                            coordinator.rtcConnect()
                        } else onSettings()
                    }, enabled = canAdd)
                SettingsPanelRow(Icons.Default.QrCodeScanner, Setting.LAN_SCAN,
                    onClick = hapticClick { if (config.enabled) scanning = true else onSettings() },
                    enabled = canAdd || canReply)
                SettingsPanelRow(Icons.Default.Link, Setting.DEVICE_SYNC_USE_LINK,
                    onClick = hapticClick { if (config.enabled) enteringCode = true else onSettings() },
                    enabled = canAdd || canReply)
            }
            if (enteringCode && (canAdd || canReply)) {
                RtcCodeDialog(onDismiss = { enteringCode = false }, onConnect = {
                    enteringCode = false
                    connect(it)
                })
            }
            if (state.error != null) {
                val message = when (state.error) {
                    "rtc_wifi" -> stringResource(R.string.legacy_ui_sync_wifi_only)
                    "invalid_invitation", "unsupported_protocol" -> stringResource(R.string.lan_invalid_code)
                    "connection_failed", "connection_closed", "transfer_timeout" -> stringResource(R.string.rtc_error)
                    else -> nearbyError(state)
                }
                Text(message, color = MaterialTheme.colorScheme.error)
            }
        }
    })
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RtcStatus(state: DeviceSyncState, config: RtcSettings, empty: Boolean, onSettings: () -> Unit) {
    val network by rememberNearbyNetwork()
    val context = LocalContext.current
    val allowed = remember(network, config.wifiOnly) { config.networkAllowed(context) }
    val status = when {
        !config.enabled -> R.string.pm_disabled
        network == R.string.nearby_network_offline -> R.string.nearby_network_offline
        !allowed -> R.string.legacy_ui_sync_wifi_only
        state.rtcCheck.isNotEmpty() -> R.string.nearby_pair_title
        state.rtcCode.isNotEmpty() -> R.string.device_sync_waiting
        state.rtcStage == "rtc_idle" -> R.string.keepass_webdav_status_connected
        state.rtcStage == "rtc_answer" || state.rtcStage == "rtc_verify" -> R.string.device_sync_waiting
        state.rtcStage == "connecting" || state.rtcStage == "rtc_connecting" -> R.string.nearby_status_connecting
        state.rtcBusy -> R.string.device_sync_syncing
        state.error != null -> R.string.nearby_status_failed
        empty -> R.string.rtc_ready_pair
        config.mode == "manual" || !state.enabled -> R.string.nearby_wait_manual
        else -> R.string.nearby_status_ready
    }
    val host = if (config.selectedDav.isEmpty()) remember(config.endpoint) { android.net.Uri.parse(config.endpoint).host }
        else rememberRtcDavChoices()?.firstOrNull { it.key == config.selectedDav }?.host
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(28.dp), color = if (config.enabled) colors.primaryContainer else colors.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = MaterialShapes.Cookie7Sided.toShape(), color = colors.primary, modifier = Modifier.size(52.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(when {
                            !config.enabled -> Icons.Default.PublicOff
                            state.rtcStage == "rtc_idle" -> Icons.Default.Link
                            else -> Icons.Default.Public
                        }, null, Modifier.size(26.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(status), style = MaterialTheme.typography.titleLarge)
                    Text(listOfNotNull(stringResource(rtcModeLabel(config.mode)), host).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalIconButton(hapticClick(onSettings), enabled = !state.pairing) {
                    Icon(Icons.Default.Settings, stringResource(R.string.settings))
                }
            }
            if (empty && !state.rtcBusy && state.error == null) Text(stringResource(if (config.enabled) R.string.device_sync_pair_hint else R.string.rtc_summary),
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun RtcCodeDialog(onDismiss: () -> Unit, onConnect: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    val valid = code.trim().startsWith("MRTC1:")
    AlertDialog(onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Link, null) },
        title = { Text(stringResource(R.string.device_sync_use_link)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.nearby_paste_hint))
                RtcField(stringResource(R.string.lan_pairing_code), code, secret = true) {
                    if (it.length <= 32768) code = it
                }
                if (code.isNotBlank() && !valid) Text(stringResource(R.string.lan_invalid_code), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(hapticClick { onConnect(code) }, enabled = valid) { Text(stringResource(R.string.device_sync_connect)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

internal fun rtcModeLabel(mode: String) = when (mode) {
    "dav" -> R.string.rtc_dav
    "ws" -> R.string.rtc_ws
    else -> R.string.rtc_manual
}

@Composable
internal fun RtcChoice(icon: ImageVector, label: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = hapticClick(onSelect), shape = RoundedCornerShape(if (selected) 20.dp else 6.dp),
        modifier = Modifier.semantics { this.selected = selected; role = Role.RadioButton },
        color = if (selected) colors.primaryContainer else colors.surfaceContainer) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = colors.primary)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (selected) Icon(Icons.Default.CheckCircle, null, tint = colors.primary)
        }
    }
}

@Composable
internal fun RtcField(label: String, value: String, secret: Boolean = false,
    placeholder: String? = null, change: (String) -> Unit) {
    TextField(value, change, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
        placeholder = { if (placeholder != null) Text(placeholder) },
        shape = RoundedCornerShape(4.dp),
        colors = TextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedIndicatorColor = Color.Transparent),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = if (secret) androidx.compose.ui.text.input.KeyboardType.Password else androidx.compose.ui.text.input.KeyboardType.Text))
}
