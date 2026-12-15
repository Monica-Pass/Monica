package takagi.ru.monica.bitwarden.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.ApprovalMorphingBadge
import takagi.ru.monica.ui.accountsync.ApprovalShapedBadge
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion
import takagi.ru.monica.ui.accountsync.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.accountsync.approvalInsetTileColor
import takagi.ru.monica.ui.accountsync.approvalMutedCardColor
import takagi.ru.monica.ui.accountsync.approvalRaisedCardColor
import takagi.ru.monica.ui.accountsync.rememberExpressiveGroupedShape
import takagi.ru.monica.ui.components.ApprovalCompactDetailCard
import takagi.ru.monica.ui.components.ApprovalDecisionButtonBar
import takagi.ru.monica.ui.components.ApprovalDetailCell
import takagi.ru.monica.ui.components.ApprovalDetailPairRow

private const val BITWARDEN_URGENT_MS = 2 * 60_000L
private const val BITWARDEN_LIFETIME_MS = 15 * 60_000L

internal class BitwardenApprovalAccount(val email: String, val serverHost: String)

internal class BitwardenApprovalUiState(
    val account: BitwardenApprovalAccount,
    val requests: List<LoginRequestItem>,
    val busy: Boolean,
    val error: String?,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenListStage(
    state: BitwardenApprovalUiState,
    nowMs: Long,
    onRefresh: () -> Unit,
    onSelectRequest: (LoginRequestItem) -> Unit,
) {
    val activeCount = state.requests.count { nowMs < it.expiresAt }
    val allExpired = state.requests.isNotEmpty() && activeCount == 0

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!state.error.isNullOrBlank()) {
            ApprovalErrorBanner(
                message = state.error,
                busy = state.busy,
                onRetry = onRefresh,
                cardTag = "approval_bw_error",
                retryTag = "approval_bw_retry",
            )
        }

        BitwardenAccountBanner(
            account = state.account,
            activeCount = activeCount,
        )

        when {
            state.requests.isEmpty() -> {
                ApprovalEmptyBlock(
                    icon = Icons.Rounded.Devices,
                    title = stringResource(if (state.busy) R.string.bw_login_requests_loading else R.string.bw_login_requests_empty_title),
                    subtitle = stringResource(R.string.bw_approval_bw_hint),
                    busy = state.busy,
                    onRefresh = onRefresh,
                    tag = "approval_bw_empty",
                )
            }

            else -> {
                if (allExpired) {
                    BitwardenExpiredNoticeCard(
                        message = stringResource(R.string.bw_approval_all_expired),
                        busy = state.busy,
                        onRefresh = onRefresh,
                    )
                }

                ApprovalSectionHeader(
                    title = stringResource(R.string.bw_login_requests_pending_section),
                    badgeText = activeCount.toString(),
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    state.requests.forEachIndexed { index, item ->
                        BitwardenRequestRowCard(
                            item = item,
                            nowMs = nowMs,
                            busy = state.busy,
                            index = index,
                            count = state.requests.size,
                            onClick = { onSelectRequest(item) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenReviewStage(
    request: LoginRequestItem,
    account: BitwardenApprovalAccount,
    nowMs: Long,
    busy: Boolean,
    error: String?,
    phraseConfirmed: Boolean,
    onPhraseConfirmedChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val remainingMs = (request.expiresAt - nowMs).coerceAtLeast(0L)
    val isExpired = nowMs >= request.expiresAt
    val isUrgent = !isExpired && remainingMs <= BITWARDEN_URGENT_MS
    val progress = computeBitwardenProgress(request.createdAt, request.expiresAt, remainingMs)
    val actionsEnabled = !busy && !isExpired

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!error.isNullOrBlank()) {
            ApprovalErrorBanner(
                message = error,
                busy = busy,
                onRetry = onRefresh,
                cardTag = "approval_bw_error",
                retryTag = "approval_bw_retry",
            )
        }

        if (isExpired) {
            BitwardenExpiredNoticeCard(
                message = stringResource(R.string.bw_approval_cannot_review),
                busy = busy,
                onRefresh = onRefresh,
            )
        }

        BitwardenFingerprintStage(
            phrase = request.phrase,
            confirmed = phraseConfirmed && !isExpired,
            expired = isExpired,
            urgent = isUrgent,
            remainingMs = remainingMs,
            progress = progress,
        )

        ApprovalCompactDetailCard(
            rows = listOf(
                ApprovalDetailPairRow(
                    primary = ApprovalDetailCell(
                        icon = bitwardenDeviceIcon(request.device),
                        label = stringResource(R.string.bw_approval_device),
                        value = request.device.ifBlank { stringResource(R.string.bw_login_requests_unknown_device) },
                    ),
                    secondary = ApprovalDetailCell(
                        icon = Icons.Rounded.Schedule,
                        label = stringResource(R.string.bw_login_requests_requested_label),
                        value = formatShortClock(request.createdAt),
                        tabular = true,
                    ),
                ),
                ApprovalDetailPairRow(
                    primary = ApprovalDetailCell(
                        icon = Icons.Rounded.Public,
                        label = stringResource(R.string.bw_login_requests_ip_label),
                        value = request.ip.ifBlank { stringResource(R.string.bw_login_requests_unknown_ip) },
                        tabular = true,
                    ),
                ),
                ApprovalDetailPairRow(
                    primary = ApprovalDetailCell(
                        icon = Icons.Rounded.AlternateEmail,
                        label = stringResource(R.string.bw_approval_host),
                        value = account.email,
                        supporting = account.serverHost,
                    ),
                ),
            ),
        )

        BitwardenMatchConfirmationTile(
            checked = phraseConfirmed && !isExpired,
            enabled = actionsEnabled,
            onCheckedChange = onPhraseConfirmedChange,
        )

        ApprovalDecisionButtonBar(
            busy = busy,
            approveLabel = stringResource(R.string.bw_approval_approve),
            denyLabel = stringResource(R.string.bw_login_requests_deny),
            canApprove = actionsEnabled && phraseConfirmed,
            canDeny = actionsEnabled,
            approveTag = "bw_request_approve",
            denyTag = "bw_request_deny",
            onApprove = onApprove,
            onDeny = onDeny,
        )

        Text(
            text = stringResource(R.string.bw_approval_close_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BitwardenAccountBanner(
    account: BitwardenApprovalAccount,
    activeCount: Int,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("approval_bw_account"),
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
                    icon = Icons.Rounded.VerifiedUser,
                    polygon = MaterialShapes.Clover4Leaf,
                    containerColor = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = account.email,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = account.serverHost,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = if (activeCount > 0) colors.primaryContainer else colors.surfaceContainerHigh,
            ) {
                Text(
                    text = if (activeCount > 0) stringResource(R.string.bw_login_requests_active_count, activeCount) else stringResource(R.string.bw_approval_no_active),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (activeCount > 0) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BitwardenRequestRowCard(
    item: LoginRequestItem,
    nowMs: Long,
    busy: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val remainingMs = (item.expiresAt - nowMs).coerceAtLeast(0L)
    val isExpired = nowMs >= item.expiresAt
    val isUrgent = !isExpired && remainingMs <= BITWARDEN_URGENT_MS
    val progress = computeBitwardenProgress(item.createdAt, item.expiresAt, remainingMs)
    val enabled = !busy && !isExpired

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberExpressiveGroupedShape(index = index, count = count, pressed = pressed && enabled)

    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()
    val badgeBg by animateColorAsState(
        targetValue = when {
            isExpired -> colors.surfaceContainerHighest
            isUrgent -> colors.errorContainer
            else -> colors.primaryContainer
        },
        animationSpec = colorSpec,
        label = "bwRowBadgeBg",
    )
    val badgeFg by animateColorAsState(
        targetValue = when {
            isExpired -> colors.onSurfaceVariant
            isUrgent -> colors.onErrorContainer
            else -> colors.onPrimaryContainer
        },
        animationSpec = colorSpec,
        label = "bwRowBadgeFg",
    )
    val barColor by animateColorAsState(
        targetValue = when {
            isExpired -> colors.outlineVariant
            isUrgent -> colors.error
            else -> colors.primary
        },
        animationSpec = colorSpec,
        label = "bwRowBar",
    )

    val expiredDescription = stringResource(R.string.bw_login_requests_expired)
    val countdownText = if (isExpired) expiredDescription else formatCountdown(remainingMs)
    val remainingDescription = stringResource(R.string.bw_login_requests_expires_in, countdownText)
    val polygon = when {
        isExpired -> MaterialShapes.Circle
        isUrgent -> MaterialShapes.Cookie7Sided
        else -> MaterialShapes.Clover4Leaf
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bw_request_review_${item.id}")
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onClickLabel = stringResource(R.string.bw_login_requests_review_action),
                onClick = onClick,
            ),
        shape = shape,
        color = if (isExpired) approvalMutedCardColor() else approvalRaisedCardColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ApprovalShapedBadge(
                    icon = bitwardenDeviceIcon(item.device),
                    polygon = polygon,
                    containerColor = badgeBg,
                    contentColor = badgeFg,
                    size = 38.dp,
                    iconSize = 19.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.device.ifBlank { stringResource(R.string.bw_login_requests_unknown_device) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface.copy(alpha = if (enabled) 1f else 0.56f),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = item.ip.ifBlank { stringResource(R.string.bw_login_requests_unknown_ip) },
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = formatShortClock(item.createdAt),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    contentColor = badgeFg,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = if (isExpired) expiredDescription else remainingDescription
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isExpired) Icons.Rounded.TimerOff else Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = countdownText,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (!isExpired) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape),
                    color = barColor,
                    trackColor = colors.surfaceContainerHighest,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(approvalInsetTileColor())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    tint = if (enabled) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = if (isExpired) stringResource(R.string.bw_approval_expired_phrase) else stringResource(R.string.bw_approval_full_phrase),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (!isExpired) {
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
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BitwardenFingerprintStage(
    phrase: String,
    confirmed: Boolean,
    expired: Boolean,
    urgent: Boolean,
    remainingMs: Long,
    progress: Float,
) {
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()

    val stageBg by animateColorAsState(
        targetValue = when {
            expired -> approvalMutedCardColor()
            confirmed -> colors.primaryContainer
            else -> colors.secondaryContainer
        },
        animationSpec = colorSpec,
        label = "bwPhraseStageBg",
    )
    val timerAccent by animateColorAsState(
        targetValue = if (urgent) colors.error else colors.primary,
        animationSpec = colorSpec,
        label = "bwTimerAccent",
    )
    val titleColor = when {
        expired -> colors.onSurfaceVariant
        confirmed -> colors.onPrimaryContainer
        else -> colors.onSecondaryContainer
    }
    val countdownText = formatCountdown(remainingMs)
    val remainingDescription = stringResource(R.string.bw_login_requests_expires_in, countdownText)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("approval_bw_phrase_stage"),
        shape = RoundedCornerShape(24.dp),
        color = stageBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ApprovalMorphingBadge(
                        icon = if (confirmed) Icons.Rounded.VerifiedUser else Icons.Rounded.Fingerprint,
                        active = confirmed,
                        inactivePolygon = MaterialShapes.Clover4Leaf,
                        activePolygon = MaterialShapes.Sunny,
                        activeContainer = colors.primary,
                        activeContent = colors.onPrimary,
                        inactiveContainer = if (expired) colors.surfaceContainerHighest else approvalRaisedCardColor(),
                        inactiveContent = if (expired) colors.onSurfaceVariant else colors.primary,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = stringResource(R.string.bw_login_requests_phrase_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = titleColor,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = when {
                                expired -> stringResource(R.string.bw_approval_expired_request)
                                confirmed -> stringResource(R.string.bw_approval_matched)
                                else -> stringResource(R.string.bw_approval_match_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = titleColor.copy(alpha = 0.82f),
                        )
                    }
                }

                if (!expired) {
                    Surface(
                        shape = CircleShape,
                        color = if (urgent) colors.errorContainer else approvalRaisedCardColor(),
                        contentColor = timerAccent,
                        modifier = Modifier.semantics(mergeDescendants = true) {
                            contentDescription = remainingDescription
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .size(15.dp)
                                    .clearAndSetSemantics {},
                                color = timerAccent,
                                trackColor = timerAccent.copy(alpha = 0.22f),
                                strokeWidth = 2.2.dp,
                            )
                            Text(
                                text = countdownText,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Text(
                text = phrase,
                modifier = Modifier.fillMaxWidth().testTag("approval_bw_phrase_text"),
                color = titleColor,
                style = MaterialTheme.typography.titleMedium.copy(
                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 23.sp,
                    letterSpacing = 0.sp,
                    localeList = LocaleList("en"),
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BitwardenMatchConfirmationTile(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberExpressiveGroupedShape(
        index = 0,
        count = 1,
        pressed = pressed && enabled,
        outer = 18.dp,
        pressedRadius = 12.dp,
    )
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> approvalMutedCardColor()
            checked -> colors.primaryContainer
            else -> approvalRaisedCardColor()
        },
        animationSpec = colorSpec,
        label = "bwMatchBg",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bw_request_match")
            .clip(shape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onValueChange = onCheckedChange,
            ),
        shape = shape,
        color = bg,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.primary,
                    checkmarkColor = colors.onPrimary,
                ),
                modifier = Modifier.clearAndSetSemantics {},
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = stringResource(R.string.bw_login_requests_match_label),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = (if (checked && enabled) colors.onPrimaryContainer else colors.onSurface)
                        .copy(alpha = if (enabled) 1f else 0.45f),
                )
                Text(
                    text = stringResource(R.string.bw_approval_confirm_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = (if (checked && enabled) colors.onPrimaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant)
                        .copy(alpha = if (enabled) 1f else 0.45f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BitwardenExpiredNoticeCard(
    message: String,
    busy: Boolean,
    onRefresh: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("approval_bw_expired_banner"),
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
                    color = colors.onErrorContainer,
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
                Text(stringResource(R.string.bw_login_requests_refresh), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ApprovalSectionHeader(
    title: String,
    badgeText: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.primary,
            modifier = Modifier.semantics { heading() },
        )
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ApprovalErrorBanner(
    message: String,
    busy: Boolean,
    onRetry: () -> Unit,
    cardTag: String,
    retryTag: String,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTag),
        shape = RoundedCornerShape(20.dp),
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ApprovalShapedBadge(
                    icon = Icons.Rounded.ErrorOutline,
                    polygon = MaterialShapes.SoftBurst,
                    containerColor = colors.error.copy(alpha = 0.16f),
                    contentColor = colors.error,
                    size = 34.dp,
                    iconSize = 17.dp,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onErrorContainer,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 2.dp),
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(
                    onClick = onRetry,
                    enabled = !busy,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.surface.copy(alpha = 0.78f),
                        contentColor = colors.onErrorContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(retryTag),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.bw_login_requests_retry), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ApprovalEmptyBlock(
    icon: ImageVector,
    title: String,
    subtitle: String,
    busy: Boolean,
    onRefresh: () -> Unit,
    tag: String,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(22.dp),
        color = approvalRaisedCardColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ApprovalShapedBadge(
                icon = icon,
                polygon = MaterialShapes.Sunny,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                size = 54.dp,
                iconSize = 24.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onRefresh,
                    enabled = !busy,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.bw_login_requests_refresh), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private fun computeBitwardenProgress(
    createdAtMs: Long,
    expiresAtMs: Long,
    remainingMs: Long,
): Float {
    val totalMs = (expiresAtMs - createdAtMs).takeIf { it > 0L }
        ?: BITWARDEN_LIFETIME_MS
    return (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
}

private fun bitwardenDeviceIcon(device: String): ImageVector {
    val lower = device.lowercase(Locale.ROOT)
    return when {
        "ipad" in lower || "tablet" in lower -> Icons.Rounded.TabletAndroid
        "android" in lower || "ios" in lower || "iphone" in lower || "mobile" in lower || "phone" in lower ->
            Icons.Rounded.Smartphone
        "cli" in lower || "terminal" in lower -> Icons.Rounded.Terminal
        "chrome" in lower || "firefox" in lower || "safari" in lower || "edge" in lower || "web" in lower ->
            Icons.Rounded.Language
        "windows" in lower || "mac" in lower || "linux" in lower || "desktop" in lower || "laptop" in lower ->
            Icons.Rounded.Laptop
        else -> Icons.Rounded.Devices
    }
}

private fun formatCountdown(remainingMs: Long): String {
    val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1_000L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

internal fun formatShortClock(epochMs: Long): String {
    if (epochMs <= 0L) return "--:--"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
}
