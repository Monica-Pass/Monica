package takagi.ru.monica.ui.screens

import takagi.ru.monica.utils.AppLocaleStringResolver

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import takagi.ru.monica.utils.OneDriveAccountSession
import takagi.ru.monica.utils.OneDriveAuthManager
import takagi.ru.monica.utils.OneDriveKeePassFileSource
import takagi.ru.monica.utils.toOneDriveUserMessage
import takagi.ru.monica.viewmodel.MdbxKeyFileSelection
import takagi.ru.monica.viewmodel.MdbxViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MdbxOneDriveOpenScreen(
    viewModel: MdbxViewModel,
    onNavigateBack: () -> Unit
) {
    val strings = rememberScreenStrings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val operationState by viewModel.operationState.collectAsState()

    val authManager = remember { OneDriveAuthManager(context) }
    var session by remember { mutableStateOf<OneDriveAccountSession?>(null) }
    var isConnecting by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    var currentPath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<FileSourceEntry>>(emptyList()) }
    var isLoadingEntries by remember { mutableStateOf(false) }
    var selectedFile by remember { mutableStateOf<FileSourceEntry?>(null) }

    var masterPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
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
    val normalizedConfirmPassword = remember(confirmPassword) {
        Normalizer.normalize(confirmPassword, Normalizer.Form.NFC)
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

    fun loadDirectory(targetPath: String) {
        val activeSession = session ?: return
        scope.launch {
            isLoadingEntries = true
            viewModel.listOneDriveMdbxDirectory(
                accountId = activeSession.accountId,
                currentPath = targetPath
            ).fold(
                onSuccess = { listing ->
                    authError = null
                    currentPath = listing.currentPath
                    entries = listing.entries
                },
                onFailure = { error ->
                    authError = error.toOneDriveUserMessage(
                        AppLocaleStringResolver(context),
                        strings.get(R.string.mdbx_ui_onedrive_folder_error)
                    )
                }
            )
            isLoadingEntries = false
        }
    }

    LaunchedEffect(Unit) {
        viewModel.clearOperationState()
        runCatching { authManager.getCachedSession() }
            .getOrNull()
            ?.let { cached ->
                session = cached
                loadDirectory("")
            }
    }
    LaunchedEffect(selectedEngine) {
        if (selectedEngine == MdbxEngineType.RUST_MDBX2) {
            unlockMethod = MdbxUnlockMethod.MASTER_PASSWORD
            keyFile = null
        }
    }
    LaunchedEffect(operationState, submitted) {
        if (submitted && operationState is MdbxViewModel.OperationState.Success) {
            submitted = false
            viewModel.clearOperationState()
            onNavigateBack()
        }
    }

    fun signInOrSwitchAccount() {
        if (activity == null) return
        isConnecting = true
        authError = null
        scope.launch {
            runCatching { authManager.signIn(activity) }
                .onSuccess { activeSession ->
                    session = activeSession
                    selectedFile = null
                    loadDirectory("")
                }
                .onFailure { error ->
                    authError = error.toOneDriveUserMessage(
                        AppLocaleStringResolver(context),
                        strings.get(R.string.keepass_onedrive_sign_in_failed)
                    )
                }
            isConnecting = false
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
                val isFormValid = session != null &&
                    selectedFile != null &&
                    (!passwordRequired || (
                        normalizedMasterPassword.isNotBlank() &&
                            normalizedMasterPassword == normalizedConfirmPassword
                        )) &&
                    (!keyFileRequired || keyFile != null) &&
                    operationState !is MdbxViewModel.OperationState.Loading

                Button(
                    onClick = {
                        val submit: () -> Unit = submit@{
                            val s = session ?: return@submit
                            val file = selectedFile ?: return@submit
                            submitted = true
                            viewModel.connectToOneDriveVault(
                                masterPassword = masterPassword,
                                unlockMethod = unlockMethod,
                                keyFile = keyFile,
                                tigaMode = MdbxTigaMode.MULTI,
                                accountId = s.accountId,
                                accountLabel = s.displayName.ifBlank { s.username },
                                remoteFilePath = file.path,
                                description = null,
                                engineType = selectedEngine
                            )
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
                OneDriveLocationPanel(
                    session = session,
                    isConnecting = isConnecting,
                    accountActionLabel = if (session == null) {
                        stringResource(R.string.keepass_onedrive_sign_in_action)
                    } else {
                        stringResource(R.string.keepass_onedrive_switch_account)
                    },
                    connectionLabel = when {
                        isConnecting -> stringResource(R.string.keepass_webdav_status_connecting)
                        authError != null -> stringResource(R.string.keepass_webdav_status_failed)
                        session != null -> stringResource(R.string.keepass_webdav_status_connected)
                        else -> stringResource(R.string.keepass_webdav_status_not_connected)
                    },
                    connectionFailed = authError != null,
                    errorMessage = authError,
                    onAccountAction = ::signInOrSwitchAccount,
                    browserTitle = stringResource(R.string.mdbx_select_remote_file),
                    currentPath = currentPath,
                    isLoadingEntries = isLoadingEntries,
                    entries = entries,
                    emptyMessage = stringResource(R.string.mdbx_no_mdbx_files),
                    onNavigateUp = {
                        loadDirectory(
                            OneDriveKeePassFileSource.parentPathOf(
                                currentPath,
                                strings = AppLocaleStringResolver(context)
                            )
                        )
                        selectedFile = null
                    },
                    onRefresh = { loadDirectory(currentPath) },
                    entryEnabled = { entry ->
                        entry.isDirectory || entry.name.endsWith(".mdbx", ignoreCase = true)
                    },
                    entrySelected = { entry -> selectedFile?.path == entry.path },
                    entryIcon = { entry -> if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Key },
                    entrySupportingText = { entry -> entry.path.toOneDriveDisplayPath() },
                    onEntryClick = { entry ->
                        if (entry.isDirectory) {
                            loadDirectory(entry.path)
                            selectedFile = null
                        } else {
                            selectedFile = entry
                        }
                    }
                )

                // Vault unlock settings (only after file selected)
                DatabaseManagementAnimatedReveal(visible = selectedFile != null) {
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
                                    MdbxPasswordFieldSection(
                                        masterPassword = masterPassword,
                                        onMasterPasswordChange = { masterPassword = it },
                                        confirmPassword = confirmPassword,
                                        onConfirmPasswordChange = { confirmPassword = it },
                                        passwordRequired = passwordRequired
                                    )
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
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
