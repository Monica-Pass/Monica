package takagi.ru.monica.ui.screens

import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.lansync.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.*
import takagi.ru.monica.ui.haptic.hapticClick

@Composable
internal fun RtcOptionsScreen(back: () -> Unit) {
    val context = LocalContext.current
    val coordinator = remember(context) { DeviceSyncCoordinator.get(context) }
    val state by coordinator.state.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    LaunchedEffect(coordinator) { coordinator.start() }
    if (!unlocked || !state.appVisible) return
    val initial = state.rtcSettings ?: return
    RtcOptions(initial, back) { draft -> coordinator.configureRtc(draft).await() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RtcOptions(initial: RtcSettings, back: () -> Unit, save: suspend (RtcSettings) -> Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(initial.copy(enabled = true)) }
    val connections = if (draft.mode == "dav") rememberRtcDavChoices() else null
    val missing = draft.selectedDav.isNotEmpty() && connections?.none { it.key == draft.selectedDav } != false
    var advanced by remember { mutableStateOf(false) }
    var pasteMessage by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    fun update(value: RtcSettings) {
        draft = value
        pasteMessage = 0
        saveError = false
    }
    fun paste() {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val text = runCatching { clipboard?.primaryClip?.getItemAt(0)?.text }.getOrNull()
        saveError = false
        val imported = text?.let { parseRtcDeployment(it.toString(), draft) }
        if (imported == null) {
            pasteMessage = R.string.rtc_invalid_config
        } else {
            update(imported)
            advanced = imported.stun.isNotEmpty() || imported.turn.isNotEmpty()
            pasteMessage = R.string.rtc_imported
        }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.rtc_method)) }, navigationIcon = {
            IconButton(back, enabled = !saving) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.go_back)) }
        })
    }, bottomBar = {
        Surface(tonalElevation = 2.dp) {
            Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                if (saveError) Text(stringResource(R.string.rtc_error), Modifier.padding(bottom = 8.dp),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                val saveLabel = stringResource(if (initial.enabled) R.string.save else R.string.rtc_enable_save)
                key(draft) {
                    RtcActions(draft, saveLabel, saving, canSave = !draft.enabled || !missing) {
                        saving = true
                        saveError = false
                        val submitted = draft.copy(stun = draft.stun.trim(), turn = draft.turn.trim())
                        scope.launch(Dispatchers.Main.immediate) {
                            if (save(submitted)) back() else {
                                saving = false
                                saveError = true
                            }
                        }
                    }
                }
            }
        }
    }) { padding ->
        if (saving) {
            LinearProgressIndicator(Modifier.padding(padding).fillMaxWidth())
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (initial.enabled) SettingsPanelGroup("") {
                SettingsContentRow(Icons.Default.Public, stringResource(R.string.rtc_title), "",
                    checked = draft.enabled, onCheckedChange = { update(draft.copy(enabled = it)) })
            }
            SettingsPanelGroup("") {
                for (mode in listOf("manual", "dav", "ws")) {
                    val icon = when (mode) {
                        "manual" -> Icons.Default.QrCode2
                        "dav" -> Icons.Default.Cloud
                        else -> Icons.Default.Dns
                    }
                    RtcChoice(icon, stringResource(rtcModeLabel(mode)), draft.mode == mode) {
                        if (mode != draft.mode) update(draft.copy(mode = mode, useBackup = false, davSource = "",
                            endpoint = "", username = "", password = ""))
                    }
                }
            }
            Column(Modifier.fillMaxWidth().animateMonicaContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(hapticClick { paste() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Default.ContentPaste, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.rtc_paste_config))
                }
                if (pasteMessage != 0) Text(stringResource(pasteMessage), Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodyMedium, color = if (pasteMessage == R.string.rtc_imported)
                        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                if (draft.mode == "dav") SettingsPanelGroup("") {
                    RtcDavSelector(draft.selectedDav, connections) { update(draft.selectDav(it)) }
                    Column(Modifier.settingsPanelSurface().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.rtc_poll, draft.poll), style = MaterialTheme.typography.titleSmall)
                        MonicaSlider(value = draft.poll.toFloat(), onValueChange = { update(draft.copy(poll = it.roundToInt())) },
                            modifier = Modifier.fillMaxWidth(), valueRange = 3f..60f, steps = 56)
                    }
                }
                if (draft.mode != "manual" && draft.selectedDav.isEmpty()) {
                    SettingsPanelGroup("") {
                        RtcField(stringResource(R.string.webdav_server_url), draft.endpoint,
                            placeholder = if (draft.mode == "dav") "https://" else "wss://") {
                            update(draft.copy(endpoint = it.trim(), username = "", password = ""))
                        }
                        if (draft.mode == "dav") RtcField(stringResource(R.string.username), draft.username) {
                            update(draft.copy(username = it))
                        }
                        RtcField(stringResource(if (draft.mode == "dav") R.string.password else R.string.rtc_token),
                            draft.password, secret = true) { update(draft.copy(password = it)) }
                    }
                }
            }
            SettingsPanelGroup("") {
                SettingsContentRow(Icons.Default.Wifi, stringResource(R.string.legacy_ui_sync_wifi_only), "",
                    checked = draft.wifiOnly, onCheckedChange = { update(draft.copy(wifiOnly = it)) })
                SettingsContentRow(Icons.Default.Tune, stringResource(R.string.advanced_options), "STUN / TURN",
                    onClick = hapticClick { advanced = !advanced }, trailing = { MonicaExpansionChevron(advanced, null) })
                MonicaExpandableContent(advanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        RtcField("STUN", draft.stun) { update(draft.copy(stun = it)) }
                        RtcField("TURN", draft.turn) {
                            update(draft.copy(turn = it, turnUser = "", turnPassword = "", relayOnly = false))
                        }
                        if (draft.turn.isNotBlank()) {
                            RtcField("TURN · " + stringResource(R.string.username), draft.turnUser) { update(draft.copy(turnUser = it)) }
                            RtcField("TURN · " + stringResource(R.string.password), draft.turnPassword, true) { update(draft.copy(turnPassword = it)) }
                            SettingsContentRow(Icons.Default.Route, stringResource(R.string.rtc_relay), "",
                                checked = draft.relayOnly, onCheckedChange = { update(draft.copy(relayOnly = it)) })
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
internal fun rememberRtcDavChoices(): List<RtcDavChoice>? {
    val context = LocalContext.current.applicationContext
    val generation by SessionManager.lockGeneration.collectAsState()
    return key(generation) {
        val choices by produceState<List<RtcDavChoice>?>(null) {
            val loaded = withContext(Dispatchers.IO) { RtcWebDav.choices(context) }
            SessionManager.publishAtGeneration(generation) { value = loaded }
        }
        choices
    }
}

@Composable
private fun RtcDavSelector(selected: String, choices: List<RtcDavChoice>?, select: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    val title = stringResource(R.string.rtc_dav_connection)
    val manual = stringResource(R.string.steam_market_price_mode_manual)
    val backup = stringResource(R.string.preview_full)
    fun label(choice: RtcDavChoice) = (choice.label.ifEmpty { backup }) + " · " + choice.host
    val current = when {
        selected.isEmpty() -> manual
        choices == null -> stringResource(R.string.loading)
        else -> choices.find { it.key == selected }?.let(::label) ?: stringResource(R.string.keepass_webdav_not_configured)
    }
    SettingsContentRow(Icons.Default.Cloud, title, current, onClick = hapticClick { show = true },
        trailing = { Icon(Icons.Default.ArrowDropDown, null) })
    if (show) AlertDialog(onDismissRequest = { show = false }, title = { Text(title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (choices == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (choices.isEmpty()) Text(stringResource(R.string.keepass_webdav_not_configured))
            choices.orEmpty().forEach { item ->
                RtcChoice(if (item.key == RtcWebDav.BACKUP) Icons.Default.Backup else Icons.Default.Cloud,
                    label(item), item.key == selected) {
                    if (item.key != selected) select(item.key)
                    show = false
                }
            }
            RtcChoice(Icons.Default.Edit, manual, selected.isEmpty()) {
                if (selected.isNotEmpty()) select("")
                show = false
            }
        }
    }, confirmButton = { TextButton(onClick = { show = false }) { Text(stringResource(R.string.cancel)) } })
}

@Composable
private fun RtcActions(draft: RtcSettings, saveLabel: String, saving: Boolean, canSave: Boolean, onSave: () -> Unit) {
    val context = LocalContext.current.applicationContext
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val services = listOfNotNull("STUN".takeIf { draft.stun.isNotBlank() && !draft.relayOnly },
        "TURN".takeIf { draft.turn.isNotBlank() }).joinToString(" / ").ifEmpty { "ICE" }
    if (running && !saving) {
        LaunchedEffect(Unit) {
            result = try { draft.testIce(context) ?: "success" } catch (e: LanSyncException) { e.code }
            running = false
        }
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 8.dp))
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
        Text("$target · " + stringResource(message), Modifier.padding(bottom = 8.dp), color = if (code == "success") MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.error)
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val button = Modifier.weight(1f).heightIn(min = 52.dp).fillMaxHeight()
        val padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        FilledTonalButton(onClick = hapticClick { result = null; running = !running }, modifier = button,
            enabled = !saving, contentPadding = padding) {
            Text(if (running) stringResource(R.string.cancel) else stringResource(R.string.mdbx_test_connection) + " · ICE")
        }
        Button(onClick = hapticClick(onSave), modifier = button, enabled = !saving && canSave, contentPadding = padding) {
            Icon(Icons.Default.Check, null, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(saveLabel)
        }
    }
}
