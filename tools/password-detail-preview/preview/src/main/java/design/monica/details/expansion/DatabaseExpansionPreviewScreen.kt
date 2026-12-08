package design.monica.details.expansion

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import design.monica.details.motion.MotionCornerRadii
import design.monica.details.motion.MotionExpressiveFab
import design.monica.details.motion.MotionSectionHeader
import design.monica.details.motion.MotionTonalIconButton
import design.monica.details.motion.MotionTopAppBar
import design.monica.details.motion.motionCardSurfaceColor
import design.monica.details.motion.motionInnerTileColor
import design.monica.details.motion.motionPageBackgroundColor
import design.monica.details.motion.motionTintedCardSurfaceColor

private enum class VaultSourceFilter(
    val key: String,
    val label: String,
    val icon: ImageVector,
) {
    LOCAL("local", "本地数据库", Icons.Rounded.Storage),
    WEBDAV("webdav", "WebDAV", Icons.Rounded.CloudSync),
    ONEDRIVE("onedrive", "OneDrive", Icons.Rounded.Cloud),
}

@Immutable
private data class StatusPillSpec(
    val label: String,
    val icon: ImageVector? = null,
    val emphasized: Boolean = false,
    val subtle: Boolean = false,
)

@Immutable
private data class InnerRowSpec(
    val title: String,
    val icon: ImageVector,
    val supporting: String? = null,
    val trailingBadge: String? = null,
    val accentIcon: Boolean = false,
    val testTag: String,
)

@Immutable
private data class PreviewDatabaseCardItem(
    val index: Int,
    val name: String,
    val source: VaultSourceFilter,
    val subtitle: String,
    val path: String?,
    val isDefault: Boolean,
    val statusPills: List<StatusPillSpec>,
    val supportsSync: Boolean,
    val infoSupporting: String,
    val snapshotBadge: String? = null,
    val historyBadge: String? = null,
    val keepassSyncSupporting: String? = null,
) {
    val isRemote: Boolean get() = source != VaultSourceFilter.LOCAL
}

private val FictionalMdbxDatabases = listOf(
    PreviewDatabaseCardItem(
        index = 1,
        name = "个人主库",
        source = VaultSourceFilter.LOCAL,
        subtitle = "本地数据库 · MDBX 2",
        path = "应用私有目录 / main-vault.mdbx",
        isDefault = true,
        statusPills = listOf(
            StatusPillSpec("默认", Icons.Rounded.Star, emphasized = true),
            StatusPillSpec("已就绪", Icons.Rounded.CheckCircle, subtle = true),
        ),
        supportsSync = false,
        infoSupporting = "48 / 6 · 312 KB",
        snapshotBadge = "3",
        historyBadge = "18",
    ),
    PreviewDatabaseCardItem(
        index = 2,
        name = "团队协作库",
        source = VaultSourceFilter.WEBDAV,
        subtitle = "WebDAV · MDBX 2",
        path = "https://vault.example.invalid/dav/team.mdbx",
        isDefault = false,
        statusPills = listOf(
            StatusPillSpec("已同步", Icons.Rounded.CloudSync),
        ),
        supportsSync = true,
        infoSupporting = "126 / 9 · 840 KB",
        snapshotBadge = "5",
        historyBadge = "42",
    ),
    PreviewDatabaseCardItem(
        index = 3,
        name = "工作归档库",
        source = VaultSourceFilter.ONEDRIVE,
        subtitle = "OneDrive · MDBX 2",
        path = "OneDrive / Monica / work-archive.mdbx",
        isDefault = false,
        statusPills = listOf(
            StatusPillSpec("已同步", Icons.Rounded.CloudSync),
        ),
        supportsSync = true,
        infoSupporting = "84 / 5 · 520 KB",
        snapshotBadge = "2",
        historyBadge = "27",
    ),
    PreviewDatabaseCardItem(
        index = 4,
        name = "离线备份库",
        source = VaultSourceFilter.LOCAL,
        subtitle = "本地数据库 · MDBX 2",
        path = "外部文档目录 / offline-backup.mdbx",
        isDefault = false,
        statusPills = listOf(
            StatusPillSpec("已就绪", Icons.Rounded.CheckCircle, subtle = true),
        ),
        supportsSync = false,
        infoSupporting = "19 / 3 · 148 KB",
        snapshotBadge = "1",
        historyBadge = "6",
    ),
)

private val FictionalKeePassDatabases = listOf(
    PreviewDatabaseCardItem(
        index = 1,
        name = "日常密码库",
        source = VaultSourceFilter.LOCAL,
        subtitle = "本地数据库 · KDBX 4 · AES-256",
        path = null,
        isDefault = true,
        statusPills = listOf(
            StatusPillSpec("默认", Icons.Rounded.Star, emphasized = true),
            StatusPillSpec("已验证", Icons.Rounded.VerifiedUser),
            StatusPillSpec("142 ms", subtle = true),
        ),
        supportsSync = false,
        infoSupporting = "AES-256 · Argon2id",
    ),
    PreviewDatabaseCardItem(
        index = 2,
        name = "家庭共享库",
        source = VaultSourceFilter.WEBDAV,
        subtitle = "WebDAV · KDBX 4 · ChaCha20",
        path = "https://vault.example.invalid/kdbx/family.kdbx",
        isDefault = false,
        statusPills = listOf(
            StatusPillSpec("已同步", Icons.Rounded.Sync),
        ),
        supportsSync = true,
        infoSupporting = "ChaCha20 · Argon2d",
        keepassSyncSupporting = "已同步",
    ),
    PreviewDatabaseCardItem(
        index = 3,
        name = "开发示例库",
        source = VaultSourceFilter.ONEDRIVE,
        subtitle = "OneDrive · KDBX 4 · AES-256",
        path = "OneDrive / KeePass / dev-sandbox.kdbx",
        isDefault = false,
        statusPills = listOf(
            StatusPillSpec("已同步", Icons.Rounded.Sync),
        ),
        supportsSync = true,
        infoSupporting = "AES-256 · Argon2id",
        keepassSyncSupporting = "已同步",
    ),
    PreviewDatabaseCardItem(
        index = 4,
        name = "离线归档库",
        source = VaultSourceFilter.LOCAL,
        subtitle = "本地数据库 · KDBX 4 · AES-256",
        path = null,
        isDefault = false,
        statusPills = listOf(
            StatusPillSpec("已验证", Icons.Rounded.VerifiedUser),
            StatusPillSpec("168 ms", subtle = true),
        ),
        supportsSync = false,
        infoSupporting = "AES-256 · Argon2id",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatabaseExpansionPreviewScreen(
    options: DatabaseExpansionOptions,
    onBack: () -> Unit,
) {
    val motionEnabled = options.isMotionEnabled()
    val timeScale = options.effectiveTimeScale.let { if (it > 0f) it else 1f }
    val allItems = remember(options.kind) {
        when (options.kind) {
            DatabaseExpansionKind.MDBX -> FictionalMdbxDatabases
            DatabaseExpansionKind.KEEPASS -> FictionalKeePassDatabases
        }
    }
    var selectedFilter by remember(options.kind) { mutableStateOf<VaultSourceFilter?>(null) }
    val visibleItems = remember(allItems, selectedFilter) {
        if (selectedFilter == null) allItems else allItems.filter { it.source == selectedFilter }
    }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .testTag(DatabaseExpansionTestTags.ROOT),
    ) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = motionPageBackgroundColor(),
            topBar = {
                MotionTopAppBar(
                    title = {
                        Text(
                            text = options.kind.titleZh,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        MotionTonalIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            motionEnabled = motionEnabled,
                            onClick = onBack,
                            modifier = Modifier.testTag(DatabaseExpansionTestTags.BACK),
                        )
                    },
                    actions = {
                        MotionTonalIconButton(
                            icon = Icons.Rounded.Sync,
                            contentDescription = "同步全部",
                            motionEnabled = motionEnabled,
                            onClick = {},
                            modifier = Modifier.testTag(DatabaseExpansionTestTags.TOP_SYNC),
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
            floatingActionButton = {
                MotionExpressiveFab(
                    icon = Icons.Rounded.Add,
                    contentDescription = "添加数据库",
                    motionEnabled = motionEnabled,
                    onClick = {},
                    modifier = Modifier.testTag(DatabaseExpansionTestTags.ADD_FAB),
                )
            },
        ) { paddingValues ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                val horizontalPadding = when {
                    maxWidth >= 840.dp -> 24.dp
                    maxWidth >= 600.dp -> 20.dp
                    else -> 16.dp
                }
                val maxListWidth = if (maxWidth >= 600.dp) 680.dp else Dp.Unspecified

                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxHeight()
                            .then(if (maxListWidth != Dp.Unspecified) Modifier.widthIn(max = maxListWidth) else Modifier)
                            .fillMaxWidth()
                            .testTag(DatabaseExpansionTestTags.LIST),
                        contentPadding = PaddingValues(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = 8.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "source_filter_bar") {
                            SourceFilterBar(
                                allItems = allItems,
                                selected = selectedFilter,
                                motionEnabled = motionEnabled,
                                timeScale = timeScale,
                                onSelect = { selectedFilter = it },
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                            )
                        }
                        item(key = "section_header") {
                            MotionSectionHeader(
                                title = selectedFilter?.label ?: "全部数据库",
                                badgeText = visibleItems.size.toString(),
                            )
                        }
                        // No Modifier.animateItem(): cards below move in exact pixel lockstep with
                        // the expanding card's single-measured height instead of jumping and gliding back.
                        items(visibleItems, key = { it.index }) { item ->
                            ExpandableDatabaseVaultCard(
                                kind = options.kind,
                                item = item,
                                motionEnabled = motionEnabled,
                                timeScale = timeScale,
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
private fun SourceFilterBar(
    allItems: List<PreviewDatabaseCardItem>,
    selected: VaultSourceFilter?,
    motionEnabled: Boolean,
    timeScale: Float,
    onSelect: (VaultSourceFilter?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val colorSpec = scaledEffectsColorSpec(motionEnabled, timeScale)
    val options = remember(allItems) {
        listOf(
            Triple<VaultSourceFilter?, String, ImageVector>(null, "全部", Icons.Rounded.Apps) to allItems.size,
            Triple<VaultSourceFilter?, String, ImageVector>(
                VaultSourceFilter.LOCAL,
                VaultSourceFilter.LOCAL.label,
                VaultSourceFilter.LOCAL.icon,
            ) to allItems.count { it.source == VaultSourceFilter.LOCAL },
            Triple<VaultSourceFilter?, String, ImageVector>(
                VaultSourceFilter.WEBDAV,
                VaultSourceFilter.WEBDAV.label,
                VaultSourceFilter.WEBDAV.icon,
            ) to allItems.count { it.source == VaultSourceFilter.WEBDAV },
            Triple<VaultSourceFilter?, String, ImageVector>(
                VaultSourceFilter.ONEDRIVE,
                VaultSourceFilter.ONEDRIVE.label,
                VaultSourceFilter.ONEDRIVE.icon,
            ) to allItems.count { it.source == VaultSourceFilter.ONEDRIVE },
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, (meta, count) ->
            val (value, label, icon) = meta
            val isSelected = value == selected
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val radii = if (isSelected) {
                MotionCornerRadii.uniform(22.dp)
            } else {
                MotionCornerRadii.horizontalConnected(
                    first = index == 0,
                    last = index == options.lastIndex,
                    outer = 22.dp,
                    inner = 8.dp,
                )
            }
            val shape = rememberScaledInteractiveShape(
                radii = radii,
                pressed = pressed,
                motionEnabled = motionEnabled,
                timeScale = timeScale,
                pressedRadius = 12.dp,
            )
            val bg by animateColorAsState(
                targetValue = if (isSelected) colors.primary else motionCardSurfaceColor(),
                animationSpec = colorSpec,
                label = "dbFilterBg_$index",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                animationSpec = colorSpec,
                label = "dbFilterFg_$index",
            )

            Surface(
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .testTag(DatabaseExpansionTestTags.filter(value?.key ?: "all"))
                    .semantics { this.selected = isSelected }
                    .clip(shape)
                    .clickable(
                        role = Role.Tab,
                        interactionSource = interactionSource,
                        indication = ripple(color = if (isSelected) colors.onPrimary else colors.primary),
                        onClick = { onSelect(value) },
                    ),
                shape = shape,
                color = bg,
                contentColor = fg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    if (count > 0) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = fg.copy(alpha = if (isSelected) 0.85f else 0.72f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpandableDatabaseVaultCard(
    kind: DatabaseExpansionKind,
    item: PreviewDatabaseCardItem,
    motionEnabled: Boolean,
    timeScale: Float,
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember(kind, item.index) { mutableStateOf(false) }

    // Created unconditionally at initial collapsed composition so the first tap always animates.
    val clock = rememberDatabaseCardExpansionClock(
        expanded = expanded,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
    )
    val colorSpec = scaledEffectsColorSpec(motionEnabled, timeScale)

    val cardBg by animateColorAsState(
        targetValue = motionTintedCardSurfaceColor(
            emphasized = item.isDefault,
            expanded = expanded,
        ),
        animationSpec = colorSpec,
        label = "dbCardBg_${item.index}",
    )
    val innerTileBg by animateColorAsState(
        targetValue = tintedInnerTileColor(emphasized = item.isDefault),
        animationSpec = colorSpec,
        label = "dbInnerTileBg_${item.index}",
    )

    val headerInteractionSource = remember { MutableInteractionSource() }
    val headerPressed by headerInteractionSource.collectIsPressedAsState()
    val cardShape = rememberScaledInteractiveShape(
        radii = MotionCornerRadii.uniform(if (expanded) 28.dp else 24.dp),
        pressed = headerPressed,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
        pressedRadius = 18.dp,
        spatialStiffness = if (headerPressed) 1400f else DB_CARD_SPATIAL_STIFFNESS,
    )

    val (collapsedPolygon, expandedPolygon) = when {
        item.isDefault -> MaterialShapes.Clover4Leaf to MaterialShapes.Sunny
        item.isRemote -> MaterialShapes.Cookie6Sided to MaterialShapes.Cookie9Sided
        else -> MaterialShapes.Circle to MaterialShapes.Cookie6Sided
    }
    val medallionBg = when {
        item.isDefault -> colors.primaryContainer
        item.isRemote -> colors.secondaryContainer
        else -> colors.primaryContainer.copy(alpha = 0.72f)
    }
    val medallionFg = when {
        item.isDefault -> colors.onPrimaryContainer
        item.isRemote -> colors.onSecondaryContainer
        else -> colors.onPrimaryContainer
    }
    val medallionIcon = when (kind) {
        DatabaseExpansionKind.MDBX -> item.source.icon
        DatabaseExpansionKind.KEEPASS -> when (item.source) {
            VaultSourceFilter.WEBDAV -> Icons.Rounded.CloudSync
            VaultSourceFilter.ONEDRIVE -> Icons.Rounded.Cloud
            VaultSourceFilter.LOCAL -> Icons.Rounded.Shield
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(DatabaseExpansionTestTags.card(item.index))
            .semantics {
                stateDescription = clock.progressStateDescription()
            }
            .clip(cardShape)
            .indication(headerInteractionSource, ripple(color = colors.primary)),
        shape = cardShape,
        color = cardBg,
        contentColor = colors.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Persistent header: single-measured editorial title + supporting metadata + status pills
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(DatabaseExpansionTestTags.header(item.index))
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
                    DatabaseCardMorphingMedallion(
                        icon = medallionIcon,
                        containerColor = medallionBg,
                        contentColor = medallionFg,
                        clock = clock,
                        fromPolygon = collapsedPolygon,
                        toPolygon = expandedPolygon,
                        size = 44.dp,
                        iconSize = 21.dp,
                        modifier = Modifier
                            .semantics(mergeDescendants = true) {}
                            .testTag(DatabaseExpansionTestTags.medallion(item.index)),
                    )

                    Text(
                        text = item.name,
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
                            .databaseCardIdentityMotion(clock, title = true)
                            .semantics(mergeDescendants = true) {}
                            .testTag(DatabaseExpansionTestTags.title(item.index)),
                    )

                    DatabaseCardToggleButton(
                        expanded = expanded,
                        clock = clock,
                        onClick = { expanded = !expanded },
                        modifier = Modifier.testTag(DatabaseExpansionTestTags.toggle(item.index)),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.subtitle,
                        modifier = Modifier.databaseCardIdentityMotion(clock, depth = 0),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!item.path.isNullOrBlank()) {
                        Text(
                            text = item.path,
                            modifier = Modifier.databaseCardIdentityMotion(clock, depth = 1),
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
                        .databaseCardIdentityMotion(clock, depth = 2),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    item.statusPills.forEach { pill ->
                        VaultStatusPill(pill)
                    }
                }
            }

            // Single-layer measured height reveal on the exact same spatial clock.
            DatabaseCardExpandableBody(
                clock = clock,
                interactive = expanded,
                modifier = Modifier.testTag(DatabaseExpansionTestTags.body(item.index)),
            ) {
                ExpandedCardContent(
                    kind = kind,
                    item = item,
                    clock = clock,
                    innerTileBg = innerTileBg,
                    motionEnabled = motionEnabled,
                    timeScale = timeScale,
                )
            }
        }
    }
}

@Composable
private fun ExpandedCardContent(
    kind: DatabaseExpansionKind,
    item: PreviewDatabaseCardItem,
    clock: DatabaseCardExpansionClock,
    innerTileBg: Color,
    motionEnabled: Boolean,
    timeScale: Float,
) {
    val colors = MaterialTheme.colorScheme
    val primaryLabel: String
    val primaryIcon: ImageVector
    val primaryTag: String
    val secondaryActions: List<SecondaryActionSpec>
    val innerRows: List<InnerRowSpec>

    when (kind) {
        DatabaseExpansionKind.MDBX -> {
            if (item.supportsSync) {
                primaryLabel = "同步"
                primaryIcon = Icons.Rounded.Sync
                primaryTag = DatabaseExpansionTestTags.actionSync(item.index)
            } else {
                primaryLabel = "数据库信息"
                primaryIcon = Icons.Rounded.Tune
                primaryTag = DatabaseExpansionTestTags.actionPrimary(item.index)
            }
            secondaryActions = buildList {
                add(
                    SecondaryActionSpec(
                        icon = Icons.Outlined.Folder,
                        contentDescription = "原生浏览",
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                        testTag = DatabaseExpansionTestTags.actionNative(item.index),
                    ),
                )
                if (!item.isDefault) {
                    add(
                        SecondaryActionSpec(
                            icon = Icons.Outlined.StarOutline,
                            contentDescription = "设为默认",
                            containerColor = innerTileBg,
                            contentColor = colors.primary,
                            testTag = DatabaseExpansionTestTags.actionDefault(item.index),
                        ),
                    )
                }
                add(
                    SecondaryActionSpec(
                        icon = Icons.Outlined.Delete,
                        contentDescription = "删除",
                        containerColor = innerTileBg,
                        contentColor = colors.error,
                        rippleColor = colors.error,
                        testTag = DatabaseExpansionTestTags.actionDelete(item.index),
                    ),
                )
            }
            innerRows = listOf(
                InnerRowSpec(
                    title = "数据库信息",
                    icon = Icons.Outlined.Info,
                    supporting = item.infoSupporting,
                    accentIcon = true,
                    testTag = DatabaseExpansionTestTags.info(item.index),
                ),
                InnerRowSpec(
                    title = "对象快照",
                    icon = Icons.Outlined.Restore,
                    trailingBadge = item.snapshotBadge,
                    testTag = DatabaseExpansionTestTags.snapshots(item.index),
                ),
                InnerRowSpec(
                    title = "提交历史",
                    icon = Icons.Outlined.History,
                    trailingBadge = item.historyBadge,
                    testTag = DatabaseExpansionTestTags.history(item.index),
                ),
            )
        }
        DatabaseExpansionKind.KEEPASS -> {
            primaryLabel = "浏览数据库"
            primaryIcon = Icons.Rounded.AccountTree
            primaryTag = DatabaseExpansionTestTags.actionPrimary(item.index)
            secondaryActions = buildList {
                if (item.supportsSync) {
                    add(
                        SecondaryActionSpec(
                            icon = Icons.Rounded.Sync,
                            contentDescription = "立即同步",
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                            testTag = DatabaseExpansionTestTags.actionSync(item.index),
                        ),
                    )
                }
                if (!item.isDefault) {
                    add(
                        SecondaryActionSpec(
                            icon = Icons.Outlined.StarOutline,
                            contentDescription = "设为默认",
                            containerColor = innerTileBg,
                            contentColor = colors.primary,
                            testTag = DatabaseExpansionTestTags.actionDefault(item.index),
                        ),
                    )
                }
                add(
                    SecondaryActionSpec(
                        icon = Icons.Outlined.Delete,
                        contentDescription = "移除数据库",
                        containerColor = innerTileBg,
                        contentColor = colors.error,
                        rippleColor = colors.error,
                        testTag = DatabaseExpansionTestTags.actionDelete(item.index),
                    ),
                )
            }
            innerRows = buildList {
                add(
                    InnerRowSpec(
                        title = "详情",
                        icon = Icons.Outlined.Info,
                        supporting = item.infoSupporting,
                        accentIcon = true,
                        testTag = DatabaseExpansionTestTags.info(item.index),
                    ),
                )
                if (item.isRemote) {
                    add(
                        InnerRowSpec(
                            title = "立即同步",
                            icon = Icons.Outlined.Sync,
                            supporting = item.keepassSyncSupporting,
                            testTag = DatabaseExpansionTestTags.remoteSyncRow(item.index),
                        ),
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Stage 0: Connected M3E action bar (responsive single-row / two-tier at large font scales)
        ConnectedVaultActionBar(
            primaryLabel = primaryLabel,
            primaryIcon = primaryIcon,
            primaryTag = primaryTag,
            secondaryActions = secondaryActions,
            motionEnabled = motionEnabled,
            timeScale = timeScale,
            modifier = Modifier.databaseCardActionEntrance(clock, stage = 0),
        )

        // Stage 1: Grouped inner menu rows
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .databaseCardActionEntrance(clock, stage = 1),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            innerRows.forEachIndexed { rowIndex, row ->
                VaultInnerMenuRow(
                    title = row.title,
                    icon = row.icon,
                    supporting = row.supporting,
                    trailingBadge = row.trailingBadge,
                    first = rowIndex == 0,
                    last = rowIndex == innerRows.lastIndex,
                    accentIcon = row.accentIcon,
                    containerColor = innerTileBg,
                    motionEnabled = motionEnabled,
                    timeScale = timeScale,
                    modifier = Modifier.testTag(row.testTag),
                )
            }
        }
    }
}

@Composable
private fun VaultStatusPill(pill: StatusPillSpec) {
    val colors = MaterialTheme.colorScheme
    val container = when {
        pill.emphasized -> colors.primaryContainer
        pill.subtle -> colors.surfaceContainerHighest.copy(alpha = 0.62f)
        else -> colors.secondaryContainer.copy(alpha = 0.78f)
    }
    val content = when {
        pill.emphasized -> colors.onPrimaryContainer
        pill.subtle -> colors.onSurfaceVariant
        else -> colors.onSecondaryContainer
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pill.icon != null) {
                Icon(pill.icon, contentDescription = null, modifier = Modifier.size(14.dp))
            }
            Text(
                text = pill.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Immutable
private data class SecondaryActionSpec(
    val icon: ImageVector,
    val contentDescription: String,
    val containerColor: Color,
    val contentColor: Color,
    val rippleColor: Color = Color.Unspecified,
    val testTag: String,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectedVaultActionBar(
    primaryLabel: String,
    primaryIcon: ImageVector,
    primaryTag: String,
    secondaryActions: List<SecondaryActionSpec>,
    motionEnabled: Boolean,
    timeScale: Float,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = ButtonGroupDefaults.ConnectedSpaceBetween
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val measuredPrimary = remember(textMeasurer, primaryLabel, labelStyle) {
        textMeasurer.measure(
            text = AnnotatedString(primaryLabel),
            style = labelStyle,
            maxLines = 1,
            softWrap = false,
        )
    }
    val singleLineTextWidth = with(density) { measuredPrimary.size.width.toDp() }
    val singleLineTextHeight = with(density) { measuredPrimary.size.height.toDp() }
    val singleRowHeight = maxOf(48.dp, maxOf(19.dp, singleLineTextHeight) + 22.dp)
    val iconButtonWidth = singleRowHeight
    val primarySingleLineWidth = singleLineTextWidth + 28.dp + 27.dp + 8.dp

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val secondaryRowMinWidth = (iconButtonWidth * secondaryActions.size) + (spacing * secondaryActions.size)
        val fitsSingleRow = primarySingleLineWidth + secondaryRowMinWidth <= maxWidth

        if (fitsSingleRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConnectedPrimaryButton(
                    label = primaryLabel,
                    icon = primaryIcon,
                    radii = MotionCornerRadii.horizontalConnected(first = true, last = false),
                    motionEnabled = motionEnabled,
                    timeScale = timeScale,
                    minHeight = singleRowHeight,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .height(singleRowHeight)
                        .testTag(primaryTag),
                )
                secondaryActions.forEachIndexed { index, action ->
                    ConnectedIconActionButton(
                        icon = action.icon,
                        contentDescription = action.contentDescription,
                        radii = MotionCornerRadii.horizontalConnected(
                            first = false,
                            last = index == secondaryActions.lastIndex,
                        ),
                        containerColor = action.containerColor,
                        contentColor = action.contentColor,
                        rippleColor = if (action.rippleColor == Color.Unspecified) colors.primary else action.rippleColor,
                        motionEnabled = motionEnabled,
                        timeScale = timeScale,
                        minHeight = singleRowHeight,
                        modifier = Modifier
                            .width(iconButtonWidth)
                            .height(singleRowHeight)
                            .testTag(action.testTag),
                    )
                }
            }
        } else {
            val secondaryRowHeight = 48.dp
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                ConnectedPrimaryButton(
                    label = primaryLabel,
                    icon = primaryIcon,
                    radii = MotionCornerRadii.vertical(first = true, last = false, outer = 24.dp, inner = 8.dp),
                    motionEnabled = motionEnabled,
                    timeScale = timeScale,
                    minHeight = 48.dp,
                    maxLines = Int.MAX_VALUE,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(primaryTag),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    secondaryActions.forEachIndexed { index, action ->
                        Box(modifier = Modifier.weight(1f)) {
                            ConnectedIconActionButton(
                                icon = action.icon,
                                contentDescription = action.contentDescription,
                                radii = MotionCornerRadii(
                                    topStart = 8.dp,
                                    topEnd = 8.dp,
                                    bottomStart = if (index == 0) 24.dp else 8.dp,
                                    bottomEnd = if (index == secondaryActions.lastIndex) 24.dp else 8.dp,
                                ),
                                containerColor = action.containerColor,
                                contentColor = action.contentColor,
                                rippleColor = if (action.rippleColor == Color.Unspecified) colors.primary else action.rippleColor,
                                motionEnabled = motionEnabled,
                                timeScale = timeScale,
                                minHeight = secondaryRowHeight,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(secondaryRowHeight)
                                    .testTag(action.testTag),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectedPrimaryButton(
    label: String,
    icon: ImageVector,
    radii: MotionCornerRadii,
    motionEnabled: Boolean,
    timeScale: Float,
    minHeight: Dp,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberScaledInteractiveShape(
        radii = radii,
        pressed = pressed,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1400f / (timeScale * timeScale))
        } else {
            snap()
        },
        label = "dbPrimaryBtnScale",
    )

    Surface(
        modifier = modifier
            .heightIn(min = minHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onClickLabel = label,
                onClick = {},
            ),
        shape = shape,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ConnectedIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    radii: MotionCornerRadii,
    containerColor: Color,
    contentColor: Color,
    rippleColor: Color,
    motionEnabled: Boolean,
    timeScale: Float,
    minHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberScaledInteractiveShape(
        radii = radii,
        pressed = pressed,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1400f / (timeScale * timeScale))
        } else {
            snap()
        },
        label = "dbIconBtnScale",
    )

    Surface(
        modifier = modifier
            .heightIn(min = minHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = rippleColor),
                onClickLabel = contentDescription,
                onClick = {},
            ),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun VaultInnerMenuRow(
    title: String,
    icon: ImageVector,
    supporting: String?,
    trailingBadge: String?,
    first: Boolean,
    last: Boolean,
    accentIcon: Boolean,
    containerColor: Color,
    motionEnabled: Boolean,
    timeScale: Float,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberScaledInteractiveShape(
        radii = MotionCornerRadii.vertical(first = first, last = last, outer = 20.dp, inner = 6.dp),
        pressed = pressed,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
        pressedRadius = 12.dp,
    )
    val iconColor = if (accentIcon) colors.primary else colors.onSurfaceVariant
    val iconBg = if (accentIcon) {
        colors.primaryContainer.copy(alpha = 0.55f)
    } else {
        colors.secondaryContainer.copy(alpha = 0.45f)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onClick = {},
            ),
        shape = shape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = RoundedCornerShape(10.dp),
                color = iconBg,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
                if (!supporting.isNullOrBlank()) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            if (!trailingBadge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                ) {
                    Text(
                        text = trailingBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.68f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun tintedInnerTileColor(emphasized: Boolean): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return if (emphasized) {
        if (dark) {
            lerp(scheme.surfaceContainer, scheme.primaryContainer, 0.34f)
        } else {
            lerp(scheme.surfaceContainerLowest, scheme.primaryContainer, 0.36f)
        }
    } else {
        motionInnerTileColor()
    }
}
