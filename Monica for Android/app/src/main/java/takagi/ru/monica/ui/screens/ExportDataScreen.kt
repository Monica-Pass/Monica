package takagi.ru.monica.ui.screens

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch

import takagi.ru.monica.bitwarden.export.*
import takagi.ru.monica.security.SessionManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.BackupPreferences
import takagi.ru.monica.data.SteamMaFileExportCandidate
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.transfer.*
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.M3IdentityVerifyDialog
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.utils.BiometricHelper

private class PendingDatabaseExport(
    val source: ImportDestination,
    val option: ExportOption,
    val preferences: BackupPreferences,
    val password: String?,
    val steamIds: Set<Long>,
    val jsonPermit: BitwardenJsonExportPermit? = null,
    val jsonRequest: BitwardenJsonExportRequest? = null,
)

private class SteamExportVerificationRequest(
    val source: ImportDestination,
    val option: ExportOption,
    val ids: Set<Long>,
    val generation: Long,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExportDataScreen(
    onNavigateBack: () -> Unit,
    onExportZip: suspend (Uri, BackupPreferences, String?, ImportDestination, TransferProgressReporter) -> Result<String>,
    onExportKdbx: suspend (Uri, String, ImportDestination, TransferProgressReporter) -> Result<String>,
    onLoadSteamMaFileCandidates: suspend (ImportDestination) -> Result<List<SteamMaFileExportCandidate>>,
    onExportSteamMaFile: suspend (Uri, Set<Long>, ImportDestination, TransferProgressReporter) -> Result<String>,
    onExportBitwardenJson: suspend (Uri, String?, ImportDestination, BitwardenJsonExportPermit, TransferProgressReporter) -> Result<String> = { _, _, _, _, _ -> Result.failure(IllegalStateException("JSON export unavailable")) },
    biometricEnabled: Boolean = false,
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var sourceKey by rememberSaveable { mutableStateOf(ImportDestination.Local.key) }
    val dataJob by DatabaseExportJobs.state.collectAsState()
    val job = dataJob?.takeIf { it.kind == DataTaskKind.EXPORT }
    LaunchedEffect(Unit) { DatabaseExportJobs.recoverInterrupted(context.applicationContext) }
    val source = ImportDestination.fromKey(job?.sourceKey ?: sourceKey)
    var formatKey by rememberSaveable { mutableStateOf(ExportOption.ZIP_BACKUP.name) }
    val option = ExportOption.valueOf(job?.formatKey ?: formatKey)
    LaunchedEffect(job?.id) {
        job?.let { sourceKey = it.sourceKey; formatKey = it.formatKey }
    }
    var preferences by remember { mutableStateOf(BackupPreferences()) }
    var showZipProtection by remember { mutableStateOf(false) }
    var showFormats by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<PendingDatabaseExport?>(null) }
    val exporting = job?.status == ExportJobStatus.RUNNING
    var steamCandidates by remember { mutableStateOf<List<SteamMaFileExportCandidate>>(emptyList()) }
    var selectedSteamIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var loadingSteam by remember { mutableStateOf(false) }
    var showSteamRisk by remember { mutableStateOf(false) }
    var showSteamIdentity by remember { mutableStateOf(false) }
    var steamIdentityRequest by remember { mutableStateOf<SteamExportVerificationRequest?>(null) }
    var steamBiometric by remember { mutableStateOf<takagi.ru.monica.utils.BiometricAuthHelper?>(null) }
    val steamLockGeneration by SecurityManager.dataReadGeneration.collectAsState()
    var identityPassword by remember { mutableStateOf("") }
    var identityError by remember { mutableStateOf(false) }
    var showJsonIdentity by remember { mutableStateOf(false) }
    var jsonPermit by remember { mutableStateOf<BitwardenJsonExportPermit?>(null) }
    var jsonRequest by remember { mutableStateOf<BitwardenJsonExportRequest?>(null) }
    var jsonGrantJob by remember { mutableStateOf<Job?>(null) }
    val jsonLifecycleOwner = LocalLifecycleOwner.current
    val jsonAlive = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    var jsonIssues by remember { mutableStateOf<List<BitwardenJsonIssue>>(emptyList()) }
    val jsonOption = option == ExportOption.BITWARDEN_JSON || option == ExportOption.BITWARDEN_JSON_ENCRYPTED
    val jsonUnlocked by SessionManager.isUnlocked.collectAsState()
    val jsonLockGeneration by SessionManager.lockGeneration.collectAsState()
    fun currentSteam(request: SteamExportVerificationRequest): Boolean {
        val activeJob = DatabaseExportJobs.state.value
        val exportJob = activeJob?.takeIf { it.kind == DataTaskKind.EXPORT }
        return jsonAlive.get() && steamIdentityRequest === request && showSteamIdentity &&
            request.source.key == (exportJob?.sourceKey ?: sourceKey) &&
            request.option.name == (exportJob?.formatKey ?: formatKey) &&
            request.ids == selectedSteamIds && activeJob?.status != ExportJobStatus.RUNNING &&
            SecurityManager.dataReadGeneration.value == request.generation &&
            jsonLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            context.getSystemService(android.os.PowerManager::class.java)?.isInteractive == true &&
            context.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == false
    }
    fun cancelSteamIdentity() {
        val prompt = steamBiometric
        steamBiometric = null
        steamIdentityRequest = null
        showSteamIdentity = false
        identityPassword = ""
        prompt?.cancelAuthentication()
    }
    LaunchedEffect(source.key, option.name, selectedSteamIds, steamLockGeneration) {
        steamIdentityRequest?.let { if (!currentSteam(it)) cancelSteamIdentity() }
    }
    fun currentJson(request: BitwardenJsonExportRequest, foreground: Boolean = true): Boolean {
        val activeJob = DatabaseExportJobs.state.value
        val exportJob = activeJob?.takeIf { it.kind == DataTaskKind.EXPORT }
        val selectedSource = exportJob?.sourceKey ?: sourceKey
        val selectedFormat = exportJob?.formatKey ?: formatKey
        return jsonAlive.get() && jsonRequest === request && request.active &&
            request.source.key == selectedSource && request.option.name == selectedFormat &&
            activeJob?.status != ExportJobStatus.RUNNING &&
            SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == request.lockGeneration &&
            (!foreground || jsonLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    fun cancelJson(preservePicker: Boolean = false) {
        jsonGrantJob?.cancel(); jsonGrantJob = null
        jsonIssues = emptyList(); showJsonIdentity = false
        if (jsonRequest != null || jsonOption) {
            showPassword = false; password = ""; confirmation = ""; identityPassword = ""
        }
        jsonPermit?.clear(); jsonPermit = null
        val preserve = preservePicker && jsonRequest?.let {
            it.choosingDocument && pending?.jsonRequest === it && currentJson(it, foreground = false)
        } == true
        if (!preserve) {
            jsonRequest?.revoke(); jsonRequest = null
            pending?.takeIf { it.jsonRequest != null }?.let { it.jsonPermit?.clear(); pending = null }
        }
    }
    LaunchedEffect(jsonUnlocked, jsonLockGeneration) {
        if (!jsonUnlocked || jsonRequest?.lockGeneration?.let { it != jsonLockGeneration } == true) cancelJson()
        else jsonIssues = emptyList()
    }
    LaunchedEffect(source.key, option.name) {
        jsonRequest?.let { if (it.source != source || it.option != option) cancelJson() }
    }
    DisposableEffect(jsonLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) cancelSteamIdentity()
            if (event == Lifecycle.Event.ON_STOP) {
                cancelJson(preservePicker = true)
                showZipProtection = false
                showPassword = false; password = ""; confirmation = ""; passwordVisible = false
            }
        }
        jsonLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            jsonLifecycleOwner.lifecycle.removeObserver(observer)
            jsonAlive.set(false); cancelSteamIdentity(); cancelJson()
        }
    }
    LaunchedEffect(source.key, option.name, jsonLockGeneration) {
        showZipProtection = false
        if (!jsonOption) { showPassword = false; password = ""; confirmation = ""; passwordVisible = false }
    }
    val security = remember { SecurityManager(context) }
    val biometric = remember { BiometricHelper(context) }

    fun loadSteam() {
        loadingSteam = true
        scope.launch {
            val requestedSource = source
            val result = onLoadSteamMaFileCandidates(requestedSource)
            if (ImportDestination.fromKey(sourceKey) == requestedSource) result.onSuccess {
                steamCandidates = it
                selectedSteamIds = it.map { account -> account.id }.toSet()
            }.onFailure { snackbar.showSnackbar(it.message ?: screenStrings.get(R.string.export_data_error)) }
            loadingSteam = false
        }
    }
    LaunchedEffect(sourceKey, option) {
        steamCandidates = emptyList(); selectedSteamIds = emptySet()
        if (option == ExportOption.STEAM_MAFILE) loadSteam()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val request = pending
        val jsonAllowed = request?.jsonRequest?.let {
            currentJson(it, foreground = false) && it.returnDocument()
        } ?: (request?.jsonPermit == null)
        pending = null
        if (request?.jsonRequest != null) {
            if (!jsonAllowed) request.jsonRequest.revoke()
            if (jsonRequest === request.jsonRequest) jsonRequest = null
        }
        val uri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && request != null && uri != null && jsonAllowed) {
            val accessModes = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val grantedModes = if (uri.scheme == ContentResolver.SCHEME_CONTENT) runCatching {
                listOf(Intent.FLAG_GRANT_READ_URI_PERMISSION, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    .fold(0) { granted, mode ->
                        if (context.checkUriPermission(uri, Process.myPid(), Process.myUid(), mode) == PackageManager.PERMISSION_GRANTED)
                            granted or mode else granted
                    }
            }.getOrDefault(0) else 0
            val requiredModes = if (request.option == ExportOption.ZIP_BACKUP || request.option == ExportOption.STEAM_MAFILE)
                accessModes else Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            if ((grantedModes and requiredModes) != requiredModes) {
                request.jsonPermit?.clear()
                request.jsonRequest?.revoke()
                scope.launch { snackbar.showSnackbar(screenStrings.get(R.string.export_document_permission_missing), duration = SnackbarDuration.Long) }
                return@rememberLauncherForActivityResult
            }
            val uriGrantFlags = (result.data?.flags ?: 0) and accessModes and grantedModes
            val started = DatabaseExportJobs.start(context.applicationContext, request.source.key, uri, request.option.name,
                uriGrantFlags = uriGrantFlags) { progress ->
                when (request.option) {
                    ExportOption.ZIP_BACKUP -> onExportZip(uri, request.preferences, request.password, request.source, progress)
                    ExportOption.TOTP_CSV, ExportOption.GOOGLE_OTP_QR -> error("Authenticator exports require a foreground session")
                    ExportOption.KDBX -> onExportKdbx(uri, checkNotNull(request.password), request.source, progress)
                    ExportOption.STEAM_MAFILE -> onExportSteamMaFile(uri, request.steamIds, request.source, progress)
                    ExportOption.BITWARDEN_JSON, ExportOption.BITWARDEN_JSON_ENCRYPTED -> {
                        val generation = SessionManager.lockGeneration.value
                        onExportBitwardenJson(uri, request.password, request.source, checkNotNull(request.jsonPermit), progress).let { result ->
                            val error = result.exceptionOrNull()
                            if (error is BitwardenJsonRejected) withContext(Dispatchers.Main) {
                                if (sourceKey == request.source.key && formatKey == request.option.name && jsonAlive.get() && jsonLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation) jsonIssues = error.issues
                            }
                            if (error == null) result else Result.failure(IllegalStateException(screenStrings.get(
                                if (error is BitwardenJsonRejected) R.string.bw_json_blocked else R.string.bw_json_reason_unavailable)))
                        }
                    }
                }
            }
            if (!started) request.jsonPermit?.clear()
            if (!started) scope.launch {
                withContext(Dispatchers.IO) {
                    runCatching {
                        if (android.provider.DocumentsContract.isDocumentUri(context, uri)) {
                            android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri)
                        }
                    }
                }
                snackbar.showSnackbar(screenStrings.get(R.string.transfer_background_start_failed))
            }
        } else request?.jsonPermit?.clear()
    }
    fun chooseLocation(secret: String? = null, expectedJson: BitwardenJsonExportRequest? = if (jsonOption) jsonRequest else null) {
        if (jsonOption && (expectedJson == null || !currentJson(expectedJson) || jsonPermit == null || !expectedJson.chooseDocument())) return
        val request = PendingDatabaseExport(expectedJson?.source ?: source, expectedJson?.option ?: option,
            preferences, secret, selectedSteamIds.toSet(), jsonPermit.takeIf { expectedJson != null }, expectedJson)
        pending = request
        if (expectedJson != null) jsonPermit = null
        var spec = exportDocumentSpec(option, encryptedZip = option == ExportOption.ZIP_BACKUP && secret != null)
        if (option == ExportOption.STEAM_MAFILE && selectedSteamIds.size == 1) {
            spec = ExportDocumentSpec("steam_${System.currentTimeMillis()}.maFile", "application/json")
        }
        try {
            picker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = spec.mimeType
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                putExtra(Intent.EXTRA_TITLE, spec.fileName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    // This is a navigation hint; the returned document still needs an actual grant.
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                        DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download"))
                }
            })
        } catch (error: Exception) {
            pending?.jsonPermit?.clear(); pending = null
            if (expectedJson != null) cancelJson()
            scope.launch { snackbar.showSnackbar(if (expectedJson != null) screenStrings.get(R.string.bw_json_reason_unavailable) else screenStrings.get(R.string.error_launch_export, error.message.orEmpty())) }
        }
        password = ""; confirmation = ""
    }
    fun verifiedSteam(request: SteamExportVerificationRequest) {
        if (!currentSteam(request)) return
        cancelSteamIdentity()
        chooseLocation()
    }
    fun verifiedJson(request: BitwardenJsonExportRequest) {
        if (!currentJson(request) || !showJsonIdentity || !request.authenticated()) return
        showJsonIdentity = false; identityPassword = ""
        jsonGrantJob = scope.launch {
            var granted: BitwardenJsonExportPermit? = null
            try {
                val permit = BitwardenJsonExportPermit.grant(context, request.source, request.lockGeneration)
                granted = permit
                currentCoroutineContext().ensureActive()
                if (!currentJson(request)) return@launch
                jsonPermit?.clear(); jsonPermit = permit; granted = null
                if (request.option == ExportOption.BITWARDEN_JSON_ENCRYPTED) {
                    password = ""; confirmation = ""; passwordError = null; showPassword = true
                } else chooseLocation(expectedJson = request)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (currentJson(request)) { cancelJson(); snackbar.showSnackbar(screenStrings.get(R.string.bw_json_reason_unavailable)) }
            } finally { granted?.clear() }
        }
    }
    fun begin() {
        if (dataJob?.status == ExportJobStatus.RUNNING || pending != null) return
        if (jsonOption) {
            if (jsonRequest != null || !SessionManager.isUnlocked.value) return
            jsonIssues = emptyList(); identityPassword = ""; identityError = false
            jsonRequest = BitwardenJsonExportRequest(source, option, SessionManager.lockGeneration.value)
            showJsonIdentity = true; return
        }
        if (option == ExportOption.STEAM_MAFILE) { showSteamRisk = true; return }
        if (option == ExportOption.ZIP_BACKUP) { showZipProtection = true; return }
        if (option == ExportOption.KDBX) {
            password = ""; confirmation = ""; passwordError = null; showPassword = true
        } else chooseLocation()
    }
    val formatTitle = option.titleRes()
    val topBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val fontScale = LocalDensity.current.fontScale
    val selectedScopeCount = listOf(
        preferences.includePasswords,
        preferences.includePasskeys,
        preferences.includeAuthenticators,
        preferences.includeBankCards || preferences.includeDocuments,
        preferences.includeNotes,
        preferences.includeImages,
        preferences.includeTrash,
    ).count { it }

    Scaffold(
        modifier = Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.export_data_title),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                subtitle = if (fontScale < 1.3f) {
                    {
                        Text(
                            text = stringResource(R.string.export_data_description),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else null,
                navigationIcon = {
                    TransferTopBarBackButton(onClick = onNavigateBack)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                scrollBehavior = topBarScrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            TransferExpressiveBottomBar {
                if (!exporting && option in listOf(ExportOption.GOOGLE_OTP_QR, ExportOption.TOTP_CSV)) {
                    key(source, option) {
                        AuthenticatorExportAction(source, option, dataJob?.status != ExportJobStatus.RUNNING && pending == null)
                    }
                } else {
                Button(
                    onClick = { if (exporting) onNavigateBack() else begin() },
                    shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                    enabled = exporting || (dataJob?.status != ExportJobStatus.RUNNING && pending == null && (option != ExportOption.ZIP_BACKUP || preferences.hasDatabaseExportContent()) &&
                        (option != ExportOption.STEAM_MAFILE || (!loadingSteam && selectedSteamIds.isNotEmpty()))),
                    modifier = Modifier
                        .testTag("database_export_start")
                        .fillMaxWidth()
                        .heightIn(min = ButtonDefaults.MediumContainerHeight),
                    contentPadding = ButtonDefaults.MediumContentPadding,
                ) {
                    Icon(
                        imageVector = if (exporting) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Upload,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.MediumIconSize),
                    )
                    Spacer(Modifier.width(ButtonDefaults.MediumIconSpacing))
                    Text(
                        text = stringResource(
                            if (exporting) R.string.transfer_background_continue else R.string.transfer_choose_location
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (exporting) {
                TransferProgressCard(job!!.progress, background = true)
            } else job?.let { state ->
                val succeeded = state.status == ExportJobStatus.SUCCEEDED
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = if (succeeded) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    contentColor = if (succeeded) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            ExpressiveDynamicBadge(
                                icon = if (succeeded) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                polygon = if (succeeded) MaterialShapes.Sunny else MaterialShapes.SoftBurst,
                                containerColor = if (succeeded) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                contentColor = if (succeeded) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onError
                                },
                                size = 46.dp,
                                iconSize = 24.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (succeeded) R.string.transfer_export_done else R.string.export_data_error
                                    ),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                state.message?.let {
                                    Text(
                                        text = it,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            FilledTonalButton(
                                onClick = DatabaseExportJobs::dismiss,
                                shapes = ButtonDefaults.shapes(),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                    contentColor = if (succeeded) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    },
                                ),
                            ) {
                                Text(stringResource(R.string.close))
                            }
                        }
                    }
                }
            }

            TransferDestinationField(
                destination = source,
                onSelect = { sourceKey = it.key; DatabaseExportJobs.dismiss() },
                enabled = !exporting && pending == null,
                forExport = true,
            )

            TransferSectionHeader(title = stringResource(R.string.content_block_format))
            TransferChoiceRow(
                title = stringResource(formatTitle),
                subtitle = stringResource(option.descriptionRes()),
                icon = option.transferIcon(),
                enabled = !exporting && pending == null,
                iconPolygon = option.transferPolygon(),
                morphOnPolygonChange = true,
                onClick = { showFormats = true },
            )

            if (jsonOption) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TransferTonalNoticeCard(
                        text = stringResource(R.string.bw_json_boundary),
                        icon = Icons.Default.Info,
                        iconPolygon = MaterialShapes.Pentagon,
                    )
                    if (option == ExportOption.BITWARDEN_JSON) {
                        TransferTonalNoticeCard(
                            text = stringResource(R.string.bw_json_plain_warning),
                            icon = Icons.Default.WarningAmber,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            badgeContainerColor = MaterialTheme.colorScheme.error,
                            badgeContentColor = MaterialTheme.colorScheme.onError,
                            iconPolygon = MaterialShapes.SoftBurst,
                        )
                    }
                }
            }
            if (jsonIssues.isNotEmpty()) BitwardenJsonIssueList(jsonIssues)

            if (!exporting && option == ExportOption.ZIP_BACKUP) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TransferSectionHeader(
                        title = stringResource(R.string.transfer_contents),
                        badgeText = "$selectedScopeCount/7",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        ExportScopeToggle(
                            title = stringResource(R.string.backup_content_passwords),
                            checked = preferences.includePasswords,
                            icon = Icons.Default.Password,
                            index = 0,
                            count = 7,
                        ) {
                            preferences = preferences.copy(includePasswords = it)
                        }
                        ExportScopeToggle(
                            title = stringResource(R.string.backup_content_passkeys),
                            checked = preferences.includePasskeys,
                            icon = Icons.Default.Key,
                            index = 1,
                            count = 7,
                        ) {
                            preferences = preferences.copy(includePasskeys = it)
                        }
                        ExportScopeToggle(
                            title = stringResource(R.string.backup_content_authenticators),
                            checked = preferences.includeAuthenticators,
                            icon = Icons.Default.Security,
                            index = 2,
                            count = 7,
                        ) {
                            preferences = preferences.copy(includeAuthenticators = it)
                        }
                        ExportScopeToggle(
                            title = stringResource(R.string.backup_content_wallet),
                            checked = preferences.includeBankCards || preferences.includeDocuments,
                            icon = Icons.Default.CreditCard,
                            index = 3,
                            count = 7,
                        ) {
                            preferences = preferences.copy(includeBankCards = it, includeDocuments = it)
                        }
                        ExportScopeToggle(
                            title = stringResource(R.string.backup_content_notes),
                            checked = preferences.includeNotes,
                            icon = Icons.Default.Description,
                            index = 4,
                            count = 7,
                        ) {
                            preferences = preferences.copy(includeNotes = it)
                        }
                        ExportScopeToggle(
                            title = stringResource(R.string.transfer_images_attachments),
                            checked = preferences.includeImages,
                            icon = Icons.Default.Image,
                            index = 5,
                            count = 7,
                        ) {
                            preferences = preferences.copy(includeImages = it)
                        }
                        ExportScopeToggle(
                            title = stringResource(R.string.backup_content_trash),
                            checked = preferences.includeTrash,
                            icon = Icons.Default.DeleteOutline,
                            index = 6,
                            count = 7,
                        ) {
                            preferences = preferences.copy(
                                includeTrash = it,
                                includeTrashAndHistory = it,
                                includeGeneratorHistory = false,
                            )
                        }
                    }
                    ExportScopeToggle(
                        title = stringResource(R.string.backup_content_webdav_config),
                        checked = preferences.includeWebDavConfig,
                        icon = Icons.Default.Tune,
                        index = 0,
                        count = 1,
                        checkedPolygon = MaterialShapes.Clover4Leaf,
                    ) {
                        preferences = preferences.copy(includeWebDavConfig = it)
                    }
                    TransferTonalNoticeCard(
                        text = stringResource(R.string.zip_config_backup_hint),
                        icon = Icons.Default.Lock,
                        iconPolygon = MaterialShapes.Clover4Leaf,
                    )
                }
            }
            if (!exporting && option == ExportOption.STEAM_MAFILE) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(Modifier.padding(16.dp)) {
                        SteamMaFileExportOptionsContent(
                            candidates = steamCandidates,
                            selectedIds = selectedSteamIds,
                            isLoading = loadingSteam,
                            onToggle = { selectedSteamIds = if (it in selectedSteamIds) selectedSteamIds - it else selectedSteamIds + it },
                            onSelectAll = { selectedSteamIds = steamCandidates.map { it.id }.toSet() },
                            onClear = { selectedSteamIds = emptySet() },
                            onRefresh = ::loadSteam,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
    if (showFormats) ModalBottomSheet(
        onDismissRequest = { showFormats = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
                        Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(22.dp))
                    }
                }
                Text(
                    text = stringResource(R.string.content_block_format),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ExportOption.entries.forEachIndexed { index, value ->
                    TransferChoiceRow(
                        title = stringResource(value.titleRes()),
                        subtitle = stringResource(value.descriptionRes()),
                        icon = value.transferIcon(),
                        selected = option == value,
                        index = index,
                        count = ExportOption.entries.size,
                        selectionOption = true,
                        inSheet = true,
                        iconPolygon = MaterialShapes.Circle,
                        selectedPolygon = value.transferPolygon(),
                        onClick = {
                            formatKey = value.name
                            DatabaseExportJobs.dismiss()
                            showFormats = false
                        },
                    )
                }
            }
        }
    }
    if (showZipProtection && option == ExportOption.ZIP_BACKUP) ZipBackupProtectionDialog(
        encryptionRequired = preferences.includePasskeys || preferences.includeImages || preferences.includeWebDavConfig,
        onDismiss = { showZipProtection = false },
        onConfirm = { encrypted, format ->
            showZipProtection = false
            preferences = preferences.copy(encryptionFormat = format)
            if (encrypted) {
                password = ""; confirmation = ""; passwordError = null; passwordVisible = false; showPassword = true
            } else chooseLocation()
        },
    )
    if (showPassword) ZipEncryptionPasswordDialog(password, confirmation, passwordVisible, passwordError,
        title = stringResource(if (option == ExportOption.KDBX) R.string.export_option_kdbx else if (jsonOption) R.string.bw_json_encrypted_title else R.string.zip_backup_password_title),
        description = stringResource(if (option == ExportOption.KDBX) R.string.transfer_kdbx_password_description else if (jsonOption) R.string.bw_json_file_password else R.string.zip_backup_password_desc),
        onPasswordChange = { password = it; passwordError = null }, onConfirmationChange = { confirmation = it; passwordError = null },
        onPasswordVisibleChange = { passwordVisible = it },
        onDismiss = { showPassword = false; password = ""; confirmation = ""; if (jsonOption) cancelJson() },
        onConfirm = {
            passwordError = when {
                password.isEmpty() -> screenStrings.get(R.string.import_data_password_cannot_be_empty)
                password != confirmation -> screenStrings.get(R.string.transfer_password_mismatch)
                else -> null
            }
            if (passwordError == null) { showPassword = false; chooseLocation(password) }
        })
    if (showJsonIdentity) {
    val request = jsonRequest
    if (request != null) takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog(
        manager = security,
        title = stringResource(R.string.export_data),
        icon = Icons.Default.Upload,
        message = stringResource(R.string.bw_json_boundary),
        confirmText = stringResource(R.string.start_export),
        requirePassword = security.isMasterPasswordSet(),
        isRequestCurrent = { showJsonIdentity && currentJson(request) },
        onDismiss = { cancelJson() },
        onSuccess = { verifiedJson(request) },
        onBiometricClick = if (context is FragmentActivity && biometricEnabled && biometric.isBiometricAvailable()) ({
            biometric.authenticate(context, screenStrings.get(R.string.verify_identity), screenStrings.get(R.string.bw_json_title),
                onSuccess = { verifiedJson(request) }, onError = { if (currentJson(request)) scope.launch { snackbar.showSnackbar(it) } }, onFailed = {})
        }) else null,
    )
    }
    if (showSteamRisk) AlertDialog(onDismissRequest = { showSteamRisk = false },
        title = { Text(stringResource(R.string.steam_mafile_export_confirm_title)) },
        text = { Text(stringResource(R.string.steam_mafile_export_confirm_message, selectedSteamIds.size)) },
        confirmButton = { TextButton(onClick = {
            showSteamRisk = false
            cancelSteamIdentity()
            steamIdentityRequest = SteamExportVerificationRequest(source, option, selectedSteamIds.toSet(), SecurityManager.dataReadGeneration.value)
            showSteamIdentity = true
        }) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = { showSteamRisk = false }) { Text(stringResource(R.string.cancel)) } })
    val steamRequest = steamIdentityRequest
    if (showSteamIdentity && steamRequest != null) key(steamRequest) {
        takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog(
            manager = security,
            title = stringResource(R.string.export_data),
            icon = Icons.Default.Upload,
            message = stringResource(R.string.steam_mafile_export_verify_message),
            confirmText = stringResource(R.string.start_export),
            requirePassword = security.isMasterPasswordSet(),
            isRequestCurrent = { currentSteam(steamRequest) },
            onDismiss = ::cancelSteamIdentity,
            onSuccess = { verifiedSteam(steamRequest) },
            onBiometricClick = if (context is FragmentActivity && biometricEnabled && biometric.isBiometricAvailable()) ({
                if (currentSteam(steamRequest)) {
                    steamBiometric?.cancelAuthentication()
                    val prompt = takagi.ru.monica.utils.BiometricAuthHelper(context)
                    steamBiometric = prompt
                    prompt.authenticate(context, screenStrings.get(R.string.verify_identity), screenStrings.get(R.string.steam_mafile_export_verify_subtitle),
                        onSuccess = { if (steamBiometric === prompt) verifiedSteam(steamRequest) },
                        onError = { _, message ->
                            if (steamBiometric === prompt && currentSteam(steamRequest)) {
                                steamBiometric = null
                                scope.launch { snackbar.showSnackbar(message) }
                            }
                        },
                        onCancel = { if (steamBiometric === prompt) steamBiometric = null },
                    )
                }
            }) else null,
        )
    }
}

private fun ExportOption.titleRes(): Int = when (this) {
    ExportOption.GOOGLE_OTP_QR -> R.string.google_otp_qr
    ExportOption.TOTP_CSV -> R.string.totp_csv_title
    ExportOption.ZIP_BACKUP -> R.string.transfer_zip_title
    ExportOption.KDBX -> R.string.export_option_kdbx
    ExportOption.BITWARDEN_JSON -> R.string.bw_json_title
    ExportOption.BITWARDEN_JSON_ENCRYPTED -> R.string.bw_json_encrypted_title
    ExportOption.STEAM_MAFILE -> R.string.steam_mafile_export_title
}

private fun ExportOption.descriptionRes(): Int = when (this) {
    ExportOption.GOOGLE_OTP_QR -> R.string.google_otp_export
    ExportOption.TOTP_CSV -> R.string.totp_csv_description
    ExportOption.ZIP_BACKUP -> R.string.transfer_zip_description
    ExportOption.KDBX -> R.string.transfer_kdbx_description
    ExportOption.BITWARDEN_JSON, ExportOption.BITWARDEN_JSON_ENCRYPTED -> R.string.bw_json_description
    ExportOption.STEAM_MAFILE -> R.string.steam_mafile_export_desc
}

private fun ExportOption.transferIcon(): ImageVector = when (this) {
    ExportOption.GOOGLE_OTP_QR -> Icons.Default.QrCode
    ExportOption.TOTP_CSV -> Icons.Default.TableChart
    ExportOption.ZIP_BACKUP -> Icons.Default.Archive
    ExportOption.KDBX -> Icons.Default.Key
    ExportOption.BITWARDEN_JSON -> Icons.Default.Description
    ExportOption.BITWARDEN_JSON_ENCRYPTED -> Icons.Default.Lock
    ExportOption.STEAM_MAFILE -> Icons.Default.Security
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun ExportOption.transferPolygon(): RoundedPolygon = when (this) {
    ExportOption.GOOGLE_OTP_QR -> MaterialShapes.Cookie6Sided
    ExportOption.TOTP_CSV -> MaterialShapes.Square
    ExportOption.ZIP_BACKUP -> MaterialShapes.Cookie9Sided
    ExportOption.KDBX -> MaterialShapes.Gem
    ExportOption.BITWARDEN_JSON -> MaterialShapes.Pentagon
    ExportOption.BITWARDEN_JSON_ENCRYPTED -> MaterialShapes.SoftBurst
    ExportOption.STEAM_MAFILE -> MaterialShapes.Clover4Leaf
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExportScopeToggle(
    title: String,
    checked: Boolean,
    icon: ImageVector,
    index: Int,
    count: Int,
    enabled: Boolean = true,
    checkedPolygon: RoundedPolygon = MaterialShapes.Cookie4Sided,
    onChange: (Boolean) -> Unit,
) {
    val toggle = takagi.ru.monica.ui.haptic.switchCheckedChange(checked, enabled, onCheckedChange = onChange)
    val reduceAnimations = LocalReduceAnimations.current
    val effectsSpec = if (reduceAnimations) snap<Color>() else MaterialTheme.motionScheme.fastEffectsSpec()
    val containerColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = effectsSpec,
        label = "scopeToggleContainer",
    )
    val shape = rememberTransferGroupedShape(
        index = index,
        count = count,
        selected = false,
        outerRadius = 24.dp,
        innerRadius = 6.dp,
    )
    Surface(
        onClick = { toggle(!checked) },
        enabled = enabled,
        shape = shape,
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressiveMorphingBadge(
                icon = icon,
                fromPolygon = MaterialShapes.Circle,
                toPolygon = checkedPolygon,
                morphed = checked,
                containerColor = if (checked) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (checked) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                size = 36.dp,
                iconSize = 18.dp,
            )
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
            )
            Switch(checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ZipEncryptionPasswordDialog(
    password: String,
    confirmation: String,
    passwordVisible: Boolean,
    errorMessage: String?,
    hintMessage: String? = null,
    title: String = stringResource(R.string.zip_backup_password_title),
    description: String = stringResource(R.string.zip_backup_password_desc),
    onPasswordChange: (String) -> Unit,
    onConfirmationChange: (String) -> Unit,
    onPasswordVisibleChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ExpressiveDynamicBadge(
                icon = Icons.Default.Lock,
                polygon = MaterialShapes.SoftBurst,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
        },
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hintMessage != null) {
                    Text(
                        text = hintMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TransferPasswordField(
                        value = password,
                        onValueChange = onPasswordChange,
                        label = stringResource(R.string.zip_backup_password_label),
                        passwordVisible = passwordVisible,
                        onTogglePasswordVisible = { onPasswordVisibleChange(!passwordVisible) },
                        showVisibilityToggle = true,
                        isError = errorMessage != null && password.isEmpty(),
                        groupPosition = TransferFieldGroupPosition.Top,
                        imeAction = ImeAction.Next,
                    )
                    TransferPasswordField(
                        value = confirmation,
                        onValueChange = onConfirmationChange,
                        label = stringResource(R.string.zip_backup_password_confirm_label),
                        passwordVisible = passwordVisible,
                        showVisibilityToggle = false,
                        isError = errorMessage != null,
                        errorMessage = errorMessage,
                        groupPosition = TransferFieldGroupPosition.Bottom,
                        imeAction = ImeAction.Done,
                        keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.zip_backup_password_export))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamMaFileExportOptionsContent(
    candidates: List<SteamMaFileExportCandidate>,
    selectedIds: Set<Long>,
    isLoading: Boolean,
    onToggle: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onRefresh: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.steam_mafile_export_selected_count, selectedIds.size),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onSelectAll, enabled = candidates.isNotEmpty()) {
                Text(stringResource(R.string.steam_mafile_export_select_all))
            }
            TextButton(onClick = onClear, enabled = selectedIds.isNotEmpty()) {
                Text(stringResource(R.string.steam_mafile_export_clear))
            }
            FilledTonalIconButton(onClick = onRefresh, enabled = !isLoading) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
            }
        }

        if (isLoading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(32.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.steam_mafile_export_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (candidates.isEmpty()) {
            TransferTonalNoticeCard(
                text = stringResource(R.string.steam_mafile_export_empty),
                icon = Icons.Default.Security,
                iconPolygon = MaterialShapes.Clover4Leaf,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                candidates.forEachIndexed { index, account ->
                    val checked = account.id in selectedIds
                    Surface(
                        onClick = { onToggle(account.id) },
                        shape = rememberTransferGroupedShape(
                            index = index,
                            count = candidates.size,
                            selected = checked,
                            outerRadius = 20.dp,
                            innerRadius = 6.dp,
                            selectedInnerRadius = 14.dp,
                        ),
                        color = if (checked) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MaterialTheme.colorScheme.primary,
                                    uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = account.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
