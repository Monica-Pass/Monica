package takagi.ru.monica.passkey.hardware

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import takagi.ru.monica.R

data class HardwareKeyUiState(
    val info: DeviceInfo? = null,
    val transport: String = "",
    val busy: Boolean = false,
    val error: Int? = null,
    val requestError: Int? = null,
    val status: Int? = null,
    val request: HardwareWebAuthn? = null,
    val featureEnabled: Boolean = true,
    val providerMode: Boolean = false,
    val pin: String = "",
    val pinDialog: Boolean = false,
    val currentPin: String = "",
    val newPin: String = "",
    val confirmPin: String = "",
    val credentials: HardwareCredentials.Snapshot? = null,
    val assertions: List<FidoCommands.GetAssertionResponse> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HardwareKeyScreen(
    state: HardwareKeyUiState,
    onBack: () -> Unit,
    onConnectUsb: () -> Unit,
    onDisconnect: () -> Unit,
    onPin: (String) -> Unit,
    onPinDialog: (Boolean) -> Unit,
    onPinFields: (String, String, String) -> Unit,
    onSavePin: () -> Unit,
    onReadCredentials: () -> Unit,
    onPerform: () -> Unit,
    onChooseAssertion: (FidoCommands.GetAssertionResponse) -> Unit
) {
    val dialogProperties = hardwareDialogProperties()
    var showRegistrationHelp by remember { mutableStateOf(false) }
    var pinVisible by remember(state.pin.isEmpty()) { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.hardware_key_title),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        AnimatedContent(
                            targetState = state.info != null,
                            label = "subtitle_anim"
                        ) { connected ->
                            if (connected) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                    Text(
                                        text = stringResource(R.string.hardware_key_connected_via, state.transport.uppercase()),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.hardware_key_connect_short),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onBack,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.hardware_key_back)
                        )
                    }
                },
                actions = {
                    if (state.info != null) {
                        FilledTonalIconButton(
                            onClick = onDisconnect,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.LinkOff,
                                contentDescription = stringResource(R.string.hardware_key_disconnect)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (state.providerMode && state.featureEnabled) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 4.dp,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val canPerform = !state.busy && state.request != null && state.info != null &&
                            (!state.info.clientPinSet || state.pin.isNotEmpty())

                        Button(
                            onClick = onPerform,
                            enabled = canPerform,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("hardware-perform"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = if (state.request?.create == true) Icons.Default.AddModerator else Icons.Default.VerifiedUser,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(if (state.request?.create == true) R.string.hardware_key_create else R.string.hardware_key_authenticate),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = onBack,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.hardware_key_cancel),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Setting toggle
            if (!state.providerMode) {
                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    HardwarePasskeySetting()
                }
            }

            if (!state.featureEnabled) return@Column

            // Trusted browsers subpage row
            if (!state.providerMode) {
                val context = LocalContext.current
                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    takagi.ru.monica.ui.components.SettingsSubpageRow(
                        setting = takagi.ru.monica.ui.screens.Setting.TRUSTED_BROWSERS,
                        icon = Icons.Default.Language,
                        index = 0,
                        count = 1,
                        onClick = {
                            context.startActivity(
                                android.content.Intent(
                                    context,
                                    takagi.ru.monica.passkey.TrustedBrowsersActivity::class.java
                                )
                            )
                        }
                    )
                }
            }

            // WebAuthn request highlight card
            state.request?.let { request ->
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (request.create) Icons.Default.Key else Icons.Default.Security,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = stringResource(if (request.create) R.string.hardware_key_create else R.string.hardware_key_authenticate),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = request.rpId,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        if (request.userName.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.AccountCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = request.userName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Text(
                            text = stringResource(if (request.create) R.string.hardware_key_create_note else R.string.hardware_key_get_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            lineHeight = 20.sp
                        )
                    }
                }
            }

            // Connection / Discovery Hero Card
            if (state.info == null || state.busy) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Usb,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.hardware_key_connect),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.hardware_key_connect_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (state.busy) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.TouchApp,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = stringResource(R.string.hardware_key_wait),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onConnectUsb,
                                enabled = !state.busy,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.weight(1f).height(48.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.hardware_key_find_usb),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (state.busy) {
                                FilledTonalButton(
                                    onClick = onDisconnect,
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.height(48.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                ) {
                                    Text(stringResource(R.string.hardware_key_disconnect))
                                }
                            }
                        }
                    }
                }
            }

            // Error banner
            (state.requestError ?: state.error)?.let { errorRes ->
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().testTag("hardware-error")
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = stringResource(errorRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Status banner
            state.status?.let { statusRes ->
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.CheckCircleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = stringResource(statusRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Connected Device Details
            state.info?.let { info ->
                ExpressiveCard(
                    modifier = Modifier.testTag("hardware-info-card"),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    SectionHeader(
                        title = R.string.hardware_key_information,
                        icon = Icons.Outlined.PermDeviceInformation,
                        badge = state.transport.uppercase()
                    )

                    // Hero feature pill row (Material 3 Expressive chip style)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExpressiveFeaturePill(
                            modifier = Modifier.weight(1f),
                            label = R.string.hardware_key_resident,
                            supported = info.options["rk"] == true,
                            icon = Icons.Default.VpnKey
                        )
                        ExpressiveFeaturePill(
                            modifier = Modifier.weight(1f),
                            label = R.string.hardware_key_uv,
                            supported = info.supportsBuiltInUv,
                            icon = Icons.Default.Fingerprint
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        thickness = 1.dp
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoRow(R.string.hardware_key_aaguid, info.aaguid?.toString().orEmpty(), monospace = true)
                        InfoRow(R.string.hardware_key_protocols, info.versions.joinToString(", "))
                        info.firmwareVersion?.let { InfoRow(R.string.hardware_key_firmware, it.toString()) }
                        InfoRow(
                            R.string.hardware_key_pin_status,
                            stringResource(
                                when (info.options["clientPin"]) {
                                    true -> R.string.hardware_key_pin_set
                                    false -> R.string.hardware_key_pin_unset
                                    else -> R.string.hardware_key_unsupported
                                }
                            )
                        )
                    }
                }

                // PIN Management Card
                val canManagePin = info.options.containsKey("clientPin") && info.pinUvAuthProtocols.any { it in 1..2 }
                val needsPin = info.clientPinSet && (state.providerMode || info.supportsCredMgmt || info.supportsCredMgmtPreview)
                if (canManagePin || needsPin) {
                    ExpressiveCard(
                        modifier = Modifier.testTag("hardware-pin-card"),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        SectionHeader(
                            title = R.string.hardware_key_pin_section,
                            icon = Icons.Outlined.Lock
                        )

                        Text(
                            text = stringResource(if (info.clientPinSet) R.string.hardware_key_pin_ready_hint else R.string.hardware_key_pin_setup_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (needsPin) {
                            OutlinedTextField(
                                value = state.pin,
                                onValueChange = onPin,
                                label = { Text(stringResource(R.string.hardware_key_pin)) },
                                singleLine = true,
                                visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { pinVisible = !pinVisible }, enabled = !state.busy) {
                                        Icon(if (pinVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            stringResource(if (pinVisible) R.string.hide_password else R.string.show_password))
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                enabled = !state.busy,
                                shape = RoundedCornerShape(16.dp),
                                leadingIcon = {
                                    Icon(Icons.Default.Pin, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hardware-pin")
                            )
                        }

                        if (canManagePin) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onPinDialog(true) },
                                    enabled = !state.busy && !info.clientPinSet,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.hardware_key_set_pin))
                                }
                                FilledTonalButton(
                                    onClick = { onPinDialog(true) },
                                    enabled = !state.busy && info.clientPinSet,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.hardware_key_change_pin))
                                }
                            }
                        }
                    }
                }

                // Credentials Management on Key Card
                if (!state.providerMode && (info.supportsCredMgmt || info.supportsCredMgmtPreview)) {
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        SectionHeader(
                            title = R.string.hardware_key_credentials_section,
                            icon = Icons.Outlined.Key
                        )
                        FilledTonalButton(
                            onClick = onReadCredentials,
                            enabled = !state.busy && state.pin.isNotEmpty(),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.hardware_key_read_credentials),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // How to Register Card (Material 3 Expressive Action Panel)
            if (!state.providerMode) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SectionHeader(
                            title = R.string.hardware_key_registration_section,
                            icon = Icons.Outlined.AddCircleOutline
                        )
                        Text(
                            text = stringResource(R.string.hardware_key_registration_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = { showRegistrationHelp = true },
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.hardware_key_registration_help),
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    }
                }
            }

            // Credentials snapshot view
            state.credentials?.let { snapshot ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.hardware_key_count, snapshot.existing, snapshot.remaining),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        snapshot.accounts.forEachIndexed { index, account ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                    thickness = 1.dp
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Key,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = account.rpId,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = account.userName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Assertions selection list
            if (state.assertions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.hardware_key_choose_account),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    state.assertions.forEach { assertion ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onChooseAssertion(assertion) }
                        ) {
                            Row(
                                Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.AccountCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = assertion.user?.displayName ?: assertion.user?.name ?: stringResource(R.string.hardware_key_unknown_account),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Help Dialog with Expressive Shape & Tone
    if (showRegistrationHelp) {
        AlertDialog(
            properties = dialogProperties,
            onDismissRequest = { showRegistrationHelp = false },
            icon = {
                Icon(
                    Icons.Outlined.HelpOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.hardware_key_registration_help),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.hardware_key_instructions),
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 22.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.hardware_key_no_import),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRegistrationHelp = false }) {
                    Text(stringResource(R.string.hardware_key_back), fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Set / Change PIN Dialog
    if (state.pinDialog) {
        AlertDialog(
            properties = dialogProperties,
            onDismissRequest = { if (!state.busy) onPinDialog(false) },
            icon = {
                Icon(
                    Icons.Outlined.Pin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(if (state.info?.clientPinSet == true) R.string.hardware_key_change_pin else R.string.hardware_key_set_pin),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.hardware_key_pin_policy, maxOf(4, state.info?.minPinLength ?: 4)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.info?.clientPinSet == true) {
                        PinField(state.currentPin, R.string.hardware_key_current_pin, state.busy) {
                            onPinFields(it, state.newPin, state.confirmPin)
                        }
                    }
                    PinField(state.newPin, R.string.hardware_key_new_pin, state.busy) {
                        onPinFields(state.currentPin, it, state.confirmPin)
                    }
                    PinField(state.confirmPin, R.string.hardware_key_confirm_pin, state.busy) {
                        onPinFields(state.currentPin, state.newPin, it)
                    }
                    state.error?.let {
                        Text(
                            text = stringResource(it),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onSavePin,
                    enabled = !state.busy && state.newPin.isNotEmpty() && state.newPin == state.confirmPin &&
                        (state.info?.clientPinSet != true || state.currentPin.isNotEmpty())
                ) {
                    Text(stringResource(R.string.hardware_key_save_pin), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onPinDialog(false) },
                    enabled = !state.busy
                ) {
                    Text(stringResource(R.string.hardware_key_cancel))
                }
            }
        )
    }
}

/** Expressive container card with Material 3 styling. */
@Composable
private fun ExpressiveCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

/** Expressive section header with badge support. */
@Composable
private fun SectionHeader(
    label: Int? = null,
    title: Int? = null,
    icon: ImageVector,
    badge: String? = null
) {
    val resId = title ?: label ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Text(
            text = stringResource(resId),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        if (badge != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/** Expressive pill chip for hardware capability inspection. */
@Composable
private fun ExpressiveFeaturePill(
    label: Int,
    supported: Boolean,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val containerColor = if (supported) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
    }
    val contentColor = if (supported) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(if (supported) R.string.hardware_key_supported else R.string.hardware_key_unsupported),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: Int, value: String, monospace: Boolean = false) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(label),
            modifier = Modifier.weight(0.42f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (monospace) MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f) else Color.Transparent,
            modifier = Modifier.weight(0.58f)
        ) {
            Text(
                text = value,
                modifier = if (monospace) Modifier.padding(horizontal = 8.dp, vertical = 4.dp) else Modifier,
                style = if (monospace) MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp) else MaterialTheme.typography.bodyMedium,
                fontWeight = if (monospace) FontWeight.Medium else FontWeight.SemiBold,
                fontFamily = if (monospace) FontFamily.Monospace else null,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PinField(value: String, label: Int, busy: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        enabled = !busy,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

internal fun segmentedItemShape(index: Int, count: Int): RoundedCornerShape {
    val large = 20.dp
    val small = 6.dp
    return when {
        count <= 1 -> RoundedCornerShape(large)
        index == 0 -> RoundedCornerShape(topStart = large, topEnd = large, bottomStart = small, bottomEnd = small)
        index == count - 1 -> RoundedCornerShape(topStart = small, topEnd = small, bottomStart = large, bottomEnd = large)
        else -> RoundedCornerShape(small)
    }
}
