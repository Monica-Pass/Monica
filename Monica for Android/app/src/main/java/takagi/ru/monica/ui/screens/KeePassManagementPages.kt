package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import takagi.ru.monica.R
import takagi.ru.monica.data.KeePassDatabaseSourceType
import takagi.ru.monica.data.KeePassFormatVersion
import takagi.ru.monica.data.KeePassStorageLocation
import takagi.ru.monica.data.KeePassSyncStatus
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.isRemoteSource
import takagi.ru.monica.data.toCreationOptions
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import takagi.ru.monica.utils.KeePassUriPermissionState
import takagi.ru.monica.viewmodel.LocalKeePassViewModel

/**
 * Supported KeePass management sources.
 * Google Drive is intentionally excluded from management UI even if legacy metadata exists.
 */
internal enum class KeePassManagementSource {
    LOCAL, WEBDAV, ONEDRIVE;

    fun contains(database: LocalKeePassDatabase): Boolean = when (this) {
        LOCAL -> !database.isRemoteSource()
        WEBDAV -> database.sourceType == KeePassDatabaseSourceType.REMOTE_WEBDAV
        ONEDRIVE -> database.sourceType == KeePassDatabaseSourceType.REMOTE_ONEDRIVE
    }

    val icon: ImageVector get() = when (this) {
        LOCAL -> Icons.Default.Storage
        WEBDAV -> Icons.Default.CloudSync
        ONEDRIVE -> Icons.Default.Cloud
    }
}

internal fun LocalKeePassDatabase.isSupportedInManagementUi(): Boolean =
    sourceType != KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE

@Composable
internal fun KeePassManagementSource.title(): String = when (this) {
    KeePassManagementSource.LOCAL -> stringResource(R.string.mdbx_ui_local_databases)
    KeePassManagementSource.WEBDAV -> "WebDAV"
    KeePassManagementSource.ONEDRIVE -> "OneDrive"
}

/**
 * Unified Material 3 Expressive KeePass management dashboard modeled after Bitwarden Settings:
 * - Direct expandable vault cards with morphing geometric medallions and spring choreography
 * - Connected M3E source filter bar (All / Local / WebDAV / OneDrive — never Google Drive)
 * - Long-press drag-to-reorder + responsive two-pane layout on wide screens
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun KeePassExpressiveManagementDashboard(
    allDatabases: List<LocalKeePassDatabase>,
    selectedSource: KeePassManagementSource?,
    onSelectSource: (KeePassManagementSource?) -> Unit,
    verificationStates: Map<Long, LocalKeePassViewModel.VerificationState>,
    uriPermissionStates: Map<Long, KeePassUriPermissionState>,
    permissionResolver: (LocalKeePassDatabase) -> KeePassUriPermissionState,
    onReorder: suspend (List<Long>) -> Unit,
    onOpenNativeManager: (LocalKeePassDatabase) -> Unit,
    onOpenDatabaseDetail: (LocalKeePassDatabase) -> Unit,
    onSyncRemote: (LocalKeePassDatabase) -> Unit,
    onResolveConflict: (LocalKeePassDatabase) -> Unit,
    onRepairPermission: (LocalKeePassDatabase) -> Unit,
    onSetDefault: (LocalKeePassDatabase) -> Unit,
    onRequestDelete: (LocalKeePassDatabase) -> Unit,
    onCreateForSource: (KeePassManagementSource) -> Unit,
    onOpenForSource: (KeePassManagementSource) -> Unit,
    onOpenAddSheet: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val colors = MaterialTheme.colorScheme
    val supportedDatabases = remember(allDatabases) {
        allDatabases.filter { it.isSupportedInManagementUi() }
    }
    val localDatabases = remember(supportedDatabases) {
        supportedDatabases.filter { KeePassManagementSource.LOCAL.contains(it) }
    }
    val webDavDatabases = remember(supportedDatabases) {
        supportedDatabases.filter { KeePassManagementSource.WEBDAV.contains(it) }
    }
    val oneDriveDatabases = remember(supportedDatabases) {
        supportedDatabases.filter { KeePassManagementSource.ONEDRIVE.contains(it) }
    }
    val visibleDatabases = when (selectedSource) {
        null -> supportedDatabases
        KeePassManagementSource.LOCAL -> localDatabases
        KeePassManagementSource.WEBDAV -> webDavDatabases
        KeePassManagementSource.ONEDRIVE -> oneDriveDatabases
    }

    var preferredOrder by remember(selectedSource) { mutableStateOf<List<Long>?>(null) }
    var savingOrder by remember { mutableStateOf(false) }
    var reorderFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticFeedback()
    val motionEnabled = databaseManagementMotionEnabled()
    val latestReorder by rememberUpdatedState(onReorder)
    val ids = visibleDatabases.map(LocalKeePassDatabase::id)
    val lookup = visibleDatabases.associateBy(LocalKeePassDatabase::id)
    val orderedIds = (preferredOrder.orEmpty().filter { it in lookup } + ids).distinct()
    val orderedDatabases = orderedIds.mapNotNull(lookup::get)
    val latestIds by rememberUpdatedState(ids)
    val latestOrder by rememberUpdatedState(orderedIds)
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val order = latestOrder.toMutableList()
        val sourceIdx = order.indexOf(from.key)
        val targetIdx = order.indexOf(to.key)
        if (!savingOrder && sourceIdx >= 0 && targetIdx >= 0 && sourceIdx != targetIdx) {
            order.add(targetIdx, order.removeAt(sourceIdx))
            preferredOrder = order
        }
    }
    LaunchedEffect(ids, reorderState.isAnyItemDragging, savingOrder) {
        if (!reorderState.isAnyItemDragging && !savingOrder && preferredOrder == ids) {
            preferredOrder = null
        }
    }
    fun commitOrder() {
        haptic.performSuccess()
        val order = latestOrder
        if (order == latestIds) return
        savingOrder = true
        reorderFailed = false
        scope.launch {
            try {
                latestReorder(order)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                preferredOrder = null
                reorderFailed = true
            } finally {
                savingOrder = false
            }
        }
    }

    val filterOptions = listOf(
        DatabaseManagementSourceFilterOption<KeePassManagementSource?>(
            value = null,
            label = stringResource(R.string.filter_all),
            icon = Icons.Rounded.Apps,
            count = supportedDatabases.size,
            testTag = "keepass_filter_all",
        ),
        DatabaseManagementSourceFilterOption<KeePassManagementSource?>(
            value = KeePassManagementSource.LOCAL,
            label = stringResource(R.string.mdbx_ui_local_databases),
            icon = Icons.Default.Storage,
            count = localDatabases.size,
            testTag = "keepass_filter_local",
        ),
        DatabaseManagementSourceFilterOption<KeePassManagementSource?>(
            value = KeePassManagementSource.WEBDAV,
            label = "WebDAV",
            icon = Icons.Default.CloudSync,
            count = webDavDatabases.size,
            testTag = "keepass_filter_webdav",
        ),
        DatabaseManagementSourceFilterOption<KeePassManagementSource?>(
            value = KeePassManagementSource.ONEDRIVE,
            label = "OneDrive",
            icon = Icons.Default.Cloud,
            count = oneDriveDatabases.size,
            testTag = "keepass_filter_onedrive",
        ),
    )

    val renderVaultListItems: LazyListScope.() -> Unit = {
        item(key = "keepass_source_filter_bar") {
            DatabaseManagementSourceFilterBar(
                options = filterOptions,
                selected = selectedSource,
                onSelect = onSelectSource,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )
        }
        item(key = "keepass_section_header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DatabaseManagementSectionHeader(
                    title = selectedSource?.title() ?: stringResource(R.string.password_picker_all_databases),
                    badgeText = visibleDatabases.size.takeIf { it > 0 }?.toString(),
                )
                if (reorderFailed) {
                    Text(
                        text = stringResource(R.string.save_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
        if (orderedDatabases.isEmpty()) {
            item(key = "keepass_empty_card") {
                KeePassExpressiveEmptyCard(
                    selectedSource = selectedSource,
                    onPrimaryAction = {
                        if (selectedSource != null) onCreateForSource(selectedSource) else onOpenAddSheet()
                    },
                )
            }
        } else {
            items(orderedDatabases, key = { it.id }) { database ->
                ReorderableItem(reorderState, key = database.id, enabled = !savingOrder) { dragging ->
                    val elevation by animateDpAsState(
                        targetValue = if (dragging) 10.dp else 0.dp,
                        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                        label = "kpCardDragElevation",
                    )
                    val dragScale by animateFloatAsState(
                        targetValue = if (dragging) 1.02f else 1f,
                        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                        label = "kpCardDragScale",
                    )
                    val permissionState = uriPermissionStates[database.id] ?: permissionResolver(database)
                    KeePassExpressiveVaultCard(
                        database = database,
                        verificationState = verificationStates[database.id] ?: LocalKeePassViewModel.VerificationState.Unknown,
                        permissionState = permissionState,
                        onOpenNativeManager = { onOpenNativeManager(database) },
                        onOpenDetail = { onOpenDatabaseDetail(database) },
                        onSyncRemote = { onSyncRemote(database) },
                        onResolveConflict = { onResolveConflict(database) },
                        onRepairPermission = { onRepairPermission(database) },
                        onSetDefault = { onSetDefault(database) },
                        onRequestDelete = { onRequestDelete(database) },
                        modifier = Modifier
                            .graphicsLayer {
                                shadowElevation = elevation.toPx()
                                scaleX = dragScale
                                scaleY = dragScale
                            }
                            .longPressDraggableHandle(
                                enabled = !savingOrder,
                                onDragStarted = { haptic.performLongPress() },
                                onDragStopped = { commitOrder() },
                            ),
                    )
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val safeFontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val effectiveWidth = maxWidth / safeFontScale
            val useTwoPane = maxWidth >= 840.dp && effectiveWidth >= 600.dp
            val horizontalPadding = when {
                maxWidth >= 840.dp -> 24.dp
                maxWidth >= 600.dp -> 20.dp
                else -> 16.dp
            }
            val listBottomPadding = if (selectedSource == null) 96.dp else 20.dp

            if (useTwoPane) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 1120.dp)
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(0.58f)
                                .fillMaxHeight()
                                .testTag("keepass_hub"),
                            contentPadding = PaddingValues(top = 8.dp, bottom = listBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = renderVaultListItems,
                        )
                        Column(
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 8.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            DatabaseManagementSectionHeader(title = stringResource(R.string.storage_location))
                            KeePassTwoPaneSourceCard(
                                source = KeePassManagementSource.LOCAL,
                                count = localDatabases.size,
                                containerColor = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer,
                                onOpen = { onOpenForSource(KeePassManagementSource.LOCAL) },
                                onCreate = { onCreateForSource(KeePassManagementSource.LOCAL) },
                            )
                            KeePassTwoPaneSourceCard(
                                source = KeePassManagementSource.WEBDAV,
                                count = webDavDatabases.size,
                                containerColor = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer,
                                onOpen = { onOpenForSource(KeePassManagementSource.WEBDAV) },
                                onCreate = { onCreateForSource(KeePassManagementSource.WEBDAV) },
                            )
                            KeePassTwoPaneSourceCard(
                                source = KeePassManagementSource.ONEDRIVE,
                                count = oneDriveDatabases.size,
                                containerColor = colors.tertiaryContainer,
                                contentColor = colors.onTertiaryContainer,
                                onOpen = { onOpenForSource(KeePassManagementSource.ONEDRIVE) },
                                onCreate = { onCreateForSource(KeePassManagementSource.ONEDRIVE) },
                            )
                        }
                    }
                }
            } else {
                val maxListWidth = if (maxWidth >= 600.dp) 680.dp else Dp.Unspecified
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxHeight()
                            .then(if (maxListWidth != Dp.Unspecified) Modifier.widthIn(max = maxListWidth) else Modifier)
                            .fillMaxWidth()
                            .testTag("keepass_hub"),
                        contentPadding = PaddingValues(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = 8.dp,
                            bottom = listBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = renderVaultListItems,
                    )
                }
            }
        }

        if (selectedSource != null) {
            DatabaseManagementCreateOpenActions(
                onCreateClick = { onCreateForSource(selectedSource) },
                onOpenClick = { onOpenForSource(selectedSource) },
                testTagPrefix = "keepass",
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KeePassTwoPaneSourceCard(
    source: KeePassManagementSource,
    count: Int,
    containerColor: Color,
    contentColor: Color,
    onOpen: () -> Unit,
    onCreate: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    DatabaseManagementCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DatabaseManagementIconBadge(
                    icon = source.icon,
                    tint = contentColor,
                    containerColor = containerColor,
                    expressiveShape = MaterialShapes.Cookie6Sided.toShape(),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(source.title(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.mdbx_ui_database_count, count),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                DatabaseManagementConnectedActionButton(
                    label = stringResource(R.string.attachment_open),
                    icon = Icons.Rounded.FolderOpen,
                    radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 20.dp, inner = 8.dp),
                    minHeight = 44.dp,
                    containerColor = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                    onClick = onOpen,
                    modifier = Modifier.weight(1f),
                )
                DatabaseManagementConnectedActionButton(
                    label = stringResource(R.string.create_new),
                    icon = Icons.Rounded.Add,
                    radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 20.dp, inner = 8.dp),
                    minHeight = 44.dp,
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    onClick = onCreate,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KeePassExpressiveEmptyCard(
    selectedSource: KeePassManagementSource?,
    onPrimaryAction: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = databaseManagementCardSurfaceColor(),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.22f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(60.dp),
                shape = MaterialShapes.Cookie7Sided.toShape(),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = selectedSource?.icon ?: Icons.Rounded.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.no_keepass_database),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.no_keepass_database_description),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (selectedSource == null) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onPrimaryAction,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.create_new),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * Material 3 Expressive expandable KeePass vault card modeled after Bitwarden's `VaultCard`:
 * - Morphing polygon medallion (`Clover4Leaf <-> Sunny`, `Cookie6Sided <-> Cookie9Sided`, `SoftBurst` on alert)
 * - Persistent editorial header choreography + 360° spinning toggle pill
 * - Single-measured spring reveal with connected M3E actions, alert banner, and inner menu rows
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KeePassExpressiveVaultCard(
    database: LocalKeePassDatabase,
    verificationState: LocalKeePassViewModel.VerificationState,
    permissionState: KeePassUriPermissionState,
    onOpenNativeManager: () -> Unit,
    onOpenDetail: () -> Unit,
    onSyncRemote: () -> Unit,
    onResolveConflict: () -> Unit,
    onRepairPermission: () -> Unit,
    onSetDefault: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable(database.id) { mutableStateOf(false) }

    val motion = rememberDatabaseManagementExpansionMotion(expanded)
    val motionEnabled = databaseManagementMotionEnabled()
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val isRemote = database.isRemoteSource()
    val isSyncing = isRemote && database.lastSyncStatus == KeePassSyncStatus.SYNCING
    val isVerifying = verificationState is LocalKeePassViewModel.VerificationState.Verifying
    val isConflict = isRemote && database.lastSyncStatus == KeePassSyncStatus.CONFLICT
    val isVerificationFailed = verificationState is LocalKeePassViewModel.VerificationState.Failed
    val needsPermissionRepair = !isRemote &&
        database.storageLocation == KeePassStorageLocation.EXTERNAL &&
        permissionState != KeePassUriPermissionState.READ_WRITE
    val hasWarning = isConflict || isVerificationFailed || needsPermissionRepair ||
        (isRemote && database.lastSyncStatus in setOf(KeePassSyncStatus.FAILED, KeePassSyncStatus.REMOTE_CHANGED))

    val creationOptions = remember(database) { database.toCreationOptions() }
    val cryptoSubtitle = listOf(
        keePassSourceLabel(database.sourceType),
        stringResource(
            when (creationOptions.formatVersion) {
                KeePassFormatVersion.KDBX3 -> R.string.local_keepass_kdbx3
                KeePassFormatVersion.KDBX4 -> R.string.local_keepass_kdbx4
            }
        ),
        creationOptions.cipherAlgorithm.toReadableLabel(),
    ).joinToString(" · ")

    val borderTint by animateColorAsState(
        targetValue = when {
            hasWarning -> colors.error.copy(alpha = if (expanded) 0.42f else 0.28f)
            database.isDefault -> colors.primary.copy(alpha = if (expanded) 0.34f else 0.20f)
            else -> colors.outlineVariant.copy(alpha = if (expanded) 0.32f else 0.16f)
        },
        animationSpec = colorSpec,
        label = "kpVaultCardBorder",
    )

    val headerInteractionSource = remember { MutableInteractionSource() }
    val headerPressed by headerInteractionSource.collectIsPressedAsState()
    val cardShape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.uniform(if (expanded) 28.dp else 24.dp),
        pressed = headerPressed,
        pressedRadius = 18.dp,
    )

    val (collapsedPolygon, expandedPolygon) = when {
        hasWarning -> MaterialShapes.SoftBurst to MaterialShapes.Cookie9Sided
        database.isDefault -> MaterialShapes.Clover4Leaf to MaterialShapes.Sunny
        isRemote -> MaterialShapes.Cookie6Sided to MaterialShapes.Cookie9Sided
        else -> MaterialShapes.Circle to MaterialShapes.Cookie6Sided
    }
    val medallionBg = when {
        hasWarning -> colors.errorContainer
        database.isDefault -> colors.primaryContainer
        isRemote -> colors.secondaryContainer
        else -> colors.primaryContainer.copy(alpha = 0.72f)
    }
    val medallionFg = when {
        hasWarning -> colors.onErrorContainer
        database.isDefault -> colors.onPrimaryContainer
        isRemote -> colors.onSecondaryContainer
        else -> colors.onPrimaryContainer
    }
    val medallionIcon = when (database.sourceType) {
        KeePassDatabaseSourceType.REMOTE_WEBDAV -> Icons.Default.CloudSync
        KeePassDatabaseSourceType.REMOTE_ONEDRIVE -> Icons.Default.Cloud
        else -> Icons.Rounded.Shield
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("keepass_database_${database.id}")
            .clip(cardShape)
            .indication(headerInteractionSource, ripple(color = colors.primary)),
        shape = cardShape,
        color = databaseManagementCardSurfaceColor(),
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, borderTint),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        interactionSource = headerInteractionSource,
                        indication = null,
                        onClick = { expanded = !expanded },
                    )
                    .padding(start = 16.dp, end = 10.dp, top = 16.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DatabaseManagementMorphingMedallion(
                        icon = medallionIcon,
                        containerColor = medallionBg,
                        contentColor = medallionFg,
                        fromPolygon = collapsedPolygon,
                        toPolygon = expandedPolygon,
                        progress = { motion.expressiveProgress() },
                        busy = isSyncing || isVerifying,
                        size = 44.dp,
                        iconSize = 21.dp,
                    )

                    Text(
                        text = database.name,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 26.sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 3.dp)
                            .databaseManagementHeaderMotion(motion, title = true, editorial = true),
                    )

                    DatabaseManagementTogglePill(
                        expanded = expanded,
                        motion = motion,
                        onClick = { expanded = !expanded },
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = cryptoSubtitle,
                        modifier = Modifier.databaseManagementHeaderMotion(motion, depth = 0),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isRemote && database.filePath.isNotBlank()) {
                        Text(
                            text = database.filePath,
                            modifier = Modifier.databaseManagementHeaderMotion(motion, depth = 1),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, end = 6.dp)
                        .databaseManagementHeaderMotion(motion, depth = 2),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (database.isDefault) {
                        DatabaseManagementStatusPill(
                            label = stringResource(R.string.default_label),
                            icon = Icons.Rounded.Star,
                            emphasized = true,
                        )
                    }
                    if (isRemote) {
                        DatabaseManagementStatusPill(
                            label = remoteSyncStatusLabel(database.lastSyncStatus),
                            icon = Icons.Rounded.Sync,
                            warning = database.lastSyncStatus in setOf(
                                KeePassSyncStatus.CONFLICT,
                                KeePassSyncStatus.FAILED,
                                KeePassSyncStatus.REMOTE_CHANGED,
                            ),
                            busy = isSyncing,
                        )
                    } else {
                        DatabaseManagementStatusPill(
                            label = keePassVerificationLabel(verificationState),
                            icon = when (verificationState) {
                                is LocalKeePassViewModel.VerificationState.Verified -> Icons.Rounded.VerifiedUser
                                is LocalKeePassViewModel.VerificationState.Failed -> Icons.Default.Warning
                                else -> Icons.Rounded.CheckCircle
                            },
                            warning = isVerificationFailed,
                            busy = isVerifying,
                            subtle = verificationState is LocalKeePassViewModel.VerificationState.Unknown,
                        )
                    }
                    if (verificationState is LocalKeePassViewModel.VerificationState.Verified) {
                        DatabaseManagementStatusPill(
                            label = stringResource(R.string.local_keepass_decrypt_time_value, verificationState.decryptTimeMs),
                            subtle = true,
                        )
                    }
                }
            }

            // Expanded expressive body
            DatabaseManagementExpandableBody(motion = motion) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Stage 0: Connected M3E Action Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .databaseManagementStaggerEntrance(motion, stage = 0),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DatabaseManagementConnectedActionButton(
                            label = stringResource(R.string.keepass_native_open_manager),
                            icon = Icons.Rounded.AccountTree,
                            radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false),
                            onClick = onOpenNativeManager,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("keepass_card_browse_${database.id}"),
                        )
                        if (isRemote) {
                            DatabaseManagementConnectedIconButton(
                                icon = Icons.Rounded.Sync,
                                contentDescription = stringResource(R.string.sync_now),
                                radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = false),
                                containerColor = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer,
                                enabled = !isSyncing,
                                busy = isSyncing,
                                onClick = onSyncRemote,
                                modifier = Modifier.width(48.dp),
                            )
                        }
                        if (!database.isDefault) {
                            DatabaseManagementConnectedIconButton(
                                icon = Icons.Outlined.StarOutline,
                                contentDescription = stringResource(R.string.set_as_default),
                                radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = false),
                                containerColor = databaseManagementInnerTileColor(),
                                contentColor = colors.primary,
                                onClick = onSetDefault,
                                modifier = Modifier.width(48.dp),
                            )
                        }
                        DatabaseManagementConnectedIconButton(
                            icon = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.remove_database),
                            radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true),
                            containerColor = databaseManagementInnerTileColor(),
                            contentColor = colors.error,
                            rippleColor = colors.error,
                            onClick = onRequestDelete,
                            modifier = Modifier.width(48.dp),
                        )
                    }

                    // Stage 1: Inline Alert Banner (Conflict / Verification Failed / External Permission)
                    val hasAlert = isConflict || isVerificationFailed || needsPermissionRepair
                    if (isConflict) {
                        DatabaseManagementAlertBanner(
                            title = stringResource(R.string.keepass_conflict_review),
                            supporting = database.lastSyncError?.takeIf { it.isNotBlank() },
                            icon = Icons.Default.Merge,
                            onClick = onResolveConflict,
                            modifier = Modifier.databaseManagementStaggerEntrance(motion, stage = 1),
                        )
                    } else if (isVerificationFailed) {
                        DatabaseManagementAlertBanner(
                            title = stringResource(R.string.local_keepass_repair_credentials),
                            supporting = (verificationState as? LocalKeePassViewModel.VerificationState.Failed)?.message,
                            icon = Icons.Default.Warning,
                            onClick = onOpenDetail,
                            modifier = Modifier.databaseManagementStaggerEntrance(motion, stage = 1),
                        )
                    } else if (needsPermissionRepair) {
                        DatabaseManagementAlertBanner(
                            title = stringResource(R.string.keepass_file_permission_title),
                            supporting = stringResource(R.string.keepass_file_permission_repair_hint),
                            icon = Icons.Rounded.Lock,
                            onClick = onRepairPermission,
                            modifier = Modifier.databaseManagementStaggerEntrance(motion, stage = 1),
                        )
                    }

                    // Stage 2: Elevated Inner Grouped Menu Rows
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .databaseManagementStaggerEntrance(motion, stage = if (hasAlert) 2 else 1),
                        verticalArrangement = Arrangement.spacedBy(DatabaseManagementGroupSpacing),
                    ) {
                        DatabaseManagementInnerMenuRow(
                            title = stringResource(R.string.details),
                            icon = Icons.Outlined.Info,
                            supporting = "${creationOptions.cipherAlgorithm.toReadableLabel()} · ${creationOptions.kdfAlgorithm.toReadableLabel()}",
                            first = true,
                            last = !isRemote,
                            accentIcon = true,
                            onClick = onOpenDetail,
                            modifier = Modifier.testTag("keepass_card_details_${database.id}"),
                        )
                        if (isRemote) {
                            DatabaseManagementInnerMenuRow(
                                title = stringResource(if (isConflict) R.string.keepass_conflict_review else R.string.sync_now),
                                icon = if (isConflict) Icons.Default.Merge else Icons.Outlined.Sync,
                                supporting = remoteSyncStatusLabel(database.lastSyncStatus),
                                first = false,
                                last = true,
                                enabled = !isSyncing,
                                busy = isSyncing,
                                destructive = isConflict,
                                onClick = { if (isConflict) onResolveConflict() else onSyncRemote() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun KeePassManagementHub(
    databases: List<LocalKeePassDatabase>,
    googleDriveEnabled: Boolean,
    onSourceSelected: (KeePassManagementSource) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val supportedDatabases = remember(databases) {
        databases.filter { it.isSupportedInManagementUi() }
    }
    val counts = remember(supportedDatabases) {
        KeePassManagementSource.entries.associateWith { source -> supportedDatabases.count(source::contains) }
    }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("keepass_hub"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                DatabaseManagementHubSummaryCard(
                    icon = Icons.Default.Shield,
                    headline = stringResource(R.string.mdbx_ui_database_count, supportedDatabases.size),
                    subtitle = "KeePass · KDBX",
                )
            }
            item {
                DatabaseManagementActionGroup(
                    title = stringResource(R.string.storage_location),
                    actions = KeePassManagementSource.entries.map { source ->
                        val count = counts.getValue(source)
                        val tintBg = when (source) {
                            KeePassManagementSource.LOCAL -> colors.primaryContainer.copy(alpha = 0.78f)
                            KeePassManagementSource.WEBDAV -> colors.secondaryContainer.copy(alpha = 0.82f)
                            KeePassManagementSource.ONEDRIVE -> colors.tertiaryContainer.copy(alpha = 0.78f)
                        }
                        DatabaseManagementAction(
                            icon = source.icon,
                            title = source.title(),
                            onClick = { onSourceSelected(source) },
                            subtitle = stringResource(R.string.mdbx_ui_database_count, count),
                            trailingBadge = count.takeIf { it > 0 }?.toString(),
                            iconContainerColor = tintBg,
                        )
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun KeePassSourceManagementPage(
    source: KeePassManagementSource,
    databases: List<LocalKeePassDatabase>,
    verificationStates: Map<Long, LocalKeePassViewModel.VerificationState>,
    onCreateClick: () -> Unit,
    onOpenClick: () -> Unit,
    onOpenDatabase: (LocalKeePassDatabase) -> Unit,
    onResolveConflict: (LocalKeePassDatabase) -> Unit,
    gridState: LazyGridState = rememberLazyGridState(),
    sourceActionsEnabled: Boolean = true,
    onReorder: suspend (List<Long>) -> Unit = {},
) {
    val reserveConflictActionSlot = remember(databases) {
        databases.any { it.isRemoteSource() && it.lastSyncStatus == KeePassSyncStatus.CONFLICT }
    }
    val tileMetrics = rememberDatabaseManagementTileMetrics()
    Column(Modifier.fillMaxSize()) {
        if (databases.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                KeePassExpressiveEmptyCard(
                    selectedSource = source,
                    onPrimaryAction = onCreateClick,
                )
            }
        } else {
            DatabaseManagementReorderableGrid(
                databases, LocalKeePassDatabase::id, gridState, "keepass_database_grid", onReorder,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { database, modifier, dragging ->
                KeePassDatabaseTile(
                    database,
                    verificationStates[database.id] ?: LocalKeePassViewModel.VerificationState.Unknown,
                    onClick = { if (!dragging) onOpenDatabase(database) },
                    onResolveConflict = { if (!dragging) onResolveConflict(database) },
                    reserveConflictActionSlot = reserveConflictActionSlot,
                    metrics = tileMetrics,
                    modifier = modifier,
                )
            }
        }
        DatabaseManagementCreateOpenActions(
            onCreateClick,
            onOpenClick,
            testTagPrefix = "keepass",
            enabled = sourceActionsEnabled,
        )
    }
}

@Composable
internal fun keePassSourceLabel(source: KeePassDatabaseSourceType): String = stringResource(when (source) {
    KeePassDatabaseSourceType.LOCAL_INTERNAL -> R.string.internal_storage
    KeePassDatabaseSourceType.LOCAL_DOCUMENT_URI -> R.string.external_storage
    KeePassDatabaseSourceType.REMOTE_WEBDAV -> R.string.keepass_webdav_database_badge
    KeePassDatabaseSourceType.REMOTE_ONEDRIVE -> R.string.keepass_onedrive_database_badge
    KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE -> R.string.external_storage
})

@Composable
internal fun keePassVerificationLabel(state: LocalKeePassViewModel.VerificationState): String = stringResource(when (state) {
    is LocalKeePassViewModel.VerificationState.Verified -> R.string.local_keepass_status_verified
    is LocalKeePassViewModel.VerificationState.Verifying -> R.string.local_keepass_status_verifying
    is LocalKeePassViewModel.VerificationState.Failed -> R.string.local_keepass_status_unverified
    else -> R.string.local_keepass_status_unknown
})

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KeePassDatabaseTile(
    database: LocalKeePassDatabase,
    verificationState: LocalKeePassViewModel.VerificationState,
    onClick: () -> Unit,
    onResolveConflict: () -> Unit,
    reserveConflictActionSlot: Boolean,
    metrics: DatabaseManagementTileMetrics,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val remote = database.isRemoteSource()
    val conflict = remote && database.lastSyncStatus == KeePassSyncStatus.CONFLICT
    val failed = verificationState is LocalKeePassViewModel.VerificationState.Failed
    val warning = failed || (remote && database.lastSyncStatus in setOf(KeePassSyncStatus.CONFLICT, KeePassSyncStatus.FAILED, KeePassSyncStatus.REMOTE_CHANGED))
    DatabaseManagementCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().testTag("keepass_database_${database.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (database.isDefault) {
                colors.primaryContainer
            } else {
                databaseManagementCardSurfaceColor()
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                warning -> colors.error.copy(alpha = 0.34f)
                database.isDefault -> colors.primary.copy(alpha = 0.26f)
                else -> colors.outlineVariant.copy(alpha = 0.22f)
            }
        ),
    ) {
        val status = if (remote) remoteSyncStatusLabel(database.lastSyncStatus) else keePassVerificationLabel(verificationState)
        DatabaseManagementTileContent(
            name = database.name,
            sourceLabel = keePassSourceLabel(database.sourceType),
            status = if (remote && failed) "$status\n${keePassVerificationLabel(verificationState)}" else status,
            warning = warning,
            metrics = metrics,
            titleColor = if (database.isDefault) colors.onPrimaryContainer else colors.onSurface,
            statusColor = if (database.isDefault) colors.onPrimaryContainer.copy(alpha = 0.85f) else colors.onSurfaceVariant,
            reserveActionSlot = reserveConflictActionSlot,
            actionLabel = stringResource(R.string.keepass_conflict_review),
            onAction = if (conflict) onResolveConflict else null,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = if (warning) MaterialShapes.SoftBurst.toShape() else MaterialShapes.Cookie6Sided.toShape(),
                    color = when {
                        warning -> colors.errorContainer
                        database.isDefault -> colors.primary.copy(alpha = 0.16f)
                        else -> colors.primaryContainer.copy(alpha = 0.72f)
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(21.dp),
                            tint = when {
                                warning -> colors.onErrorContainer
                                database.isDefault -> colors.onPrimaryContainer
                                else -> colors.onPrimaryContainer
                            }
                        )
                    }
                }
                if (database.isDefault) {
                    Surface(
                        shape = CircleShape,
                        color = colors.primary.copy(alpha = 0.16f),
                        modifier = Modifier.size(28.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = stringResource(R.string.default_label),
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
