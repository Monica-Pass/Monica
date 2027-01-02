package takagi.ru.monica.ui.securitycenter

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.passkey.PasskeyPortability
import takagi.ru.monica.security.SessionManager

internal fun SecurityAnalysisScopeOption.includesKey(row: PasskeyEntry): Boolean = when (type) {
    SecurityAnalysisScopeType.ALL -> true
    SecurityAnalysisScopeType.LOCAL -> row.keepassDatabaseId == null && row.bitwardenVaultId == null && row.mdbxDatabaseId == null
    SecurityAnalysisScopeType.KEEPASS -> sourceId != null && row.keepassDatabaseId == sourceId
    SecurityAnalysisScopeType.BITWARDEN -> sourceId != null && row.bitwardenVaultId == sourceId
}

internal data class KeyInventory(val algorithms: Map<String, Int>, val prf: Int, val restricted: Int,
    val unknown: Int, val sources: Map<String, Pair<Int, Int>>)

internal suspend fun keyInventory(rows: List<PasskeyEntry>, inspect: (PasskeyEntry) -> PasskeyPortability): KeyInventory {
    var prf = 0
    var restricted = 0
    var unknown = 0
    val sources = linkedMapOf<String, Pair<Int, Int>>()
    for (row in rows) {
        currentCoroutineContext().ensureActive()
        val status = inspect(row)
        if (status is PasskeyPortability.WithPrf) prf++
        val signing = (status as? PasskeyPortability.WithPrf)?.signingKeyStatus ?: status
        val unverified = signing == PasskeyPortability.UNKNOWN || signing == PasskeyPortability.KEY_UNAVAILABLE
        if (unverified) unknown++ else if (status != PasskeyPortability.PORTABLE) restricted++
        val source = when {
            row.bitwardenVaultId != null -> "Bitwarden"
            row.keepassDatabaseId != null -> "KDBX"
            row.mdbxDatabaseId != null -> "MDBX"
            else -> "Monica"
        }
        val (limited, total) = sources[source] ?: (0 to 0)
        sources[source] = (limited + if (status == PasskeyPortability.PORTABLE) 0 else 1) to total + 1
    }
    return KeyInventory(rows.groupingBy { row -> row.getAlgorithmName().takeUnless { it.startsWith("Unknown") }
        ?: "COSE " + row.publicKeyAlgorithm }.eachCount(), prf, restricted, unknown, sources)
}

@Composable
internal fun PasskeyOverviewCard(scope: SecurityAnalysisScopeOption) {
    val context = LocalContext.current.applicationContext
    val generation by SessionManager.lockGeneration.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateFlow.collectAsState()
    if (!unlocked || !phase.isAtLeast(Lifecycle.State.STARTED)) return
    var open by remember(scope.key, generation) { mutableStateOf(false) }
    Surface(onClick = { open = !open }, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag("center_passkeys")) {
        Column(Modifier.animateContentSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.VpnKey, null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.key_inventory), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    stringResource(if (open) R.string.collapse else R.string.details))
            }
            if (open) key(scope.key, generation) {
                var result by remember { mutableStateOf<KeyInventory?>(null) }
                var failed by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    try {
                        PasswordDatabase.getDatabase(context).passkeyDao().getAllPasskeys().collectLatest { rows ->
                            result = null
                            val counts = withContext(Dispatchers.IO) {
                                keyInventory(rows.filter(scope::includesKey)) {
                                    ensureActive()
                                    check(SessionManager.isUnlocked.value && generation == SessionManager.lockGeneration.value)
                                    PasskeyPortability.inspect(context, it)
                                }
                            }
                            if (generation == SessionManager.lockGeneration.value && SessionManager.isUnlocked.value) result = counts
                        }
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { failed = true; result = null }
                }
                val counts = result
                if (counts == null) Text(stringResource(if (failed) R.string.passkey_portability_unknown else R.string.loading))
                else {
                    @Composable fun line(label: String, value: String) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(label, Modifier.weight(1f)); Text(value, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    line(stringResource(R.string.backup_content_passkeys), counts.algorithms.values.sum().toString())
                    counts.algorithms.forEach { (label, count) -> line(label, count.toString()) }
                    HorizontalDivider()
                    line("PRF", counts.prf.toString())
                    line(stringResource(R.string.passkey_portability_restricted), counts.restricted.toString())
                    line(stringResource(R.string.passkey_portability_unknown), counts.unknown.toString())
                    Text(stringResource(R.string.key_inventory_sources), style = MaterialTheme.typography.labelLarge)
                    counts.sources.forEach { (label, pair) -> line(label, pair.first.toString() + " / " + pair.second) }
                    Text(stringResource(R.string.key_inventory_help), style = MaterialTheme.typography.bodySmall)
                    if (counts.prf > 0) Text(stringResource(R.string.passkey_prf_portability_hint), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
