package takagi.ru.monica.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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

@Composable
internal fun RtcSyncScreen(onNavigateBack: () -> Unit) {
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
    val peers = state.peers.filter { it.webRtc }
    var scanning by remember(config) { mutableStateOf(false) }
    var selected by remember(config) { mutableStateOf<String?>(null) }
    val target = peers.firstOrNull { it.deviceId == selected }
    val responding = state.rtcCode.startsWith("MRTC1:P:") || state.rtcCode.startsWith("MRTC1:T:")
    fun connect(code: String) {
        coordinator.rtcConnect(code.trim(), target?.deviceId)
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
        if (config != null && state.appVisible) {
            var editing by remember(config) { mutableStateOf(false) }
            var code by remember(config, selected, state.rtcCode) { mutableStateOf("") }
            if (editing) RtcOptions(config, { editing = false }) {
                coordinator.configureRtc(it)
                editing = false
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.rtc_summary), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton({ editing = true }, Modifier.fillMaxWidth(), enabled = !state.pairing) {
                        Text(stringResource(R.string.settings) + " · " + stringResource(rtcModeLabel(config.mode)))
                    }
                    if (config.enabled) {
                        if (!state.rtcBusy) {
                            if (peers.isNotEmpty()) {
                                RtcChoice(stringResource(R.string.nearby_add_device), target == null) { selected = null }
                                peers.forEach { peer ->
                                    RtcChoice(peer.name, peer == target) { selected = peer.deviceId }
                                }
                            }
                            Button({ connect("") }, Modifier.fillMaxWidth()) {
                                Text(stringResource(if (target == null) R.string.device_sync_show_qr else R.string.device_sync_now))
                            }
                        }
                        if (state.rtcCode.isNotEmpty()) {
                            key(state.rtcCode) { NearbyPairingCode(state.rtcCode) }
                            Text(stringResource(if (config.mode == "manual") R.string.rtc_response else R.string.device_sync_scan_other))
                            OutlinedButton({ copyNearbyText(context, state.rtcCode, true) }, Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.copy))
                            }
                        }
                        if ((!state.rtcBusy && (target == null || config.mode == "manual")) ||
                            (responding && config.mode == "manual")) {
                            OutlinedButton({ scanning = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.lan_scan)) }
                            RtcField(stringResource(R.string.lan_pairing_code), code, secret = true) {
                                if (it.length <= 32768) code = it
                            }
                            FilledTonalButton({ connect(code); code = "" }, Modifier.fillMaxWidth(), enabled = code.isNotBlank()) {
                                Text(stringResource(R.string.device_sync_connect))
                            }
                        }
                        if (state.rtcCheck.isNotEmpty()) {
                            Text(stringResource(R.string.rtc_verify))
                            Text(state.rtcCheck, style = MaterialTheme.typography.displaySmall)
                            Button({ coordinator.rtcConfirm(state.rtcCheck) }, Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.confirm))
                            }
                        }
                        if (state.rtcBusy) {
                            if (state.phase != "rtc_idle") LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(stringResource(when (state.phase) {
                                "rtc_idle" -> R.string.device_sync_online
                                "rtc_connecting", "rtc_answer", "rtc_verify" -> R.string.device_sync_waiting
                                else -> R.string.device_sync_syncing
                            }))
                            TextButton(coordinator::cancelSync) { Text(stringResource(R.string.cancel)) }
                        }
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
            }
        }
    })
}

private fun rtcModeLabel(mode: String) = when (mode) {
    "dav" -> R.string.rtc_dav
    "ws" -> R.string.rtc_ws
    else -> R.string.rtc_manual
}

@Composable
private fun RtcChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Surface(onClick = onSelect, shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 48.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            RadioButton(selected, onClick = null)
            Text(label, Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun RtcField(label: String, value: String, secret: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = if (secret) androidx.compose.ui.text.input.KeyboardType.Password else androidx.compose.ui.text.input.KeyboardType.Text))
}

@Composable
private fun IceTestButton(draft: RtcSettings) {
    val context = LocalContext.current.applicationContext
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val services = listOfNotNull("STUN".takeIf { draft.stun.isNotBlank() && !draft.relayOnly },
        "TURN".takeIf { draft.turn.isNotBlank() }).joinToString(" / ").ifEmpty { "ICE" }
    if (running) {
        LaunchedEffect(Unit) {
            result = try { draft.testIce(context) ?: "success" } catch (e: LanSyncException) { e.code }
            running = false
        }
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    OutlinedButton({ result = null; running = !running }, Modifier.fillMaxWidth()) {
        Text(if (running) stringResource(R.string.cancel) else stringResource(R.string.mdbx_test_connection) + " · " + services)
    }
    result?.let { code ->
        val target = when (code) {
            "stun_unavailable" -> "STUN"
            "turn_unavailable" -> "TURN"
            else -> services
        }
        val message = when (code) {
            "success" -> R.string.mdbx_connection_success
            "rtc_wifi" -> R.string.legacy_ui_sync_wifi_only
            else -> R.string.mdbx_connection_failed
        }
        Text("$target · " + stringResource(message), color = if (code == "success") MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.error)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RtcOptions(initial: RtcSettings, close: () -> Unit, save: (RtcSettings) -> Unit) {
    var draft by remember { mutableStateOf(initial) }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.rtc_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                val title = stringResource(R.string.rtc_title)
                Switch(draft.enabled, { draft = draft.copy(enabled = it) },
                    Modifier.semantics { contentDescription = title })
            }
            listOf("manual", "dav", "ws").forEach { mode ->
                RtcChoice(stringResource(rtcModeLabel(mode)), mode == draft.mode) {
                    if (draft.mode != mode) {
                        draft = draft.copy(mode = mode, useBackup = false, endpoint = "", username = "", password = "")
                    }
                }
            }
            if (draft.mode == "dav") {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(R.string.webdav_reuse_backup), Modifier.weight(1f))
                    Switch(draft.useBackup, {
                        draft = draft.copy(useBackup = it, endpoint = "", username = "", password = "")
                    })
                }
                Text(stringResource(R.string.rtc_poll, draft.poll))
                Slider(value = draft.poll.toFloat(), onValueChange = { draft = draft.copy(poll = it.toInt()) },
                    valueRange = 3f..60f, steps = 56)
            }
            if (draft.mode != "manual" && !draft.useBackup) {
                RtcField(if (draft.mode == "dav") "https://" else "wss://", draft.endpoint) {
                    draft = draft.copy(endpoint = it.trim(), username = "", password = "")
                }
                if (draft.mode == "dav") RtcField(stringResource(R.string.username), draft.username) {
                    draft = draft.copy(username = it)
                }
                RtcField(if (draft.mode == "dav") stringResource(R.string.password) else stringResource(R.string.rtc_token),
                    draft.password, secret = true) { draft = draft.copy(password = it) }
            }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.legacy_ui_sync_wifi_only), Modifier.weight(1f))
                Switch(draft.wifiOnly, { draft = draft.copy(wifiOnly = it) })
            }
            RtcField("STUN", draft.stun) { draft = draft.copy(stun = it) }
            RtcField("TURN", draft.turn) { draft = draft.copy(turn = it, turnUser = "", turnPassword = "", relayOnly = false) }
            if (draft.turn.isNotBlank()) {
                RtcField("TURN · " + stringResource(R.string.username), draft.turnUser) { draft = draft.copy(turnUser = it) }
                RtcField("TURN · " + stringResource(R.string.password), draft.turnPassword, true) { draft = draft.copy(turnPassword = it) }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(R.string.rtc_relay), Modifier.weight(1f))
                    Switch(draft.relayOnly, { draft = draft.copy(relayOnly = it) })
                }
            }
            key(draft) { IceTestButton(draft) }
            Button({ save(draft.copy(stun = draft.stun.trim(), turn = draft.turn.trim())) },
                Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save))
            }
        }
    }
}
