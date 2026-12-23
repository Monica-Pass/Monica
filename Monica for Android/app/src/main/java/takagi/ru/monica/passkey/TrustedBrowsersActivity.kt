package takagi.ru.monica.passkey

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.ThemeMode
import takagi.ru.monica.passkey.hardware.segmentedItemShape
import takagi.ru.monica.ui.screens.rememberScreenStrings
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.LocaleHelper
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.StartupLanguageCache

/**
 * Manages the user-trusted extension of the delegated-origin allowlist used by both
 * physical-key and software passkey paths. Only installed single-signer apps can be
 * pinned; their SHA-256 fingerprints are read from PackageManager (see [TrustedBrowsers]).
 */
class TrustedBrowsersActivity : FragmentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.setLocale(newBase, StartupLanguageCache.read(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        takagi.ru.monica.utils.ScreenshotProtectionUtil.enableScreenshotProtection(this)
        setContent {
            val settingsManager = remember { SettingsManager(this@TrustedBrowsersActivity) }
            val settings by settingsManager.settingsFlow.collectAsState(initial = AppSettings(screenshotProtectionEnabled = true))
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            MonicaTheme(
                darkTheme,
                oledPureBlackEnabled = settings.oledPureBlackEnabled,
                colorScheme = settings.colorScheme,
                customPrimaryColor = settings.customPrimaryColor,
                customSecondaryColor = settings.customSecondaryColor,
                customTertiaryColor = settings.customTertiaryColor,
                customNeutralColor = settings.customNeutralColor,
                customNeutralVariantColor = settings.customNeutralVariantColor,
            ) {
                takagi.ru.monica.utils.ScreenshotProtection(settings.screenshotProtectionEnabled)
                TrustedBrowsersScreen(onBack = { finish() })
            }
        }
    }
}

private data class PendingTrustConsent(
    val item: TrustedBrowsers.Item,
    val initialHardware: Boolean,
    val initialSoftware: Boolean,
    val allowScopeChoice: Boolean,
)

private data class TrustedSnapshot(
    val browsers: List<TrustedBrowsers.Item> = emptyList(),
    val customApps: List<TrustedBrowsers.Item> = emptyList(),
    val orphans: List<TrustedBrowsers.Item> = emptyList(),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrustedBrowsersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    var snapshot by remember { mutableStateOf(TrustedSnapshot()) }
    val scope = rememberCoroutineScope()
    var revision by remember { mutableStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var pickerCandidates by remember { mutableStateOf<List<TrustedBrowsers.Item>?>(null) }
    var pendingConsent by remember { mutableStateOf<PendingTrustConsent?>(null) }
    val snackbar = remember { SnackbarHostState() }

    suspend fun readSnapshot(): TrustedSnapshot = withContext(Dispatchers.IO) {
        TrustedSnapshot(
            browsers = TrustedBrowsers.installedBrowsers(context),
            customApps = TrustedBrowsers.customTrustedApps(context),
            orphans = TrustedBrowsers.orphanTrusted(context),
        )
    }

    LifecycleResumeEffect(Unit) {
        revision++
        onPauseOrDispose { }
    }
    LaunchedEffect(revision) {
        snapshot = readSnapshot()
        loaded = true
    }
    LaunchedEffect(showAppPicker, revision) {
        if (showAppPicker) {
            pickerCandidates = null
            pickerCandidates = withContext(Dispatchers.IO) {
                TrustedBrowsers.installedCustomAppCandidates(context)
            }
        }
    }

    fun saveHardwareSwitch(browser: TrustedBrowsers.Item, trusted: Boolean) {
        if (saving) return
        saving = true
        scope.launch {
            var saved = false
            try {
                val (ok, refreshed) = withContext(Dispatchers.IO) {
                    val result = TrustedBrowsers.setTrusted(context, browser, trusted)
                    result to TrustedSnapshot(
                        browsers = TrustedBrowsers.installedBrowsers(context),
                        customApps = TrustedBrowsers.customTrustedApps(context),
                        orphans = TrustedBrowsers.orphanTrusted(context),
                    )
                }
                saved = ok
                snapshot = refreshed
                loaded = true
            } finally {
                saving = false
            }
            if (!saved) {
                scope.launch { snackbar.showSnackbar(screenStrings.get(R.string.save_failed)) }
            }
        }
    }

    fun saveScopes(item: TrustedBrowsers.Item, hardware: Boolean, software: Boolean) {
        if (saving) return
        saving = true
        scope.launch {
            var saved = false
            try {
                val (ok, refreshed) = withContext(Dispatchers.IO) {
                    val result = TrustedBrowsers.setTrustScopes(context, item, hardware = hardware, software = software)
                    result to TrustedSnapshot(
                        browsers = TrustedBrowsers.installedBrowsers(context),
                        customApps = TrustedBrowsers.customTrustedApps(context),
                        orphans = TrustedBrowsers.orphanTrusted(context),
                    )
                }
                saved = ok
                snapshot = refreshed
                loaded = true
            } finally {
                saving = false
            }
            if (!saved) {
                scope.launch { snackbar.showSnackbar(screenStrings.get(R.string.save_failed)) }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.hardware_key_trusted_browsers)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("trusted-browsers-back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.hardware_key_back))
                    }
                },
                actions = {
                    IconButton(onClick = { revision++ }, enabled = !saving) {
                        Icon(Icons.Default.Refresh, stringResource(R.string.refresh))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Icon(
                                Icons.Rounded.Shield,
                                null,
                                Modifier.padding(12.dp).size(28.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            stringResource(R.string.hardware_key_trusted_browsers_summary),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            stringResource(R.string.hardware_key_trusted_browsers_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (!loaded) LinearProgressIndicator(Modifier.fillMaxWidth())

                // Section 1: Installed browsers + browser orphans
                Text(
                    text = stringResource(R.string.trusted_browsers_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
                val browserOrphans = snapshot.orphans.filter { !it.customApp }
                val browserList = snapshot.browsers + browserOrphans
                if (loaded && browserList.isEmpty()) {
                    Text(
                        stringResource(R.string.hardware_key_trusted_browsers_empty),
                        Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    browserList.forEachIndexed { index, browser ->
                        Surface(
                            shape = segmentedItemShape(index, browserList.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            BrowserRow(
                                item = browser,
                                saving = saving,
                                onHardwareChange = { trusted -> saveHardwareSwitch(browser, trusted) },
                                onSoftwareChange = { enabled ->
                                    if (enabled) {
                                        pendingConsent = PendingTrustConsent(
                                            item = browser,
                                            initialHardware = browser.trusted,
                                            initialSoftware = true,
                                            allowScopeChoice = false,
                                        )
                                    } else {
                                        saveScopes(browser, hardware = browser.trusted, software = false)
                                    }
                                },
                                onRefreshSignature = {
                                    val wantHardware = browser.storedHardware || !browser.storedSoftware
                                    val wantSoftware = browser.storedSoftware
                                    if (wantSoftware) {
                                        pendingConsent = PendingTrustConsent(
                                            item = browser,
                                            initialHardware = wantHardware,
                                            initialSoftware = true,
                                            allowScopeChoice = true,
                                        )
                                    } else {
                                        saveHardwareSwitch(browser, true)
                                    }
                                },
                                onRemoveAll = { saveScopes(browser, hardware = false, software = false) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Section 2: Custom privileged apps (non-browsers)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.trusted_custom_apps_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.trusted_custom_apps_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    FilledTonalButton(
                        onClick = { showAppPicker = true },
                        enabled = !saving,
                        modifier = Modifier.testTag("trusted-custom-app-add"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.trusted_custom_apps_add))
                    }
                }

                val customOrphans = snapshot.orphans.filter { it.customApp }
                val customList = snapshot.customApps + customOrphans
                if (loaded && customList.isEmpty()) {
                    Text(
                        text = stringResource(R.string.trusted_custom_apps_empty),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    customList.forEachIndexed { index, app ->
                        Surface(
                            shape = segmentedItemShape(index, customList.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            CustomAppRow(
                                item = app,
                                saving = saving,
                                onToggleSoftware = { enabled ->
                                    if (enabled) {
                                        pendingConsent = PendingTrustConsent(
                                            item = app,
                                            initialHardware = app.trusted,
                                            initialSoftware = true,
                                            allowScopeChoice = false,
                                        )
                                    } else {
                                        saveScopes(app, hardware = app.trusted, software = false)
                                    }
                                },
                                onToggleHardware = { enabled ->
                                    if (enabled) {
                                        pendingConsent = PendingTrustConsent(
                                            item = app,
                                            initialHardware = true,
                                            initialSoftware = app.softwareTrusted,
                                            allowScopeChoice = false,
                                        )
                                    } else {
                                        saveScopes(app, hardware = false, software = app.softwareTrusted)
                                    }
                                },
                                onRefreshSignature = {
                                    pendingConsent = PendingTrustConsent(
                                        item = app,
                                        initialHardware = app.storedHardware,
                                        initialSoftware = app.storedSoftware || !app.storedHardware,
                                        allowScopeChoice = true,
                                    )
                                },
                                onRemoveAll = { saveScopes(app, hardware = false, software = false) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showAppPicker) {
        CustomAppPickerDialog(
            candidates = pickerCandidates,
            onDismiss = { showAppPicker = false },
            onSelect = { selected ->
                showAppPicker = false
                pendingConsent = PendingTrustConsent(
                    item = selected,
                    initialHardware = selected.storedHardware,
                    initialSoftware = if (selected.hasStoredTrust) selected.storedSoftware else true,
                    allowScopeChoice = true,
                )
            },
        )
    }

    pendingConsent?.let { consent ->
        TrustAppConsentDialog(
            consent = consent,
            saving = saving,
            onDismiss = { pendingConsent = null },
            onConfirm = { hardware, software ->
                pendingConsent = null
                saveScopes(consent.item, hardware = hardware, software = software)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrowserRow(
    item: TrustedBrowsers.Item,
    saving: Boolean,
    onHardwareChange: (Boolean) -> Unit,
    onSoftwareChange: (Boolean) -> Unit,
    onRefreshSignature: () -> Unit,
    onRemoveAll: () -> Unit,
) {
    val currentVersion = item.currentVersion
    val trustedVersion = item.trustedVersion?.takeIf { it != currentVersion }
    val details = listOfNotNull(
        item.packageName,
        if (!item.installed) stringResource(R.string.hardware_key_trusted_browsers_not_installed) else null,
        currentVersion?.let { stringResource(R.string.hardware_key_trusted_browsers_current_version, it) },
        trustedVersion?.let { stringResource(R.string.hardware_key_trusted_browsers_trusted_version, it) },
        if (item.builtIn) stringResource(R.string.hardware_key_trusted_browsers_builtin) else null,
    )
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Icon(
                    if (item.builtIn) Icons.Rounded.VerifiedUser else Icons.Rounded.Language,
                    null,
                    Modifier.padding(10.dp).size(24.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        },
        headlineContent = { Text(item.label) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(details.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                if (item.signatureChanged) {
                    Text(
                        stringResource(R.string.hardware_key_trusted_browsers_signature_changed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (!item.builtIn && item.installed && item.browserCandidate && item.certificateSha256 != null && !item.signatureChanged) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = item.softwareTrusted,
                            enabled = !saving,
                            onClick = { onSoftwareChange(!item.softwareTrusted) },
                            label = { Text(stringResource(R.string.trusted_browsers_software_toggle)) },
                            leadingIcon = if (item.softwareTrusted) {
                                { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("trusted-browser-software-${item.packageName}"),
                        )
                    }
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.signatureChanged) {
                    IconButton(
                        enabled = !saving && item.browserCandidate && item.certificateSha256 != null,
                        onClick = onRefreshSignature,
                        modifier = Modifier.testTag("trusted-browser-refresh-${item.packageName}"),
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            stringResource(R.string.hardware_key_trusted_browsers_refresh),
                        )
                    }
                }
                if (item.hasStoredTrust && (!item.trusted || item.builtIn)) {
                    IconButton(
                        onClick = onRemoveAll,
                        enabled = !saving,
                        modifier = Modifier.testTag("trusted-browser-remove-${item.packageName}"),
                    ) {
                        Icon(Icons.Default.DeleteOutline, stringResource(R.string.remove))
                    }
                }
                val hardwareScopeLabel = stringResource(R.string.hardware_key_title)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = hardwareScopeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Switch(
                        checked = item.trusted,
                        enabled = !saving && !item.builtIn && (item.trusted || (item.browserCandidate && item.certificateSha256 != null)),
                        onCheckedChange = onHardwareChange,
                        modifier = Modifier
                            .semantics { contentDescription = hardwareScopeLabel }
                            .testTag("trusted-browser-${item.packageName}"),
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth().testTag("trusted-browser-row-${item.packageName}"),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomAppRow(
    item: TrustedBrowsers.Item,
    saving: Boolean,
    onToggleSoftware: (Boolean) -> Unit,
    onToggleHardware: (Boolean) -> Unit,
    onRefreshSignature: () -> Unit,
    onRemoveAll: () -> Unit,
) {
    val currentVersion = item.currentVersion
    val trustedVersion = item.trustedVersion?.takeIf { it != currentVersion }
    val details = listOfNotNull(
        item.packageName,
        if (!item.installed) stringResource(R.string.hardware_key_trusted_browsers_not_installed) else null,
        currentVersion?.let { stringResource(R.string.hardware_key_trusted_browsers_current_version, it) },
        trustedVersion?.let { stringResource(R.string.hardware_key_trusted_browsers_trusted_version, it) },
        item.certificateSha256?.let {
            stringResource(R.string.trusted_apps_fingerprint_label, abbreviateFingerprint(it))
        },
        if (item.builtIn) stringResource(R.string.hardware_key_trusted_browsers_builtin) else null,
    )
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Icon(
                    if (item.builtIn) Icons.Rounded.VerifiedUser else Icons.Rounded.Apps,
                    null,
                    Modifier.padding(10.dp).size(24.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        },
        headlineContent = { Text(item.label) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(details.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                if (item.signatureChanged) {
                    Text(
                        stringResource(R.string.hardware_key_trusted_browsers_signature_changed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (item.installed && item.certificateSha256 != null && !item.signatureChanged && !item.builtIn) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = item.softwareTrusted,
                            enabled = !saving,
                            onClick = { onToggleSoftware(!item.softwareTrusted) },
                            label = { Text(stringResource(R.string.trusted_browsers_software_toggle)) },
                            leadingIcon = if (item.softwareTrusted) {
                                { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("trusted-custom-app-software-${item.packageName}"),
                        )
                        FilterChip(
                            selected = item.trusted,
                            enabled = !saving,
                            onClick = { onToggleHardware(!item.trusted) },
                            label = { Text(stringResource(R.string.hardware_key_title)) },
                            leadingIcon = if (item.trusted) {
                                { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("trusted-custom-app-hardware-${item.packageName}"),
                        )
                    }
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.signatureChanged && item.installed && item.certificateSha256 != null) {
                    IconButton(
                        enabled = !saving,
                        onClick = onRefreshSignature,
                        modifier = Modifier.testTag("trusted-custom-app-refresh-${item.packageName}"),
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            stringResource(R.string.hardware_key_trusted_browsers_refresh),
                        )
                    }
                }
                IconButton(
                    onClick = onRemoveAll,
                    enabled = !saving,
                    modifier = Modifier.testTag("trusted-custom-app-remove-${item.packageName}"),
                ) {
                    Icon(Icons.Default.DeleteOutline, stringResource(R.string.remove))
                }
            }
        },
        modifier = Modifier.fillMaxWidth().testTag("trusted-custom-app-row-${item.packageName}"),
    )
}

@Composable
private fun CustomAppPickerDialog(
    candidates: List<TrustedBrowsers.Item>?,
    onDismiss: () -> Unit,
    onSelect: (TrustedBrowsers.Item) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(candidates, query) {
        val q = query.trim().lowercase()
        candidates.orEmpty().filter { item ->
            q.isEmpty() || item.label.lowercase().contains(q) || item.packageName.lowercase().contains(q)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trusted_custom_apps_picker_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.trusted_custom_apps_search_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    candidates == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    filtered.isEmpty() -> Text(
                        text = stringResource(R.string.trusted_custom_apps_picker_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                    ) {
                        items(filtered, key = { it.packageName }) { item ->
                            val selectable = item.installed && item.certificateSha256 != null && !item.builtIn
                            ListItem(
                                headlineContent = { Text(item.label) },
                                supportingContent = {
                                    val subLines = listOfNotNull(
                                        item.packageName,
                                        item.currentVersion?.let {
                                            stringResource(R.string.hardware_key_trusted_browsers_current_version, it)
                                        },
                                        item.certificateSha256?.let {
                                            stringResource(R.string.trusted_apps_fingerprint_label, abbreviateFingerprint(it))
                                        } ?: stringResource(R.string.trusted_custom_apps_multi_signer),
                                    )
                                    Text(
                                        text = subLines.joinToString("\n"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.certificateSha256 == null) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = selectable) { onSelect(item) }
                                    .testTag("trusted-custom-app-pick-${item.packageName}"),
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun TrustAppConsentDialog(
    consent: PendingTrustConsent,
    saving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (hardware: Boolean, software: Boolean) -> Unit,
) {
    var hardwareChecked by remember(consent) { mutableStateOf(consent.initialHardware) }
    var softwareChecked by remember(consent) { mutableStateOf(consent.initialSoftware) }
    val canConfirm = !saving && (hardwareChecked || softwareChecked) && consent.item.certificateSha256 != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trusted_apps_confirm_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = consent.item.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = listOfNotNull(
                        consent.item.packageName,
                        consent.item.currentVersion?.let {
                            stringResource(R.string.hardware_key_trusted_browsers_current_version, it)
                        },
                    ).joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                consent.item.certificateSha256?.let { fp ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.trusted_apps_fingerprint_label, fp),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.trusted_apps_confirm_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (consent.allowScopeChoice) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { softwareChecked = !softwareChecked },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = softwareChecked,
                                onCheckedChange = { softwareChecked = it },
                                modifier = Modifier.testTag("trusted-consent-software"),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.trusted_apps_scope_software),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { hardwareChecked = !hardwareChecked },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = hardwareChecked,
                                onCheckedChange = { hardwareChecked = it },
                                modifier = Modifier.testTag("trusted-consent-hardware"),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.trusted_apps_scope_hardware),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                } else {
                    val fixedScopes = listOfNotNull(
                        if (softwareChecked) stringResource(R.string.trusted_apps_scope_software) else null,
                        if (hardwareChecked) stringResource(R.string.trusted_apps_scope_hardware) else null,
                    )
                    if (fixedScopes.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth().testTag("trusted-consent-fixed-scope"),
                        ) {
                            Text(
                                text = fixedScopes.joinToString("\n"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = { onConfirm(hardwareChecked, softwareChecked) },
                modifier = Modifier.testTag("trusted-consent-confirm"),
            ) {
                Text(stringResource(R.string.trusted_apps_confirm_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

private fun abbreviateFingerprint(sha256: String): String {
    val parts = sha256.split(":")
    if (parts.size <= 8) return sha256
    return "${parts.take(4).joinToString(":")}…${parts.takeLast(4).joinToString(":")}"
}
