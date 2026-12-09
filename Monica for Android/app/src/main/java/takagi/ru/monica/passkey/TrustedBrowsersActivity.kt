package takagi.ru.monica.passkey

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.ThemeMode
import takagi.ru.monica.ui.screens.rememberScreenStrings
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.LocaleHelper
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.StartupLanguageCache
import takagi.ru.monica.passkey.hardware.segmentedItemShape

/**
 * Manages the user-trusted extension of the delegated-origin allowlist used by the
 * physical-key path. Only installed apps can be picked; their fingerprints are read
 * from PackageManager (see [TrustedBrowsers]).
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
            MonicaTheme(darkTheme, oledPureBlackEnabled = settings.oledPureBlackEnabled,
                colorScheme = settings.colorScheme,
                customPrimaryColor = settings.customPrimaryColor,
                customSecondaryColor = settings.customSecondaryColor,
                customTertiaryColor = settings.customTertiaryColor,
                customNeutralColor = settings.customNeutralColor,
                customNeutralVariantColor = settings.customNeutralVariantColor) {
                takagi.ru.monica.utils.ScreenshotProtection(settings.screenshotProtectionEnabled)
                TrustedBrowsersScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrustedBrowsersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    var browsers by remember { mutableStateOf(emptyList<TrustedBrowsers.Item>()) }
    var others by remember { mutableStateOf(emptyList<TrustedBrowsers.Item>()) }
    val scope = rememberCoroutineScope()
    var revision by remember { mutableStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LifecycleResumeEffect(Unit) {
        revision++
        onPauseOrDispose { }
    }
    LaunchedEffect(revision) {
        val snapshot = withContext(Dispatchers.IO) { TrustedBrowsers.installedBrowsers(context) to TrustedBrowsers.orphanTrusted(context) }
        browsers = snapshot.first
        others = snapshot.second
        loaded = true
    }
    fun update(browser: TrustedBrowsers.Item, trusted: Boolean) {
        if (saving) return
        saving = true
        scope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { TrustedBrowsers.setTrusted(context, browser, trusted) }
                revision++
                if (!saved) snackbar.showSnackbar(screenStrings.get(R.string.save_failed))
            } finally { saving = false }
        }
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        snackbarHost = { SnackbarHost(snackbar) }, topBar = {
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
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(Icons.Rounded.Shield, null, Modifier.padding(12.dp).size(28.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Text(stringResource(R.string.hardware_key_trusted_browsers_summary),
                        style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.hardware_key_trusted_browsers_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            if (!loaded) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (loaded && browsers.isEmpty() && others.isEmpty()) {
                Text(
                    stringResource(R.string.hardware_key_trusted_browsers_empty),
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val all = browsers + others
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                all.forEachIndexed { index, browser ->
                    Surface(shape = segmentedItemShape(index, all.size), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        BrowserRow(browser, saving) { trusted -> update(browser, trusted) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        }
    }
}

@Composable
private fun BrowserRow(item: TrustedBrowsers.Item, saving: Boolean, onTrustedChange: (Boolean) -> Unit) {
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
                Icon(if (item.builtIn) Icons.Rounded.VerifiedUser else Icons.Rounded.Language, null,
                    Modifier.padding(10.dp).size(24.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        },
        headlineContent = { Text(item.label) },
        supportingContent = {
            Column {
                Text(details.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                if (item.signatureChanged) {
                    Text(
                        stringResource(R.string.hardware_key_trusted_browsers_signature_changed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.signatureChanged) {
                    IconButton(
                        enabled = !saving && item.browserCandidate && item.certificateSha256 != null,
                        onClick = { onTrustedChange(true) },
                        modifier = Modifier.testTag("trusted-browser-refresh-${item.packageName}"),
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            stringResource(R.string.hardware_key_trusted_browsers_refresh),
                        )
                    }
                }
                if (item.hasStoredTrust && (!item.trusted || item.builtIn)) {
                    IconButton(onClick = { onTrustedChange(false) }, enabled = !saving,
                        modifier = Modifier.testTag("trusted-browser-remove-${item.packageName}")) {
                        Icon(Icons.Default.DeleteOutline, stringResource(R.string.remove))
                    }
                }
                Switch(
                    checked = item.trusted,
                    enabled = !saving && !item.builtIn && (item.trusted || (item.browserCandidate && item.certificateSha256 != null)),
                    onCheckedChange = onTrustedChange,
                    modifier = Modifier.testTag("trusted-browser-${item.packageName}"),
                )
            }
        },
        modifier = Modifier.fillMaxWidth().testTag("trusted-browser-row-${item.packageName}"),
    )
}
