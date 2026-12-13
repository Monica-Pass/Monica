package design.monica.details.approvaldesign

import androidx.compose.ui.res.stringResource
import design.monica.details.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SteamListStage(
    state: SteamApprovalUiState,
    activeTab: SteamListTab,
    qrInput: String,
    onSelectTab: (SteamListTab) -> Unit,
    onQrInputChange: (String) -> Unit,
    onFillSampleQr: () -> Unit,
    onRefresh: () -> Unit,
    onSelectLogin: (SteamPendingLoginUi) -> Unit,
    onRequestQrConfirm: (rawQr: String, approve: Boolean) -> Unit,
) {
    val canApprove = state.account.canApproveLogins

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!state.error.isNullOrBlank()) {
            ApprovalErrorBanner(
                message = state.error,
                busy = state.busy,
                onRetry = onRefresh,
                cardTag = ApprovalTestTags.STEAM_ERROR_CARD,
                retryTag = ApprovalTestTags.STEAM_RETRY,
            )
        }

        SteamAccountBanner(
            account = state.account,
            pendingCount = state.pendingLogins.size,
        )

        if (!canApprove) {
            val reason = state.account.unavailableReason ?: SteamUnavailableReason.MISSING_SESSION
            ApprovalUnavailableBlock(
                title = reason.titleZh,
                message = reason.messageZh,
                tag = ApprovalTestTags.STEAM_UNAVAILABLE_CARD,
            )
        } else {
            SteamModeSwitcher(
                activeTab = activeTab,
                pendingCount = state.pendingLogins.size,
                onSelectTab = onSelectTab,
            )

            when (activeTab) {
                SteamListTab.PENDING -> {
                    if (!state.expiredNotice.isNullOrBlank()) {
                        SteamExpiredNoticeCard(
                            message = state.expiredNotice,
                            busy = state.busy,
                            onRefresh = onRefresh,
                        )
                    }

                    if (state.pendingLogins.isEmpty()) {
                        ApprovalEmptyBlock(
                            icon = ApprovalSteamIcon,
                            title = stringResource(R.string.preview_empty_steam),
                            subtitle = stringResource(R.string.preview_empty_steam_hint),
                            busy = state.busy,
                            onRefresh = onRefresh,
                            tag = ApprovalTestTags.STEAM_EMPTY_STATE,
                            secondaryActionLabel = stringResource(R.string.preview_qr_tab),
                            onSecondaryAction = { onSelectTab(SteamListTab.QR) },
                        )
                    } else {
                        ApprovalSectionHeader(
                            title = stringResource(R.string.preview_pending),
                            badgeText = state.pendingLogins.size.toString(),
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            state.pendingLogins.forEachIndexed { index, login ->
                                SteamPendingLoginRowCard(
                                    login = login,
                                    busy = state.busy,
                                    index = index,
                                    count = state.pendingLogins.size,
                                    onClick = { onSelectLogin(login) },
                                )
                            }
                        }
                    }
                }

                SteamListTab.QR -> {
                    SteamQrInputPanel(
                        qrInput = qrInput,
                        enabled = !state.busy && canApprove,
                        onQrInputChange = onQrInputChange,
                        onFillSampleQr = onFillSampleQr,
                        onSubmit = { approve ->
                            val trimmed = qrInput.trim()
                            if (trimmed.isNotEmpty()) {
                                onRequestQrConfirm(trimmed, approve)
                            }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SteamReviewStage(
    login: SteamPendingLoginUi,
    account: SteamApprovalAccount,
    busy: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val canAct = !busy && account.canApproveLogins

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!error.isNullOrBlank()) {
            ApprovalErrorBanner(
                message = error,
                busy = busy,
                onRetry = onRefresh,
                cardTag = ApprovalTestTags.STEAM_ERROR_CARD,
                retryTag = ApprovalTestTags.STEAM_RETRY,
            )
        }

        if (!account.canApproveLogins) {
            val reason = account.unavailableReason ?: SteamUnavailableReason.MISSING_SESSION
            ApprovalUnavailableBlock(
                title = reason.titleZh,
                message = reason.messageZh,
                tag = ApprovalTestTags.STEAM_UNAVAILABLE_CARD,
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ApprovalShapedBadge(
                    icon = Icons.Rounded.Computer,
                    polygon = MaterialShapes.Cookie9Sided,
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    size = 44.dp,
                    iconSize = 21.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = login.deviceName.ifBlank { stringResource(R.string.preview_device_unknown) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimaryContainer,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = listOf(
                            login.location.ifBlank { stringResource(R.string.preview_location_unknown) },
                            formatMonthDayTime(login.detectedAtMs),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onPrimaryContainer.copy(alpha = 0.84f),
                    )
                }
            }
        }

        ApprovalCompactDetailCard(
            rows = listOf(
                ApprovalDetailPairRow(
                    primary = ApprovalDetailCell(
                        icon = Icons.Rounded.Person,
                        label = stringResource(R.string.preview_steam_account),
                        value = account.displayName.ifBlank { account.accountName },
                        supporting = "${account.accountName} · ${account.steamId}",
                    ),
                ),
                ApprovalDetailPairRow(
                    primary = ApprovalDetailCell(
                        icon = Icons.Rounded.LocationOn,
                        label = stringResource(R.string.preview_location),
                        value = login.location.ifBlank { "-" },
                    ),
                    secondary = ApprovalDetailCell(
                        icon = Icons.Rounded.Schedule,
                        label = stringResource(R.string.preview_detected),
                        value = formatMonthDayTime(login.detectedAtMs),
                        tabular = true,
                    ),
                ),
                ApprovalDetailPairRow(
                    primary = ApprovalDetailCell(
                        icon = Icons.Rounded.Public,
                        label = stringResource(R.string.preview_ip),
                        value = login.ip.ifBlank { "-" },
                        tabular = true,
                    ),
                    secondary = ApprovalDetailCell(
                        icon = Icons.Rounded.Tag,
                        label = stringResource(R.string.preview_client),
                        value = login.clientId.toString(),
                        tabular = true,
                    ),
                ),
            ),
        )

        ApprovalDecisionButtonBar(
            busy = busy,
            approveLabel = stringResource(R.string.preview_approve),
            denyLabel = stringResource(R.string.preview_deny),
            canApprove = canAct,
            canDeny = canAct,
            approveTag = ApprovalTestTags.STEAM_APPROVE,
            denyTag = ApprovalTestTags.STEAM_DENY,
            onApprove = onApprove,
            onDeny = onDeny,
        )

        Text(
            text = stringResource(R.string.preview_steam_hint),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SteamQrConfirmStage(
    rawQrUrl: String,
    approve: Boolean,
    account: SteamApprovalAccount,
    busy: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val canSubmit = !busy && account.canApproveLogins && rawQrUrl.isNotBlank()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = if (approve) colors.primaryContainer else colors.errorContainer,
            contentColor = if (approve) colors.onPrimaryContainer else colors.onErrorContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ApprovalShapedBadge(
                    icon = Icons.Rounded.QrCode2,
                    polygon = if (approve) MaterialShapes.Sunny else MaterialShapes.SoftBurst,
                    containerColor = if (approve) colors.primary else colors.error,
                    contentColor = if (approve) colors.onPrimary else colors.onError,
                    size = 44.dp,
                    iconSize = 21.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (approve) stringResource(R.string.preview_confirm_approve_qr) else stringResource(R.string.preview_confirm_deny_qr),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = if (approve) {
                            stringResource(R.string.preview_qr_yes)
                        } else {
                            stringResource(R.string.preview_qr_no)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (!account.canApproveLogins) {
            val reason = account.unavailableReason ?: SteamUnavailableReason.MISSING_SESSION
            ApprovalUnavailableBlock(
                title = reason.titleZh,
                message = reason.messageZh,
                tag = ApprovalTestTags.STEAM_UNAVAILABLE_CARD,
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = approvalRaisedCardColor(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.preview_target),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${account.displayName} (${account.accountName})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
                Text(
                    text = stringResource(R.string.preview_qr_url),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = approvalInsetTileColor(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = rawQrUrl,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = onCancel,
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag(ApprovalTestTags.STEAM_QR_CONFIRM_CANCEL),
            ) {
                Text(stringResource(R.string.preview_edit), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onConfirm,
                enabled = canSubmit,
                shapes = ButtonDefaults.shapes(),
                colors = if (approve) {
                    ButtonDefaults.buttonColors()
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onError,
                    )
                },
                modifier = Modifier
                    .weight(1.25f)
                    .heightIn(min = 48.dp)
                    .testTag(ApprovalTestTags.STEAM_QR_CONFIRM_SUBMIT),
            ) {
                Icon(
                    imageVector = if (approve) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (approve) stringResource(R.string.preview_confirm_approve) else stringResource(R.string.preview_confirm_deny),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamAccountBanner(
    account: SteamApprovalAccount,
    pendingCount: Int,
) {
    val colors = MaterialTheme.colorScheme
    val ready = account.canApproveLogins

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ApprovalTestTags.STEAM_ACCOUNT_CARD),
        shape = RoundedCornerShape(20.dp),
        color = approvalRaisedCardColor(),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ApprovalShapedBadge(
                    icon = if (ready) ApprovalSteamIcon else Icons.Rounded.Lock,
                    polygon = if (ready) MaterialShapes.Cookie7Sided else MaterialShapes.SoftBurst,
                    containerColor = if (ready) colors.secondaryContainer else colors.errorContainer,
                    contentColor = if (ready) colors.onSecondaryContainer else colors.onErrorContainer,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = account.displayName.ifBlank { account.accountName },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "${account.accountName} · ${account.steamId}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = when {
                    !ready -> colors.errorContainer
                    pendingCount > 0 -> colors.primaryContainer
                    else -> colors.surfaceContainerHigh
                },
            ) {
                Text(
                    text = when {
                        !ready -> stringResource(R.string.preview_unavailable)
                        pendingCount > 0 -> stringResource(R.string.preview_waiting_count, pendingCount)
                        else -> stringResource(R.string.preview_ready)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        !ready -> colors.onErrorContainer
                        pendingCount > 0 -> colors.onPrimaryContainer
                        else -> colors.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamModeSwitcher(
    activeTab: SteamListTab,
    pendingCount: Int,
    onSelectTab: (SteamListTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToggleButton(
            checked = activeTab == SteamListTab.PENDING,
            onCheckedChange = { checked -> if (checked) onSelectTab(SteamListTab.PENDING) },
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .heightIn(min = 48.dp)
                .testTag(ApprovalTestTags.STEAM_TAB_PENDING),
        ) {
            Icon(Icons.Rounded.Devices, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (pendingCount > 0) stringResource(R.string.preview_pending_tab_count, pendingCount) else stringResource(R.string.preview_pending_tab),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Clip,
            )
        }
        ToggleButton(
            checked = activeTab == SteamListTab.QR,
            onCheckedChange = { checked -> if (checked) onSelectTab(SteamListTab.QR) },
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .heightIn(min = 48.dp)
                .testTag(ApprovalTestTags.STEAM_TAB_QR),
        ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.preview_qr_tab),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamPendingLoginRowCard(
    login: SteamPendingLoginUi,
    busy: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberExpressiveGroupedShape(index = index, count = count, pressed = pressed && !busy)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ApprovalTestTags.steamRequestRow(login.id))
            .clip(shape)
            .clickable(
                enabled = !busy,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onClickLabel = stringResource(R.string.preview_steam_details),
                onClick = onClick,
            ),
        shape = shape,
        color = approvalRaisedCardColor(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ApprovalShapedBadge(
                icon = Icons.Rounded.Computer,
                polygon = if (index % 2 == 0) MaterialShapes.Clover4Leaf else MaterialShapes.Cookie7Sided,
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                size = 38.dp,
                iconSize = 19.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = login.deviceName.ifBlank { stringResource(R.string.preview_steam_login) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = login.location.ifBlank { "-" },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        text = formatMonthDayTime(login.detectedAtMs),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.preview_steam_ip, login.ip, login.clientId),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamQrInputPanel(
    qrInput: String,
    enabled: Boolean,
    onQrInputChange: (String) -> Unit,
    onFillSampleQr: () -> Unit,
    onSubmit: (approve: Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val canProceed = enabled && qrInput.isNotBlank()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = approvalRaisedCardColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.preview_steam_qr),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.preview_steam_qr_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }

            TextField(
                value = qrInput,
                onValueChange = onQrInputChange,
                enabled = enabled,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                label = { Text(stringResource(R.string.preview_qr_url)) },
                placeholder = { Text("https://s.team/q/1/...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = colors.primary,
                    )
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = approvalInsetTileColor(),
                    unfocusedContainerColor = approvalInsetTileColor(),
                    disabledContainerColor = approvalMutedCardColor(),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ApprovalTestTags.STEAM_QR_INPUT),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onFillSampleQr,
                    enabled = enabled,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(ApprovalTestTags.STEAM_QR_SAMPLE),
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.preview_example), style = MaterialTheme.typography.labelLarge)
                }
                if (qrInput.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = { onQrInputChange("") },
                        enabled = enabled,
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = approvalInsetTileColor(),
                            contentColor = colors.onSurfaceVariant,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.preview_clear), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            ApprovalDecisionButtonBar(
                busy = false,
                approveLabel = stringResource(R.string.preview_review_yes),
                denyLabel = stringResource(R.string.preview_review_no),
                canApprove = canProceed,
                canDeny = canProceed,
                approveTag = ApprovalTestTags.STEAM_QR_APPROVE_ENTRY,
                denyTag = ApprovalTestTags.STEAM_QR_REJECT_ENTRY,
                onApprove = { onSubmit(true) },
                onDeny = { onSubmit(false) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamExpiredNoticeCard(
    message: String,
    busy: Boolean,
    onRefresh: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ApprovalShapedBadge(
                    icon = Icons.Rounded.TimerOff,
                    polygon = MaterialShapes.SoftBurst,
                    containerColor = colors.error.copy(alpha = 0.16f),
                    contentColor = colors.error,
                    size = 34.dp,
                    iconSize = 17.dp,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            FilledTonalButton(
                onClick = onRefresh,
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.surface.copy(alpha = 0.78f),
                    contentColor = colors.onErrorContainer,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.preview_refresh), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
