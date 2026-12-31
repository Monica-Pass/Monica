package takagi.ru.monica.passkey.hardware

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AddModerator
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.passkey.TrustedBrowsersActivity
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.ui.screens.Setting

data class HardwareKeyUiState(
    val info: DeviceInfo? = null,
    val transport: String = "",
    val busy: Boolean = false,
    val error: Int? = null,
    val requestError: Int? = null,
    val unsupportedOption: String? = null,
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
) {
    val canPerform: Boolean
        get() = providerMode && featureEnabled && !busy && request != null && info != null &&
            (!request.requiresPin(info) || pin.isNotEmpty())
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val motion = hardwareMotionEnabled()
    val pageBackground = hardwarePageBackgroundColor()
    val cardSurface = hardwareCardSurfaceColor()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = pageBackground,
        topBar = {
            val density = LocalDensity.current
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.hardware_key_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                expandedHeight = if (density.fontScale > 1.2f) {
                    with(density) { MaterialTheme.typography.titleLarge.lineHeight.toDp() * 2 + 12.dp }
                } else {
                    64.dp
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = pageBackground,
                    scrolledContainerColor = hardwareScrolledBarColor(),
                ),
                navigationIcon = {
                    HardwareTonalIconAction(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.hardware_key_back),
                        onClick = onBack,
                        containerColor = cardSurface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                },
                actions = {
                    AnimatedVisibility(
                        visible = state.info != null && (!state.providerMode || state.request != null),
                        enter = if (motion) {
                            fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                scaleIn(MaterialTheme.motionScheme.fastSpatialSpec(), initialScale = 0.86f)
                        } else {
                            fadeIn(snap())
                        },
                        exit = if (motion) {
                            fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = 0.86f)
                        } else {
                            fadeOut(snap())
                        },
                    ) {
                        HardwareTonalIconAction(
                            icon = Icons.Rounded.LinkOff,
                            contentDescription = stringResource(R.string.hardware_key_disconnect),
                            onClick = onDisconnect,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (state.providerMode && state.featureEnabled) {
                ProviderActionDock(
                    state = state,
                    onPerform = onPerform,
                    onCancel = onBack,
                )
            }
        },
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            val horizontalPadding = when {
                maxWidth >= 840.dp -> 24.dp
                maxWidth >= 600.dp -> 20.dp
                else -> 16.dp
            }
            val maxContentWidth = if (maxWidth >= 600.dp) 680.dp else Dp.Unspecified

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .then(
                            if (maxContentWidth != Dp.Unspecified) {
                                Modifier.widthIn(max = maxContentWidth)
                            } else {
                                Modifier
                            },
                        )
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = 8.dp,
                            bottom = 28.dp,
                        ),
                ) {
                    // Grouped settings rows: Enable toggle seamlessly couples with Trusted Browsers
                    if (!state.providerMode) {
                        HardwareManagementSettingsGroup(featureEnabled = state.featureEnabled)
                    }

                    // Everything below smoothly expands/collapses as a single M3E height reveal
                    // (including its top spacing so collapsing leaves zero pixel pop) and unmounts cleanly.
                    HardwareRevealBlock(visible = state.featureEnabled) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = if (!state.providerMode) 12.dp else 0.dp),
                        ) keyContent@{
                            if (state.providerMode && state.request == null) {
                                if (state.requestError != null) {
                                    HardwareFeedbackBanner(
                                        text = if (state.unsupportedOption != null) {
                                            stringResource(state.requestError, state.unsupportedOption)
                                        } else {
                                            stringResource(state.requestError)
                                        },
                                        isError = true,
                                        modifier = Modifier.testTag("hardware-error"),
                                    )
                                } else if (state.busy) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                                return@keyContent
                            }

                            // WebAuthn provider request highlight card
                            state.request?.let { request ->
                                ProviderRequestCard(
                                    request = request,
                                    modifier = Modifier.padding(bottom = 12.dp),
                                )
                            }

                            // Error feedback banner (smoothly revealed & dismissed with zero spacing pop)
                            val activeError = state.error
                            var lastErrorRes by remember { mutableStateOf<Int?>(null) }
                            if (activeError != null) lastErrorRes = activeError
                            HardwareRevealBlock(visible = activeError != null) {
                                val shownError = activeError ?: lastErrorRes
                                if (shownError != null) {
                                    HardwareFeedbackBanner(
                                        text = stringResource(shownError),
                                        isError = true,
                                        modifier = Modifier
                                            .padding(bottom = 12.dp)
                                            .testTag("hardware-error"),
                                    )
                                }
                            }

                            // Positive status banner (smoothly revealed & dismissed with zero spacing pop)
                            var lastStatusRes by remember { mutableStateOf<Int?>(null) }
                            if (state.status != null) lastStatusRes = state.status
                            HardwareRevealBlock(visible = state.status != null) {
                                val shownStatus = state.status ?: lastStatusRes
                                if (shownStatus != null) {
                                    HardwareFeedbackBanner(
                                        text = stringResource(shownStatus),
                                        isError = false,
                                        modifier = Modifier.padding(bottom = 12.dp),
                                    )
                                }
                            }

                            // Unified Security Key Hero Card: morphs cleanly between
                            // disconnected discovery and connected inspector with smooth expand/collapse
                            SecurityKeyHeroCard(
                                state = state,
                                onConnectUsb = onConnectUsb,
                                onDisconnect = onDisconnect,
                            )

                            // Connected PIN & User Verification Card
                            val info = state.info
                            val canManagePin = info != null &&
                                info.options.containsKey("clientPin") &&
                                info.pinUvAuthProtocols.any { it in 1..2 }
                            val needsPin = when {
                                info == null -> false
                                state.providerMode -> state.request?.requiresPin(info) == true
                                else -> info.clientPinSet && (info.supportsCredMgmt || info.supportsCredMgmtPreview)
                            }

                            if (info != null && (canManagePin || needsPin)) {
                                PinManagementCard(
                                    info = info,
                                    pin = state.pin,
                                    busy = state.busy,
                                    pinVisible = pinVisible,
                                    needsPin = needsPin,
                                    canManagePin = canManagePin,
                                    onPinChange = onPin,
                                    onSubmit = if (state.canPerform) onPerform else null,
                                    onTogglePinVisible = { pinVisible = !pinVisible },
                                    onOpenPinDialog = { onPinDialog(true) },
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }

                            // Connected Credentials Card (management mode only)
                            if (!state.providerMode && info != null &&
                                (info.supportsCredMgmt || info.supportsCredMgmtPreview)
                            ) {
                                KeyCredentialsCard(
                                    busy = state.busy,
                                    hasPin = state.pin.isNotEmpty(),
                                    snapshot = state.credentials,
                                    onReadCredentials = onReadCredentials,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }

                            // Account assertions picker (provider mode when multiple accounts match)
                            if (state.assertions.isNotEmpty()) {
                                AssertionsSelectionSection(
                                    assertions = state.assertions,
                                    onChooseAssertion = onChooseAssertion,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }

                            // Passkeys registration guide card (management mode)
                            if (!state.providerMode) {
                                RegistrationGuideCard(
                                    onShowHelp = { showRegistrationHelp = true },
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRegistrationHelp) {
        RegistrationHelpDialog(
            dialogProperties = dialogProperties,
            onDismiss = { showRegistrationHelp = false },
        )
    }

    if (state.pinDialog) {
        PinEditorDialog(
            state = state,
            dialogProperties = dialogProperties,
            onDismiss = { if (!state.busy) onPinDialog(false) },
            onPinFields = onPinFields,
            onSavePin = onSavePin,
        )
    }
}

@Composable
private fun HardwareManagementSettingsGroup(featureEnabled: Boolean) {
    val context = LocalContext.current
    val changes = remember(context) { HardwarePasskeyPreferences.observe(context) }
    val enabled by changes.collectAsState(initial = HardwarePasskeyPreferences.isEnabled(context))
    val trustedBrowsersMotion = rememberHardwareSectionMotion(featureEnabled)

    Column(modifier = Modifier.fillMaxWidth()) {
        HardwareSettingRow(
            setting = Setting.HARDWARE_KEY_ENABLE,
            icon = Icons.Rounded.Usb,
            first = true,
            last = !featureEnabled,
            checked = enabled,
            onCheckedChange = { HardwarePasskeyPreferences.setEnabled(context, it) },
            modifier = Modifier.testTag("hardware-passkey-enabled"),
        )
        HardwareExpandableSection(motion = trustedBrowsersMotion) {
            HardwareSettingRow(
                setting = Setting.TRUSTED_BROWSERS,
                icon = Icons.Rounded.Language,
                first = false,
                last = true,
                onClick = {
                    context.startActivity(Intent(context, TrustedBrowsersActivity::class.java))
                },
                modifier = Modifier.padding(top = HardwareGroupGap),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProviderRequestCard(
    request: HardwareWebAuthn,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.primaryContainer,
        contentColor = colorScheme.onPrimaryContainer,
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.22f)),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = MaterialShapes.Clover4Leaf.toShape(),
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (request.create) Icons.Rounded.Key else Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (request.create) R.string.hardware_key_create else R.string.hardware_key_authenticate,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                    Text(
                        text = request.rpId,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onPrimaryContainer,
                    )
                }
            }

            if (request.userName.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.surface.copy(alpha = 0.72f),
                    contentColor = colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = request.userName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            Text(
                text = stringResource(
                    if (request.create) R.string.hardware_key_create_note else R.string.hardware_key_get_note,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HardwareFeedbackBanner(
    text: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = if (isError) colorScheme.errorContainer else colorScheme.tertiaryContainer,
        contentColor = if (isError) colorScheme.onErrorContainer else colorScheme.onTertiaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = if (isError) MaterialShapes.SoftBurst.toShape() else MaterialShapes.Sunny.toShape(),
                color = if (isError) colorScheme.error else colorScheme.tertiary,
                contentColor = if (isError) colorScheme.onError else colorScheme.onTertiary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Living Material 3 Expressive Security Key card inspired by Bitwarden's [VaultCard]:
 * - Single cohesive container that morphs calmly between disconnected discovery and connected key inspector.
 * - Polygon medallion morphs with state & expansion; 360° chevron toggle smoothly expands/collapses
 *   detailed key capabilities and identifiers with exact pixel-lockstep sibling movement.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SecurityKeyHeroCard(
    state: HardwareKeyUiState,
    onConnectUsb: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val info = state.info
    val connected = info != null
    val isNfc = state.transport.equals("nfc", ignoreCase = true)
    // Management mode opens details immediately so key specs are readable at a glance;
    // provider mode starts compact to keep confirmation & PIN front and center.
    var detailsExpanded by remember(state.providerMode, connected) {
        mutableStateOf(connected && !state.providerMode)
    }

    val colorScheme = MaterialTheme.colorScheme
    val motion = hardwareMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val detailsMotion = rememberHardwareSectionMotion(connected && detailsExpanded)
    val disconnectedBodyMotion = rememberHardwareSectionMotion(!connected)
    val busyMorphProgress by animateFloatAsState(
        targetValue = if (!connected && state.busy) 1f else 0f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "hwBusyMedallionMorph",
    )

    val headerInteractionSource = remember { MutableInteractionSource() }
    val headerPressed by headerInteractionSource.collectIsPressedAsState()
    val cardShape = rememberHardwareInteractiveShape(
        radii = HardwareCornerRadii.uniform(if (connected && detailsExpanded) 28.dp else 24.dp),
        pressed = connected && headerPressed,
        pressedRadius = 18.dp,
    )
    val borderTint by animateColorAsState(
        targetValue = when {
            connected -> colorScheme.primary.copy(alpha = if (detailsExpanded) 0.30f else 0.20f)
            state.busy -> colorScheme.primary.copy(alpha = 0.24f)
            else -> colorScheme.outlineVariant.copy(alpha = 0.18f)
        },
        animationSpec = colorSpec,
        label = "hwHeroCardBorder",
    )

    val (fromPolygon, toPolygon) = when {
        connected -> MaterialShapes.Clover4Leaf to MaterialShapes.Sunny
        state.busy -> MaterialShapes.Circle to MaterialShapes.Cookie7Sided
        else -> MaterialShapes.Circle to MaterialShapes.Cookie6Sided
    }
    val medallionBg = when {
        connected -> colorScheme.primaryContainer
        state.busy -> colorScheme.primaryContainer
        else -> colorScheme.secondaryContainer
    }
    val medallionFg = when {
        connected -> colorScheme.onPrimaryContainer
        state.busy -> colorScheme.onPrimaryContainer
        else -> colorScheme.onSecondaryContainer
    }
    val transportIcon = if (connected && isNfc) Icons.Rounded.Nfc else Icons.Rounded.Usb

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (connected) Modifier.testTag("hardware-info-card") else Modifier)
            .clip(cardShape)
            .then(
                if (connected) {
                    Modifier.indication(headerInteractionSource, ripple(color = colorScheme.primary))
                } else {
                    Modifier
                },
            ),
        shape = cardShape,
        color = hardwareCardSurfaceColor(),
        contentColor = colorScheme.onSurface,
        border = BorderStroke(1.dp, borderTint),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Card Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (connected) {
                            Modifier.clickable(
                                role = Role.Button,
                                interactionSource = headerInteractionSource,
                                indication = null,
                                onClick = { detailsExpanded = !detailsExpanded },
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(
                        start = 16.dp,
                        end = if (connected) 10.dp else 16.dp,
                        top = 16.dp,
                        bottom = if (connected) 14.dp else 12.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HardwareMorphingMedallion(
                        icon = transportIcon,
                        containerColor = medallionBg,
                        contentColor = medallionFg,
                        fromPolygon = fromPolygon,
                        toPolygon = toPolygon,
                        progress = {
                            if (connected) detailsMotion.expressiveProgress() else busyMorphProgress
                        },
                        busy = state.busy,
                        size = 44.dp,
                        iconSize = 21.dp,
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (connected) Modifier.hardwareHeaderMotion(detailsMotion, title = true)
                                else Modifier,
                            ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (connected) R.string.hardware_key_connected else R.string.hardware_key_connect,
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )
                        Text(
                            text = if (connected) {
                                stringResource(R.string.hardware_key_connected_via, state.transport.uppercase())
                            } else {
                                stringResource(R.string.hardware_key_connect_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (connected) colorScheme.primary else colorScheme.onSurfaceVariant,
                        )
                    }

                    if (connected) {
                        HardwareExpandToggleButton(
                            expanded = detailsExpanded,
                            motion = detailsMotion,
                            onClick = { detailsExpanded = !detailsExpanded },
                        )
                    }
                }

                // Connected summary chips (transport + PIN status + capabilities)
                if (info != null) {
                    val pinLabelRes = when (info.options["clientPin"]) {
                        true -> R.string.hardware_key_pin_set
                        false -> R.string.hardware_key_pin_unset
                        else -> R.string.hardware_key_unsupported
                    }
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 6.dp)
                            .hardwareHeaderMotion(detailsMotion, title = false),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.transport.isNotBlank()) {
                            HardwareStatusChip(
                                text = state.transport.uppercase(),
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer,
                                leadingIcon = transportIcon,
                            )
                        }
                        HardwareStatusChip(
                            text = "${stringResource(R.string.hardware_key_pin_status)}: ${stringResource(pinLabelRes)}",
                            containerColor = if (info.clientPinSet) {
                                colorScheme.secondaryContainer.copy(alpha = 0.80f)
                            } else {
                                colorScheme.surfaceContainerHighest.copy(alpha = 0.68f)
                            },
                            contentColor = if (info.clientPinSet) {
                                colorScheme.onSecondaryContainer
                            } else {
                                colorScheme.onSurfaceVariant
                            },
                            leadingIcon = if (info.clientPinSet) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        )
                        if (state.busy) {
                            HardwareStatusChip(
                                text = stringResource(R.string.hardware_key_wait),
                                containerColor = colorScheme.primaryContainer.copy(alpha = 0.62f),
                                contentColor = colorScheme.primary,
                                busy = true,
                            )
                        }
                    }
                }
            }

            // Disconnected Discovery Body (smoothly collapses once a key connects)
            HardwareExpandableSection(motion = disconnectedBodyMotion) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HardwareRevealBlock(visible = state.busy) {
                        WaitingTouchStrip(
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val stackButtons = state.busy &&
                            (LocalDensity.current.fontScale > 1.35f || maxWidth < 320.dp)
                        if (stackButtons) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(HardwareGroupGap),
                            ) {
                                HardwareConnectedActionButton(
                                    label = stringResource(R.string.hardware_key_find_usb),
                                    icon = Icons.Rounded.Search,
                                    radii = HardwareCornerRadii.vertical(first = true, last = false, outer = 20.dp, inner = 8.dp),
                                    enabled = !state.busy,
                                    busy = state.busy,
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary,
                                    onClick = onConnectUsb,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                HardwareConnectedActionButton(
                                    label = stringResource(R.string.hardware_key_disconnect),
                                    icon = Icons.Rounded.LinkOff,
                                    radii = HardwareCornerRadii.vertical(first = false, last = true, outer = 20.dp, inner = 8.dp),
                                    containerColor = colorScheme.errorContainer,
                                    contentColor = colorScheme.onErrorContainer,
                                    rippleColor = colorScheme.error,
                                    onClick = onDisconnect,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HardwareConnectedActionButton(
                                    label = stringResource(R.string.hardware_key_find_usb),
                                    icon = Icons.Rounded.Search,
                                    radii = if (state.busy) {
                                        HardwareCornerRadii.horizontalConnected(first = true, last = false)
                                    } else {
                                        HardwareCornerRadii.uniform(22.dp)
                                    },
                                    enabled = !state.busy,
                                    busy = state.busy,
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary,
                                    onClick = onConnectUsb,
                                    modifier = Modifier.weight(1f),
                                )
                                if (state.busy) {
                                    HardwareConnectedActionButton(
                                        label = stringResource(R.string.hardware_key_disconnect),
                                        icon = Icons.Rounded.LinkOff,
                                        radii = HardwareCornerRadii.horizontalConnected(first = false, last = true),
                                        containerColor = colorScheme.errorContainer,
                                        contentColor = colorScheme.onErrorContainer,
                                        rippleColor = colorScheme.error,
                                        onClick = onDisconnect,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Connected Expandable Inspector Body
            if (info != null) {
                HardwareExpandableSection(motion = detailsMotion) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Busy touch prompt while connected (e.g., reading credentials or WebAuthn touch)
                        HardwareRevealBlock(visible = state.busy) {
                            Column(
                                modifier = Modifier.padding(bottom = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                WaitingTouchStrip()
                                HardwareConnectedActionButton(
                                    label = stringResource(R.string.hardware_key_disconnect),
                                    icon = Icons.Rounded.LinkOff,
                                    radii = HardwareCornerRadii.uniform(18.dp),
                                    containerColor = colorScheme.errorContainer,
                                    contentColor = colorScheme.onErrorContainer,
                                    rippleColor = colorScheme.error,
                                    onClick = onDisconnect,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        // Capability highlight tiles (2-up or stacked on narrow / large font)
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hardwareCascadeEntrance(detailsMotion, stage = 0),
                        ) {
                            val stackCapabilities = LocalDensity.current.fontScale > 1.3f || maxWidth < 300.dp
                            if (stackCapabilities) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(HardwareGroupGap),
                                ) {
                                    CapabilityTile(
                                        label = stringResource(R.string.hardware_key_resident),
                                        supported = info.options["rk"] == true,
                                        icon = Icons.Rounded.VpnKey,
                                        radii = HardwareCornerRadii.vertical(first = true, last = false, outer = 18.dp, inner = 6.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    CapabilityTile(
                                        label = stringResource(R.string.hardware_key_uv),
                                        supported = info.supportsBuiltInUv,
                                        icon = Icons.Rounded.Fingerprint,
                                        radii = HardwareCornerRadii.vertical(first = false, last = true, outer = 18.dp, inner = 6.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    CapabilityTile(
                                        label = stringResource(R.string.hardware_key_resident),
                                        supported = info.options["rk"] == true,
                                        icon = Icons.Rounded.VpnKey,
                                        radii = HardwareCornerRadii.horizontalConnected(first = true, last = false, outer = 18.dp, inner = 8.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    CapabilityTile(
                                        label = stringResource(R.string.hardware_key_uv),
                                        supported = info.supportsBuiltInUv,
                                        icon = Icons.Rounded.Fingerprint,
                                        radii = HardwareCornerRadii.horizontalConnected(first = false, last = true, outer = 18.dp, inner = 8.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        // Technical specification grouped rows
                        val specs = buildList {
                            add(SpecEntry(R.string.hardware_key_aaguid, info.aaguid?.toString().orEmpty(), monospace = true))
                            add(SpecEntry(R.string.hardware_key_protocols, info.versions.joinToString(", ")))
                            info.firmwareVersion?.let {
                                add(SpecEntry(R.string.hardware_key_firmware, it.toString(), monospace = true))
                            }
                            add(
                                SpecEntry(
                                    R.string.hardware_key_pin_status,
                                    stringResource(
                                        when (info.options["clientPin"]) {
                                            true -> R.string.hardware_key_pin_set
                                            false -> R.string.hardware_key_pin_unset
                                            else -> R.string.hardware_key_unsupported
                                        },
                                    ),
                                ),
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hardwareCascadeEntrance(detailsMotion, stage = 1),
                            verticalArrangement = Arrangement.spacedBy(HardwareGroupGap),
                        ) {
                            specs.forEachIndexed { index, spec ->
                                SpecRowTile(
                                    label = stringResource(spec.labelRes),
                                    value = spec.value,
                                    monospace = spec.monospace,
                                    first = index == 0,
                                    last = index == specs.lastIndex,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class SpecEntry(
    val labelRes: Int,
    val value: String,
    val monospace: Boolean = false,
)

@Composable
private fun WaitingTouchStrip(modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = hardwareInnerTileColor(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = colorScheme.primary,
                trackColor = colorScheme.surfaceContainerHighest,
            )
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.TouchApp,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp),
                    tint = colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.hardware_key_wait),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CapabilityTile(
    label: String,
    supported: Boolean,
    icon: ImageVector,
    radii: HardwareCornerRadii,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(
        topStart = radii.topStart,
        topEnd = radii.topEnd,
        bottomEnd = radii.bottomEnd,
        bottomStart = radii.bottomStart,
    )
    val bg = if (supported) {
        colorScheme.primaryContainer.copy(alpha = 0.50f)
    } else {
        hardwareInnerTileColor()
    }
    val fg = if (supported) {
        colorScheme.onPrimaryContainer
    } else {
        colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = bg,
        contentColor = fg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(30.dp),
                shape = RoundedCornerShape(10.dp),
                color = if (supported) {
                    colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    colorScheme.surfaceContainerHighest.copy(alpha = 0.70f)
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (supported) colorScheme.primary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.85f),
                )
                Text(
                    text = stringResource(
                        if (supported) R.string.hardware_key_supported else R.string.hardware_key_unsupported,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                )
            }
        }
    }
}

@Composable
private fun SpecRowTile(
    label: String,
    value: String,
    monospace: Boolean,
    first: Boolean,
    last: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val radii = HardwareCornerRadii.vertical(first = first, last = last, outer = 18.dp, inner = 6.dp)
    val shape = RoundedCornerShape(
        topStart = radii.topStart,
        topEnd = radii.topEnd,
        bottomEnd = radii.bottomEnd,
        bottomStart = radii.bottomStart,
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = hardwareInnerTileColor(),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            val stack = LocalDensity.current.fontScale > 1.3f || maxWidth < 300.dp || (monospace && value.length > 16)
            if (stack) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = value,
                        style = if (monospace) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        fontFamily = if (monospace) FontFamily.Monospace else null,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.weight(0.40f),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = value,
                        modifier = Modifier.weight(0.60f),
                        style = if (monospace) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        fontFamily = if (monospace) FontFamily.Monospace else null,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PinManagementCard(
    info: DeviceInfo,
    pin: String,
    busy: Boolean,
    pinVisible: Boolean,
    needsPin: Boolean,
    canManagePin: Boolean,
    onPinChange: (String) -> Unit,
    onSubmit: (() -> Unit)?,
    onTogglePinVisible: () -> Unit,
    onOpenPinDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("hardware-pin-card"),
        shape = RoundedCornerShape(24.dp),
        color = hardwareCardSurfaceColor(),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.18f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = MaterialShapes.Cookie6Sided.toShape(),
                    color = colorScheme.primaryContainer.copy(alpha = 0.85f),
                    contentColor = colorScheme.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.hardware_key_pin_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(
                            if (info.clientPinSet) R.string.hardware_key_pin_ready_hint else R.string.hardware_key_pin_setup_hint,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (needsPin) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = onPinChange,
                    label = { Text(stringResource(R.string.hardware_key_pin)) },
                    singleLine = true,
                    visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Pin,
                            contentDescription = null,
                            tint = colorScheme.primary,
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = onTogglePinVisible, enabled = !busy) {
                            Icon(
                                imageVector = if (pinVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(
                                    if (pinVisible) R.string.hide_password else R.string.show_password,
                                ),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = if (onSubmit != null) {
                        KeyboardActions(onDone = { onSubmit() })
                    } else {
                        KeyboardActions.Default
                    },
                    enabled = !busy,
                    saveTextState = false,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hardware-pin"),
                )
            }

            if (canManagePin) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackActions = LocalDensity.current.fontScale > 1.3f || maxWidth < 310.dp
                    val setEnabled = !busy && !info.clientPinSet
                    val changeEnabled = !busy && info.clientPinSet

                    if (stackActions) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(HardwareGroupGap),
                        ) {
                            HardwareConnectedActionButton(
                                label = stringResource(R.string.hardware_key_set_pin),
                                icon = Icons.Rounded.Lock,
                                radii = HardwareCornerRadii.vertical(first = true, last = false, outer = 20.dp, inner = 8.dp),
                                enabled = setEnabled,
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer,
                                onClick = onOpenPinDialog,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            HardwareConnectedActionButton(
                                label = stringResource(R.string.hardware_key_change_pin),
                                icon = Icons.Outlined.Edit,
                                radii = HardwareCornerRadii.vertical(first = false, last = true, outer = 20.dp, inner = 8.dp),
                                enabled = changeEnabled,
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                onClick = onOpenPinDialog,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        ) {
                            HardwareConnectedActionButton(
                                label = stringResource(R.string.hardware_key_set_pin),
                                icon = Icons.Rounded.Lock,
                                radii = HardwareCornerRadii.horizontalConnected(first = true, last = false),
                                enabled = setEnabled,
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer,
                                onClick = onOpenPinDialog,
                                modifier = Modifier.weight(1f),
                            )
                            HardwareConnectedActionButton(
                                label = stringResource(R.string.hardware_key_change_pin),
                                icon = Icons.Outlined.Edit,
                                radii = HardwareCornerRadii.horizontalConnected(first = false, last = true),
                                enabled = changeEnabled,
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                onClick = onOpenPinDialog,
                                modifier = Modifier.weight(1f),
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
private fun KeyCredentialsCard(
    busy: Boolean,
    hasPin: Boolean,
    snapshot: HardwareCredentials.Snapshot?,
    onReadCredentials: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = hardwareCardSurfaceColor(),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.18f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = MaterialShapes.Clover4Leaf.toShape(),
                    color = colorScheme.secondaryContainer.copy(alpha = 0.85f),
                    contentColor = colorScheme.onSecondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.hardware_key_credentials_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (snapshot != null) {
                        Text(
                            text = stringResource(R.string.hardware_key_count, snapshot.existing, snapshot.remaining),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            HardwareConnectedActionButton(
                label = stringResource(R.string.hardware_key_read_credentials),
                icon = Icons.Outlined.FolderOpen,
                radii = HardwareCornerRadii.uniform(20.dp),
                enabled = !busy && hasPin,
                busy = busy,
                containerColor = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer,
                onClick = onReadCredentials,
                modifier = Modifier.fillMaxWidth(),
            )

            // Sensitive credential snapshot unmounts immediately when snapshot becomes null.
            if (snapshot != null && snapshot.accounts.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(HardwareGroupGap),
                ) {
                    snapshot.accounts.forEachIndexed { index, account ->
                        val radii = HardwareCornerRadii.vertical(
                            first = index == 0,
                            last = index == snapshot.accounts.lastIndex,
                            outer = 18.dp,
                            inner = 6.dp,
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(
                                topStart = radii.topStart,
                                topEnd = radii.topEnd,
                                bottomEnd = radii.bottomEnd,
                                bottomStart = radii.bottomStart,
                            ),
                            color = hardwareInnerTileColor(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    modifier = Modifier.size(34.dp),
                                    shape = CircleShape,
                                    color = colorScheme.primaryContainer,
                                    contentColor = colorScheme.onPrimaryContainer,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Key,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text(
                                        text = account.rpId,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                    )
                                    if (account.userName.isNotBlank()) {
                                        Text(
                                            text = account.userName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant,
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

@Composable
private fun AssertionsSelectionSection(
    assertions: List<FidoCommands.GetAssertionResponse>,
    onChooseAssertion: (FidoCommands.GetAssertionResponse) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HardwareSectionLabel(
            title = stringResource(R.string.hardware_key_choose_account),
            badgeText = assertions.size.toString(),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = hardwareCardSurfaceColor(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.18f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(HardwareGroupGap),
            ) {
                assertions.forEachIndexed { index, assertion ->
                    HardwareInnerActionRow(
                        title = assertion.user?.displayName
                            ?: assertion.user?.name
                            ?: stringResource(R.string.hardware_key_unknown_account),
                        icon = Icons.Outlined.AccountCircle,
                        first = index == 0,
                        last = index == assertions.lastIndex,
                        accentIcon = true,
                        onClick = { onChooseAssertion(assertion) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RegistrationGuideCard(
    onShowHelp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = hardwareCardSurfaceColor(),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.18f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = MaterialShapes.Cookie7Sided.toShape(),
                    color = colorScheme.secondaryContainer.copy(alpha = 0.78f),
                    contentColor = colorScheme.onSecondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.hardware_key_registration_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.hardware_key_registration_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            HardwareInnerActionRow(
                title = stringResource(R.string.hardware_key_registration_help),
                icon = Icons.Outlined.HelpOutline,
                first = true,
                last = true,
                accentIcon = true,
                onClick = onShowHelp,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProviderActionDock(
    state: HardwareKeyUiState,
    onPerform: () -> Unit,
    onCancel: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = colorScheme.outlineVariant.copy(alpha = 0.28f),
                thickness = 1.dp,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.request?.let { request ->
                    Button(
                        onClick = onPerform,
                        enabled = state.canPerform,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("hardware-perform"),
                    ) {
                        Icon(
                            imageVector = if (request.create) {
                                Icons.Rounded.AddModerator
                            } else {
                                Icons.Rounded.VerifiedUser
                            },
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (request.create) R.string.hardware_key_create else R.string.hardware_key_authenticate,
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onCancel,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.hardware_key_cancel),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RegistrationHelpDialog(
    dialogProperties: androidx.compose.ui.window.DialogProperties,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    HardwareScaledAlertDialog(
        properties = dialogProperties,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = MaterialShapes.Cookie7Sided.toShape(),
                color = colorScheme.primaryContainer,
                contentColor = colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.HelpOutline,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(R.string.hardware_key_registration_help),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.hardware_key_instructions),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.hardware_key_no_import),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.hardware_key_back))
            }
        },
    )
}

/** Android dialog windows reset density; restore the page locals inside the new window. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HardwareScaledAlertDialog(
    properties: DialogProperties,
    onDismissRequest: () -> Unit,
    shape: androidx.compose.ui.graphics.Shape,
    icon: @Composable () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val resources = LocalResources.current
    val direction = LocalLayoutDirection.current
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalConfiguration provides configuration,
            LocalResources provides resources,
            LocalLayoutDirection provides direction,
        ) {
            Surface(
                modifier = Modifier.widthIn(min = 280.dp, max = 560.dp),
                shape = shape,
                color = androidx.compose.material3.AlertDialogDefaults.containerColor,
                tonalElevation = androidx.compose.material3.AlertDialogDefaults.TonalElevation,
            ) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    icon()
                    Spacer(Modifier.height(16.dp))
                    title()
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.weight(1f, fill = false)) { text() }
                    Spacer(Modifier.height(24.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PinEditorDialog(
    state: HardwareKeyUiState,
    dialogProperties: androidx.compose.ui.window.DialogProperties,
    onDismiss: () -> Unit,
    onPinFields: (String, String, String) -> Unit,
    onSavePin: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isChange = state.info?.clientPinSet == true
    val canSave = !state.busy &&
        state.newPin.isNotEmpty() &&
        state.newPin == state.confirmPin &&
        (!isChange || state.currentPin.isNotEmpty())

    HardwareScaledAlertDialog(
        properties = dialogProperties,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = MaterialShapes.Cookie6Sided.toShape(),
                color = colorScheme.primaryContainer,
                contentColor = colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Pin,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(
                    if (isChange) R.string.hardware_key_change_pin else R.string.hardware_key_set_pin,
                ),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.hardware_key_pin_policy,
                        maxOf(4, state.info?.minPinLength ?: 4),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                if (isChange) {
                    PinField(
                        value = state.currentPin,
                        label = R.string.hardware_key_current_pin,
                        busy = state.busy,
                        onChange = { onPinFields(it, state.newPin, state.confirmPin) },
                    )
                }
                PinField(
                    value = state.newPin,
                    label = R.string.hardware_key_new_pin,
                    busy = state.busy,
                    onChange = { onPinFields(state.currentPin, it, state.confirmPin) },
                )
                PinField(
                    value = state.confirmPin,
                    label = R.string.hardware_key_confirm_pin,
                    busy = state.busy,
                    onChange = { onPinFields(state.currentPin, state.newPin, it) },
                )
                state.error?.let { errorRes ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colorScheme.errorContainer,
                        contentColor = colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(errorRes),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSavePin,
                enabled = canSave,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.hardware_key_save_pin))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !state.busy,
            ) {
                Text(stringResource(R.string.hardware_key_cancel))
            }
        },
    )
}

@Composable
private fun PinField(
    value: String,
    label: Int,
    busy: Boolean,
    onChange: (String) -> Unit,
) {
    var visible by remember(value.isEmpty()) { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }, enabled = !busy) {
                Icon(
                    imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = stringResource(
                        if (visible) R.string.hide_password else R.string.show_password,
                    ),
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        enabled = !busy,
        saveTextState = false,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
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
