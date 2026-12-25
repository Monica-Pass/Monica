package takagi.ru.monica.ui.screens

import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.security.certificateApproval
import takagi.ru.monica.security.ServerTransport
import takagi.ru.monica.security.ServerApproval
import takagi.ru.monica.utils.AppLocaleStringResolver

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.Normalizer
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.MdbxEngineType
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.data.MdbxUnlockMethod
import takagi.ru.monica.ui.components.LocalFilledEntryForm
import takagi.ru.monica.utils.FileSourceEntry
import takagi.ru.monica.utils.WebDavKeePassFileSource
import takagi.ru.monica.viewmodel.MdbxKeyFileSelection
import takagi.ru.monica.viewmodel.MdbxViewModel
import takagi.ru.monica.webdav.WebDavErrorClassifier
import takagi.ru.monica.webdav.WebDavErrorKind

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MdbxWebDavOpenScreen(
    viewModel: MdbxViewModel,
    onNavigateBack: () -> Unit
) {
    val strings = rememberScreenStrings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val operationState by viewModel.operationState.collectAsState()

    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var webDavPassword by remember { mutableStateOf("") }
    var connectionAttempt by remember { mutableIntStateOf(0) }
    var showWebDavPassword by remember { mutableStateOf(false) }
    var connectionState by remember { mutableStateOf<ConnectionState>(ConnectionState.NotTested) }
    var pendingApproval by remember { mutableStateOf<ServerApproval?>(null) }

    var webDavCurrentPath by remember(serverUrl, username, webDavPassword) { mutableStateOf("") }
    var webDavEntries by remember { mutableStateOf<List<FileSourceEntry>>(emptyList()) }
    var webDavIsLoadingEntries by remember { mutableStateOf(false) }
    var selectedWebDavFile by remember { mutableStateOf<FileSourceEntry?>(null) }

    var masterPassword by remember { mutableStateOf("") }
    var unlockMethod by remember { mutableStateOf(MdbxUnlockMethod.MASTER_PASSWORD) }
    var keyFile by remember { mutableStateOf<MdbxKeyFileSelection?>(null) }
    var keyFileError by remember { mutableStateOf<String?>(null) }
    var selectedEngine by remember { mutableStateOf(MdbxEngineType.RUST_MDBX2) }
    var submitted by remember { mutableStateOf(false) }

    val passwordRequired = unlockMethod == MdbxUnlockMethod.MASTER_PASSWORD ||
        unlockMethod == MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE
    val keyFileRequired = unlockMethod == MdbxUnlockMethod.KEY_FILE ||
        unlockMethod == MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE

    val normalizedMasterPassword = remember(masterPassword) {
        Normalizer.normalize(masterPassword, Normalizer.Form.NFC)
    }

    val keyFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                keyFileError = null
                viewModel.readSelectedKeyFile(uri)
                    .onSuccess { keyFile = it }
                    .onFailure { keyFileError = it.message ?: strings.get(R.string.mdbx_ui_key_file_read_error) }
            }
        }
    }

    val keyFileCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                keyFileError = null
                viewModel.writeGeneratedKeyFile(uri)
                    .onSuccess { keyFile = it }
                    .onFailure { keyFileError = it.message ?: strings.get(R.string.mdbx_ui_key_file_generate_error) }
            }
        }
    }

    var listingError by remember { mutableStateOf<Int?>(null) }
    var listingRevision by remember { mutableIntStateOf(0) }
    fun loadWebDavDirectory(path: String?) {
        webDavCurrentPath = path.orEmpty()
        selectedWebDavFile = null
        webDavEntries = emptyList()
        listingError = null
        webDavIsLoadingEntries = true
        listingRevision++
    }
    LaunchedEffect(connectionState, serverUrl, username, webDavPassword, webDavCurrentPath, listingRevision) {
        if (connectionState !is ConnectionState.Connected) return@LaunchedEffect
        listingError = null
        webDavIsLoadingEntries = true
        viewModel.listWebDavDirectory(serverUrl, username, webDavPassword, webDavCurrentPath)
            .onSuccess { webDavEntries = it }
            .onFailure { error ->
                webDavEntries = emptyList()
                selectedWebDavFile = null
                listingError = when (WebDavErrorClassifier.classify(error).kind) {
                    WebDavErrorKind.AuthFailed -> R.string.webdav_error_auth_failed
                    WebDavErrorKind.PermissionDenied -> R.string.keepass_webdav_load_files_failed
                    else -> R.string.keepass_webdav_load_files_failed
                }
            }
        webDavIsLoadingEntries = false
    }

    LaunchedEffect(Unit) {
        viewModel.clearOperationState()
    }
    LaunchedEffect(operationState, submitted) {
        if (submitted && operationState is MdbxViewModel.OperationState.Success) {
            submitted = false
            viewModel.clearOperationState()
            onNavigateBack()
        }
    }

    fun testConnection() {
        val generation = SessionManager.lockGeneration.value
        val attempt = ++connectionAttempt
        connectionState = ConnectionState.Testing
        scope.launch {
            val approval = ServerTransport.webDavApproval(serverUrl)
            if (connectionAttempt != attempt) return@launch
            if (generation != SessionManager.lockGeneration.value) {
                connectionState = ConnectionState.NotTested
                return@launch
            }
            if (approval != null) {
                pendingApproval = approval
                connectionState = ConnectionState.NotTested
                return@launch
            }
            val result = viewModel.testWebDavConnection(serverUrl, username, webDavPassword)
            if (connectionAttempt != attempt) return@launch
            if (generation != SessionManager.lockGeneration.value) {
                connectionState = ConnectionState.NotTested
                return@launch
            }
            val error = result.exceptionOrNull()
            val certificateError = error?.certificateApproval()
            if (certificateError != null) {
                pendingApproval = certificateError
                connectionState = ConnectionState.NotTested
                return@launch
            }
            connectionState = if (result.isSuccess) ConnectionState.Connected
            else ConnectionState.Failed(error?.message ?: "Unknown error")
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = databaseManagementPageBackgroundColor(),
        topBar = {
            MdbxTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.mdbx_connect_to_remote_vault),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    DatabaseManagementTonalIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        onClick = onNavigateBack,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            MdbxFormActionBar {
                val isFormValid = connectionState is ConnectionState.Connected &&
                    selectedWebDavFile != null &&
                    serverUrl.isNotBlank() &&
                    username.isNotBlank() &&
                    webDavPassword.isNotBlank() &&
                    (!passwordRequired || normalizedMasterPassword.isNotBlank()) &&
                    (!keyFileRequired || keyFile != null) &&
                    operationState !is MdbxViewModel.OperationState.Loading

                Button(
                    onClick = {
                        val submit: () -> Unit = submit@{
                            selectedWebDavFile?.let { file ->
                                submitted = true
                                viewModel.connectToExistingWebDavVault(
                                    masterPassword = masterPassword,
                                    unlockMethod = unlockMethod,
                                    keyFile = keyFile,
                                    tigaMode = MdbxTigaMode.MULTI,
                                    serverUrl = serverUrl,
                                    username = username,
                                    webDavPassword = webDavPassword,
                                    remoteFilePath = file.path,
                                    description = null,
                                    engineType = selectedEngine
                                )
                            }
                        }
                        submit()
                    },
                    enabled = isFormValid,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    if (operationState is MdbxViewModel.OperationState.Loading) {
                        DatabaseManagementExpressiveSpinner(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.mdbx_creating_vault), fontWeight = FontWeight.SemiBold)
                    } else {
                        Text(stringResource(R.string.mdbx_connect_to_remote_vault), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    ) { padding ->
        CompositionLocalProvider(LocalFilledEntryForm provides true) {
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // WebDAV Connection
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DatabaseManagementSectionHeader(title = strings.get(R.string.mdbx_ui_webdav_connection))
                    MdbxCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MdbxWebDavConnectionSection(
                                serverUrl = serverUrl,
                                onServerUrlChange = {
                                    serverUrl = it
                                    connectionAttempt++
                                    pendingApproval = null
                                    connectionState = ConnectionState.NotTested
                                    selectedWebDavFile = null
                                    webDavEntries = emptyList()
                                },
                                username = username,
                                onUsernameChange = {
                                    username = it
                                    connectionAttempt++
                                    pendingApproval = null
                                    connectionState = ConnectionState.NotTested
                                    selectedWebDavFile = null
                                    webDavEntries = emptyList()
                                },
                                password = webDavPassword,
                                onPasswordChange = {
                                    webDavPassword = it
                                    connectionAttempt++
                                    pendingApproval = null
                                    connectionState = ConnectionState.NotTested
                                    selectedWebDavFile = null
                                    webDavEntries = emptyList()
                                },
                                showPassword = showWebDavPassword,
                                onTogglePasswordVisibility = { showWebDavPassword = !showWebDavPassword },
                                connectionState = connectionState,
                                onTestConnection = ::testConnection
                            )
                        }
                    }
                }

                // Browse Remote Files
                DatabaseManagementAnimatedReveal(visible = connectionState is ConnectionState.Connected) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DatabaseManagementSectionHeader(title = stringResource(R.string.mdbx_select_remote_file))
                        MdbxCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (webDavCurrentPath.isNotBlank()) "/$webDavCurrentPath" else "/",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                                        DatabaseManagementConnectedIconButton(
                                            icon = Icons.Default.ArrowUpward,
                                            contentDescription = stringResource(R.string.mdbx_webdav_parent_dir),
                                            radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 20.dp, inner = 6.dp),
                                            enabled = webDavCurrentPath.isNotBlank(),
                                            minHeight = 40.dp,
                                            onClick = {
                                                val parent = WebDavKeePassFileSource.parentPathOf(
                                                    webDavCurrentPath,
                                                    strings = AppLocaleStringResolver(context)
                                                )
                                                loadWebDavDirectory(parent)
                                                selectedWebDavFile = null
                                            },
                                            modifier = Modifier.width(40.dp),
                                        )
                                        DatabaseManagementConnectedIconButton(
                                            icon = Icons.Default.Refresh,
                                            contentDescription = stringResource(R.string.mdbx_webdav_refresh),
                                            radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 20.dp, inner = 6.dp),
                                            minHeight = 40.dp,
                                            onClick = { loadWebDavDirectory(webDavCurrentPath) },
                                            modifier = Modifier.width(40.dp),
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 320.dp),
                                    shape = MdbxFieldShape,
                                    color = databaseManagementInnerTileColor(),
                                ) {
                                    if (webDavIsLoadingEntries) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(28.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            DatabaseManagementExpressiveSpinner(
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(28.dp),
                                            )
                                        }
                                    } else if (listingError != null) {
                                        Text(
                                            stringResource(requireNotNull(listingError)),
                                            modifier = Modifier.padding(16.dp),
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    } else if (webDavEntries.isEmpty()) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                stringResource(R.string.mdbx_no_mdbx_files),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier.heightIn(max = 300.dp),
                                            contentPadding = PaddingValues(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            items(webDavEntries, key = { it.path }) { entry ->
                                                val isMdbxFile = !entry.isDirectory &&
                                                    entry.name.endsWith(".mdbx", ignoreCase = true)
                                                val isSelected = selectedWebDavFile?.path == entry.path
                                                val itemShape = RoundedCornerShape(14.dp)

                                                Surface(
                                                    shape = itemShape,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                                    } else {
                                                        databaseManagementCardSurfaceColor()
                                                    },
                                                ) {
                                                    ListItem(
                                                        headlineContent = {
                                                            Text(
                                                                entry.name,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                                color = when {
                                                                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                                                    entry.isDirectory || isMdbxFile -> MaterialTheme.colorScheme.onSurface
                                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                                                }
                                                            )
                                                        },
                                                        leadingContent = {
                                                            Icon(
                                                                if (entry.isDirectory) Icons.Default.Folder
                                                                else Icons.Default.Key,
                                                                contentDescription = null,
                                                                tint = when {
                                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                                    entry.isDirectory -> MaterialTheme.colorScheme.primary
                                                                    isMdbxFile -> MaterialTheme.colorScheme.onSurfaceVariant
                                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                                },
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        },
                                                        trailingContent = {
                                                            when {
                                                                entry.isDirectory -> Icon(
                                                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                                isSelected -> Icon(
                                                                    Icons.Default.CheckCircle,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        },
                                                        colors = ListItemDefaults.colors(
                                                            containerColor = Color.Transparent
                                                        ),
                                                        modifier = Modifier
                                                            .clip(itemShape)
                                                            .mdbxClickable(
                                                                enabled = entry.isDirectory || isMdbxFile,
                                                                shape = itemShape,
                                                            ) {
                                                                if (entry.isDirectory) {
                                                                    loadWebDavDirectory(entry.path)
                                                                    selectedWebDavFile = null
                                                                } else if (isMdbxFile) {
                                                                    selectedWebDavFile = entry
                                                                }
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                DatabaseManagementAnimatedReveal(visible = selectedWebDavFile != null) {
                                    selectedWebDavFile?.let { file ->
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MdbxFieldShape,
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                                Text(
                                                    "${stringResource(R.string.mdbx_webdav_selected_file)}: ${file.name}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Vault unlock settings (only after file selected)
                DatabaseManagementAnimatedReveal(visible = selectedWebDavFile != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        MdbxEngineTypeSection(
                            selectedEngine = selectedEngine,
                            onEngineChange = { selectedEngine = it },
                            remote = true,
                            allowLegacyImport = true
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DatabaseManagementSectionHeader(title = stringResource(R.string.mdbx_unlock_existing_vault))
                            MdbxCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (passwordRequired) {
                                        MdbxMasterPasswordField(masterPassword, { masterPassword = it })
                                    }
                                    MdbxUnlockMethodSection(
                                        unlockMethod = unlockMethod,
                                        onUnlockMethodChange = { unlockMethod = it },
                                        embedded = true
                                    )
                                    MdbxKeyFileSection(
                                        keyFile = keyFile,
                                        keyFileError = keyFileError,
                                        keyFileRequired = keyFileRequired,
                                        onPickKeyFile = { keyFilePickerLauncher.launch(arrayOf("*/*")) },
                                        onGenerateKeyFile = { keyFileCreateLauncher.launch("monica-mdbx.key") },
                                        embedded = true
                                    )
                                }
                            }
                        }
                    }
                }

                MdbxOperationFeedback(operationState)
            }
        }
        }
    }
    pendingApproval?.let { certificate ->
        ServerApprovalDialog(
            approval = certificate,
            onDismiss = { pendingApproval = null },
            onContinue = {
                pendingApproval = null
                testConnection()
            },
        )
    }
}
