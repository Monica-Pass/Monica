package takagi.ru.monica.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.model.PermissionSettingsTarget
import takagi.ru.monica.lansync.hasLocalNetworkAccess
import takagi.ru.monica.lansync.LocalServerRoutes
import takagi.ru.monica.lansync.isLocalHost
import takagi.ru.monica.lansync.serverHost

@Composable
internal fun localNetworkGranted(): Boolean {
    if (Build.VERSION.SDK_INT < 37) return true
    val context = LocalContext.current
    var granted by remember(context) { mutableStateOf(hasLocalNetworkAccess(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasLocalNetworkAccess(context) }
    return granted
}

@Composable
internal fun LocalServerPermission(vararg urls: String?) {
    if (localNetworkGranted()) return
    val observed by LocalServerRoutes.localHosts.collectAsState()
    if (urls.any { needsLocalPermission(serverHost(it), observed) }) LocalNetworkPermissionCard()
}

private fun needsLocalPermission(host: String?, observed: Set<String>): Boolean {
    return host != null && (isLocalHost(host) || (observed.isNotEmpty() && LocalServerRoutes.key(host) in observed))
}

/** Existing remote vaults only keep a source id. Do not retain a URL or credentials in UI state. */
@Composable
internal fun WebDavSourcePermission(sourceId: Long?, readUrl: suspend (PasswordDatabase, Long) -> String?) {
    if (sourceId == null || localNetworkGranted()) return
    val context = LocalContext.current
    val observed by LocalServerRoutes.localHosts.collectAsState()
    key(sourceId) {
        val hint by produceState<Pair<Boolean, String>?>(null) {
            val url = readUrl(PasswordDatabase.getDatabase(context.applicationContext), sourceId)
            value = serverHost(url)?.let { isLocalHost(it) to LocalServerRoutes.key(it) }
        }
        if (hint?.let { it.first || it.second in observed } == true) LocalNetworkPermissionCard()
    }
}

/** Permission results update visibility on resume. Never replay a pending login, pairing or write. */
@Composable
internal fun LocalNetworkPermissionCard() {
    if (Build.VERSION.SDK_INT < 37) return
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { denied = !it }
    Surface(Modifier.fillMaxWidth().testTag("local_network_permission"), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.pm_lan_name), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.pm_lan), style = MaterialTheme.typography.bodyMedium)
            Button({ request.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.grant_permission))
            }
            if (denied) TextButton({
                try {
                    context.startActivity(createPermissionSettingsIntent(context, PermissionSettingsTarget.APP))
                } catch (_: RuntimeException) {
                    Toast.makeText(context, R.string.cannot_open_settings, Toast.LENGTH_SHORT).show()
                }
            }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.permission_open_system_settings)) }
        }
    }
}
