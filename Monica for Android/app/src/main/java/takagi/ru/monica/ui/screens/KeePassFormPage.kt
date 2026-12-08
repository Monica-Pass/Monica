package takagi.ru.monica.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import takagi.ru.monica.R
import takagi.ru.monica.keepass.KeePassNativeResolvedRoute
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.LocalFilledEntryForm
import takagi.ru.monica.viewmodel.LocalKeePassViewModel

/** Only the scalar page phase participates in transitions. Credentials stay in the form. */
@Composable
internal fun LocalKeePassScreen(
    viewModel: LocalKeePassViewModel,
    onNavigateBack: () -> Unit,
    onNavigateNativeEntry: (KeePassNativeResolvedRoute) -> Unit,
) {
    var page by remember { mutableStateOf("manager") }
    var formSessionId by remember { mutableLongStateOf(0L) }
    var launchedFromSheet by remember { mutableStateOf(false) }
    var sheetResetToken by remember { mutableLongStateOf(0L) }
    var lockedDismiss by remember { mutableStateOf(false) }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var request by remember { mutableLongStateOf(0) }
    val lockGeneration by SessionManager.lockGeneration.collectAsState()
    var enteredGeneration by remember { mutableLongStateOf(lockGeneration) }
    val holder = rememberSaveableStateHolder()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun openForm(target: String, fromSheet: Boolean, selectedUri: Uri? = null) {
        lockedDismiss = false
        enteredGeneration = lockGeneration
        launchedFromSheet = fromSheet
        uri = selectedUri
        error = null
        formSessionId++
        page = target
    }

    fun close(immediateLock: Boolean = false) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        request++
        job?.cancel()
        job = null
        busy = false
        error = null
        uri = null
        lockedDismiss = immediateLock
        launchedFromSheet = false
        sheetResetToken++
        page = "manager"
    }

    DisposableEffect(Unit) { onDispose { request++; job?.cancel() } }
    LaunchedEffect(lockGeneration) {
        if (lockGeneration != enteredGeneration) {
            close(immediateLock = true)
        }
    }
    BackHandler(page != "manager") { close() }

    val isFormPage = page != "manager"
    val forceImmediateDismiss = lockedDismiss || (lockGeneration != enteredGeneration && isFormPage)

    KeePassCreateMotionHost(
        isFormPage = isFormPage,
        formSessionId = formSessionId,
        forceImmediateDismiss = forceImmediateDismiss,
        launchedFromSheet = launchedFromSheet,
        managerContent = {
            holder.SaveableStateProvider("manager") {
                LocalKeePassManagementScreen(
                    viewModel = viewModel,
                    onNavigateBack = onNavigateBack,
                    onNavigateNativeEntry = onNavigateNativeEntry,
                    isFormOpen = isFormPage && !forceImmediateDismiss,
                    launchedFromSheet = launchedFromSheet,
                    sheetResetToken = sheetResetToken,
                    onCreateDatabase = { fromSheet ->
                        openForm(target = "create", fromSheet = fromSheet)
                    },
                    onOpenDatabaseFile = { selected ->
                        openForm(target = "open", fromSheet = false, selectedUri = selected)
                    },
                )
            }
        },
        formContent = {
            // Remove sensitive form content in the same composition that observes a lock.
            if (lockGeneration != enteredGeneration) return@KeePassCreateMotionHost
            when (page) {
                "create" -> CreateKeePassDatabaseScreen(
                    onDismiss = { close() },
                    busy = busy,
                    error = error,
                    onGenerateKeyFile = { target, finished ->
                        val token = ++request
                        job = viewModel.generateKeyFile(target) { success ->
                            if (token == request) {
                                if (!success) error = (viewModel.operationState.value as? LocalKeePassViewModel.OperationState.Error)?.message
                                finished(success)
                            }
                        }
                    },
                    onCreate = { name, password, location, directory, key, options, copy ->
                        busy = true; error = null
                        val token = ++request
                        job = viewModel.createDatabase(name, password, location, directory, key, options, keepKeyFileCopy = copy) { success ->
                            if (token == request) {
                                busy = false
                                if (success) close() else error = (viewModel.operationState.value as? LocalKeePassViewModel.OperationState.Error)?.message
                            }
                        }
                    },
                )
                "open" -> uri?.let { selected ->
                    OpenKeePassDatabaseScreen(selected, { close() }, busy, error) { name, password, key, copy ->
                        busy = true; error = null
                        val token = ++request
                        job = viewModel.importExternalDatabase(name, selected, password, key, keepKeyFileCopy = copy) { success ->
                            if (token == request) {
                                busy = false
                                if (success) close() else error = (viewModel.operationState.value as? LocalKeePassViewModel.OperationState.Error)?.message
                            }
                        }
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun KeePassFormPage(
    title: String,
    onDismiss: () -> Unit,
    busy: Boolean,
    error: String?,
    testTagPrefix: String,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val createMotion = LocalKeePassCreateMotionScope.current
    CompositionLocalProvider(LocalFilledEntryForm provides true) {
        Scaffold(
            modifier = Modifier
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .testTag("${testTagPrefix}_page"),
            containerColor = databaseManagementPageBackgroundColor(),
            topBar = {
                DatabaseManagementTopAppBar(
                    title = {
                        Text(
                            title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        DatabaseManagementTonalIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.go_back),
                            onClick = onDismiss,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    },
                    scrollBehavior = scrollBehavior,
                    modifier = with(createMotion) { Modifier.keePassCreateSectionEntrance(stage = 0) },
                )
            },
            bottomBar = {
                DatabaseManagementFormActionBar(
                    testTagPrefix = testTagPrefix,
                    modifier = with(createMotion) { Modifier.keePassCreateSectionEntrance(stage = 2) },
                    content = actions,
                )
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
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("${testTagPrefix}_fields"),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    error?.let { message ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Default.Error,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.testTag("${testTagPrefix}_error"),
                                )
                            }
                        }
                    }
                    content()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun KeePassFormButtonGroup(
    firstLabel: String, secondLabel: String,
    firstClick: () -> Unit, secondClick: () -> Unit,
    enabled: Boolean = true, secondEnabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val stacked = LocalDensity.current.fontScale > 1.25f
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            DatabaseManagementConnectedActionButton(
                label = firstLabel,
                icon = null,
                radii = DatabaseManagementCornerRadii.vertical(first = true, last = false, outer = 20.dp, inner = 6.dp),
                enabled = enabled,
                minHeight = 50.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                onClick = firstClick,
                modifier = Modifier.fillMaxWidth(),
            )
            DatabaseManagementConnectedActionButton(
                label = secondLabel,
                icon = null,
                radii = DatabaseManagementCornerRadii.vertical(first = false, last = true, outer = 20.dp, inner = 6.dp),
                enabled = enabled && secondEnabled,
                minHeight = 50.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                onClick = secondClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            DatabaseManagementConnectedActionButton(
                label = firstLabel,
                icon = null,
                radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 20.dp, inner = 6.dp),
                enabled = enabled,
                minHeight = 50.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                onClick = firstClick,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            DatabaseManagementConnectedActionButton(
                label = secondLabel,
                icon = null,
                radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 20.dp, inner = 6.dp),
                enabled = enabled && secondEnabled,
                minHeight = 50.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                onClick = secondClick,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}
