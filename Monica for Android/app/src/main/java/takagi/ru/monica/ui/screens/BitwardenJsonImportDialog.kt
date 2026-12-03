package takagi.ru.monica.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import takagi.ru.monica.ui.LocalReduceAnimations
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.export.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.transfer.ExpressiveDynamicBadge
import takagi.ru.monica.transfer.TransferTonalNoticeCard
import takagi.ru.monica.transfer.rememberTransferGroupedShape

/** Preview contains titles and paths only; lock/dismiss revokes it together with the file password. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenJsonImportDialog(
    uri: Uri,
    onPreview: suspend (Uri, String?) -> Result<BitwardenJsonPreview>,
    onImport: suspend (Uri, String?) -> Result<Int>,
    onDismiss: () -> Unit,
    onImported: (Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val alive = remember { AtomicBoolean(true) }
    val requestRevision = remember { AtomicLong(0) }
    var operation by remember { mutableStateOf<Job?>(null) }
    val generation = remember { SessionManager.lockGeneration.value }
    val liveGeneration by SessionManager.lockGeneration.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<BitwardenJsonPreview?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var checkedPassword by remember { mutableStateOf<String?>(null) }
    fun current(request: Long) = alive.get() && requestRevision.get() == request &&
        SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation
    fun clear() { password = ""; passwordVisible = false; checkedPassword = null; preview = null; failure = null }
    fun cancel() {
        alive.set(false)
        requestRevision.incrementAndGet()
        operation?.cancel()
        operation = null
        busy = false
        clear()
    }
    fun dismiss() { cancel(); onDismiss() }
    fun check(secret: String?) {
        operation?.cancel()
        val request = requestRevision.incrementAndGet()
        busy = true; failure = null; preview = null
        operation = scope.launch {
            try {
                val result = onPreview(uri, secret)
                currentCoroutineContext().ensureActive()
                if (current(request)) result.onSuccess { preview = it; checkedPassword = secret }.onFailure {
                    failure = context.getString(R.string.bw_json_reason_invalid)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            finally { if (current(request)) busy = false }
        }
    }
    LaunchedEffect(uri) { check(null) }
    LaunchedEffect(unlocked, liveGeneration) { if (!unlocked || liveGeneration != generation) dismiss() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) dismiss()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); cancel() }
    }
    if (!unlocked || liveGeneration != generation) return
    val reduceAnimations = LocalReduceAnimations.current
    AlertDialog(
        onDismissRequest = { dismiss() },
        icon = {
            ExpressiveDynamicBadge(
                icon = Icons.Default.Description,
                polygon = MaterialShapes.Pentagon,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
        },
        title = { Text(stringResource(R.string.bw_json_review), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.bw_json_boundary))
                if (preview?.requiresPassword == true || checkedPassword != null || password.isNotEmpty()) {
                    TransferPasswordField(
                        value = password,
                        onValueChange = { password = it; checkedPassword = null },
                        label = stringResource(R.string.bw_json_file_password),
                        passwordVisible = passwordVisible,
                        onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                        enabled = !busy,
                        isError = failure != null,
                        groupPosition = TransferFieldGroupPosition.Single,
                        imeAction = ImeAction.Done,
                        keyboardActions = KeyboardActions(onDone = {
                            if (!busy && password.isNotEmpty()) check(password)
                        }),
                    )
                    FilledTonalButton(enabled = !busy && password.isNotEmpty(), onClick = { check(password) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.bw_json_check)) }
                }
                if (busy) {
                    if (reduceAnimations) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                }
                failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                preview?.let { result ->
                    if (!(result.requiresPassword && checkedPassword == null)) {
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
                            Text(stringResource(R.string.bw_json_counts, result.items, result.folders), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                        }
                        if (result.issues.isEmpty()) Text(stringResource(R.string.bw_json_ready))
                        else BitwardenJsonIssueList(result.issues)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.testTag("bw_json_confirm_import"),
                enabled = !busy && preview?.let { it.issues.isEmpty() && (!it.requiresPassword || checkedPassword != null) } == true,
                onClick = {
                    val secret = checkedPassword
                    val request = requestRevision.incrementAndGet()
                    busy = true
                    operation = scope.launch {
                        try {
                            val result = onImport(uri, secret)
                            currentCoroutineContext().ensureActive()
                            if (current(request)) result.onSuccess { count -> cancel(); onImported(count) }.onFailure { error ->
                                if (error is BitwardenJsonRejected) preview = BitwardenJsonPreview(0, 0, secret != null, error.issues)
                                else failure = context.getString(R.string.bw_json_reason_invalid)
                            }
                        } catch (cancelled: CancellationException) { throw cancelled }
                        finally { if (current(request)) busy = false }
                    }
                }) { Text(stringResource(R.string.import_data_title)) }
        },
        dismissButton = { TextButton(modifier = Modifier.testTag("bw_json_cancel_import"), onClick = { dismiss() }) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenJsonIssueList(issues: List<BitwardenJsonIssue>) {
    TransferTonalNoticeCard(
        text = stringResource(R.string.bw_json_blocked),
        icon = Icons.Default.WarningAmber,
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        badgeContainerColor = MaterialTheme.colorScheme.error,
        badgeContentColor = MaterialTheme.colorScheme.onError,
        iconPolygon = MaterialShapes.SoftBurst,
    )
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        itemsIndexed(issues) { index, issue ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = rememberTransferGroupedShape(index = index, count = issues.size, outerRadius = 20.dp, innerRadius = 6.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    issue.itemName?.let { Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
                    issue.itemIndex?.let { Text(stringResource(R.string.bw_json_item, it + 1), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                    Text(issue.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(when (issue.reason) {
                        BitwardenJsonIssue.Reason.INVALID -> R.string.bw_json_reason_invalid
                        BitwardenJsonIssue.Reason.UNKNOWN_FIELD -> R.string.bw_json_reason_unknown
                        BitwardenJsonIssue.Reason.UNSUPPORTED_TYPE -> R.string.bw_json_reason_type
                        BitwardenJsonIssue.Reason.UNSUPPORTED_VALUE -> R.string.bw_json_reason_value
                        BitwardenJsonIssue.Reason.RESOURCE_LIMIT -> R.string.bw_json_reason_limit
                        BitwardenJsonIssue.Reason.ORGANIZATION -> R.string.bw_json_reason_organization
                        BitwardenJsonIssue.Reason.ATTACHMENTS -> R.string.bw_json_reason_attachments
                        BitwardenJsonIssue.Reason.ARCHIVED -> R.string.bw_json_reason_archived
                        BitwardenJsonIssue.Reason.DESTINATION -> R.string.bw_json_reason_destination
                        BitwardenJsonIssue.Reason.PENDING_SYNC -> R.string.bw_json_reason_pending
                        BitwardenJsonIssue.Reason.UNAVAILABLE -> R.string.bw_json_reason_unavailable
                    }))
                }
            }
        }
    }
}
