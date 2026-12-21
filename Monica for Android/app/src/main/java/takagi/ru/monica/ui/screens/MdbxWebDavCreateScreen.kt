package takagi.ru.monica.ui.screens

import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.security.certificateApproval
import takagi.ru.monica.security.ServerTransport
import takagi.ru.monica.security.ServerApproval
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.viewmodel.MdbxKeyFileSelection
import takagi.ru.monica.viewmodel.MdbxViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MdbxWebDavCreateScreen(
    viewModel: MdbxViewModel,
    onNavigateBack: () -> Unit
) {
    val strings = rememberScreenStrings()
    val scope = rememberCoroutineScope()
    val operationState by viewModel.operationState.collectAsState()

    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var webDavPassword by remember { mutableStateOf("") }
    var connectionAttempt by remember { mutableIntStateOf(0) }
    var showWebDavPassword by remember { mutableStateOf(false) }
    var connectionState by remember { mutableStateOf<ConnectionState>(ConnectionState.NotTested) }
    var pendingApproval by remember { mutableStateOf<ServerApproval?>(null) }
    var remoteDirectory by remember { mutableStateOf("") }

    var vaultName by remember { mutableStateOf("") }
    var masterPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var unlockMethod by remember { mutableStateOf(MdbxUnlockMethod.MASTER_PASSWORD) }
    var keyFile by remember { mutableStateOf<MdbxKeyFileSelection?>(null) }
    var keyFileError by remember { mutableStateOf<String?>(null) }
    var selectedTigaMode by remember { mutableStateOf(MdbxTigaMode.MULTI) }
    var selectedEngine by remember { mutableStateOf(MdbxEngineType.RUST_MDBX2) }
    var submitted by remember { mutableStateOf(false) }

    val passwordRequired = selectedEngine == MdbxEngineType.RUST_MDBX2 ||
        unlockMethod == MdbxUnlockMethod.MASTER_PASSWORD ||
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
                        stringResource(R.string.mdbx_create_vault_title),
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
                    serverUrl.isNotBlank() &&
                    username.isNotBlank() &&
                    webDavPassword.isNotBlank() &&
                    vaultName.isNotBlank() &&
                    (!passwordRequired || (
                        normalizedMasterPassword.isNotBlank() &&
                            normalizedMasterPassword == normalizedConfirmPassword
                        )) &&
                    (!keyFileRequired || keyFile != null) &&
                    operationState !is MdbxViewModel.OperationState.Loading &&
                    selectedTigaMode != MdbxTigaMode.GLITTER

                Button(
                    onClick = {
                        val submit: () -> Unit = submit@{
                            requireMdbxTigaCreationMode(selectedTigaMode)
                            submitted = true
                            viewModel.createWebDavVault(
                                name = vaultName,
                                masterPassword = masterPassword,
                                unlockMethod = unlockMethod,
                                keyFile = keyFile,
                                tigaMode = selectedTigaMode,
                                serverUrl = serverUrl,
                                username = username,
                                webDavPassword = webDavPassword,
                                remoteDirectoryPath = remoteDirectory.ifBlank { null },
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
                        Text(strings.get(R.string.mdbx_ui_remote_create_vault), fontWeight = FontWeight.SemiBold)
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
                                },
                                username = username,
                                onUsernameChange = {
                                    username = it
                                    connectionAttempt++
                                    pendingApproval = null
                                    connectionState = ConnectionState.NotTested
                                },
                                password = webDavPassword,
                                onPasswordChange = {
                                    webDavPassword = it
                                    connectionAttempt++
                                    pendingApproval = null
                                    connectionState = ConnectionState.NotTested
                                },
                                showPassword = showWebDavPassword,
                                onTogglePasswordVisibility = { showWebDavPassword = !showWebDavPassword },
                                connectionState = connectionState,
                                onTestConnection = ::testConnection
                            )
                            DatabaseManagementAnimatedReveal(visible = connectionState is ConnectionState.Connected) {
                                OutlinedTextField(
                                    shape = MdbxFieldShape,
                                    value = remoteDirectory,
                                    onValueChange = { remoteDirectory = it },
                                    label = { Text(stringResource(R.string.mdbx_webdav_directory)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                DatabaseManagementAnimatedReveal(visible = connectionState is ConnectionState.Connected) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        MdbxTigaModeSelector(selectedTigaMode, {
                            selectedTigaMode = it
                            if (selectedEngine == MdbxEngineType.RUST_MDBX2) unlockMethod = MdbxUnlockMethod.MASTER_PASSWORD
                        })

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DatabaseManagementSectionHeader(title = stringResource(R.string.mdbx_vault_settings))
                            MdbxCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    MdbxVaultNameField(
                                        vaultName = vaultName,
                                        onVaultNameChange = { vaultName = it }
                                    )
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
