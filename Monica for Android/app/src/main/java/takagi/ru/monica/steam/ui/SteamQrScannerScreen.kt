package takagi.ru.monica.steam.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.MdbxRepositoryFactory
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.steam.data.SteamAccount
import takagi.ru.monica.steam.data.SteamAccountRepository
import takagi.ru.monica.steam.data.SteamBitwardenAccountStore
import takagi.ru.monica.steam.data.SteamDatabase
import takagi.ru.monica.steam.data.SteamKeePassAccountStore
import takagi.ru.monica.steam.data.SteamMdbxAccountStore
import takagi.ru.monica.steam.data.SteamStorageSource
import takagi.ru.monica.steam.diagnostics.SteamDiagLogger
import takagi.ru.monica.steam.network.SteamQrChallenge
import takagi.ru.monica.ui.components.MonicaModalBottomSheet
import takagi.ru.monica.ui.scanner.ScannerCornerRadii
import takagi.ru.monica.ui.scanner.ScannerPolygonBadge
import takagi.ru.monica.ui.scanner.animateScannerColor
import takagi.ru.monica.ui.scanner.animateScannerPressScale
import takagi.ru.monica.ui.scanner.rememberScannerInteractiveShape
import takagi.ru.monica.ui.screens.QrScannerScreen
import takagi.ru.monica.utils.KeePassKdbxService

@Composable
fun SteamQrScannerScreen(
    initialAccountId: Long?,
    onQrCodeScanned: (String, Long?) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val securityManager = remember(appContext) { SecurityManager(appContext) }
    val passwordDatabase = remember(appContext) { PasswordDatabase.getDatabase(appContext) }
    val repository = remember(appContext) {
        SteamAccountRepository(
            SteamDatabase.getDatabase(appContext).steamAccountDao(),
            securityManager
        )
    }
    val mdbxAccountStore = remember(appContext) {
        SteamMdbxAccountStore(
            MdbxRepositoryFactory.create(
                context = appContext,
                database = passwordDatabase,
                securityManager = securityManager,
            )
        )
    }
    val keepassAccountStore = remember(appContext) {
        SteamKeePassAccountStore(
            KeePassKdbxService(
                context = appContext,
                dao = passwordDatabase.localKeePassDatabaseDao(),
                securityManager = securityManager
            )
        )
    }
    val bitwardenAccountStore = remember(appContext) {
        SteamBitwardenAccountStore(
            database = passwordDatabase,
            bitwardenRepository = BitwardenRepository.getInstance(appContext),
            attachmentFacade = AttachmentContainer.facade(appContext)
        )
    }
    val storageSource = remember(context) { readSteamStorageSource(context) }
    val rememberedAccountId = remember(context) { readLastSteamQrAccountId(context) }
    var accounts by remember { mutableStateOf(emptyList<SteamAccount>()) }
    var selectedAccountId by rememberSaveable(initialAccountId, rememberedAccountId) {
        mutableStateOf(initialAccountId ?: rememberedAccountId)
    }
    var showAccountPicker by remember { mutableStateOf(false) }

    LaunchedEffect(repository, mdbxAccountStore, keepassAccountStore, bitwardenAccountStore, storageSource) {
        accounts = withContext(Dispatchers.IO) {
            when (storageSource) {
                SteamStorageSource.Local -> repository.getAccounts()
                is SteamStorageSource.Mdbx -> runCatching {
                    mdbxAccountStore
                        .loadAccounts(storageSource.databaseId)
                        .map { it.account }
                }.getOrDefault(emptyList())
                is SteamStorageSource.KeePass -> runCatching {
                    keepassAccountStore
                        .loadAccounts(storageSource.databaseId)
                        .map { it.account }
                }.getOrDefault(emptyList())
                is SteamStorageSource.Bitwarden -> runCatching {
                    bitwardenAccountStore
                        .loadAccounts(storageSource.vaultId)
                        .map { it.account }
                }.getOrDefault(emptyList())
            }
        }
    }

    LaunchedEffect(initialAccountId, rememberedAccountId, accounts) {
        val existingIds = accounts.map { it.id }.toSet()
        selectedAccountId = when {
            initialAccountId != null && initialAccountId in existingIds -> initialAccountId
            selectedAccountId != null && selectedAccountId in existingIds -> selectedAccountId
            rememberedAccountId != null && rememberedAccountId in existingIds -> rememberedAccountId
            else -> accounts.firstOrNull { it.selected }?.id ?: accounts.firstOrNull()?.id ?: selectedAccountId
        }
    }

    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }

    LaunchedEffect(appContext) {
        SteamDiagLogger.initialize(appContext)
        SteamDiagLogger.append(
            "qr_scan label=steam_qr event=screen_enter has_initial_account=${initialAccountId != null}"
        )
    }

    if (showAccountPicker) {
        SteamQrAccountPickerDialog(
            accounts = accounts,
            selectedAccountId = selectedAccountId,
            onSelectAccount = { account ->
                selectedAccountId = account.id
                saveLastSteamQrAccountId(context, account.id)
                showAccountPicker = false
            },
            onDismissRequest = { showAccountPicker = false }
        )
    }

    val handleValidQr: (String) -> Unit = { qrData ->
        val accountId = selectedAccount?.id ?: selectedAccountId
        saveLastSteamQrAccountId(context, accountId)
        onQrCodeScanned(qrData, accountId)
    }
    val bottomContent: @Composable (launchGallery: () -> Unit) -> Unit = { launchGallery ->
        SteamQrScannerBottomContent(
            selectedAccount = selectedAccount,
            onSelectAccount = { showAccountPicker = true },
            onPickFromGallery = launchGallery
        )
    }

    QrScannerScreen(
        onQrCodeScanned = handleValidQr,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
        title = stringResource(R.string.scan_qr_code_title),
        subtitle = stringResource(R.string.qr_align_hint),
        allowedFormats = listOf(BarcodeFormat.QR_CODE),
        resultValidator = ::isValidSteamQrPayload,
        invalidResultMessage = stringResource(R.string.steam_qr_invalid_link),
        diagnosticLabel = "steam_qr",
        onDiagnostic = SteamDiagLogger::append,
        bottomContent = bottomContent
    )
}

private fun isValidSteamQrPayload(raw: String): Boolean {
    return SteamQrChallenge.parse(raw) != null
}


@Composable
internal fun SteamQrScannerBottomContent(
    selectedAccount: SteamAccount?,
    onSelectAccount: () -> Unit,
    onPickFromGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unavailableReason = selectedAccount?.takeUnless { it.canApproveLogins }?.steamQrUnavailableText()
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("steam_qr_bottom_controls")
    ) {
        val useStackedLayout = maxWidth < 308.dp || fontScale >= 1.55f

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (unavailableReason != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("steam_qr_unavailable_reason"),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.95f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = unavailableReason,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (useStackedLayout) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SteamQrAccountTrigger(
                        selectedAccount = selectedAccount,
                        hasIssue = unavailableReason != null,
                        compact = true,
                        radii = ScannerCornerRadii.vertical(index = 0, count = 2, outer = 22.dp, inner = 8.dp),
                        onClick = onSelectAccount,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SteamQrAlbumTrigger(
                        radii = ScannerCornerRadii.vertical(index = 1, count = 2, outer = 22.dp, inner = 8.dp),
                        compact = true,
                        onClick = onPickFromGallery,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SteamQrAccountTrigger(
                        selectedAccount = selectedAccount,
                        hasIssue = unavailableReason != null,
                        compact = false,
                        radii = ScannerCornerRadii.horizontalStart(outer = 26.dp, inner = 10.dp),
                        onClick = onSelectAccount,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    SteamQrAlbumTrigger(
                        radii = ScannerCornerRadii.horizontalEnd(outer = 26.dp, inner = 10.dp),
                        compact = false,
                        onClick = onPickFromGallery,
                        modifier = Modifier.fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun SteamQrAccountTrigger(
    selectedAccount: SteamAccount?,
    hasIssue: Boolean,
    compact: Boolean,
    radii: ScannerCornerRadii,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberScannerInteractiveShape(
        radii = radii,
        pressed = pressed,
        pressedRadius = 14.dp,
    )
    val scale = animateScannerPressScale(pressed = pressed, pressedScale = 0.97f)
    val containerColor = animateScannerColor(
        targetValue = when {
            hasIssue && pressed -> MaterialTheme.colorScheme.errorContainer
            hasIssue -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f)
            pressed -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        },
        label = "SteamQrAccountContainerColor"
    )
    val contentColor = animateScannerColor(
        targetValue = if (hasIssue) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "SteamQrAccountContentColor"
    )
    val trailingTint = if (hasIssue) {
        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.80f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val avatarSize = if (compact) 30.dp else 32.dp

    Surface(
        modifier = modifier
            .heightIn(min = if (compact) 48.dp else 52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick
            )
            .testTag("steam_qr_account_button"),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = 12.dp,
                vertical = if (compact) 8.dp else 10.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedAccount != null) {
                SteamAvatarImage(
                    account = selectedAccount,
                    size = avatarSize
                )
            } else {
                Surface(
                    modifier = Modifier.size(avatarSize),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = selectedAccount?.displayNameForQr()
                    ?: stringResource(R.string.steam_no_login_session),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Icon(
                imageVector = Icons.Rounded.UnfoldMore,
                contentDescription = stringResource(R.string.steam_switch_account),
                tint = trailingTint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SteamQrAlbumTrigger(
    radii: ScannerCornerRadii,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val albumShape = rememberScannerInteractiveShape(
        radii = radii,
        pressed = pressed,
        pressedRadius = 14.dp,
    )
    val scale = animateScannerPressScale(pressed = pressed, pressedScale = 0.94f)
    val albumContainerColor = animateScannerColor(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        label = "SteamQrAlbumContainerColor"
    )
    val albumContentColor = animateScannerColor(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        label = "SteamQrAlbumContentColor"
    )

    Surface(
        modifier = modifier
            .heightIn(min = if (compact) 48.dp else 52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(albumShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick
            )
            .testTag("steam_qr_album_button"),
        shape = albumShape,
        color = albumContainerColor,
        contentColor = albumContentColor,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 16.dp else 14.dp,
                vertical = if (compact) 10.dp else 10.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = Icons.Rounded.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = stringResource(R.string.steam_qr_album_select),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
internal fun SteamQrAccountPickerDialog(
    accounts: List<SteamAccount>,
    selectedAccountId: Long?,
    onSelectAccount: (SteamAccount) -> Unit,
    onDismissRequest: () -> Unit
) {
    MonicaModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .testTag("steam_qr_account_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScannerPolygonBadge(
                    icon = Icons.Rounded.AccountCircle,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    polygon = MaterialShapes.Cookie6Sided,
                    size = 42.dp,
                    iconSize = 22.dp,
                )
                Text(
                    text = stringResource(R.string.steam_switch_account),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }

            if (accounts.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Text(
                        text = stringResource(R.string.steam_no_login_session),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    itemsIndexed(accounts, key = { _, account -> account.id }) { index, account ->
                        SteamQrAccountOptionRow(
                            account = account,
                            selected = account.id == selectedAccountId,
                            radii = ScannerCornerRadii.vertical(
                                index = index,
                                count = accounts.size,
                                outer = 22.dp,
                                inner = 6.dp,
                            ),
                            onClick = { onSelectAccount(account) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamQrAccountOptionRow(
    account: SteamAccount,
    selected: Boolean,
    radii: ScannerCornerRadii,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val displayName = account.displayNameForQr()
    val unavailableReason = account.takeUnless { it.canApproveLogins }?.steamQrUnavailableText()
    val hasIssue = unavailableReason != null
    val effectiveRadii = if (selected) ScannerCornerRadii.uniform(22.dp) else radii
    val shape = rememberScannerInteractiveShape(
        radii = effectiveRadii,
        pressed = pressed,
        pressedRadius = 14.dp,
    )
    val scale = animateScannerPressScale(pressed = pressed, pressedScale = 0.98f)
    val containerColor = animateScannerColor(
        targetValue = when {
            selected && hasIssue -> MaterialTheme.colorScheme.errorContainer
            selected -> MaterialTheme.colorScheme.primaryContainer
            pressed -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        label = "SteamQrAccountOptionContainerColor"
    )
    val contentColor = animateScannerColor(
        targetValue = when {
            selected && hasIssue -> MaterialTheme.colorScheme.onErrorContainer
            selected -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurface
        },
        label = "SteamQrAccountOptionContentColor"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag("steam_qr_account_option_${account.id}"),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SteamAvatarImage(
                account = account,
                size = 36.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val secondary = account.accountName.ifBlank { account.steamId }
                val secondaryText = unavailableReason ?: secondary.takeIf { it.isNotBlank() && it != displayName }
                if (!secondaryText.isNullOrBlank()) {
                    Text(
                        text = secondaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            unavailableReason != null && selected -> MaterialTheme.colorScheme.onErrorContainer
                            unavailableReason != null -> MaterialTheme.colorScheme.error
                            else -> contentColor.copy(alpha = 0.72f)
                        },
                        maxLines = if (unavailableReason != null) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                ScannerPolygonBadge(
                    icon = Icons.Rounded.Check,
                    containerColor = if (hasIssue) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = if (hasIssue) {
                        MaterialTheme.colorScheme.onError
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                    polygon = MaterialShapes.Cookie6Sided,
                    size = 26.dp,
                    iconSize = 15.dp,
                    contentDescription = stringResource(R.string.steam_selected_account_marker),
                )
            }
        }
    }
}

private fun SteamAccount.displayNameForQr(): String {
    return displayName.ifBlank { accountName.ifBlank { steamId } }
}

@Composable
private fun SteamAccount.steamQrUnavailableText(): String {
    return when {
        !hasRealSteamId -> stringResource(R.string.steam_no_login_missing_steamid)
        sharedSecret.isBlank() -> stringResource(R.string.steam_no_login_missing_shared_secret)
        accessToken.isNullOrBlank() && refreshToken.isNullOrBlank() ->
            stringResource(R.string.steam_no_login_missing_session_detail)
        else -> stringResource(R.string.steam_no_login_session)
    }
}
