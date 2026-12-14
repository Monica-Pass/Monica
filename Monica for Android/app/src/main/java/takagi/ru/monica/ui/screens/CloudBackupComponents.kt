package takagi.ru.monica.ui.screens

import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.BackupEncryptionFormat
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.utils.BackupFile
import takagi.ru.monica.utils.FileSourceEntry
import java.text.DateFormat

/** Full-backup providers share presentation, while each route owns its operations and dialogs. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupPage(
    title: String,
    configured: Boolean,
    backups: List<BackupFile>,
    loading: Boolean,
    refreshEnabled: Boolean,
    onRefresh: () -> Unit,
    onNavigateBack: () -> Unit,
    onCancelConnection: (() -> Unit)? = null,
    errorMessage: String? = null,
    initialTab: Int = 0,
    tabKey: Any? = null,
    keepTabOnConnectionCancel: Boolean = false,
    showLocationInSettings: Boolean = false,
    topBarActions: @Composable RowScope.() -> Unit = {},
    primaryAction: @Composable ColumnScope.() -> Unit,
    location: @Composable () -> Unit,
    connection: @Composable ColumnScope.() -> Unit,
    settings: @Composable ColumnScope.() -> Unit,
    backupRow: @Composable (Int, BackupFile) -> Unit,
) {
    var selectedTab by rememberSaveable(tabKey) { mutableIntStateOf(initialTab) }
    val historyState = rememberLazyListState()
    val settingsState = rememberLazyListState()
    val connectionState = rememberLazyListState()
    val stateHolder = rememberSaveableStateHolder()
    val navigateBack: () -> Unit = {
        when {
            !configured && onCancelConnection != null -> {
                if (!keepTabOnConnectionCancel) selectedTab = 0
                onCancelConnection()
            }
            configured && selectedTab != 0 -> selectedTab = 0
            else -> onNavigateBack()
        }
    }
    BackHandler(
        enabled = if (configured) selectedTab != 0 else onCancelConnection != null,
        onBack = navigateBack,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val layout = computeCloudBackupLayoutMetrics(
            availableWidth = maxWidth,
            fontScale = LocalDensity.current.fontScale,
        )
        CompositionLocalProvider(LocalCloudBackupLayoutMetrics provides layout) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    DatabaseManagementTopAppBar(
                        title = {
                            Text(
                                text = title,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        navigationIcon = {
                            FilledTonalIconButton(
                                onClick = navigateBack,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .testTag("cloud_backup_back"),
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                            }
                        },
                        actions = topBarActions,
                    )
                },
                bottomBar = { CloudBackupActionBar(content = primaryAction) },
            ) { padding ->
                val section = if (configured) selectedTab else 2
                val activeListState = when (section) {
                    0 -> historyState
                    1 -> settingsState
                    else -> connectionState
                }
                val contentAreaModifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)

                if (layout.useTwoPane) {
                    Box(
                        modifier = contentAreaModifier,
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = layout.contentMaxWidth)
                                .fillMaxWidth()
                                .padding(horizontal = layout.horizontalPadding),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.36f)
                                    .widthIn(min = 264.dp, max = 368.dp)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(top = 12.dp, bottom = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Column(Modifier.fillMaxWidth()) { location() }
                                if (configured) {
                                    CloudBackupSegmentedTabs(
                                        selectedTab = selectedTab,
                                        onSelect = { selectedTab = it },
                                        backupCount = backups.size,
                                        vertical = true,
                                    )
                                }
                                errorMessage?.takeIf(String::isNotBlank)?.let { message ->
                                    CloudBackupNotice(message, error = true)
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(0.64f)
                                    .fillMaxHeight(),
                            ) {
                                stateHolder.SaveableStateProvider(section) {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("cloud_backup_content"),
                                        state = activeListState,
                                        contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
                                        verticalArrangement = Arrangement.spacedBy(CloudBackupGroupGap),
                                    ) {
                                        when (section) {
                                            0 -> {
                                                // Keep backup item indices aligned with single-pane history lists.
                                                item(key = "pane-top-anchor") { Spacer(Modifier.height(0.dp)) }
                                                item(key = "history-heading") {
                                                    CloudBackupHistoryHeader(
                                                        count = backups.size,
                                                        refreshEnabled = refreshEnabled && !loading,
                                                        onRefresh = onRefresh,
                                                        modifier = Modifier.padding(bottom = 10.dp),
                                                    )
                                                }
                                                if (loading) {
                                                    item(key = "loading") { CloudBackupLoadingBar() }
                                                }
                                                if (backups.isEmpty() && !loading && errorMessage.isNullOrBlank()) {
                                                    item(key = "empty") {
                                                        CloudBackupNotice(
                                                            message = stringResource(R.string.webdav_no_backups),
                                                            icon = Icons.Default.Backup,
                                                        )
                                                    }
                                                }
                                                itemsIndexed(backups, key = { _, backup -> backup.path }) { index, backup ->
                                                    backupRow(index, backup)
                                                }
                                            }
                                            1 -> item(key = "settings") {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                                    content = settings,
                                                )
                                            }
                                            else -> item(key = "connection") {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                                    content = connection,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = contentAreaModifier,
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .then(
                                    if (layout.contentMaxWidth != Dp.Unspecified) {
                                        Modifier.widthIn(max = layout.contentMaxWidth)
                                    } else {
                                        Modifier
                                    }
                                )
                                .fillMaxWidth(),
                        ) {
                            if (configured) {
                                CloudBackupSegmentedTabs(
                                    selectedTab = selectedTab,
                                    onSelect = { selectedTab = it },
                                    backupCount = backups.size,
                                    vertical = false,
                                    modifier = Modifier.padding(
                                        start = layout.horizontalPadding,
                                        end = layout.horizontalPadding,
                                        top = 4.dp,
                                        bottom = 6.dp,
                                    ),
                                )
                            }
                            stateHolder.SaveableStateProvider(section) {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("cloud_backup_content"),
                                    state = activeListState,
                                    contentPadding = PaddingValues(
                                        start = layout.horizontalPadding,
                                        end = layout.horizontalPadding,
                                        top = 12.dp,
                                        bottom = 16.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(CloudBackupGroupGap),
                                ) {
                                    if (section != 1 || showLocationInSettings) {
                                        item(key = "location") { Column(Modifier.fillMaxWidth()) { location() } }
                                    }
                                    errorMessage?.takeIf(String::isNotBlank)?.let { message ->
                                        item(key = "error") {
                                            CloudBackupNotice(
                                                message = message,
                                                error = true,
                                                modifier = Modifier.padding(top = 12.dp),
                                            )
                                        }
                                    }
                                    when (section) {
                                        0 -> {
                                            item(key = "history-heading") {
                                                CloudBackupHistoryHeader(
                                                    count = backups.size,
                                                    refreshEnabled = refreshEnabled && !loading,
                                                    onRefresh = onRefresh,
                                                    modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                                                )
                                            }
                                            if (loading) {
                                                item(key = "loading") { CloudBackupLoadingBar() }
                                            }
                                            if (backups.isEmpty() && !loading && errorMessage.isNullOrBlank()) {
                                                item(key = "empty") {
                                                    CloudBackupNotice(
                                                        message = stringResource(R.string.webdav_no_backups),
                                                        icon = Icons.Default.Backup,
                                                    )
                                                }
                                            }
                                            itemsIndexed(backups, key = { _, backup -> backup.path }) { index, backup ->
                                                backupRow(index, backup)
                                            }
                                        }
                                        1 -> item(key = "settings") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = if (showLocationInSettings) 16.dp else 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                                content = settings,
                                            )
                                        }
                                        else -> item(key = "connection") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 14.dp),
                                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                                content = connection,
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
}

@Composable
private fun CloudBackupHistoryHeader(
    count: Int,
    refreshEnabled: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.webdav_backup_list),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (count > 0) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        FilledTonalIconButton(
            onClick = onRefresh,
            enabled = refreshEnabled,
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.testTag("cloud_backup_refresh"),
        ) {
            Icon(Icons.Default.Refresh, stringResource(R.string.refresh))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CloudBackupLoadingBar() {
    val modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 10.dp)
        .testTag("cloud_backup_loading")
    if (cloudBackupMotionEnabled()) {
        LinearWavyProgressIndicator(
            modifier = modifier,
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    } else {
        LinearProgressIndicator(
            modifier = modifier.clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@Composable
internal fun CloudBackupActionBar(content: @Composable ColumnScope.() -> Unit) {
    val layout = LocalCloudBackupLayoutMetrics.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (layout.useTwoPane) 1.dp else 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (layout.mode != CloudBackupPaneMode.Compact) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
            when {
                layout.useTwoPane -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = layout.contentMaxWidth)
                                .fillMaxWidth()
                                .padding(horizontal = layout.horizontalPadding, vertical = 12.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 240.dp, max = 380.dp)
                                    .testTag("cloud_backup_actions"),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                content = content,
                            )
                        }
                    }
                }
                layout.mode == CloudBackupPaneMode.Medium -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = layout.contentMaxWidth)
                                .fillMaxWidth()
                                .padding(horizontal = layout.horizontalPadding, vertical = 10.dp)
                                .testTag("cloud_backup_actions"),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            content = content,
                        )
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("cloud_backup_actions"),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        content = content,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupPrimaryButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    busy: Boolean = false,
    icon: ImageVector = Icons.Default.CloudUpload,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = cloudBackupMotionEnabled()
    val effectiveEnabled = enabled && !busy

    val cornerRadius by if (motion) {
        animateDpAsState(
            targetValue = if (pressed && effectiveEnabled) 14.dp else 28.dp,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "cbPrimaryCorner",
        )
    } else {
        rememberUpdatedState(28.dp)
    }

    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val colorScheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (effectiveEnabled) colorScheme.primary else colorScheme.surfaceContainerHighest,
        animationSpec = colorSpec,
        label = "cbPrimaryContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (effectiveEnabled) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "cbPrimaryContent",
    )

    Button(
        onClick = onClick,
        enabled = effectiveEnabled,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("cloud_backup_primary"),
        shape = RoundedCornerShape(cornerRadius),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor,
            disabledContentColor = contentColor.copy(alpha = 0.72f),
        ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.2.dp,
                color = LocalContentColor.current,
            )
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f, fill = false),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupLocationCard(
    title: String,
    subtitle: String,
    supporting: String? = null,
    icon: ImageVector = Icons.Default.Cloud,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onClick: (() -> Unit)? = null,
    busy: Boolean = false,
) {
    val layout = LocalCloudBackupLayoutMetrics.current
    val verticalHero = layout.mode == CloudBackupPaneMode.Expanded
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val colorScheme = MaterialTheme.colorScheme
    val configuredLook = onClick != null

    val heroShape = rememberAnimatedCloudBackupShape(
        radii = CloudBackupCornerRadii.uniform(if (verticalHero) CloudBackupHeroRadius else CloudBackupOuterRadius),
        pressed = pressed && onClick != null && !busy,
        pressedRadius = 16.dp,
    )

    val containerColor = if (configuredLook) colorScheme.primaryContainer else colorScheme.secondaryContainer
    val contentColor = if (configuredLook) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer
    val badgeContainer = if (configuredLook) colorScheme.primary else colorScheme.secondary
    val badgeContent = if (configuredLook) colorScheme.onPrimary else colorScheme.onSecondary

    val cardModifier = modifier
        .fillMaxWidth()
        .testTag("cloud_backup_location")
        .clip(heroShape)
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = colorScheme.primary),
                    enabled = !busy,
                    role = Role.Button,
                    onClick = onClick,
                )
            } else {
                Modifier
            }
        )

    Surface(
        modifier = cardModifier,
        shape = heroShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        if (verticalHero) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    CloudBackupPolygonBadge(
                        icon = icon,
                        containerColor = badgeContainer,
                        contentColor = badgeContent,
                        polygon = if (configuredLook) MaterialShapes.Cookie6Sided else MaterialShapes.Clover4Leaf,
                        morphedPolygon = MaterialShapes.SoftBurst,
                        morphed = busy,
                        size = 56.dp,
                        iconSize = 26.dp,
                    )
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.2.dp,
                            color = contentColor,
                        )
                    } else if (onClick != null) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surface.copy(alpha = 0.58f),
                            contentColor = contentColor,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Edit, actionLabel, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.86f),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                supporting?.takeIf(String::isNotBlank)?.let { info ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colorScheme.surface.copy(alpha = 0.58f),
                        contentColor = contentColor,
                    ) {
                        Text(
                            text = info,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CloudBackupPolygonBadge(
                    icon = icon,
                    containerColor = badgeContainer,
                    contentColor = badgeContent,
                    polygon = if (configuredLook) MaterialShapes.Cookie6Sided else MaterialShapes.Clover4Leaf,
                    morphedPolygon = MaterialShapes.SoftBurst,
                    morphed = busy,
                    size = 48.dp,
                    iconSize = 23.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.86f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    supporting?.takeIf(String::isNotBlank)?.let { info ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colorScheme.surface.copy(alpha = 0.55f),
                            contentColor = contentColor,
                            modifier = Modifier.padding(top = 3.dp),
                        ) {
                            Text(
                                text = info,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.2.dp,
                        color = contentColor,
                    )
                } else if (onClick != null) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surface.copy(alpha = 0.55f),
                        contentColor = contentColor,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Edit, actionLabel, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupNotice(
    message: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    icon: ImageVector = if (error) Icons.Default.ErrorOutline else Icons.Default.Info,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = if (error) colorScheme.errorContainer else colorScheme.surfaceContainer,
        contentColor = if (error) colorScheme.onErrorContainer else colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CloudBackupPolygonBadge(
                icon = icon,
                containerColor = if (error) colorScheme.error else colorScheme.surfaceContainerHighest,
                contentColor = if (error) colorScheme.onError else colorScheme.primary,
                polygon = if (error) MaterialShapes.SoftBurst else MaterialShapes.Cookie6Sided,
                size = 36.dp,
                iconSize = 18.dp,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun CloudBackupConnectionSettings(
    title: String,
    fields: List<Pair<String, String>>,
    actions: List<DatabaseManagementAction>,
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val clipboard = remember(context) { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    val count = fields.size + actions.size
    Column(verticalArrangement = Arrangement.spacedBy(CloudBackupGroupGap)) {
        CloudBackupSectionHeader(
            title = title,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        fields.forEachIndexed { index, (label, value) ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CloudBackupCornerRadii.vertical(index, count).toShape(),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    FilledTonalIconButton(
                        onClick = {
                            clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
                            Toast.makeText(context, screenStrings.get(R.string.copied_field_name, label), Toast.LENGTH_SHORT).show()
                        },
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "${stringResource(R.string.copy)} $label",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        actions.forEachIndexed { index, action ->
            DatabaseManagementActionRow(action, fields.size + index, count)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupEncryptionSettings(
    enabled: Boolean,
    password: String,
    passwordVisible: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onPasswordChange: (String) -> Unit,
    onVisibilityChange: () -> Unit,
    format: BackupEncryptionFormat = BackupEncryptionFormat.COMPATIBLE_V1,
    onFormatChange: (BackupEncryptionFormat) -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val colorScheme = MaterialTheme.colorScheme
    val motion = cloudBackupMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val headerRadii = if (enabled) {
        CloudBackupCornerRadii.topCap()
    } else {
        CloudBackupCornerRadii.uniform(CloudBackupOuterRadius)
    }
    val headerShape = rememberAnimatedCloudBackupShape(
        radii = headerRadii,
        pressed = pressed,
        pressedRadius = 14.dp,
    )
    val headerContainer by animateColorAsState(
        targetValue = if (enabled) colorScheme.surfaceContainer else colorScheme.surfaceContainerLow,
        animationSpec = colorSpec,
        label = "cbEncryptionHeaderContainer",
    )

    Column(verticalArrangement = Arrangement.spacedBy(CloudBackupGroupGap)) {
        CloudBackupSectionHeader(
            title = stringResource(R.string.onedrive_backup_security_title),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(headerShape)
                .hapticSwitchToggleable(
                    value = enabled,
                    role = Role.Switch,
                    interactionSource = interactionSource,
                    indication = ripple(color = colorScheme.primary),
                    onValueChange = onEnabledChange,
                )
                .testTag("cloud_backup_encryption"),
            shape = headerShape,
            color = headerContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CloudBackupPolygonBadge(
                    icon = Icons.Default.Lock,
                    containerColor = if (enabled) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                    contentColor = if (enabled) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    polygon = MaterialShapes.Circle,
                    morphedPolygon = MaterialShapes.Cookie6Sided,
                    morphed = enabled,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.onedrive_backup_encryption_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = stringResource(R.string.webdav_encryption_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = null)
            }
        }
        MonicaExpandableContent(enabled) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(CloudBackupGroupGap),
            ) {
                CloudBackupTonalTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    label = stringResource(R.string.webdav_encryption_password),
                    testTag = "cloud_backup_encryption_password",
                    leadingIcon = Icons.Default.Key,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = onVisibilityChange) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(
                                    if (passwordVisible) R.string.hide_password else R.string.show_password
                                ),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    radii = CloudBackupCornerRadii.middle(),
                    saveTextState = false,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CloudBackupCornerRadii.bottomCap().toShape(),
                    color = colorScheme.surfaceContainerLow,
                ) {
                    BackupEncryptionFormatField(
                        format = format,
                        onFormatChange = onFormatChange,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupOptionSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    radii: CloudBackupCornerRadii = CloudBackupCornerRadii.uniform(CloudBackupOuterRadius),
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val colorScheme = MaterialTheme.colorScheme
    val motion = cloudBackupMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val shape = rememberAnimatedCloudBackupShape(
        radii = radii,
        pressed = pressed && enabled,
        pressedRadius = 14.dp,
    )
    val containerColor by animateColorAsState(
        targetValue = if (checked) colorScheme.surfaceContainer else colorScheme.surfaceContainerLow,
        animationSpec = colorSpec,
        label = "cbOptionSwitchContainer",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .hapticSwitchToggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.primary),
                onValueChange = onCheckedChange,
            ),
        shape = shape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                CloudBackupPolygonBadge(
                    icon = icon,
                    containerColor = if (checked) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
                    contentColor = if (checked) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
                    polygon = MaterialShapes.Circle,
                    morphedPolygon = MaterialShapes.Cookie6Sided,
                    morphed = checked,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) colorScheme.onSurface else colorScheme.onSurface.copy(alpha = 0.5f),
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.6f),
                )
            }
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@Composable
internal fun backupModifiedLabel(backup: BackupFile): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale) }
    return if (backup.modified.time > 0L) formatter.format(backup.modified)
    else stringResource(R.string.webdav_backup_unknown_date)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupFileRow(
    backup: BackupFile,
    sizeLabel: String,
    index: Int,
    count: Int,
    onRestore: () -> Unit,
    onTogglePermanent: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    expiring: Boolean = false,
    warningLabel: String? = null,
    busy: Boolean = false,
    enabled: Boolean = true,
) {
    val window = backupWindowEnvironment()
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val colorScheme = MaterialTheme.colorScheme
    val shape = rememberAnimatedCloudBackupShape(
        radii = CloudBackupCornerRadii.vertical(index, count),
        pressed = pressed && enabled && !busy,
        pressedRadius = 14.dp,
    )
    val encrypted = backup.isEncrypted()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cloud_backup_file_${backup.path}")
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.primary),
                enabled = enabled && !busy,
                role = Role.Button,
                onClick = onRestore,
            ),
        shape = shape,
        color = colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CloudBackupPolygonBadge(
                icon = if (encrypted) Icons.Default.Lock else Icons.Default.Inventory2,
                containerColor = if (encrypted) colorScheme.primaryContainer else colorScheme.secondaryContainer,
                contentColor = if (encrypted) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer,
                polygon = if (encrypted) MaterialShapes.Cookie6Sided else MaterialShapes.Circle,
                size = 42.dp,
                iconSize = 20.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = backup.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${backupModifiedLabel(backup)} · $sizeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                val hasTags = encrypted || backup.isPermanent || warningLabel != null || expiring
                if (hasTags) {
                    FlowRow(
                        modifier = Modifier.padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (encrypted) {
                            BackupFileLabel(
                                label = stringResource(R.string.webdav_backup_encrypted),
                                tone = BackupLabelTone.Primary,
                            )
                        }
                        if (backup.isPermanent) {
                            BackupFileLabel(
                                label = stringResource(R.string.webdav_tag_permanent),
                                tone = BackupLabelTone.Tertiary,
                            )
                        }
                        warningLabel?.let {
                            BackupFileLabel(label = it, tone = BackupLabelTone.Warning)
                        }
                        if (expiring) {
                            BackupFileLabel(
                                label = stringResource(R.string.webdav_tag_expiring),
                                tone = BackupLabelTone.Warning,
                            )
                        }
                    }
                }
            }
            if (busy) {
                CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
            } else {
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        enabled = enabled,
                        modifier = Modifier.testTag("cloud_backup_menu_${backup.path}"),
                    ) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.more_options))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = DatabaseManagementPanelShape,
                    ) {
                        window.Provide {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.webdav_restore_action)) },
                                leadingIcon = { Icon(Icons.Default.Restore, null) },
                                onClick = { menuExpanded = false; onRestore() },
                            )
                            if (onTogglePermanent != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (backup.isPermanent) R.string.webdav_unmark_permanent
                                                else R.string.webdav_mark_permanent
                                            )
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (backup.isPermanent) Icons.Default.BookmarkRemove
                                            else Icons.Default.BookmarkAdd,
                                            null,
                                        )
                                    },
                                    onClick = { menuExpanded = false; onTogglePermanent() },
                                )
                            }
                            if (onDelete != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete), color = colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = colorScheme.error) },
                                    onClick = { menuExpanded = false; onDelete() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class BackupLabelTone {
    Primary,
    Tertiary,
    Warning,
}

@Composable
private fun BackupFileLabel(label: String, tone: BackupLabelTone = BackupLabelTone.Primary) {
    val colorScheme = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        BackupLabelTone.Primary -> colorScheme.surfaceContainerHigh to colorScheme.onSurfaceVariant
        BackupLabelTone.Tertiary -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        BackupLabelTone.Warning -> colorScheme.errorContainer to colorScheme.onErrorContainer
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        contentColor = fg,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

/** Confirmation stays outside the scrollable body, including large type and the keyboard. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CloudBackupSheet(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val window = backupWindowEnvironment()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = 560.dp,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        window.Provide {
            CompositionLocalProvider(LocalCloudBackupLayoutMetrics provides CloudBackupSheetMetrics) {
                Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.88f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp)
                            .testTag("cloud_backup_sheet_content"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content,
                    )
                    CloudBackupActionBar(content = actions)
                }
            }
        }
    }
}

@Composable
internal fun CloudBackupRestoreSheet(
    backup: BackupFile,
    sizeLabel: String,
    merge: Boolean,
    globalDedup: Boolean,
    onMergeChange: (Boolean) -> Unit,
    onGlobalDedupChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onRestore: () -> Unit,
) {
    CloudBackupSheet(
        title = stringResource(R.string.webdav_restore_backup_title),
        onDismiss = onDismiss,
        actions = {
            CloudBackupPrimaryButton(stringResource(R.string.webdav_restore_action), onRestore, icon = Icons.Default.Restore)
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
        },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(CloudBackupOuterRadius),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(backup.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${backupModifiedLabel(backup)} · $sizeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(CloudBackupGroupGap)) {
            RestoreChoice(
                selected = merge,
                index = 0,
                title = stringResource(R.string.webdav_restore_mode_merge_title),
                description = stringResource(R.string.webdav_restore_mode_merge_desc),
                icon = Icons.Default.Merge,
                onClick = { onMergeChange(true) },
            )
            RestoreChoice(
                selected = !merge,
                index = 1,
                title = stringResource(R.string.webdav_restore_mode_replace_title),
                description = stringResource(R.string.webdav_restore_mode_replace_desc),
                icon = Icons.Default.Restore,
                onClick = { onMergeChange(false) },
            )
        }
        MonicaExpandableContent(merge) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CloudBackupOuterRadius),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.webdav_restore_mode_global_dedup), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.webdav_restore_mode_local_safe_desc), style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = stringResource(R.string.webdav_restore_mode_global_dedup_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(globalDedup, onGlobalDedupChange, modifier = Modifier.testTag("cloud_backup_global_dedup"))
                }
            }
        }
        MonicaExpandableContent(!merge) {
            CloudBackupNotice(
                message = stringResource(R.string.webdav_restore_mode_replace_warning),
                error = true,
                modifier = Modifier.testTag("cloud_backup_replace_warning"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RestoreChoice(
    selected: Boolean,
    index: Int,
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val colorScheme = MaterialTheme.colorScheme
    val motion = cloudBackupMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val baseRadii = if (selected) {
        CloudBackupCornerRadii.uniform(20.dp)
    } else {
        CloudBackupCornerRadii.vertical(index, 2)
    }
    val shape = rememberAnimatedCloudBackupShape(
        radii = baseRadii,
        pressed = pressed,
        pressedRadius = 14.dp,
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) colorScheme.secondaryContainer else colorScheme.surfaceContainerLow,
        animationSpec = colorSpec,
        label = "cbRestoreChoiceContainer",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.primary),
                onClick = onClick,
            )
            .testTag("cloud_backup_restore_mode_$index"),
        shape = shape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CloudBackupPolygonBadge(
                icon = icon,
                containerColor = if (selected) colorScheme.secondary else colorScheme.surfaceContainerHigh,
                contentColor = if (selected) colorScheme.onSecondary else colorScheme.onSurfaceVariant,
                polygon = MaterialShapes.Circle,
                morphedPolygon = MaterialShapes.Cookie6Sided,
                morphed = selected,
                size = 38.dp,
                iconSize = 19.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
            RadioButton(selected, onClick = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CloudBackupFolderSheet(
    account: String,
    currentPath: String,
    entries: List<FileSourceEntry>,
    loading: Boolean,
    enabled: Boolean,
    errorMessage: String?,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onCreateFolder: () -> Unit,
    onEntryClick: (FileSourceEntry) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.onedrive_backup_browser_title),
    emptyMessage: String = stringResource(R.string.onedrive_backup_no_folders),
    canSave: Boolean = true,
) {
    val window = backupWindowEnvironment()
    val listState = rememberLazyListState()
    LaunchedEffect(currentPath) { listState.scrollToItem(0) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = 560.dp,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        window.Provide {
            CompositionLocalProvider(LocalCloudBackupLayoutMetrics provides CloudBackupSheetMetrics) {
                Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
                    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onNavigateUp, enabled = enabled && !loading && currentPath.trim('/').isNotEmpty()) {
                                Icon(Icons.Default.ArrowUpward, stringResource(R.string.onedrive_parent_folder))
                            }
                            Text(
                                text = currentPath.toOneDriveDisplayPath(),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f).testTag("cloud_backup_folder_path"),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onRefresh, enabled = !loading) {
                                Icon(Icons.Default.Refresh, stringResource(R.string.onedrive_refresh_folder))
                            }
                            IconButton(onCreateFolder, enabled = enabled && !loading) {
                                Icon(Icons.Default.CreateNewFolder, stringResource(R.string.onedrive_create_folder))
                            }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f).testTag("cloud_backup_folders"),
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(CloudBackupGroupGap),
                    ) {
                        errorMessage?.takeIf(String::isNotBlank)?.let { item { CloudBackupNotice(it, error = true) } }
                        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp)) }
                        if (entries.isEmpty() && !loading && errorMessage.isNullOrBlank()) {
                            item { CloudBackupNotice(emptyMessage, icon = Icons.Default.FolderOpen) }
                        }
                        itemsIndexed(entries, key = { _, entry -> entry.path }) { index, entry ->
                            DatabaseManagementActionRow(
                                DatabaseManagementAction(
                                    Icons.Default.Folder,
                                    entry.name,
                                    { onEntryClick(entry) },
                                    enabled = enabled && !loading,
                                ),
                                index,
                                entries.size,
                                modifier = Modifier.testTag("cloud_backup_folder_${entry.path}"),
                            )
                        }
                    }
                    CloudBackupActionBar {
                        CloudBackupPrimaryButton(
                            stringResource(R.string.onedrive_backup_use_current_folder),
                            onSave,
                            enabled = enabled && !loading && canSave,
                            icon = Icons.Default.Done,
                        )
                        TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
                    }
                }
            }
        }
    }
}

/** App locale and interface scale must survive the separate dialog window. */
internal class BackupWindowEnvironment(
    private val context: Context,
    private val configuration: android.content.res.Configuration,
    private val density: androidx.compose.ui.unit.Density,
) {
    @Composable
    fun Provide(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalContext provides context,
            LocalConfiguration provides configuration,
            LocalDensity provides density,
            content = content,
        )
    }
}

@Composable
internal fun backupWindowEnvironment() = BackupWindowEnvironment(
    LocalContext.current,
    LocalConfiguration.current,
    LocalDensity.current,
)
