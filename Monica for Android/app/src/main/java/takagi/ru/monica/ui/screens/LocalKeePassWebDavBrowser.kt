package takagi.ru.monica.ui.screens

import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.security.certificateApproval
import takagi.ru.monica.security.ServerTransport
import takagi.ru.monica.security.ServerApproval
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.KeePassCipherAlgorithm
import takagi.ru.monica.data.KeePassDatabaseCreationOptions
import takagi.ru.monica.data.KeePassFormatVersion
import takagi.ru.monica.data.KeePassKdfAlgorithm
import takagi.ru.monica.ui.components.LocalFilledEntryForm
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.FileSourceEntry
import takagi.ru.monica.utils.WebDavHelper
import takagi.ru.monica.utils.WebDavKeePassFileSource
import takagi.ru.monica.viewmodel.LocalKeePassViewModel

// Identity distinguishes reconnects even when credentials change back to their old values.
// Kept only in memory; do not make credentials saveable or include them in diagnostics.
private class KeepassWebDavConnection(
    val serverUrl: String,
    val username: String,
    val password: String,
)

private enum class KeepassWebDavConnectionState {
    NotConnected,
    Connecting,
    Connected,
    Failed
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun KeepassWebDavBrowserBottomSheet(
    viewModel: LocalKeePassViewModel,
    startWithCreate: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val coroutineScope = rememberCoroutineScope()
    val webDavHelper = remember { WebDavHelper(context) }
    val colors = MaterialTheme.colorScheme
    val motionEnabled = databaseManagementMotionEnabled()
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var webDavPassword by remember { mutableStateOf("") }
    var showWebDavPassword by remember { mutableStateOf(false) }
    var currentPath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<FileSourceEntry>>(emptyList()) }
    var browserError by remember { mutableStateOf<String?>(null) }
    var isConnecting by remember { mutableStateOf(false) }
    var isLoadingEntries by remember { mutableStateOf(false) }
    var selectedDatabaseEntry by remember { mutableStateOf<FileSourceEntry?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateDatabaseDialog by remember { mutableStateOf(false) }
    var connectionState by remember { mutableStateOf(KeepassWebDavConnectionState.NotConnected) }
    var credentialsExpanded by remember { mutableStateOf(true) }
    var initialCreatePending by remember { mutableStateOf(startWithCreate) }

    LaunchedEffect(connectionState) {
        if (connectionState == KeepassWebDavConnectionState.Connected) {
            credentialsExpanded = false
            if (initialCreatePending) {
                initialCreatePending = false
                showCreateDatabaseDialog = true
            }
        } else if (connectionState == KeepassWebDavConnectionState.Failed) {
            credentialsExpanded = true
        }
    }

    LaunchedEffect(Unit) {
        webDavHelper.getCurrentConfig()?.let { config ->
            if (serverUrl.isBlank()) serverUrl = config.serverUrl
            if (username.isBlank()) username = config.username
        }
    }

    var activeConnection by remember { mutableStateOf<KeepassWebDavConnection?>(null) }
    var requestJob by remember { mutableStateOf<Job?>(null) }

    var pendingApproval by remember { mutableStateOf<ServerApproval?>(null) }
    fun revokeConnection() {
        pendingApproval = null
        activeConnection = null
        requestJob?.cancel()
        requestJob = null
        currentPath = ""
        entries = emptyList()
        selectedDatabaseEntry = null
        showCreateFolderDialog = false
        showCreateDatabaseDialog = false
        browserError = null
        isConnecting = false
        isLoadingEntries = false
        connectionState = KeepassWebDavConnectionState.NotConnected
        credentialsExpanded = true
    }

    DisposableEffect(Unit) {
        onDispose { revokeConnection() }
    }

    fun dismissBrowser() {
        revokeConnection()
        onDismiss()
    }

    fun canOperate(connection: KeepassWebDavConnection?): Boolean =
        connection != null && activeConnection === connection &&
            connectionState == KeepassWebDavConnectionState.Connected && !isLoadingEntries

    suspend fun readDirectory(connection: KeepassWebDavConnection, targetPath: String) {
        val result = viewModel.listWebDavDirectory(
            serverUrl = connection.serverUrl,
            username = connection.username,
            webDavPassword = connection.password,
            currentPath = targetPath
        )
        // Cancellation alone cannot retract blocking provider calls or their results.
        if (activeConnection !== connection) return
        result.fold(
            onSuccess = { listing ->
                currentPath = listing.currentPath
                entries = listing.entries
                connectionState = KeepassWebDavConnectionState.Connected
            },
            onFailure = { error ->
                browserError = error.message ?: screenStrings.get(R.string.keepass_webdav_load_files_failed)
                connectionState = KeepassWebDavConnectionState.Failed
            }
        )
        isLoadingEntries = false
        isConnecting = false
    }

    fun loadDirectory(connection: KeepassWebDavConnection?, targetPath: String) {
        if (!canOperate(connection)) return
        isLoadingEntries = true
        browserError = null
        requestJob = coroutineScope.launch { readDirectory(requireNotNull(connection), targetPath) }
    }

    fun testAndConnect() {
        if (serverUrl.isBlank() || isConnecting || isLoadingEntries) return
        revokeConnection()
        val generation = SessionManager.lockGeneration.value
        val connection = KeepassWebDavConnection(serverUrl, username, webDavPassword)
        activeConnection = connection
        connectionState = KeepassWebDavConnectionState.Connecting
        isConnecting = true
        requestJob = coroutineScope.launch {
            val approval = ServerTransport.webDavApproval(connection.serverUrl)
            if (activeConnection !== connection) return@launch
            if (generation != SessionManager.lockGeneration.value) return@launch revokeConnection()
            if (approval != null) {
                revokeConnection()
                pendingApproval = approval
                return@launch
            }
            val result = viewModel.testWebDavConnection(connection.serverUrl, connection.username, connection.password)
            if (activeConnection !== connection) return@launch
            if (generation != SessionManager.lockGeneration.value) return@launch revokeConnection()
            result.fold(
                onSuccess = {
                    isLoadingEntries = true
                    readDirectory(connection, "")
                },
                onFailure = { error ->
                    error.certificateApproval()?.let {
                        revokeConnection()
                        pendingApproval = it
                        return@launch
                    }
                    isConnecting = false
                    connectionState = KeepassWebDavConnectionState.Failed
                    browserError = error.message ?: screenStrings.get(R.string.keepass_webdav_connection_test_failed)
                }
            )
        }
    }

    pendingApproval?.let { approval ->
        ServerApprovalDialog(approval, onDismiss = { pendingApproval = null }, onContinue = ::testAndConnect)
    }

    // Callbacks from an exiting animation/dialog retain the connection and path they displayed.
    val displayedConnection = activeConnection
    val displayedPath = currentPath
    val canConnect = serverUrl.isNotBlank()
    val isConnected = connectionState == KeepassWebDavConnectionState.Connected
    val currentPathLabel = if (currentPath.isBlank()) stringResource(R.string.keepass_webdav_root_path) else "/$currentPath"
    val credentialsMotion = rememberDatabaseManagementExpansionMotion(credentialsExpanded)

    val statusText = when (connectionState) {
        KeepassWebDavConnectionState.NotConnected -> stringResource(R.string.keepass_webdav_status_not_connected)
        KeepassWebDavConnectionState.Connecting -> stringResource(R.string.keepass_webdav_status_connecting)
        KeepassWebDavConnectionState.Connected -> stringResource(R.string.keepass_webdav_status_connected)
        KeepassWebDavConnectionState.Failed -> stringResource(R.string.keepass_webdav_status_failed)
    }

    val headerPolygon = when (connectionState) {
        KeepassWebDavConnectionState.NotConnected -> MaterialShapes.Cookie6Sided
        KeepassWebDavConnectionState.Connecting -> MaterialShapes.Cookie7Sided
        KeepassWebDavConnectionState.Connected -> MaterialShapes.Clover4Leaf
        KeepassWebDavConnectionState.Failed -> MaterialShapes.SoftBurst
    }
    val headerBadgeBg = when (connectionState) {
        KeepassWebDavConnectionState.Connected -> colors.primaryContainer
        KeepassWebDavConnectionState.Failed -> colors.errorContainer
        else -> colors.secondaryContainer
    }
    val headerBadgeFg = when (connectionState) {
        KeepassWebDavConnectionState.Connected -> colors.onPrimaryContainer
        KeepassWebDavConnectionState.Failed -> colors.onErrorContainer
        else -> colors.onSecondaryContainer
    }

    val credentialsCardBg by animateColorAsState(
        targetValue = databaseManagementTintedCardSurfaceColor(
            warning = connectionState == KeepassWebDavConnectionState.Failed,
            emphasized = isConnected && !credentialsExpanded,
            expanded = credentialsExpanded,
        ),
        animationSpec = colorSpec,
        label = "kpWebDavCredsBg",
    )

    DatabaseManagementFormSheet(
        onDismiss = ::dismissBrowser,
        testTagPrefix = "keepass_webdav",
        actions = {
            if (isConnected) {
                Button(
                    onClick = { if (canOperate(displayedConnection)) showCreateDatabaseDialog = true },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp),
                    enabled = canOperate(displayedConnection)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.keepass_webdav_create_action),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    DatabaseManagementConnectedActionButton(
                        label = stringResource(R.string.cancel),
                        icon = Icons.Rounded.Close,
                        radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 28.dp, inner = 8.dp),
                        minHeight = 54.dp,
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                        onClick = ::dismissBrowser,
                        modifier = Modifier.weight(0.42f),
                    )
                    DatabaseManagementConnectedActionButton(
                        label = stringResource(R.string.webdav_test_connection),
                        icon = Icons.Rounded.Sync,
                        radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 28.dp, inner = 8.dp),
                        minHeight = 54.dp,
                        enabled = canConnect && !isConnecting && !isLoadingEntries,
                        busy = isConnecting,
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        onClick = ::testAndConnect,
                        modifier = Modifier.weight(0.58f),
                    )
                }
            }
        }
    ) {
        // Expressive Sheet Header with morphing connection polygon medallion
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DatabaseManagementStateMorphBadge(
                icon = when (connectionState) {
                    KeepassWebDavConnectionState.Connected -> Icons.Rounded.CloudDone
                    KeepassWebDavConnectionState.Failed -> Icons.Default.Warning
                    else -> Icons.Default.CloudSync
                },
                targetPolygon = headerPolygon,
                containerColor = headerBadgeBg,
                contentColor = headerBadgeFg,
                busy = isConnecting,
                size = 48.dp,
                iconSize = 23.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(R.string.keepass_webdav_attach_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.keepass_webdav_browser_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // Collapsible M3E WebDAV Credentials & Connection Status Card
        DatabaseManagementCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = credentialsCardBg),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .databaseManagementClickable(
                            shape = RoundedCornerShape(24.dp),
                            enabled = isConnected,
                            onClick = { credentialsExpanded = !credentialsExpanded },
                        )
                        .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.keepass_webdav_status_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            DatabaseManagementStatusPill(
                                label = statusText,
                                icon = when (connectionState) {
                                    KeepassWebDavConnectionState.Connected -> Icons.Default.CheckCircle
                                    KeepassWebDavConnectionState.Failed -> Icons.Default.Warning
                                    else -> Icons.Default.Cloud
                                },
                                emphasized = isConnected,
                                warning = connectionState == KeepassWebDavConnectionState.Failed,
                                busy = isConnecting,
                                subtle = connectionState == KeepassWebDavConnectionState.NotConnected,
                            )
                        }
                        Text(
                            text = if (isConnected && serverUrl.isNotBlank()) {
                                "${serverUrl.trim()} · ${stringResource(R.string.keepass_webdav_user_summary, username.ifBlank { "-" })}"
                            } else {
                                stringResource(R.string.keepass_webdav_user_summary, username.ifBlank { "-" })
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isConnected) {
                        DatabaseManagementTogglePill(
                            expanded = credentialsExpanded,
                            motion = credentialsMotion,
                        )
                    }
                }

                DatabaseManagementExpandableBody(motion = credentialsMotion) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            saveTextState = false,
                            shape = DatabaseManagementFieldShape,
                            value = serverUrl,
                            onValueChange = {
                                if (serverUrl != it) {
                                    revokeConnection()
                                    serverUrl = it
                                }
                            },
                            label = { Text(stringResource(R.string.webdav_server_url)) },
                            placeholder = { Text("https://example.com/webdav") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Cloud, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                        )

                        OutlinedTextField(
                            saveTextState = false,
                            shape = DatabaseManagementFieldShape,
                            value = username,
                            onValueChange = {
                                if (username != it) {
                                    revokeConnection()
                                    username = it
                                }
                            },
                            label = { Text(stringResource(R.string.webdav_username_optional)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) }
                        )

                        OutlinedTextField(
                            saveTextState = false,
                            shape = DatabaseManagementFieldShape,
                            value = webDavPassword,
                            onValueChange = {
                                if (webDavPassword != it) {
                                    revokeConnection()
                                    webDavPassword = it
                                }
                            },
                            label = { Text(stringResource(R.string.webdav_password_optional)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            visualTransformation = if (showWebDavPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { showWebDavPassword = !showWebDavPassword }) {
                                    Icon(
                                        if (showWebDavPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                }
                            }
                        )

                        LocalServerPermission(serverUrl)
                        if (isConnected) {
                            DatabaseManagementConnectedActionButton(
                                label = stringResource(R.string.webdav_test_connection),
                                icon = Icons.Rounded.Sync,
                                radii = DatabaseManagementCornerRadii.uniform(20.dp),
                                enabled = canConnect && !isConnecting && !isLoadingEntries,
                                busy = isConnecting,
                                containerColor = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer,
                                onClick = ::testAndConnect,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        // Smooth inline error reveal
        DatabaseManagementAnimatedReveal(visible = !browserError.isNullOrBlank()) {
            browserError?.takeIf { it.isNotBlank() }?.let { error ->
                DatabaseManagementAlertBanner(
                    title = stringResource(R.string.keepass_webdav_status_failed),
                    supporting = error,
                )
            }
        }

        // Expressive Remote Directory Browser
        DatabaseManagementAnimatedReveal(visible = isConnected) {
            DatabaseManagementCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Path & Connected M3E Toolbar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DatabaseManagementIconBadge(
                            icon = Icons.Default.Folder,
                            tint = colors.onSecondaryContainer,
                            containerColor = colors.secondaryContainer,
                            expressiveShape = MaterialShapes.Cookie6Sided.toShape(),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.keepass_webdav_remote_files_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = currentPathLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DatabaseManagementConnectedIconButton(
                                icon = Icons.Default.ArrowUpward,
                                contentDescription = stringResource(R.string.keepass_webdav_go_parent),
                                radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 20.dp, inner = 6.dp),
                                enabled = displayedPath.isNotBlank() && canOperate(displayedConnection),
                                minHeight = 42.dp,
                                onClick = {
                                    loadDirectory(displayedConnection, WebDavKeePassFileSource.parentPathOf(displayedPath, strings = AppLocaleStringResolver(context)))
                                },
                                modifier = Modifier.width(42.dp),
                            )
                            DatabaseManagementConnectedIconButton(
                                icon = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.refresh),
                                radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = false, outer = 20.dp, inner = 6.dp),
                                enabled = canOperate(displayedConnection),
                                minHeight = 42.dp,
                                onClick = { loadDirectory(displayedConnection, displayedPath) },
                                modifier = Modifier.width(42.dp),
                            )
                            DatabaseManagementConnectedIconButton(
                                icon = Icons.Default.CreateNewFolder,
                                contentDescription = stringResource(R.string.keepass_webdav_create_folder_action),
                                radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 20.dp, inner = 6.dp),
                                enabled = canOperate(displayedConnection),
                                minHeight = 42.dp,
                                containerColor = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer,
                                onClick = { if (canOperate(displayedConnection)) showCreateFolderDialog = true },
                                modifier = Modifier.width(42.dp),
                            )
                        }
                    }

                    when {
                        isLoadingEntries -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                DatabaseManagementExpressiveSpinner(
                                    color = colors.primary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                        entries.isEmpty() -> {
                            Text(
                                text = stringResource(R.string.keepass_webdav_browser_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                            )
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(DatabaseManagementGroupSpacing)) {
                                entries.forEachIndexed { index, entry ->
                                    DatabaseManagementInnerMenuRow(
                                        title = entry.name,
                                        icon = if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Key,
                                        supporting = if (entry.isDirectory) stringResource(R.string.folder_generic) else entry.path,
                                        first = index == 0,
                                        last = index == entries.lastIndex,
                                        accentIcon = entry.isDirectory,
                                        showChevron = true,
                                        onClick = {
                                            if (canOperate(displayedConnection)) {
                                                if (entry.isDirectory) loadDirectory(displayedConnection, entry.path)
                                                else selectedDatabaseEntry = entry
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        CreateWebDavFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { folderName ->
                val connection = displayedConnection
                if (connection != null && canOperate(connection)) {
                    isLoadingEntries = true
                    requestJob = coroutineScope.launch {
                        val result = viewModel.createWebDavFolder(
                            connection.serverUrl, connection.username, connection.password, displayedPath, folderName
                        )
                        if (activeConnection !== connection) return@launch
                        isLoadingEntries = false
                        result.fold(
                            onSuccess = { listing ->
                                currentPath = listing.currentPath
                                entries = listing.entries
                                browserError = null
                                showCreateFolderDialog = false
                            },
                            onFailure = { error ->
                                browserError = error.message ?: screenStrings.get(R.string.keepass_webdav_create_folder_failed)
                            }
                        )
                    }
                }
            }
        )
    }

    selectedDatabaseEntry?.let { entry ->
        AttachExistingWebDavDatabaseDialog(
            entry = entry,
            onDismiss = { selectedDatabaseEntry = null },
            onAttach = { displayName, databasePassword, keyFileUri, description, keepKeyFileCopy ->
                val connection = displayedConnection
                if (connection != null && canOperate(connection)) {
                    viewModel.addWebDavDatabase(
                        name = displayName,
                        serverUrl = connection.serverUrl,
                        username = connection.username,
                        webDavPassword = connection.password,
                        remotePath = entry.path,
                        databasePassword = databasePassword,
                        keyFileUri = keyFileUri,
                        description = description,
                        keepKeyFileCopy = keepKeyFileCopy
                    )
                    selectedDatabaseEntry = null
                    dismissBrowser()
                }
            }
        )
    }

    if (showCreateDatabaseDialog) {
        CreateWebDavDatabaseDialog(
            currentPath = currentPath,
            onDismiss = { showCreateDatabaseDialog = false },
            onGenerateKeyFile = { uri -> viewModel.generateKeyFile(uri) },
            onCreate = { name, password, keyFileUri, options, description, keepKeyFileCopy ->
                val connection = displayedConnection
                if (connection != null && canOperate(connection)) {
                    viewModel.createWebDavDatabase(
                        directoryPath = displayedPath,
                        name = name,
                        serverUrl = connection.serverUrl,
                        username = connection.username,
                        webDavPassword = connection.password,
                        databasePassword = password,
                        keyFileUri = keyFileUri,
                        creationOptions = options,
                        description = description,
                        keepKeyFileCopy = keepKeyFileCopy
                    )
                    showCreateDatabaseDialog = false
                    dismissBrowser()
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateWebDavFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var folderName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = MaterialShapes.Cookie6Sided.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(24.dp))
                }
            }
        },
        title = { Text(stringResource(R.string.keepass_webdav_create_folder_title)) },
        text = {
            CompositionLocalProvider(LocalFilledEntryForm provides true) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.keepass_webdav_create_folder_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        saveTextState = false,
                        shape = DatabaseManagementFieldShape,
                        value = folderName,
                        onValueChange = { folderName = it },
                        label = { Text(stringResource(R.string.folder_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(folderName.trim()) },
                enabled = folderName.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.keepass_webdav_create_folder_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AttachExistingWebDavDatabaseDialog(
    entry: FileSourceEntry,
    onDismiss: () -> Unit,
    onAttach: (displayName: String, databasePassword: String, keyFileUri: Uri?, description: String?, keepKeyFileCopy: Boolean) -> Unit
) {
    var displayName by remember(entry.path) { mutableStateOf(entry.name.removeSuffix(".kdbx")) }
    var databasePassword by remember(entry.path) { mutableStateOf("") }
    var showDatabasePassword by remember(entry.path) { mutableStateOf(false) }
    var description by remember(entry.path) { mutableStateOf("") }
    var keyFileUri by remember(entry.path) { mutableStateOf<Uri?>(null) }
    var keyFileName by remember(entry.path) { mutableStateOf("") }
    var keepKeyFileCopy by remember(entry.path) { mutableStateOf(false) }

    val keyFilePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            keyFileUri = it
            keyFileName = it.lastPathSegment?.substringAfterLast("/") ?: "keyfile"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = MaterialShapes.Cookie6Sided.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(24.dp))
                }
            }
        },
        title = { Text(stringResource(R.string.keepass_webdav_attach_title)) },
        text = {
            CompositionLocalProvider(LocalFilledEntryForm provides true) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(entry.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        saveTextState = false,
                        shape = DatabaseManagementFieldShape,
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text(stringResource(R.string.database_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        saveTextState = false,
                        shape = DatabaseManagementFieldShape,
                        value = databasePassword,
                        onValueChange = { databasePassword = it },
                        label = { Text(stringResource(R.string.keepass_webdav_database_password)) },
                        placeholder = { Text(stringResource(R.string.keepass_webdav_database_password_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (showDatabasePassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = keepassCredentialKeyboardOptions(),
                        trailingIcon = {
                            IconButton(onClick = { showDatabasePassword = !showDatabasePassword }) {
                                Icon(
                                    if (showDatabasePassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        }
                    )
                    OutlinedTextField(
                        saveTextState = false,
                        shape = DatabaseManagementFieldShape,
                        value = keyFileName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.local_keepass_key_file_optional)) },
                        placeholder = { Text(stringResource(R.string.local_keepass_key_file_tap_to_select)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { keyFilePickerLauncher.launch(arrayOf("*/*")) },
                        trailingIcon = {
                            IconButton(onClick = { keyFilePickerLauncher.launch(arrayOf("*/*")) }) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null)
                            }
                        }
                    )
                    DatabaseManagementAnimatedReveal(visible = keyFileUri != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { keepKeyFileCopy = !keepKeyFileCopy }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = keepKeyFileCopy,
                                onCheckedChange = { keepKeyFileCopy = it },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.local_keepass_keep_key_file_copy))
                                Text(
                                    stringResource(R.string.local_keepass_keep_key_file_copy_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        saveTextState = false,
                        shape = DatabaseManagementFieldShape,
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(stringResource(R.string.description_optional)) },
                        placeholder = { Text(stringResource(R.string.description_placeholder)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAttach(
                        displayName.trim(),
                        databasePassword,
                        keyFileUri,
                        description.takeIf { it.isNotBlank() },
                        keyFileUri != null && keepKeyFileCopy,
                    )
                },
                shapes = ButtonDefaults.shapes(),
                enabled = displayName.isNotBlank() && (databasePassword.isNotBlank() || keyFileUri != null)
            ) {
                Text(stringResource(R.string.keepass_webdav_confirm_attach))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateWebDavDatabaseDialog(
    currentPath: String,
    onDismiss: () -> Unit,
    onGenerateKeyFile: (Uri) -> Unit,
    onCreate: (
        name: String,
        password: String,
        keyFileUri: Uri?,
        options: KeePassDatabaseCreationOptions,
        description: String?,
        keepKeyFileCopy: Boolean
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var useKeyFile by remember { mutableStateOf(false) }
    var keyFileUri by remember { mutableStateOf<Uri?>(null) }
    var keyFileName by remember { mutableStateOf("") }
    var keepKeyFileCopy by remember { mutableStateOf(false) }
    val defaultOptions = remember { KeePassDatabaseCreationOptions.remoteCompatibilityDefaults() }
    var formatVersion by remember { mutableStateOf(defaultOptions.formatVersion) }
    var cipherAlgorithm by remember { mutableStateOf(defaultOptions.cipherAlgorithm) }
    var kdfAlgorithm by remember { mutableStateOf(defaultOptions.kdfAlgorithm) }
    var transformRounds by remember { mutableStateOf(defaultOptions.transformRounds.toString()) }
    var memoryMb by remember {
        mutableStateOf((defaultOptions.memoryBytes / 1024L / 1024L).toString())
    }
    var parallelism by remember { mutableStateOf(defaultOptions.parallelism.toString()) }

    fun setUseKeyFile(enabled: Boolean) {
        useKeyFile = enabled
        if (!enabled) keepKeyFileCopy = false
    }

    val keyFilePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            keyFileUri = it
            keyFileName = it.lastPathSegment?.substringAfterLast("/") ?: "keyfile"
        }
    }
    val createKeyFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri: Uri? ->
        uri?.let {
            onGenerateKeyFile(it)
            keyFileUri = it
            keyFileName = it.lastPathSegment?.substringAfterLast("/") ?: "new_keyfile.xml"
        }
    }

    val availableCipherOptions = remember(formatVersion) {
        if (formatVersion == KeePassFormatVersion.KDBX3) {
            listOf(KeePassCipherAlgorithm.AES, KeePassCipherAlgorithm.TWOFISH)
        } else {
            listOf(KeePassCipherAlgorithm.AES, KeePassCipherAlgorithm.CHACHA20, KeePassCipherAlgorithm.TWOFISH)
        }
    }
    val availableKdfOptions = remember(formatVersion) {
        if (formatVersion == KeePassFormatVersion.KDBX3) {
            listOf(KeePassKdfAlgorithm.AES_KDF)
        } else {
            listOf(KeePassKdfAlgorithm.ARGON2D, KeePassKdfAlgorithm.ARGON2ID, KeePassKdfAlgorithm.AES_KDF)
        }
    }

    LaunchedEffect(formatVersion) {
        if (cipherAlgorithm !in availableCipherOptions) cipherAlgorithm = availableCipherOptions.first()
        if (kdfAlgorithm !in availableKdfOptions) {
            val previousDefaultRounds = KeePassDatabaseCreationOptions
                .defaultTransformRoundsFor(kdfAlgorithm)
                .toString()
            val nextKdfAlgorithm = availableKdfOptions.first()
            val shouldUseNextDefaultRounds = transformRounds.isBlank() || transformRounds == previousDefaultRounds
            kdfAlgorithm = nextKdfAlgorithm
            if (shouldUseNextDefaultRounds) {
                transformRounds = KeePassDatabaseCreationOptions
                    .defaultTransformRoundsFor(nextKdfAlgorithm)
                    .toString()
            }
        }
    }

    val roundsValue = transformRounds.toLongOrNull()
    val memoryMbValue = memoryMb.toLongOrNull()
    val parallelismValue = parallelism.toIntOrNull()
    val advancedOptionsValid = roundsValue != null && roundsValue > 0L &&
        (
            kdfAlgorithm == KeePassKdfAlgorithm.AES_KDF ||
                ((memoryMbValue != null && memoryMbValue > 0L) && (parallelismValue != null && parallelismValue > 0))
            )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = MaterialShapes.Clover4Leaf.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(24.dp))
                }
            }
        },
        title = { Text(stringResource(R.string.keepass_webdav_create_title)) },
        text = {
            CompositionLocalProvider(LocalFilledEntryForm provides true) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        stringResource(
                            R.string.keepass_webdav_create_target_path,
                            if (currentPath.isBlank()) stringResource(R.string.keepass_webdav_root_path) else "/$currentPath"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        saveTextState = false,
                        shape = DatabaseManagementFieldShape,
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.keepass_webdav_create_name_label)) },
                        placeholder = { Text(stringResource(R.string.keepass_webdav_create_name_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        saveTextState = false,
                        shape = DatabaseManagementFieldShape,
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.database_password)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = keepassCredentialKeyboardOptions(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        }
                    )
                    OutlinedTextField(
                        saveTextState = false,
                        shape = DatabaseManagementFieldShape,
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text(stringResource(R.string.confirm_password)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = keepassCredentialKeyboardOptions(),
                        isError = confirmPassword.isNotBlank() && confirmPassword != password
                    )
                    DatabaseManagementSwitchRow(
                        title = stringResource(R.string.local_keepass_use_key_file),
                        supporting = stringResource(R.string.local_keepass_use_key_file_desc),
                        icon = Icons.Default.Key,
                        checked = useKeyFile,
                        onCheckedChange = ::setUseKeyFile,
                        containerColor = databaseManagementInnerTileColor(),
                    )
                    DatabaseManagementAnimatedReveal(visible = useKeyFile) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                saveTextState = false,
                                shape = DatabaseManagementFieldShape,
                                value = keyFileName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.local_keepass_key_file)) },
                                placeholder = { Text(stringResource(R.string.local_keepass_key_file_pick_or_generate)) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { keyFilePickerLauncher.launch(arrayOf("*/*")) },
                                trailingIcon = {
                                    Row {
                                        IconButton(onClick = { createKeyFileLauncher.launch("monica.key") }) {
                                            Icon(Icons.Default.Add, contentDescription = null)
                                        }
                                        IconButton(onClick = { keyFilePickerLauncher.launch(arrayOf("*/*")) }) {
                                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                                        }
                                    }
                                }
                            )
                            DatabaseManagementAnimatedReveal(visible = keyFileUri != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { keepKeyFileCopy = !keepKeyFileCopy }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = keepKeyFileCopy,
                                        onCheckedChange = { keepKeyFileCopy = it },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.local_keepass_keep_key_file_copy))
                                        Text(
                                            stringResource(R.string.local_keepass_keep_key_file_copy_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    DatabaseManagementExpandableSection(
                        title = stringResource(R.string.local_keepass_advanced_crypto_options),
                        subtitle = "${keepassCipherLabel(cipherAlgorithm)} · ${keepassKdfLabel(kdfAlgorithm)}",
                        icon = Icons.Default.Tune,
                    ) {
                        KeepassWebDavOptionDropdown(
                            label = stringResource(R.string.local_keepass_kdbx_version),
                            selectedText = if (formatVersion == KeePassFormatVersion.KDBX3) {
                                stringResource(R.string.local_keepass_kdbx3)
                            } else {
                                stringResource(R.string.local_keepass_kdbx4)
                            },
                            options = KeePassFormatVersion.entries,
                            optionLabel = {
                                if (it == KeePassFormatVersion.KDBX3) stringResource(R.string.local_keepass_kdbx3)
                                else stringResource(R.string.local_keepass_kdbx4)
                            },
                            onSelected = { formatVersion = it }
                        )
                        KeepassWebDavOptionDropdown(
                            label = stringResource(R.string.local_keepass_cipher_algorithm),
                            selectedText = keepassCipherLabel(cipherAlgorithm),
                            options = availableCipherOptions,
                            optionLabel = { keepassCipherLabel(it) },
                            onSelected = { cipherAlgorithm = it }
                        )
                        KeepassWebDavOptionDropdown(
                            label = stringResource(R.string.local_keepass_kdf_algorithm),
                            selectedText = keepassKdfLabel(kdfAlgorithm),
                            options = availableKdfOptions,
                            optionLabel = { keepassKdfLabel(it) },
                            onSelected = {
                                val previousDefaultRounds = KeePassDatabaseCreationOptions
                                    .defaultTransformRoundsFor(kdfAlgorithm)
                                    .toString()
                                val shouldUseNextDefaultRounds = transformRounds.isBlank() ||
                                    transformRounds == previousDefaultRounds
                                kdfAlgorithm = it
                                if (shouldUseNextDefaultRounds) {
                                    transformRounds = KeePassDatabaseCreationOptions
                                        .defaultTransformRoundsFor(it)
                                        .toString()
                                }
                            }
                        )
                        OutlinedTextField(
                            saveTextState = false,
                            shape = DatabaseManagementFieldShape,
                            value = transformRounds,
                            onValueChange = { transformRounds = it.filter(Char::isDigit) },
                            label = { Text(stringResource(R.string.local_keepass_transform_rounds)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        DatabaseManagementAnimatedReveal(visible = kdfAlgorithm != KeePassKdfAlgorithm.AES_KDF) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    saveTextState = false,
                                    shape = DatabaseManagementFieldShape,
                                    value = memoryMb,
                                    onValueChange = { memoryMb = it.filter(Char::isDigit) },
                                    label = { Text(stringResource(R.string.local_keepass_kdf_memory_mb)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                                OutlinedTextField(
                                    saveTextState = false,
                                    shape = DatabaseManagementFieldShape,
                                    value = parallelism,
                                    onValueChange = { parallelism = it.filter(Char::isDigit) },
                                    label = { Text(stringResource(R.string.local_keepass_kdf_parallelism)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        saveTextState = false,
                        shape = DatabaseManagementFieldShape,
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(stringResource(R.string.description_optional)) },
                        placeholder = { Text(stringResource(R.string.description_placeholder)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val options = KeePassDatabaseCreationOptions(
                        formatVersion = formatVersion,
                        cipherAlgorithm = cipherAlgorithm,
                        kdfAlgorithm = kdfAlgorithm,
                        transformRounds = roundsValue ?: KeePassDatabaseCreationOptions.defaultTransformRoundsFor(kdfAlgorithm),
                        memoryBytes = ((memoryMbValue ?: (defaultOptions.memoryBytes / 1024L / 1024L)) * 1024L * 1024L),
                        parallelism = parallelismValue ?: defaultOptions.parallelism
                    ).normalized()
                    onCreate(
                        name.trim(),
                        password,
                        if (useKeyFile) keyFileUri else null,
                        options,
                        description.takeIf { it.isNotBlank() },
                        useKeyFile && keepKeyFileCopy,
                    )
                },
                shapes = ButtonDefaults.shapes(),
                enabled = name.isNotBlank() &&
                    ((password.isNotBlank() && password == confirmPassword) || (useKeyFile && keyFileUri != null)) &&
                    advancedOptionsValid
            ) {
                Text(stringResource(R.string.keepass_webdav_create_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> KeepassWebDavOptionDropdown(
    label: String,
    selectedText: String,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onSelected: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            saveTextState = false,
            shape = DatabaseManagementFieldShape,
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun keepassCipherLabel(algorithm: KeePassCipherAlgorithm): String {
    return when (algorithm) {
        KeePassCipherAlgorithm.AES -> stringResource(R.string.local_keepass_cipher_aes)
        KeePassCipherAlgorithm.CHACHA20 -> stringResource(R.string.local_keepass_cipher_chacha20)
        KeePassCipherAlgorithm.TWOFISH -> stringResource(R.string.local_keepass_cipher_twofish)
    }
}

@Composable
private fun keepassKdfLabel(algorithm: KeePassKdfAlgorithm): String {
    return when (algorithm) {
        KeePassKdfAlgorithm.AES_KDF -> stringResource(R.string.local_keepass_kdf_aes)
        KeePassKdfAlgorithm.ARGON2D -> stringResource(R.string.local_keepass_kdf_argon2d)
        KeePassKdfAlgorithm.ARGON2ID -> stringResource(R.string.local_keepass_kdf_argon2id)
    }
}
