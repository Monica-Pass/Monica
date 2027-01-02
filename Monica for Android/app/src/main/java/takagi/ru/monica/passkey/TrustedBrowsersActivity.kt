package takagi.ru.monica.passkey

import takagi.ru.monica.ui.base.enableMonicaEdgeToEdge
import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
        enableMonicaEdgeToEdge()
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
        val startedAt = revision
        if (saving) return@LaunchedEffect
        val refreshed = readSnapshot()
        if (revision == startedAt && !saving) {
            snapshot = refreshed
            loaded = true
        }
    }
    LaunchedEffect(showAppPicker, revision) {
        if (showAppPicker) {
            pickerCandidates = null
            pickerCandidates = withContext(Dispatchers.IO) {
                TrustedBrowsers.installedCustomAppCandidates(context)
            }
        }
    }

    fun save(update: () -> Boolean) {
        if (saving) return
        saving = true
        revision++ // Invalidate any refresh started before the write.
        scope.launch {
            val saved = try {
                val result = withContext(Dispatchers.IO) { update() }
                snapshot = readSnapshot()
                loaded = true
                result
            } finally {
                saving = false
            }
            if (!saved) snackbar.showSnackbar(screenStrings.get(R.string.save_failed))
        }
    }

    fun saveHardwareSwitch(browser: TrustedBrowsers.Item, trusted: Boolean) =
        save { TrustedBrowsers.setTrusted(context, browser, trusted) }

    fun saveScopes(item: TrustedBrowsers.Item, hardware: Boolean, software: Boolean) =
        save { TrustedBrowsers.setTrustScopes(context, item, hardware, software) }

    TrustPage(
        items = remember(snapshot) {
            (snapshot.browsers + snapshot.customApps + snapshot.orphans).distinctBy { it.packageName }
        },
        loaded = loaded,
        saving = saving,
        snackbar = snackbar,
        onBack = onBack,
        onRefresh = { revision++ },
        onAdd = { showAppPicker = true },
        onHardware = { item, enabled ->
            when {
                !item.customApp -> saveHardwareSwitch(item, enabled)
                enabled -> pendingConsent = PendingTrustConsent(
                    item = item,
                    initialHardware = true,
                    initialSoftware = item.softwareTrusted,
                    allowScopeChoice = false,
                )
                else -> saveScopes(item, hardware = false, software = item.softwareTrusted)
            }
        },
        onSoftware = { item, enabled ->
            if (enabled) {
                pendingConsent = PendingTrustConsent(
                    item = item,
                    initialHardware = item.trusted,
                    initialSoftware = true,
                    allowScopeChoice = false,
                )
            } else {
                saveScopes(item, hardware = item.trusted, software = false)
            }
        },
        onReview = { item ->
            if (item.customApp || item.storedSoftware) {
                pendingConsent = PendingTrustConsent(
                    item = item,
                    initialHardware = item.storedHardware,
                    initialSoftware = item.storedSoftware || !item.storedHardware,
                    allowScopeChoice = true,
                )
            } else {
                saveHardwareSwitch(item, true)
            }
        },
        onRemove = { saveScopes(it, hardware = false, software = false) },
    )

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
                                leadingContent = { AppMark(item) },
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
