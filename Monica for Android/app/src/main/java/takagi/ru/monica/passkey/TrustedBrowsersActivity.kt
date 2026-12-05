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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.LocaleHelper
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.StartupLanguageCache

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
        setContent {
            val settingsManager = remember { SettingsManager(this@TrustedBrowsersActivity) }
            val settings by settingsManager.settingsFlow.collectAsState(initial = AppSettings())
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
                TrustedBrowsersScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrustedBrowsersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var browsers by remember { mutableStateOf(emptyList<TrustedBrowsers.Item>()) }
    var others by remember { mutableStateOf(emptyList<TrustedBrowsers.Item>()) }
    fun reload() {
        browsers = TrustedBrowsers.installedBrowsers(context)
        others = TrustedBrowsers.orphanTrusted(context)
    }
    LaunchedEffect(Unit) { reload() }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.hardware_key_trusted_browsers)) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("trusted-browsers-back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.hardware_key_back))
                }
            },
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(R.string.hardware_key_trusted_browsers_hint),
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (browsers.isEmpty() && others.isEmpty()) {
                Text(
                    stringResource(R.string.hardware_key_trusted_browsers_empty),
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                browsers.forEach { browser ->
                    BrowserRow(browser) { trusted ->
                        TrustedBrowsers.setTrusted(context, browser.packageName, trusted)
                        reload()
                    }
                }
                others.forEach { browser ->
                    BrowserRow(browser) { trusted ->
                        TrustedBrowsers.setTrusted(context, browser.packageName, trusted)
                        reload()
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun BrowserRow(item: TrustedBrowsers.Item, onTrustedChange: (Boolean) -> Unit) {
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
        headlineContent = { Text(item.label) },
        supportingContent = {
            Column {
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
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
                        onClick = { onTrustedChange(true) },
                        modifier = Modifier.testTag("trusted-browser-refresh-${item.packageName}"),
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            stringResource(R.string.hardware_key_trusted_browsers_refresh),
                        )
                    }
                }
                Switch(
                    checked = item.trusted,
                    enabled = !item.builtIn,
                    onCheckedChange = onTrustedChange,
                    modifier = Modifier.testTag("trusted-browser-${item.packageName}"),
                )
            }
        },
        modifier = Modifier.fillMaxWidth().testTag("trusted-browser-row-${item.packageName}"),
    )
}
