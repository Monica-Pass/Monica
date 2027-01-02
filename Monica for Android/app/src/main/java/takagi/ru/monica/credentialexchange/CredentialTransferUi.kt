package takagi.ru.monica.credentialexchange

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.flow.collectLatest
import takagi.ru.monica.R
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.transfer.ExpressiveDynamicBadge
import takagi.ru.monica.transfer.ExpressiveMorphingBadge
import takagi.ru.monica.transfer.TransferSectionHeader
import takagi.ru.monica.transfer.rememberTransferGroupedShape
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.utils.KeePassKdbxService

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun ImportDestinationKind.transferIcon(): ImageVector = when (this) {
    ImportDestinationKind.LOCAL -> Icons.Default.Shield
    ImportDestinationKind.KEEPASS -> Icons.Default.Key
    ImportDestinationKind.MDBX -> Icons.Default.Storage
    ImportDestinationKind.BITWARDEN -> Icons.Default.Cloud
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun ImportDestinationKind.transferPolygon(): RoundedPolygon = when (this) {
    ImportDestinationKind.LOCAL -> MaterialShapes.Sunny
    ImportDestinationKind.KEEPASS -> MaterialShapes.Gem
    ImportDestinationKind.MDBX -> MaterialShapes.Cookie6Sided
    ImportDestinationKind.BITWARDEN -> MaterialShapes.Clover4Leaf
}

/** Shared import/export controls, based on the editable M3E Canvas transfer design. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferChoiceRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    index: Int = 0,
    count: Int = 1,
    titleDetail: String? = null,
    iconPolygon: RoundedPolygon = MaterialShapes.Circle,
    selectedPolygon: RoundedPolygon = MaterialShapes.Cookie9Sided,
    morphOnPolygonChange: Boolean = false,
    selectionOption: Boolean = false,
    inSheet: Boolean = false,
) {
    val reduceAnimations = LocalReduceAnimations.current
    val effectsSpec = if (reduceAnimations) snap<Color>() else MaterialTheme.motionScheme.fastEffectsSpec()
    val fontScale = LocalDensity.current.fontScale

    val shape = rememberTransferGroupedShape(
        index = index,
        count = count,
        selected = selected,
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            if (inSheet) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = effectsSpec,
        label = "choiceContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = effectsSpec,
        label = "choiceContent",
    )
    val badgeContainerColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    }
    val badgeContentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.fillMaxWidth().semantics {
            if (selectionOption) { role = Role.RadioButton; this.selected = selected }
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (morphOnPolygonChange) {
                ExpressiveDynamicBadge(
                    icon = icon,
                    polygon = iconPolygon,
                    containerColor = badgeContainerColor,
                    contentColor = badgeContentColor,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
            } else {
                ExpressiveMorphingBadge(
                    icon = icon,
                    fromPolygon = iconPolygon,
                    toPolygon = selectedPolygon,
                    morphed = selected,
                    containerColor = badgeContainerColor,
                    contentColor = badgeContentColor,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (titleDetail != null && fontScale < 1.3f) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = title,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TransferDetailPill(text = titleDetail, emphasized = selected)
                    }
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (titleDetail != null) {
                        TransferDetailPill(text = titleDetail, emphasized = selected)
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (selectionOption && !selected) {
                RadioButton(selected = false, onClick = null, enabled = enabled)
            } else Icon(
                imageVector = if (selected) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (selected) 24.dp else 22.dp),
            )
        }
    }
}

@Composable
private fun TransferDetailPill(
    text: String,
    emphasized: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (emphasized) {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        contentColor = if (emphasized) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferDestinationField(
    destination: ImportDestination,
    onSelect: (ImportDestination) -> Unit,
    enabled: Boolean = true,
    forExport: Boolean = false,
) {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    val options by produceState<List<ImportDestinationOption>?>(null, context, show, forExport) {
        value = ImportDestinationWriter.destinations(context, forExport)
    }
    val current = options?.firstOrNull { it.destination == destination }
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val showCounts = forExport && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val lockVersions by KeePassKdbxService.nativeLockVersions.collectAsState()
    val nativeRecordCounts by KeePassKdbxService.nativeRecordCounts.collectAsState()
    val lockGeneration by SessionManager.lockGeneration.collectAsState()
    val dataGeneration by SecurityManager.dataReadGeneration.collectAsState()
    val counter = remember(context) { DatabaseRecordCounts(context) }
    val counts by produceState<Map<ImportDestination, DatabaseRecordCount>>(
        emptyMap(),
        options,
        destination,
        show,
        showCounts,
        unlocked,
        lockVersions,
        nativeRecordCounts,
        lockGeneration,
        dataGeneration,
    ) {
        value = emptyMap()
        if (showCounts && unlocked) {
            val requested = if (show) {
                options.orEmpty().sortedBy { it.destination != destination }.map { it.destination }
            } else {
                listOf(destination)
            }
            suspend fun refreshCounts() {
                value = emptyMap()
                for (source in requested) value = value + (source to counter.load(source))
            }
            if (requested.any { it.kind == ImportDestinationKind.KEEPASS }) {
                // A registered file or its credentials can change while the sheet is open.
                counter.keepassRegistrationChanges().collectLatest { refreshCounts() }
            } else {
                refreshCounts()
            }
        }
    }

    @Composable
    fun countLabel(source: ImportDestination): String? {
        if (!showCounts) return null
        return when (val state = if (counter.isLocked(source)) DatabaseRecordCount.Locked else counts[source]) {
            is DatabaseRecordCount.Ready -> stringResource(R.string.export_source_record_count, state.count)
            DatabaseRecordCount.Locked -> stringResource(R.string.export_source_count_locked)
            DatabaseRecordCount.Unavailable -> stringResource(R.string.export_source_count_unavailable)
            null -> stringResource(R.string.export_source_count_loading)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TransferSectionHeader(
            title = stringResource(if (forExport) R.string.exchange_source else R.string.exchange_save_to),
        )
        TransferChoiceRow(
            title = current?.title ?: if (destination == ImportDestination.Local) {
                "Monica"
            } else {
                stringResource(R.string.exchange_destination_unavailable)
            },
            subtitle = current?.subtitle.orEmpty(),
            icon = destination.kind.transferIcon(),
            enabled = enabled,
            onClick = { show = true },
            titleDetail = countLabel(destination),
            iconPolygon = destination.kind.transferPolygon(),
            morphOnPolygonChange = true,
        )
    }

    if (show) {
        ModalBottomSheet(
            onDismissRequest = { show = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = MaterialShapes.Cookie9Sided.toShape(),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Storage,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(if (forExport) R.string.exchange_source else R.string.exchange_save_to),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(options.orEmpty(), key = { _, it -> it.destination.key }) { index, option ->
                    TransferChoiceRow(
                        title = option.title,
                        subtitle = option.subtitle,
                        icon = option.destination.kind.transferIcon(),
                        enabled = option.available,
                        selected = destination == option.destination,
                        selectionOption = true,
                        inSheet = true,
                        index = index,
                        count = options.orEmpty().size,
                        titleDetail = countLabel(option.destination),
                        iconPolygon = MaterialShapes.Circle,
                        selectedPolygon = option.destination.kind.transferPolygon(),
                        onClick = {
                            onSelect(option.destination)
                            show = false
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferSummary(summary: ImportResultSummary) {
    val allSucceeded = summary.failed == 0 && summary.skipped == 0 && summary.warnings == 0 &&
        !summary.queuedToBitwarden && summary.breakdown.isNotEmpty() && summary.breakdown.all { it.decoded == it.written }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (allSucceeded) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.tertiaryContainer
        },
        contentColor = if (allSucceeded) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onTertiaryContainer
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .padding(20.dp)
                .animateMonicaContentSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ExpressiveDynamicBadge(
                    icon = if (allSucceeded) Icons.Default.CheckCircle else Icons.Default.Info,
                    polygon = if (allSucceeded) MaterialShapes.Sunny else MaterialShapes.SoftBurst,
                    containerColor = if (allSucceeded) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                    contentColor = if (allSucceeded) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onTertiary
                    },
                    size = 48.dp,
                    iconSize = 24.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.exchange_import_done),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Text(
                            text = stringResource(R.string.exchange_result, summary.imported, summary.skipped, summary.failed),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            var expanded by remember(summary) { mutableStateOf(false) }
            if (summary.breakdown.isNotEmpty()) {
                androidx.compose.material3.TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.collapse else R.string.details))
                }
                if (expanded) {
                    Text(stringResource(R.string.transfer_decoded), style = MaterialTheme.typography.labelLarge)
                    summary.breakdown.forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(row.label), Modifier.weight(1f))
                            Text((row.written?.toString() ?: "—") + " / " + row.decoded)
                        }
                        if (row.skipped + row.failed > 0) Text(stringResource(R.string.exchange_result,
                            row.written ?: 0, row.skipped, row.failed), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (summary.warnings > 0) Text(stringResource(R.string.transfer_warnings_count, summary.warnings))
            if (expanded || !allSucceeded) Text(stringResource(R.string.transfer_limits), style = MaterialTheme.typography.bodySmall)
            if (summary.failed > 0) {
                Text(
                    text = stringResource(R.string.exchange_import_partial),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (summary.queuedToBitwarden) {
                Text(
                    text = stringResource(R.string.exchange_pending),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TransferSkippedReasons(summary.skippedDuringDecode)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferCredentialCounts(
    passwords: Int,
    passkeys: Int,
    skipped: Int,
    exporting: Boolean = false,
    skippedReasons: Map<CxfCredentialCodec.SkipReason, Int> = emptyMap(),
) {
    val largeFont = LocalDensity.current.fontScale >= 1.3f
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (largeFont) {
            CredentialMetricTile(
                text = stringResource(R.string.exchange_password_count, passwords),
                icon = Icons.Default.Password,
                polygon = MaterialShapes.Cookie4Sided,
                modifier = Modifier.fillMaxWidth(),
            )
            CredentialMetricTile(
                text = stringResource(R.string.exchange_passkey_count, passkeys),
                icon = Icons.Default.Key,
                polygon = MaterialShapes.Gem,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CredentialMetricTile(
                    text = stringResource(R.string.exchange_password_count, passwords),
                    icon = Icons.Default.Password,
                    polygon = MaterialShapes.Cookie4Sided,
                    modifier = Modifier.weight(1f),
                )
                CredentialMetricTile(
                    text = stringResource(R.string.exchange_passkey_count, passkeys),
                    icon = Icons.Default.Key,
                    polygon = MaterialShapes.Gem,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (skipped > 0) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                    Text(
                        text = stringResource(
                            if (exporting) R.string.exchange_export_skipped else R.string.exchange_skipped_count,
                            skipped,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (!exporting) TransferSkippedReasons(skippedReasons)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CredentialMetricTile(
    text: String,
    icon: ImageVector,
    polygon: RoundedPolygon,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(34.dp),
                shape = polygon.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TransferSkippedReasons(reasons: Map<CxfCredentialCodec.SkipReason, Int>) {
    val rows = CxfCredentialCodec.SkipReason.entries.filter { (reasons[it] ?: 0) > 0 }
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = stringResource(R.string.exchange_skip_reasons),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
        )
        rows.forEachIndexed { index, reason ->
            val label = when (reason) {
                CxfCredentialCodec.SkipReason.UNSUPPORTED_CREDENTIAL -> R.string.exchange_skip_unsupported
                CxfCredentialCodec.SkipReason.UNSUPPORTED_TOTP -> R.string.exchange_skip_totp
                CxfCredentialCodec.SkipReason.INVALID_CREDENTIAL -> R.string.exchange_skip_invalid
                CxfCredentialCodec.SkipReason.PASSKEY_PAYMENT -> R.string.exchange_skip_payment
                CxfCredentialCodec.SkipReason.PRIVATE_KEY -> R.string.exchange_skip_private_key
                CxfCredentialCodec.SkipReason.NONZERO_COUNTER -> R.string.exchange_skip_counter
                else -> when (requireNotNull(reason.problem)) {
                    CxfCredentialCodec.FieldProblem.TARGET_UNSUPPORTED -> R.string.exchange_skip_bitwarden_blob
                    CxfCredentialCodec.FieldProblem.INVALID -> R.string.exchange_field_invalid
                    CxfCredentialCodec.FieldProblem.EMPTY -> R.string.exchange_field_empty
                    CxfCredentialCodec.FieldProblem.OBJECT -> R.string.exchange_field_object
                    CxfCredentialCodec.FieldProblem.UNKNOWN_FIELD -> R.string.exchange_field_unknown_field
                    CxfCredentialCodec.FieldProblem.BOOLEAN -> R.string.exchange_field_boolean
                    CxfCredentialCodec.FieldProblem.STRING -> R.string.exchange_field_string
                    CxfCredentialCodec.FieldProblem.BASE64 -> R.string.exchange_field_base64
                    CxfCredentialCodec.FieldProblem.LIMIT -> R.string.exchange_field_limit
                    CxfCredentialCodec.FieldProblem.MISSING -> R.string.exchange_field_missing
                    CxfCredentialCodec.FieldProblem.UINT -> R.string.exchange_field_uint
                    CxfCredentialCodec.FieldProblem.DEFLATE -> R.string.exchange_field_deflate
                    CxfCredentialCodec.FieldProblem.TRUNCATED -> R.string.exchange_field_truncated
                    CxfCredentialCodec.FieldProblem.TRAILING -> R.string.exchange_field_trailing
                    CxfCredentialCodec.FieldProblem.SIZE_MISMATCH -> R.string.exchange_field_size_mismatch
                    CxfCredentialCodec.FieldProblem.DICTIONARY -> R.string.exchange_field_dictionary
                    CxfCredentialCodec.FieldProblem.BATCH_LIMIT -> R.string.exchange_field_batch_limit
                    CxfCredentialCodec.FieldProblem.ALGORITHM -> R.string.exchange_field_algorithm
                    CxfCredentialCodec.FieldProblem.SEED_SIZE -> R.string.exchange_field_seed_size
                }
            }
            Surface(
                shape = RoundedCornerShape(
                    topStart = if (index == 0) 20.dp else 6.dp,
                    topEnd = if (index == 0) 20.dp else 6.dp,
                    bottomStart = if (index == rows.lastIndex) 20.dp else 6.dp,
                    bottomEnd = if (index == rows.lastIndex) 20.dp else 6.dp,
                ),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(label, reasons.getValue(reason), reason.field, reason.limit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        }
    }
}
