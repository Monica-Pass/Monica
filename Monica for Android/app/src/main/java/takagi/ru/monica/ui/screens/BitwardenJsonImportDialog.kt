package takagi.ru.monica.ui.screens

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.export.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.transfer.ExpressiveDynamicBadge
import takagi.ru.monica.transfer.TransferTonalNoticeCard
import takagi.ru.monica.transfer.rememberTransferGroupedShape
import takagi.ru.monica.ui.LocalReduceAnimations

/** Preview contains titles and paths only; lock/dismiss revokes it together with the file password. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenJsonImportDialog(
    uri: Uri,
    onPreview: suspend (Uri, String?) -> Result<BitwardenJsonPreview>,
    onImport: suspend (Uri, String?, BitwardenJsonPreview) -> Result<Int>,
    onDismiss: () -> Unit,
    onImported: (Int) -> Unit,
) {
    val screenStrings = rememberScreenStrings()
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
    var encryptedFile by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<BitwardenJsonPreview?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var rejectedIssues by remember { mutableStateOf<List<BitwardenJsonIssue>>(emptyList()) }
    var partialConsent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var checkedPassword by remember { mutableStateOf<String?>(null) }

    fun current(request: Long) = alive.get() && requestRevision.get() == request &&
        SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation

    fun clear() {
        password = ""
        passwordVisible = false
        encryptedFile = false
        checkedPassword = null
        preview = null
        failure = null
        rejectedIssues = emptyList()
        partialConsent = false
    }

    fun cancel() {
        alive.set(false)
        requestRevision.incrementAndGet()
        operation?.cancel()
        operation = null
        busy = false
        clear()
    }

    fun dismiss() {
        cancel()
        onDismiss()
    }

    fun check(secret: String?) {
        operation?.cancel()
        val request = requestRevision.incrementAndGet()
        busy = true
        failure = null
        rejectedIssues = emptyList()
        preview = null
        partialConsent = false
        checkedPassword = null
        operation = scope.launch {
            try {
                val result = onPreview(uri, secret)
                currentCoroutineContext().ensureActive()
                if (current(request)) {
                    result.onSuccess { next ->
                        preview = next
                        if (next.requiresPassword) encryptedFile = true
                        checkedPassword = secret
                        partialConsent = false
                    }.onFailure { error ->
                        partialConsent = false
                        checkedPassword = null
                        if (error is BitwardenJsonRejected && error.issues.isNotEmpty()) {
                            rejectedIssues = error.issues
                            failure = null
                        } else {
                            rejectedIssues = emptyList()
                            failure = screenStrings.get(R.string.bw_json_reason_invalid)
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                if (current(request)) busy = false
            }
        }
    }

    LaunchedEffect(uri) {
        clear()
        check(null)
    }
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
    val showPasswordSection = encryptedFile || preview?.requiresPassword == true || checkedPassword != null || password.isNotEmpty()
    val awaitingPassword = preview?.let { it.requiresPassword && checkedPassword == null } == true
    val activePreview = preview?.takeUnless { it.requiresPassword && checkedPassword == null }
    val hasSkippedOrIssues = activePreview != null && (activePreview.skippedItems > 0 || activePreview.issues.isNotEmpty())
    val effectiveCanImport = activePreview != null &&
        activePreview.canImport &&
        (activePreview.importableItems > 0 || !hasSkippedOrIssues)
    val isPartialImport = effectiveCanImport && hasSkippedOrIssues
    val isBlockedOrError = failure != null || rejectedIssues.isNotEmpty() || (activePreview != null && !effectiveCanImport)
    val canOfferConfirm = effectiveCanImport && failure == null && rejectedIssues.isEmpty()
    val confirmEnabled = !busy && canOfferConfirm && (!isPartialImport || partialConsent)

    val badgeIcon = when {
        awaitingPassword -> Icons.Default.Lock
        isBlockedOrError -> Icons.Default.WarningAmber
        isPartialImport -> Icons.Default.WarningAmber
        effectiveCanImport -> Icons.Default.CheckCircle
        else -> Icons.Default.Description
    }
    val badgePolygon = when {
        awaitingPassword -> MaterialShapes.Pentagon
        isBlockedOrError -> MaterialShapes.SoftBurst
        isPartialImport -> MaterialShapes.Cookie6Sided
        effectiveCanImport -> MaterialShapes.Cookie7Sided
        else -> MaterialShapes.Pentagon
    }
    val badgeContainerColor = when {
        awaitingPassword -> MaterialTheme.colorScheme.secondaryContainer
        isBlockedOrError -> MaterialTheme.colorScheme.errorContainer
        isPartialImport -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val badgeContentColor = when {
        awaitingPassword -> MaterialTheme.colorScheme.onSecondaryContainer
        isBlockedOrError -> MaterialTheme.colorScheme.onErrorContainer
        isPartialImport -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    AlertDialog(
        onDismissRequest = { dismiss() },
        icon = if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 400) null else {
            @Composable {
            ExpressiveDynamicBadge(
                icon = badgeIcon,
                polygon = badgePolygon,
                containerColor = badgeContainerColor,
                contentColor = badgeContentColor,
                size = 48.dp,
                iconSize = 24.dp,
            )
            }
        },
        title = { Text(stringResource(R.string.bw_json_review), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.bw_json_import_boundary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (showPasswordSection) {
                    if (awaitingPassword && failure == null && rejectedIssues.isEmpty()) {
                        TransferTonalNoticeCard(
                            text = stringResource(R.string.bw_json_password_required_hint),
                            icon = Icons.Default.Lock,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            badgeContainerColor = MaterialTheme.colorScheme.secondary,
                            badgeContentColor = MaterialTheme.colorScheme.onSecondary,
                            iconPolygon = MaterialShapes.Pentagon,
                        )
                    }
                    TransferPasswordField(
                        value = password,
                        onValueChange = { next ->
                            password = next
                            checkedPassword = null
                            preview = null
                            failure = null
                            rejectedIssues = emptyList()
                            partialConsent = false
                        },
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
                    FilledTonalButton(
                        enabled = !busy && password.isNotEmpty(),
                        onClick = { check(password) },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bw_json_check_file"),
                    ) {
                        Text(stringResource(R.string.bw_json_check))
                    }
                }

                if (busy) {
                    if (reduceAnimations) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                }

                failure?.let { message ->
                    TransferTonalNoticeCard(
                        text = message,
                        icon = Icons.Default.ErrorOutline,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        badgeContainerColor = MaterialTheme.colorScheme.error,
                        badgeContentColor = MaterialTheme.colorScheme.onError,
                        iconPolygon = MaterialShapes.SoftBurst,
                    )
                    if (!showPasswordSection) {
                        RecheckFileButton(enabled = !busy, onClick = { check(null) })
                    }
                }

                if (rejectedIssues.isNotEmpty()) {
                    BitwardenJsonIssueList(rejectedIssues)
                    if (!showPasswordSection) {
                        RecheckFileButton(enabled = !busy, onClick = { check(null) })
                    }
                }

                activePreview?.let { result ->
                    when {
                        effectiveCanImport && !isPartialImport -> {
                            BitwardenJsonCountsPill(items = result.items, folders = result.folders)
                            TransferTonalNoticeCard(
                                text = stringResource(R.string.bw_json_ready),
                                icon = Icons.Default.CheckCircle,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                badgeContainerColor = MaterialTheme.colorScheme.primary,
                                badgeContentColor = MaterialTheme.colorScheme.onPrimary,
                                iconPolygon = MaterialShapes.Cookie7Sided,
                            )
                        }

                        effectiveCanImport && isPartialImport -> {
                            BitwardenJsonPreviewMetrics(
                                preview = result,
                                isBlocked = false,
                            )
                            TransferTonalNoticeCard(
                                text = stringResource(
                                    R.string.bw_json_partial_notice,
                                    result.importableItems,
                                    result.skippedItems,
                                ),
                                icon = Icons.Default.WarningAmber,
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                badgeContainerColor = MaterialTheme.colorScheme.tertiary,
                                badgeContentColor = MaterialTheme.colorScheme.onTertiary,
                                iconPolygon = MaterialShapes.Cookie6Sided,
                            )
                            if (result.issues.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.bw_json_skipped_reasons_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                BitwardenJsonIssueCards(
                                    issues = result.issues,
                                    maxHeight = 220.dp,
                                )
                            }
                            PartialImportConsentCard(
                                checked = partialConsent,
                                enabled = !busy,
                                importableItems = result.importableItems,
                                skippedItems = result.skippedItems,
                                reduceAnimations = reduceAnimations,
                                onCheckedChange = { partialConsent = it },
                            )
                        }

                        else -> {
                            if (result.items > 0 || result.skippedItems > 0) {
                                BitwardenJsonPreviewMetrics(
                                    preview = result,
                                    isBlocked = true,
                                )
                            } else if (result.folders > 0) {
                                BitwardenJsonCountsPill(items = result.items, folders = result.folders)
                            }
                            TransferTonalNoticeCard(
                                text = stringResource(
                                    if (result.items > 0 && result.importableItems == 0) {
                                        R.string.bw_json_all_invalid
                                    } else {
                                        R.string.bw_json_blocked
                                    },
                                ),
                                icon = Icons.Default.WarningAmber,
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                badgeContainerColor = MaterialTheme.colorScheme.error,
                                badgeContentColor = MaterialTheme.colorScheme.onError,
                                iconPolygon = MaterialShapes.SoftBurst,
                            )
                            if (result.issues.isNotEmpty()) {
                                BitwardenJsonIssueCards(
                                    issues = result.issues,
                                    maxHeight = 240.dp,
                                )
                            }
                            if (!showPasswordSection) {
                                RecheckFileButton(enabled = !busy, onClick = { check(null) })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (canOfferConfirm && activePreview != null) {
                Button(
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("bw_json_confirm_import"),
                    enabled = confirmEnabled,
                    onClick = {
                        if (busy) return@Button
                        val confirmedPreview = activePreview
                        val secret = checkedPassword
                        if (confirmedPreview.requiresPassword && secret == null) return@Button
                        if (isPartialImport && !partialConsent) return@Button
                        val request = requestRevision.incrementAndGet()
                        busy = true
                        operation = scope.launch {
                            try {
                                val result = onImport(uri, secret, confirmedPreview)
                                currentCoroutineContext().ensureActive()
                                if (current(request)) {
                                    result.onSuccess { count ->
                                        cancel()
                                        onImported(count)
                                    }.onFailure { error ->
                                        partialConsent = false
                                        preview = null
                                        checkedPassword = null
                                        if (error is BitwardenJsonRejected && error.issues.isNotEmpty()) {
                                            rejectedIssues = error.issues
                                            failure = null
                                        } else {
                                            rejectedIssues = emptyList()
                                            failure = screenStrings.get(R.string.bw_json_reason_invalid)
                                        }
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } finally {
                                if (current(request)) busy = false
                            }
                        }
                    },
                ) {
                    Text(
                        if (isPartialImport) {
                            stringResource(R.string.bw_json_confirm_partial, activePreview.importableItems)
                        } else {
                            stringResource(R.string.import_data_title)
                        },
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                modifier = Modifier.testTag("bw_json_cancel_import"),
                onClick = { dismiss() },
            ) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RecheckFileButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        enabled = enabled,
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bw_json_recheck_file"),
    ) {
        Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.bw_json_recheck))
    }
}

@Composable
private fun BitwardenJsonCountsPill(
    items: Int,
    folders: Int,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = stringResource(R.string.bw_json_counts, items, folders),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun BitwardenJsonPreviewMetrics(
    preview: BitwardenJsonPreview,
    isBlocked: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val importContainer = if (preview.importableItems > 0 && !isBlocked) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
            val importContent = if (preview.importableItems > 0 && !isBlocked) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {}
                    .testTag("bw_json_importable_count"),
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    bottomStart = 20.dp,
                    topEnd = 6.dp,
                    bottomEnd = 6.dp,
                ),
                color = importContainer,
                contentColor = importContent,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = preview.importableItems.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = stringResource(R.string.bw_json_metric_will_import),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            val skippedContainer = if (isBlocked) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.tertiaryContainer
            }
            val skippedContent = if (isBlocked) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onTertiaryContainer
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {}
                    .testTag("bw_json_skipped_count"),
                shape = RoundedCornerShape(
                    topStart = 6.dp,
                    bottomStart = 6.dp,
                    topEnd = 20.dp,
                    bottomEnd = 20.dp,
                ),
                color = skippedContainer,
                contentColor = skippedContent,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Block,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = preview.skippedItems.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = stringResource(R.string.bw_json_metric_skipped),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        BitwardenJsonCountsPill(items = preview.items, folders = preview.folders)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PartialImportConsentCard(
    checked: Boolean,
    enabled: Boolean,
    importableItems: Int,
    skippedItems: Int,
    reduceAnimations: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colorSpec = if (reduceAnimations) snap<Color>() else MaterialTheme.motionScheme.fastEffectsSpec()
    val containerColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = colorSpec,
        label = "bwJsonConsentContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = colorSpec,
        label = "bwJsonConsentContent",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = colorSpec,
        label = "bwJsonConsentBorder",
    )
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .testTag("bw_json_partial_consent"),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(if (checked) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
            )
            Text(
                text = stringResource(R.string.bw_json_partial_consent, importableItems, skippedItems),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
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
    BitwardenJsonIssueCards(issues = issues, maxHeight = 300.dp)
}

@Composable
private fun BitwardenJsonIssueCards(
    issues: List<BitwardenJsonIssue>,
    maxHeight: Dp,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        itemsIndexed(issues) { index, issue ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = rememberTransferGroupedShape(
                    index = index,
                    count = issues.size,
                    outerRadius = 20.dp,
                    innerRadius = 6.dp,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    issue.itemIndex?.let { itemIndex ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.bw_json_item, itemIndex + 1),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    issue.itemName?.takeIf { it.isNotBlank() }?.let { itemName ->
                        Text(
                            text = itemName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (issue.path.isNotBlank()) {
                        Text(
                            text = issue.path,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = stringResource(bitwardenJsonReasonRes(issue.reason)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

private fun bitwardenJsonReasonRes(reason: BitwardenJsonIssue.Reason): Int = when (reason) {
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
}
