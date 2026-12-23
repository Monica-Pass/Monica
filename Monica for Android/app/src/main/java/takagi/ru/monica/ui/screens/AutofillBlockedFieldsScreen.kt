package takagi.ru.monica.ui.screens

import androidx.compose.runtime.produceState
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.TextFields
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillPreferences

private const val BLOCKED_FIELDS_SHARE_DIR = "temp_share"
private const val BLOCKED_FIELDS_SHARE_PREFIX = "monica_blocked_fields_"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AutofillBlockedFieldsScreen(
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val scope = rememberCoroutineScope()
    val preferences = remember { AutofillPreferences(context) }
    val records by preferences.blockedFieldSignatureRecords.collectAsState(initial = emptyList())
    val sortedRecords = remember(records) { records.sortedByDescending { it.blockedAt } }
    val formatter = remember {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    }
    val packages = remember(sortedRecords) { sortedRecords.mapNotNull { it.packageName }.distinct() }
    val appLabels by produceState<Map<String, String>>(emptyMap(), packages, context) {
        value = withContext(Dispatchers.IO) {
            packages.associateWith { resolveBlockedFieldAppLabel(context, it) ?: it }
        }
    }
    val groups = remember(sortedRecords) {
        sortedRecords.groupBy { record ->
            record.packageName?.let { "app:$it" } ?: record.webDomain?.let { "web:$it" } ?: "field:" + record.signatureKey
        }.entries.toList()
    }
    var showClearAllDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.autofill_blocked_fields_dialog_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.autofill_settings_back),
                        )
                    }
                },
                actions = {
                    if (sortedRecords.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        val shareIntent = createBlockedFieldsShareIntent(
                                            context = context,
                                            records = sortedRecords,
                                            appLabels = appLabels,
                                        )
                                        context.startActivity(
                                            Intent.createChooser(
                                                shareIntent,
                                                screenStrings.get(R.string.autofill_blocked_fields_share_title),
                                            ),
                                        )
                                    }.onFailure { error ->
                                        Toast.makeText(
                                            context,
                                            screenStrings.get(
                                                R.string.autofill_blocked_fields_share_failed,
                                                error.message ?: error.javaClass.simpleName,
                                            ),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.autofill_blocked_fields_share),
                            )
                        }
                        TextButton(onClick = { showClearAllDialog = true }) {
                            Text(text = stringResource(R.string.autofill_blocked_fields_clear_all))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
            )
        },
    ) { padding ->
        AutofillRuleList(
            padding, stringResource(R.string.autofill_blocked_fields_manage_desc, sortedRecords.size), groups,
            key = { it.key },
            searchText = { group -> group.value.joinToString(" ") { record ->
                listOfNotNull(record.packageName, appLabels[record.packageName], record.webDomain,
                    record.hints.joinToString(), record.signatureKey.takeLast(6)).joinToString(" ")
            } },
            emptyLabel = stringResource(R.string.autofill_blocked_fields_empty),
        ) { index, total, (owner, fields) ->
            val first = fields.first()
            var expanded by rememberSaveable(owner) { mutableStateOf(groups.size == 1) }
            RuleGroup(index, total, expanded, fields.size, { expanded = !expanded }, identity = {
                val title = appLabels[first.packageName] ?: first.packageName ?: first.webDomain ?: first.signatureKey.takeLast(6)
                RuleIdentity(title, first.packageName)
            }) {
                val duplicates = remember(fields) { fields.groupingBy { it.hints }.eachCount() }
                fields.forEach { field ->
                    key(field.signatureKey) {
                        val hints = field.hints.map { hint ->
                                when (hint) {
                                    "USERNAME" -> stringResource(R.string.username)
                                    "EMAIL_ADDRESS" -> stringResource(R.string.email)
                                    "PHONE", "PHONE_NUMBER" -> stringResource(R.string.phone)
                                    "PASSWORD" -> stringResource(R.string.password)
                                    else -> hint
                                }
                            }.joinToString().ifBlank { stringResource(R.string.autofill_blocked_fields_badge) }
                        val label = if (duplicates.getValue(field.hints) > 1) {
                            "$hints  ·  \u2066#" + field.signatureKey.takeLast(6) + "\u2069"
                        } else hints
                        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.TextFields, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 5.dp)) {
                                Text(label, style = MaterialTheme.typography.titleSmall)
                                Text(listOfNotNull(field.webDomain, formatter.format(Date(field.blockedAt))).joinToString("  ·  "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            RemoveRule { scope.launch { preferences.removeBlockedFieldSignature(field.signatureKey) } }
                        }
                    }
                }
            }
        }
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text(text = stringResource(R.string.autofill_blocked_fields_clear_all)) },
            text = { Text(text = stringResource(R.string.autofill_blocked_fields_dialog_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        scope.launch { preferences.clearBlockedFieldSignatures() }
                    },
                ) {
                    Text(text = stringResource(R.string.autofill_blocked_fields_clear_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text(text = stringResource(R.string.autofill_blacklist_dialog_done))
                }
            },
        )
    }
}

private fun resolveBlockedFieldAppLabel(
    context: android.content.Context,
    packageName: String?,
): String? {
    val normalized = packageName?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return runCatching {
        val appInfo = context.packageManager.getApplicationInfo(normalized, 0)
        context.packageManager.getApplicationLabel(appInfo).toString().trim().ifBlank { null }
    }.getOrNull()
}

private suspend fun createBlockedFieldsShareIntent(
    context: Context,
    records: List<AutofillPreferences.BlockedFieldSignatureRecord>,
    appLabels: Map<String, String?>,
): Intent = withContext(Dispatchers.IO) {
    val shareDir = File(context.cacheDir, BLOCKED_FIELDS_SHARE_DIR).apply {
        if (!exists()) {
            mkdirs()
        }
    }
    cleanupOldBlockedFieldExports(shareDir)

    val formatter = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    val fileName = "$BLOCKED_FIELDS_SHARE_PREFIX${formatter.format(Date())}.txt"
    val file = File(shareDir, fileName)
    file.writeText(buildBlockedFieldsShareText(records, appLabels))

    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )

    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.autofill_blocked_fields_share_subject))
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.autofill_blocked_fields_share_file_hint))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

private fun cleanupOldBlockedFieldExports(dir: File) {
    val exported = dir.listFiles { file ->
        file.isFile && file.name.startsWith(BLOCKED_FIELDS_SHARE_PREFIX) && file.name.endsWith(".txt")
    } ?: return
    if (exported.size <= 10) return
    exported.sortedByDescending { it.lastModified() }
        .drop(10)
        .forEach { stale ->
            runCatching { stale.delete() }
        }
}

private fun buildBlockedFieldsShareText(
    records: List<AutofillPreferences.BlockedFieldSignatureRecord>,
    appLabels: Map<String, String?>,
): String {
    val exportedAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
    val lineBreak = System.lineSeparator()
    val builder = StringBuilder()

    builder.appendLine("Monica Autofill Blocked Fields Export")
    builder.appendLine("exported_at=$exportedAt")
    builder.appendLine("record_count=${records.size}")
    builder.appendLine()

    records.forEachIndexed { index, record ->
        builder.appendLine("[record_${index + 1}]")
        builder.appendLine("signature_key=${record.signatureKey}")
        builder.appendLine("blocked_at=${record.blockedAt}")
        record.packageName?.takeIf { it.isNotBlank() }?.let { packageName ->
            builder.appendLine("package_name=$packageName")
            appLabels[packageName]
                ?.takeIf { it.isNotBlank() }
                ?.let { label ->
                    builder.appendLine("app_label=$label")
                }
        }
        record.webDomain?.takeIf { it.isNotBlank() }?.let { domain ->
            builder.appendLine("web_domain=$domain")
        }
        builder.appendLine("hints=${record.hints.joinToString(",").ifBlank { "-" }}")
        builder.append(lineBreak)
    }

    return builder.toString().trimEnd()
}
