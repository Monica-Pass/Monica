package takagi.ru.monica.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Restore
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
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.data.MdbxUnlockMethod
import takagi.ru.monica.ui.components.LocalFilledEntryForm
import takagi.ru.monica.viewmodel.MdbxKeyFileSelection
import takagi.ru.monica.viewmodel.MdbxViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MdbxLocalOpenScreen(
    viewModel: MdbxViewModel,
    onNavigateBack: () -> Unit
) {
    val strings = rememberScreenStrings()
    val scope = rememberCoroutineScope()
    val operationState by viewModel.operationState.collectAsState()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var restoreBackup by remember { mutableStateOf(false) }
    var masterPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var unlockMethod by remember { mutableStateOf(MdbxUnlockMethod.MASTER_PASSWORD) }
    var keyFile by remember { mutableStateOf<MdbxKeyFileSelection?>(null) }
    var keyFileError by remember { mutableStateOf<String?>(null) }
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

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) { selectedUri = uri; restoreBackup = false }
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { selectedUri = uri; restoreBackup = true }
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

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = databaseManagementPageBackgroundColor(),
        topBar = {
            MdbxTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.mdbx_open_vault_button),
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
                val isFormValid = selectedUri != null &&
                    (!passwordRequired || (
                        normalizedMasterPassword.isNotBlank() &&
                            normalizedMasterPassword == normalizedConfirmPassword
                        )) &&
                    (!keyFileRequired || keyFile != null) &&
                    operationState !is MdbxViewModel.OperationState.Loading

                Button(
                    onClick = {
                        val submit: () -> Unit = submit@{
                            selectedUri?.let { uri ->
                                submitted = true
                                if (restoreBackup) {
                                    viewModel.restoreCompleteMdbxBackup(uri, masterPassword, unlockMethod, keyFile)
                                    return@submit
                                }
                                viewModel.importLocalVault(
                                    sourceUri = uri,
                                    name = null,
                                    masterPassword = masterPassword,
                                    unlockMethod = unlockMethod,
                                    keyFile = keyFile,
                                    tigaMode = MdbxTigaMode.MULTI,
                                    description = null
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
                        Text(
                            stringResource(if (restoreBackup) R.string.webdav_restore_backup_title else R.string.mdbx_open_vault_button),
                            fontWeight = FontWeight.SemiBold,
                        )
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
                // Select File section
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DatabaseManagementSectionHeader(title = strings.get(R.string.import_data_select_file))
                    MdbxCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                                DatabaseManagementConnectedActionButton(
                                    label = stringResource(R.string.mdbx_open_local_vault_button),
                                    icon = Icons.Rounded.FolderOpen,
                                    radii = DatabaseManagementCornerRadii.vertical(first = true, last = false, outer = 22.dp, inner = 8.dp),
                                    minHeight = 52.dp,
                                    containerColor = if (selectedUri != null && !restoreBackup) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    contentColor = if (selectedUri != null && !restoreBackup) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                DatabaseManagementConnectedActionButton(
                                    label = stringResource(R.string.webdav_restore_backup_title),
                                    icon = Icons.Rounded.Restore,
                                    radii = DatabaseManagementCornerRadii.vertical(first = false, last = true, outer = 22.dp, inner = 8.dp),
                                    minHeight = 52.dp,
                                    containerColor = if (selectedUri != null && restoreBackup) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        databaseManagementInnerTileColor()
                                    },
                                    contentColor = if (selectedUri != null && restoreBackup) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    onClick = { backupPicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            DatabaseManagementAnimatedReveal(visible = selectedUri != null) {
                                selectedUri?.let { uri ->
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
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
                                                Icons.Default.Description,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Text(
                                                text = uri.lastPathSegment.orEmpty(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Unlock Vault section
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
                                includeDeviceKey = true,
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

                MdbxOperationFeedback(operationState)
            }
        }
        }
    }
}
