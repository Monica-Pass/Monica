package design.monica.details.motion

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class PreviewVaultSource(val label: String, val icon: ImageVector) {
    LOCAL("本地数据库", Icons.Rounded.Storage),
    WEBDAV("WebDAV", Icons.Rounded.CloudSync),
    ONEDRIVE("OneDrive", Icons.Rounded.Cloud),
}

private data class PreviewVaultFixture(
    val id: Long,
    val name: String,
    val source: PreviewVaultSource,
    val cryptoSummary: String,
    val statusText: String,
    val isDefault: Boolean = false,
)

private val FictionalKeePassVaults = listOf(
    PreviewVaultFixture(
        id = 1L,
        name = "日常演示库",
        source = PreviewVaultSource.LOCAL,
        cryptoSummary = "本地数据库 · KDBX 4 · AES-256",
        statusText = "内部加密存储",
        isDefault = true,
    ),
    PreviewVaultFixture(
        id = 2L,
        name = "离线归档库",
        source = PreviewVaultSource.LOCAL,
        cryptoSummary = "本地数据库 · KDBX 4 · ChaCha20",
        statusText = "外部文档目录",
    ),
    PreviewVaultFixture(
        id = 3L,
        name = "云端示例库",
        source = PreviewVaultSource.WEBDAV,
        cryptoSummary = "WebDAV · KDBX 4 · AES-256",
        statusText = "已同步 · 示例只读",
    ),
)

private enum class PreviewKdbxVersion(val label: String) {
    KDBX4("KDBX 4"),
    KDBX3("KDBX 3"),
}

private enum class PreviewCipher(val label: String) {
    AES("AES-256"),
    CHACHA20("ChaCha20"),
    TWOFISH("Twofish"),
}

private enum class PreviewKdf(val label: String) {
    ARGON2D("Argon2d"),
    ARGON2ID("Argon2id"),
    AES_KDF("AES-KDF"),
}

private enum class PreviewStorageLocation {
    INTERNAL,
    EXTERNAL,
}

private data class PreviewFilterTab(
    val value: PreviewVaultSource?,
    val label: String,
    val icon: ImageVector,
    val count: Int,
)

@Composable
fun KeePassCreateMotionFlowScreen(
    options: CreateMotionOptions,
    onExitFlow: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val motionEnabled = createMotionEnabled(options.reduceMotion)

    var page by remember { mutableStateOf(CreateMotionPage.MANAGER) }
    var formSessionId by remember { mutableLongStateOf(0L) }
    var sheetResetToken by remember { mutableLongStateOf(0L) }
    var showSourceSheet by remember { mutableStateOf(options.start == CreateMotionStart.SHEET) }
    var launchedFromSheet by remember { mutableStateOf(false) }
    var selectedSource by remember { mutableStateOf<PreviewVaultSource?>(null) }
    val listState = rememberLazyListState()

    fun enterCreate(fromSheet: Boolean) {
        // Logically close the sheet so returning never re-opens it, while keeping its non-sensitive
        // visual layer intact inside the pointer-blocked receding backdrop during enter.
        showSourceSheet = false
        launchedFromSheet = fromSheet
        formSessionId++
        page = CreateMotionPage.CREATE
    }

    fun dismissCreate() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        showSourceSheet = false
        launchedFromSheet = false
        sheetResetToken++
        page = CreateMotionPage.MANAGER
    }

    BackHandler(enabled = page == CreateMotionPage.CREATE) {
        dismissCreate()
    }
    BackHandler(enabled = page == CreateMotionPage.MANAGER && showSourceSheet) {
        showSourceSheet = false
    }

    val sheetVisuallyOpen = showSourceSheet || (page == CreateMotionPage.CREATE && launchedFromSheet)
    val sheetInteractive = page == CreateMotionPage.MANAGER && showSourceSheet

    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true },
    ) {
        KeePassCreateMotionHost(
            isCreatePage = page == CreateMotionPage.CREATE,
            formSessionId = formSessionId,
            variant = options.variant,
            reduceMotion = options.reduceMotion,
            pageBackgroundColor = motionPageBackgroundColor(),
            launchedFromSheet = launchedFromSheet,
            managerContent = {
                KeePassMotionManagerScreen(
                    vaults = FictionalKeePassVaults,
                    selectedSource = selectedSource,
                    onSelectSource = { selectedSource = it },
                    listState = listState,
                    motionEnabled = motionEnabled,
                    sheetVisuallyOpen = sheetVisuallyOpen,
                    sheetInteractive = sheetInteractive,
                    sheetResetToken = sheetResetToken,
                    onOpenSourceSheet = { showSourceSheet = true },
                    onDismissSourceSheet = { showSourceSheet = false },
                    onCreateLocalFromSheet = { enterCreate(fromSheet = true) },
                    onCreateLocalDirect = { enterCreate(fromSheet = false) },
                    onNavigateBack = onExitFlow,
                )
            },
            createContent = {
                KeePassMotionCreateFormScreen(
                    motionEnabled = motionEnabled,
                    onDismiss = ::dismissCreate,
                )
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KeePassMotionManagerScreen(
    vaults: List<PreviewVaultFixture>,
    selectedSource: PreviewVaultSource?,
    onSelectSource: (PreviewVaultSource?) -> Unit,
    listState: LazyListState,
    motionEnabled: Boolean,
    sheetVisuallyOpen: Boolean,
    sheetInteractive: Boolean,
    sheetResetToken: Long,
    onOpenSourceSheet: () -> Unit,
    onDismissSourceSheet: () -> Unit,
    onCreateLocalFromSheet: () -> Unit,
    onCreateLocalDirect: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val localCount = remember(vaults) { vaults.count { it.source == PreviewVaultSource.LOCAL } }
    val webDavCount = remember(vaults) { vaults.count { it.source == PreviewVaultSource.WEBDAV } }
    val oneDriveCount = remember(vaults) { vaults.count { it.source == PreviewVaultSource.ONEDRIVE } }
    val visibleVaults = remember(vaults, selectedSource) {
        if (selectedSource == null) vaults else vaults.filter { it.source == selectedSource }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag(CreateMotionTestTags.MANAGER),
    ) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = motionPageBackgroundColor(),
            topBar = {
                MotionTopAppBar(
                    title = {
                        Text(
                            text = "KeePass 数据库",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        MotionTonalIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            motionEnabled = motionEnabled,
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .testTag(CreateMotionTestTags.MANAGER_BACK),
                        )
                    },
                    actions = {
                        MotionTonalIconButton(
                            icon = Icons.Rounded.Sync,
                            contentDescription = "立即同步",
                            motionEnabled = motionEnabled,
                            onClick = {},
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
            floatingActionButton = {
                if (selectedSource == null) {
                    MotionExpressiveFab(
                        icon = Icons.Rounded.Add,
                        contentDescription = "添加数据库",
                        motionEnabled = motionEnabled,
                        onClick = onOpenSourceSheet,
                        modifier = Modifier.testTag(CreateMotionTestTags.ADD),
                    )
                }
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = if (selectedSource == null) 96.dp else 20.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "filter_bar") {
                            SourceFilterBar(
                                totalCount = vaults.size,
                                localCount = localCount,
                                webDavCount = webDavCount,
                                oneDriveCount = oneDriveCount,
                                selected = selectedSource,
                                motionEnabled = motionEnabled,
                                onSelect = onSelectSource,
                            )
                        }
                        item(key = "section_header") {
                            MotionSectionHeader(
                                title = selectedSource?.label ?: "全部数据库",
                                badgeText = visibleVaults.size.takeIf { it > 0 }?.toString(),
                            )
                        }
                        if (visibleVaults.isEmpty()) {
                            item(key = "empty_source") {
                                EmptySourceCard(source = selectedSource)
                            }
                        } else {
                            items(visibleVaults, key = { it.id }) { vault ->
                                VaultPreviewCard(vault = vault)
                            }
                        }
                    }
                }

                if (selectedSource != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = motionPageBackgroundColor(),
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            val stacked = maxWidth / LocalDensity.current.fontScale < 260.dp
                            val colors = MaterialTheme.colorScheme
                            val createAction: () -> Unit = {
                                if (selectedSource == PreviewVaultSource.LOCAL) {
                                    onCreateLocalDirect()
                                }
                            }
                            if (stacked) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(
                                        ButtonGroupDefaults.ConnectedSpaceBetween,
                                    ),
                                ) {
                                    MotionConnectedActionButton(
                                        label = "打开",
                                        icon = Icons.Rounded.FolderOpen,
                                        radii = MotionCornerRadii.vertical(first = true, last = false, outer = 28.dp, inner = 8.dp),
                                        motionEnabled = motionEnabled,
                                        minHeight = 54.dp,
                                        containerColor = colors.secondaryContainer,
                                        contentColor = colors.onSecondaryContainer,
                                        onClick = {},
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    MotionConnectedActionButton(
                                        label = "新建",
                                        icon = Icons.Rounded.Add,
                                        radii = MotionCornerRadii.vertical(first = false, last = true, outer = 28.dp, inner = 8.dp),
                                        motionEnabled = motionEnabled,
                                        minHeight = 54.dp,
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary,
                                        onClick = createAction,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(
                                        ButtonGroupDefaults.ConnectedSpaceBetween,
                                    ),
                                ) {
                                    MotionConnectedActionButton(
                                        label = "打开",
                                        icon = Icons.Rounded.FolderOpen,
                                        radii = MotionCornerRadii.horizontalConnected(first = true, last = false, outer = 28.dp, inner = 8.dp),
                                        motionEnabled = motionEnabled,
                                        minHeight = 54.dp,
                                        containerColor = colors.secondaryContainer,
                                        contentColor = colors.onSecondaryContainer,
                                        onClick = {},
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                    MotionConnectedActionButton(
                                        label = "新建",
                                        icon = Icons.Rounded.Add,
                                        radii = MotionCornerRadii.horizontalConnected(first = false, last = true, outer = 28.dp, inner = 8.dp),
                                        motionEnabled = motionEnabled,
                                        minHeight = 54.dp,
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary,
                                        onClick = createAction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        androidx.compose.runtime.key(sheetResetToken) {
            StorageLocationSheetOverlay(
                visible = sheetVisuallyOpen,
                interactive = sheetInteractive,
                localCount = localCount,
                webDavCount = webDavCount,
                oneDriveCount = oneDriveCount,
                motionEnabled = motionEnabled,
                onDismiss = onDismissSourceSheet,
                onCreateLocal = onCreateLocalFromSheet,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SourceFilterBar(
    totalCount: Int,
    localCount: Int,
    webDavCount: Int,
    oneDriveCount: Int,
    selected: PreviewVaultSource?,
    motionEnabled: Boolean,
    onSelect: (PreviewVaultSource?) -> Unit,
) {
    val tabs = listOf(
        PreviewFilterTab(null, "全部", Icons.Rounded.Apps, totalCount),
        PreviewFilterTab(PreviewVaultSource.LOCAL, "本地数据库", Icons.Rounded.Storage, localCount),
        PreviewFilterTab(PreviewVaultSource.WEBDAV, "WebDAV", Icons.Rounded.CloudSync, webDavCount),
        PreviewFilterTab(PreviewVaultSource.ONEDRIVE, "OneDrive", Icons.Rounded.Cloud, oneDriveCount),
    )
    val colors = MaterialTheme.colorScheme
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = tab.value == selected
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val radii = if (isSelected) {
                MotionCornerRadii.uniform(22.dp)
            } else {
                MotionCornerRadii.horizontalConnected(
                    first = index == 0,
                    last = index == tabs.lastIndex,
                    outer = 22.dp,
                    inner = 8.dp,
                )
            }
            val shape = rememberMotionInteractiveShape(
                radii = radii,
                pressed = pressed,
                motionEnabled = motionEnabled,
                pressedRadius = 12.dp,
            )
            val scale by animateFloatAsState(
                targetValue = if (pressed) 0.95f else 1f,
                animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                label = "motionFilterScale_$index",
            )
            val bg by animateColorAsState(
                targetValue = if (isSelected) colors.primary else motionCardSurfaceColor(),
                animationSpec = colorSpec,
                label = "motionFilterBg_$index",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                animationSpec = colorSpec,
                label = "motionFilterFg_$index",
            )

            Surface(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .semantics { this.selected = isSelected }
                    .clip(shape)
                    .clickable(
                        role = Role.Tab,
                        interactionSource = interactionSource,
                        indication = ripple(color = if (isSelected) colors.onPrimary else colors.primary),
                        onClick = { onSelect(tab.value) },
                    ),
                shape = shape,
                color = bg,
                contentColor = fg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                    )
                    if (tab.count > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) {
                                colors.onPrimary.copy(alpha = 0.22f)
                            } else {
                                colors.surfaceContainerHighest.copy(alpha = 0.72f)
                            },
                            contentColor = fg,
                        ) {
                            Text(
                                text = tab.count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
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
private fun VaultPreviewCard(vault: PreviewVaultFixture) {
    val colors = MaterialTheme.colorScheme
    val isRemote = vault.source != PreviewVaultSource.LOCAL
    val badgeShape = when {
        vault.isDefault -> MaterialShapes.Clover4Leaf.toShape()
        isRemote -> MaterialShapes.Cookie6Sided.toShape()
        else -> MaterialShapes.Circle.toShape()
    }
    val badgeBg = when {
        vault.isDefault -> colors.primaryContainer
        isRemote -> colors.secondaryContainer
        else -> colors.primaryContainer.copy(alpha = 0.72f)
    }
    val badgeFg = when {
        vault.isDefault -> colors.onPrimaryContainer
        isRemote -> colors.onSecondaryContainer
        else -> colors.onPrimaryContainer
    }
    val icon = when (vault.source) {
        PreviewVaultSource.WEBDAV -> Icons.Rounded.CloudSync
        PreviewVaultSource.ONEDRIVE -> Icons.Rounded.Cloud
        PreviewVaultSource.LOCAL -> Icons.Rounded.Shield
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = motionTintedCardSurfaceColor(emphasized = vault.isDefault),
        contentColor = colors.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MotionIconBadge(
                    icon = icon,
                    tint = badgeFg,
                    containerColor = badgeBg,
                    expressiveShape = badgeShape,
                    size = 44.dp,
                    iconSize = 21.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = vault.name,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                lineHeight = 25.sp,
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (vault.isDefault) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "默认",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = vault.cryptoSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = vault.statusText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 56.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptySourceCard(source: PreviewVaultSource?) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = motionCardSurfaceColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MotionIconBadge(
                icon = source?.icon ?: Icons.Rounded.Shield,
                tint = colors.onPrimaryContainer,
                containerColor = colors.primaryContainer,
                expressiveShape = MaterialShapes.Cookie7Sided.toShape(),
                size = 56.dp,
                iconSize = 26.dp,
            )
            Text(
                text = "暂无数据库",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * In-tree Material 3 Expressive storage location sheet replicating `DatabaseManagementSourceActionSheet`.
 * Staying in-tree prevents abrupt Dialog window teardown when handing off from "新建" into the
 * Create KeePass Database transition while blocking further sheet touches immediately on selection.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StorageLocationSheetOverlay(
    visible: Boolean,
    interactive: Boolean,
    localCount: Int,
    webDavCount: Int,
    oneDriveCount: Int,
    motionEnabled: Boolean,
    onDismiss: () -> Unit,
    onCreateLocal: () -> Unit,
) {
    val progress = remember { Animatable(if (visible) 1f else 0f) }

    LaunchedEffect(visible, motionEnabled) {
        val target = if (visible) 1f else 0f
        if (!motionEnabled) {
            progress.snapTo(target)
        } else if (progress.value != target) {
            progress.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = if (visible) 420f else 520f,
                    visibilityThreshold = 0.001f,
                ),
            )
        }
    }

    val isSheetMounted by remember(motionEnabled, visible) {
        derivedStateOf { if (!motionEnabled) visible else (visible || progress.value > 0.001f) }
    }
    if (!isSheetMounted) return

    val colors = MaterialTheme.colorScheme
    val readSheetProgress: () -> Float = {
        if (!motionEnabled) (if (visible) 1f else 0f) else progress.value.coerceIn(0f, 1f)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(CreateMotionTestTags.SHEET_SCRIM)
                .graphicsLayer {
                    alpha = 0.34f * readSheetProgress()
                }
                .background(Color.Black)
                .then(
                    if (interactive) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        )
                    } else {
                        Modifier
                    },
                ),
        )

        // Sheet surface anchored at bottom
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .testTag(CreateMotionTestTags.SHEET)
                .graphicsLayer {
                    val p = readSheetProgress()
                    translationY = size.height * (1f - p)
                    alpha = motionSmoothstep(0.0f, 0.25f, p)
                }
                .then(
                    if (!interactive) {
                        Modifier.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = motionPageBackgroundColor(),
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    BottomSheetDefaults.DragHandle()
                }
                Text(
                    text = "存储位置",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )

                SourceActionSheetCard(
                    title = "本地数据库",
                    subtitle = "$localCount 个数据库",
                    icon = Icons.Rounded.Storage,
                    iconShape = MaterialShapes.Clover4Leaf.toShape(),
                    iconContainerColor = colors.primaryContainer,
                    iconContentColor = colors.onPrimaryContainer,
                    openTag = CreateMotionTestTags.OPEN_LOCAL,
                    createTag = CreateMotionTestTags.CREATE_LOCAL,
                    motionEnabled = motionEnabled,
                    buttonsEnabled = true,
                    onOpen = {},
                    onCreate = { if (interactive) onCreateLocal() },
                )
                SourceActionSheetCard(
                    title = "WebDAV",
                    subtitle = "$webDavCount 个数据库",
                    icon = Icons.Rounded.CloudSync,
                    iconShape = MaterialShapes.Cookie6Sided.toShape(),
                    iconContainerColor = colors.secondaryContainer,
                    iconContentColor = colors.onSecondaryContainer,
                    openTag = CreateMotionTestTags.OPEN_WEBDAV,
                    createTag = CreateMotionTestTags.CREATE_WEBDAV,
                    motionEnabled = motionEnabled,
                    buttonsEnabled = true,
                    onOpen = {},
                    onCreate = {},
                )
                SourceActionSheetCard(
                    title = "OneDrive",
                    subtitle = "$oneDriveCount 个数据库",
                    icon = Icons.Rounded.Cloud,
                    iconShape = MaterialShapes.Cookie7Sided.toShape(),
                    iconContainerColor = colors.tertiaryContainer,
                    iconContentColor = colors.onTertiaryContainer,
                    openTag = CreateMotionTestTags.OPEN_ONEDRIVE,
                    createTag = CreateMotionTestTags.CREATE_ONEDRIVE,
                    motionEnabled = motionEnabled,
                    buttonsEnabled = true,
                    onOpen = {},
                    onCreate = {},
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SourceActionSheetCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconShape: androidx.compose.ui.graphics.Shape,
    iconContainerColor: Color,
    iconContentColor: Color,
    openTag: String,
    createTag: String,
    motionEnabled: Boolean,
    buttonsEnabled: Boolean,
    onOpen: () -> Unit,
    onCreate: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val stacked = LocalDensity.current.fontScale > 1.35f

    MotionCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MotionIconBadge(
                    icon = icon,
                    tint = iconContentColor,
                    containerColor = iconContainerColor,
                    expressiveShape = iconShape,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            if (stacked) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    MotionConnectedActionButton(
                        label = "打开",
                        icon = Icons.Rounded.FolderOpen,
                        radii = MotionCornerRadii.vertical(first = true, last = false, outer = 22.dp, inner = 8.dp),
                        motionEnabled = motionEnabled,
                        enabled = buttonsEnabled,
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                        onClick = onOpen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(openTag),
                    )
                    MotionConnectedActionButton(
                        label = "新建",
                        icon = Icons.Rounded.Add,
                        radii = MotionCornerRadii.vertical(first = false, last = true, outer = 22.dp, inner = 8.dp),
                        motionEnabled = motionEnabled,
                        enabled = buttonsEnabled,
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        onClick = onCreate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(createTag),
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    MotionConnectedActionButton(
                        label = "打开",
                        icon = Icons.Rounded.FolderOpen,
                        radii = MotionCornerRadii.horizontalConnected(first = true, last = false),
                        motionEnabled = motionEnabled,
                        enabled = buttonsEnabled,
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                        onClick = onOpen,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag(openTag),
                    )
                    MotionConnectedActionButton(
                        label = "新建",
                        icon = Icons.Rounded.Add,
                        radii = MotionCornerRadii.horizontalConnected(first = false, last = true),
                        motionEnabled = motionEnabled,
                        enabled = buttonsEnabled,
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        onClick = onCreate,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag(createTag),
                    )
                }
            }
        }
    }
}

/**
 * Faithful standalone visual replica of `CreateKeePassDatabaseScreen` + `KeePassFormPage`.
 *
 * Security & preview guarantees:
 * - All form inputs live strictly in ephemeral `remember` (never `rememberSaveable`), so returning
 *   immediately clears values and focus.
 * - Never auto-focuses any input field (keyboard never auto-pops on entry).
 * - Bottom "创建" button stays permanently disabled (`enabled = false`) and never simulates success.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateMotionScope.KeePassMotionCreateFormScreen(
    motionEnabled: Boolean,
    onDismiss: () -> Unit,
) {
    // Ephemeral form state — strictly in-memory `remember`, never `rememberSaveable`.
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var useKeyFile by remember { mutableStateOf(false) }

    var cryptoExpanded by remember { mutableStateOf(false) }
    var formatVersion by remember { mutableStateOf(PreviewKdbxVersion.KDBX4) }
    var cipherAlgorithm by remember { mutableStateOf(PreviewCipher.AES) }
    var kdfAlgorithm by remember { mutableStateOf(PreviewKdf.ARGON2D) }
    var transformRounds by remember { mutableStateOf("8") }
    var memoryMb by remember { mutableStateOf("32") }
    var parallelism by remember { mutableStateOf("2") }

    var storageLocation by remember { mutableStateOf(PreviewStorageLocation.INTERNAL) }

    val availableCiphers = remember(formatVersion) {
        if (formatVersion == PreviewKdbxVersion.KDBX3) {
            listOf(PreviewCipher.AES, PreviewCipher.TWOFISH)
        } else {
            listOf(PreviewCipher.AES, PreviewCipher.CHACHA20, PreviewCipher.TWOFISH)
        }
    }
    val availableKdfs = remember(formatVersion) {
        if (formatVersion == PreviewKdbxVersion.KDBX3) {
            listOf(PreviewKdf.AES_KDF)
        } else {
            listOf(PreviewKdf.ARGON2D, PreviewKdf.ARGON2ID, PreviewKdf.AES_KDF)
        }
    }
    LaunchedEffect(formatVersion) {
        if (cipherAlgorithm !in availableCiphers) cipherAlgorithm = availableCiphers.first()
        if (kdfAlgorithm !in availableKdfs) kdfAlgorithm = availableKdfs.first()
    }

    val cryptoSummary = "${formatVersion.label} · ${cipherAlgorithm.label} · ${kdfAlgorithm.label}"
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val colors = MaterialTheme.colorScheme
    val credentialKeyboard = remember {
        KeyboardOptions.Default.copy(
            keyboardType = KeyboardType.Password,
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .testTag(CreateMotionTestTags.FORM),
        containerColor = motionPageBackgroundColor(),
        topBar = {
            MotionTopAppBar(
                modifier = Modifier.createFormSectionEntrance(stage = 0),
                title = {
                    Text(
                        text = "创建 KeePass 数据库",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    MotionTonalIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        motionEnabled = motionEnabled,
                        onClick = onDismiss,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .testTag(CreateMotionTestTags.BACK),
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            Surface(
                color = motionPageBackgroundColor(),
                modifier = Modifier.createFormSectionEntrance(stage = 2),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        // Preview-only: remains non-submittable and never simulates creation success.
                        Button(
                            onClick = {},
                            enabled = false,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag(CreateMotionTestTags.SUBMIT),
                        ) {
                            Text(
                                text = "创建",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Section 1: Database identity & master password (3 tonal surface fields)
                MotionCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .createFormSectionEntrance(stage = 1),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MotionFilledTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = "数据库名称",
                            placeholder = "例如：个人密码库",
                            leadingIcon = Icons.Rounded.Label,
                            modifier = Modifier.testTag(CreateMotionTestTags.NAME),
                        )

                        MotionFilledTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "数据库密码",
                            leadingIcon = Icons.Rounded.Password,
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = credentialKeyboard,
                            trailingIcon = {
                                IconButton(
                                    onClick = { showPassword = !showPassword },
                                    modifier = Modifier.testTag(CreateMotionTestTags.PASSWORD_VISIBILITY),
                                ) {
                                    Icon(
                                        imageVector = if (showPassword) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = if (showPassword) "隐藏密码" else "显示密码",
                                    )
                                }
                            },
                            modifier = Modifier.testTag(CreateMotionTestTags.PASSWORD),
                        )

                        val mismatch = confirmPassword.isNotBlank() && password != confirmPassword
                        MotionFilledTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = "确认密码",
                            leadingIcon = Icons.Rounded.Lock,
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = credentialKeyboard,
                            isError = mismatch,
                            supportingText = if (mismatch) "两次输入的密码不一致" else null,
                            modifier = Modifier.testTag(CreateMotionTestTags.CONFIRM),
                        )
                    }
                }

                // Section 2: Security options & key file
                Column(
                    modifier = Modifier.createFormSectionEntrance(stage = 2),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MotionSectionHeader(title = "安全选项")
                    MotionCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            MotionSwitchRow(
                                title = "使用密钥文件",
                                supporting = "结合密钥文件增强数据库安全性",
                                icon = Icons.Rounded.Key,
                                checked = useKeyFile,
                                motionEnabled = motionEnabled,
                                onCheckedChange = { useKeyFile = it },
                                containerColor = Color.Transparent,
                                modifier = Modifier.testTag(CreateMotionTestTags.KEYFILE_SWITCH),
                            )

                            MotionAnimatedReveal(
                                visible = useKeyFile,
                                motionEnabled = motionEnabled,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MotionFilledTextField(
                                        value = "",
                                        onValueChange = {},
                                        readOnly = true,
                                        label = "密钥文件",
                                        placeholder = "选择或生成密钥文件",
                                        leadingIcon = Icons.Rounded.FileOpen,
                                    )
                                    KeyFileActionPair(motionEnabled = motionEnabled)
                                }
                            }
                        }
                    }
                }

                // Section 3: Advanced crypto options (single-layer M3E collapse/expand)
                AdvancedCryptoSection(
                    expanded = cryptoExpanded,
                    onToggle = { cryptoExpanded = !cryptoExpanded },
                    summary = cryptoSummary,
                    formatVersion = formatVersion,
                    onSelectVersion = { formatVersion = it },
                    cipherAlgorithm = cipherAlgorithm,
                    availableCiphers = availableCiphers,
                    onSelectCipher = { cipherAlgorithm = it },
                    kdfAlgorithm = kdfAlgorithm,
                    availableKdfs = availableKdfs,
                    onSelectKdf = { kdfAlgorithm = it },
                    transformRounds = transformRounds,
                    onChangeRounds = { transformRounds = it.filter(Char::isDigit) },
                    memoryMb = memoryMb,
                    onChangeMemoryMb = { memoryMb = it.filter(Char::isDigit) },
                    parallelism = parallelism,
                    onChangeParallelism = { parallelism = it.filter(Char::isDigit) },
                    motionEnabled = motionEnabled,
                    modifier = Modifier.createFormSectionEntrance(stage = 3),
                )

                // Section 4: Storage location (Internal / External)
                Column(
                    modifier = Modifier.createFormSectionEntrance(stage = 4),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MotionSectionHeader(title = "存储位置")
                    MotionCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                StorageLocationCard(
                                    icon = Icons.Outlined.PhoneAndroid,
                                    title = "内部存储",
                                    selected = storageLocation == PreviewStorageLocation.INTERNAL,
                                    motionEnabled = motionEnabled,
                                    onClick = { storageLocation = PreviewStorageLocation.INTERNAL },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .testTag(CreateMotionTestTags.STORAGE_INTERNAL),
                                )
                                StorageLocationCard(
                                    icon = Icons.Outlined.SdStorage,
                                    title = "外部存储",
                                    selected = storageLocation == PreviewStorageLocation.EXTERNAL,
                                    motionEnabled = motionEnabled,
                                    onClick = { storageLocation = PreviewStorageLocation.EXTERNAL },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .testTag(CreateMotionTestTags.STORAGE_EXTERNAL),
                                )
                            }

                            MotionAnimatedReveal(
                                visible = storageLocation == PreviewStorageLocation.EXTERNAL,
                                motionEnabled = motionEnabled,
                            ) {
                                Surface(
                                    shape = MotionFieldShape,
                                    color = colors.secondaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = colors.onSecondaryContainer,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "选择位置",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.onSecondaryContainer,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = null,
                                            tint = colors.onSecondaryContainer,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KeyFileActionPair(motionEnabled: Boolean) {
    val colors = MaterialTheme.colorScheme
    val stacked = LocalDensity.current.fontScale > 1.25f
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            MotionConnectedActionButton(
                label = "选择已有密钥文件",
                icon = null,
                radii = MotionCornerRadii.vertical(first = true, last = false, outer = 20.dp, inner = 6.dp),
                motionEnabled = motionEnabled,
                minHeight = 50.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
            )
            MotionConnectedActionButton(
                label = "生成新密钥文件",
                icon = null,
                radii = MotionCornerRadii.vertical(first = false, last = true, outer = 20.dp, inner = 6.dp),
                motionEnabled = motionEnabled,
                minHeight = 50.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            MotionConnectedActionButton(
                label = "选择已有密钥文件",
                icon = null,
                radii = MotionCornerRadii.horizontalConnected(first = true, last = false, outer = 20.dp, inner = 6.dp),
                motionEnabled = motionEnabled,
                minHeight = 50.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                onClick = {},
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            MotionConnectedActionButton(
                label = "生成新密钥文件",
                icon = null,
                radii = MotionCornerRadii.horizontalConnected(first = false, last = true, outer = 20.dp, inner = 6.dp),
                motionEnabled = motionEnabled,
                minHeight = 50.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                onClick = {},
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AdvancedCryptoSection(
    expanded: Boolean,
    onToggle: () -> Unit,
    summary: String,
    formatVersion: PreviewKdbxVersion,
    onSelectVersion: (PreviewKdbxVersion) -> Unit,
    cipherAlgorithm: PreviewCipher,
    availableCiphers: List<PreviewCipher>,
    onSelectCipher: (PreviewCipher) -> Unit,
    kdfAlgorithm: PreviewKdf,
    availableKdfs: List<PreviewKdf>,
    onSelectKdf: (PreviewKdf) -> Unit,
    transformRounds: String,
    onChangeRounds: (String) -> Unit,
    memoryMb: String,
    onChangeMemoryMb: (String) -> Unit,
    parallelism: String,
    onChangeParallelism: (String) -> Unit,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val clock = rememberMotionExpansionClock(expanded = expanded, motionEnabled = motionEnabled)
    val colors = MaterialTheme.colorScheme
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cardShape = rememberMotionInteractiveShape(
        radii = MotionCornerRadii.uniform(if (expanded) 28.dp else 24.dp),
        pressed = pressed,
        motionEnabled = motionEnabled,
        pressedRadius = 18.dp,
    )
    val cardBg by animateColorAsState(
        targetValue = motionTintedCardSurfaceColor(expanded = expanded),
        animationSpec = colorSpec,
        label = "motionCryptoCardBg",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = cardShape,
        color = cardBg,
        contentColor = colors.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(CreateMotionTestTags.CRYPTO_TOGGLE)
                    .clip(cardShape)
                    .clickable(
                        role = Role.Button,
                        interactionSource = interactionSource,
                        indication = ripple(color = colors.primary),
                        onClick = onToggle,
                    )
                    .heightIn(min = 72.dp)
                    .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MotionStateMorphBadge(
                    icon = Icons.Rounded.Tune,
                    targetPolygon = if (expanded) MaterialShapes.Cookie6Sided else MaterialShapes.Circle,
                    containerColor = if (expanded) colors.primaryContainer else colors.secondaryContainer.copy(alpha = 0.62f),
                    contentColor = if (expanded) colors.onPrimaryContainer else colors.primary,
                    motionEnabled = motionEnabled,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "高级加密选项",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                MotionTogglePill(
                    clock = clock,
                    contentDescription = if (expanded) "收起高级加密选项" else "展开高级加密选项",
                )
            }

            MotionSingleLayerExpandableBody(clock = clock) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PreviewOptionDropdown(
                        label = "KDBX 版本",
                        selectedText = formatVersion.label,
                        options = PreviewKdbxVersion.entries,
                        optionLabel = { it.label },
                        onSelected = onSelectVersion,
                    )
                    PreviewOptionDropdown(
                        label = "加密算法",
                        selectedText = cipherAlgorithm.label,
                        options = availableCiphers,
                        optionLabel = { it.label },
                        onSelected = onSelectCipher,
                    )
                    PreviewOptionDropdown(
                        label = "密钥派生算法",
                        selectedText = kdfAlgorithm.label,
                        options = availableKdfs,
                        optionLabel = { it.label },
                        onSelected = onSelectKdf,
                    )
                    MotionFilledTextField(
                        value = transformRounds,
                        onValueChange = onChangeRounds,
                        label = "变换轮数",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    if (kdfAlgorithm != PreviewKdf.AES_KDF) {
                        MotionFilledTextField(
                            value = memoryMb,
                            onValueChange = onChangeMemoryMb,
                            label = "内存大小 (MB)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        MotionFilledTextField(
                            value = parallelism,
                            onValueChange = onChangeParallelism,
                            label = "并行度",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> PreviewOptionDropdown(
    label: String,
    selectedText: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
    ) {
        MotionFilledTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            label = label,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StorageLocationCard(
    icon: ImageVector,
    title: String,
    selected: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberMotionInteractiveShape(
        radii = MotionCornerRadii.uniform(if (selected) 24.dp else 18.dp),
        pressed = pressed,
        motionEnabled = motionEnabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "motionStorageScale",
    )
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else motionInnerTileColor(),
        animationSpec = colorSpec,
        label = "motionStorageBg",
    )

    Surface(
        shape = shape,
        color = bg,
        modifier = modifier
            .heightIn(min = 92.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onClick = onClick,
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
        ) {
            MotionStateMorphBadge(
                icon = icon,
                targetPolygon = if (selected) MaterialShapes.Cookie6Sided else MaterialShapes.Circle,
                containerColor = if (selected) colors.primary else colors.surfaceContainerHigh.copy(alpha = 0.72f),
                contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                motionEnabled = motionEnabled,
                size = 38.dp,
                iconSize = 20.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
