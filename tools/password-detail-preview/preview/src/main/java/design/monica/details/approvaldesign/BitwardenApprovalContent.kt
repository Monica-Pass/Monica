package design.monica.details.approvaldesign

import androidx.compose.ui.res.stringResource
import design.monica.details.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BitwardenListStage(
    state: BitwardenApprovalUiState,
    nowMs: Long,
    onRefresh: () -> Unit,
    onSelectRequest: (BitwardenLoginRequestUi) -> Unit,
) {
    val activeCount = state.requests.count { nowMs < it.expiresAtMs }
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
                cardTag = ApprovalTestTags.BW_ERROR_CARD,
                retryTag = ApprovalTestTags.BW_RETRY,
            )
        }

        BitwardenAccountBanner(
            account = state.account,
            activeCount = activeCount,
            unavailable = !state.unavailableMessage.isNullOrBlank(),
        )

        when {
            !state.unavailableMessage.isNullOrBlank() -> {
                ApprovalUnavailableBlock(
                    title = stringResource(R.string.preview_bw_blocked),
                    message = state.unavailableMessage,
                    tag = ApprovalTestTags.BW_EMPTY_STATE,
                )
            }

            state.requests.isEmpty() -> {
                ApprovalEmptyBlock(
                    icon = Icons.Rounded.Devices,
                    title = stringResource(R.string.preview_no_pending),
                    subtitle = stringResource(R.string.preview_bw_hint),
                    busy = state.busy,
                    onRefresh = onRefresh,
                    tag = ApprovalTestTags.BW_EMPTY_STATE,
                )
            }

            else -> {
                if (allExpired) {
                    BitwardenExpiredNoticeCard(
                        message = stringResource(R.string.preview_all_expired),
                        busy = state.busy,
                        onRefresh = onRefresh,
                    )
                }

                ApprovalSectionHeader(
                    title = stringResource(R.string.preview_waiting),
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
    request: BitwardenLoginRequestUi,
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
    val remainingMs = (request.expiresAtMs - nowMs).coerceAtLeast(0L)
    val isExpired = nowMs >= request.expiresAtMs
    val isUrgent = !isExpired && remainingMs <= ApprovalDesignFixtures.BITWARDEN_URGENT_MS
    val progress = computeBitwardenProgress(request.createdAtMs, request.expiresAtMs, remainingMs)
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
                cardTag = ApprovalTestTags.BW_ERROR_CARD,
                retryTag = ApprovalTestTags.BW_RETRY,
            )
        }

        if (isExpired) {
            BitwardenExpiredNoticeCard(
                message = stringResource(R.string.preview_cannot_review),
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
                        label = stringResource(R.string.preview_device),
                        value = request.device.ifBlank { stringResource(R.string.preview_device_unknown) },
                    ),
                    secondary = ApprovalDetailCell(
                        icon = Icons.Rounded.Schedule,
                        label = stringResource(R.string.preview_requested),
                        value = formatShortClock(request.createdAtMs),
                        tabular = true,
                    ),
                ),
                ApprovalDetailPairRow(
                    primary = ApprovalDetailCell(
                        icon = Icons.Rounded.Public,
                        label = stringResource(R.string.preview_ip),
                        value = request.ip.ifBlank { stringResource(R.string.preview_unknown_ip) },
                        tabular = true,
                    ),
                ),
                ApprovalDetailPairRow(
                    primary = ApprovalDetailCell(
                        icon = Icons.Rounded.AlternateEmail,
                        label = stringResource(R.string.preview_host),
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
            approveLabel = stringResource(R.string.preview_approve),
            denyLabel = stringResource(R.string.preview_deny),
            canApprove = actionsEnabled && phraseConfirmed,
            canDeny = actionsEnabled,
            approveTag = ApprovalTestTags.BW_APPROVE,
            denyTag = ApprovalTestTags.BW_DENY,
            onApprove = onApprove,
            onDeny = onDeny,
        )

        Text(
            text = stringResource(R.string.preview_close_hint),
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
    unavailable: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ApprovalTestTags.BW_ACCOUNT_CARD),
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
                    icon = if (unavailable) Icons.Rounded.Lock else Icons.Rounded.VerifiedUser,
                    polygon = if (unavailable) MaterialShapes.SoftBurst else MaterialShapes.Clover4Leaf,
                    containerColor = if (unavailable) colors.errorContainer else colors.secondaryContainer,
                    contentColor = if (unavailable) colors.onErrorContainer else colors.onSecondaryContainer,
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
            if (!unavailable) {
                Surface(
                    shape = CircleShape,
                    color = if (activeCount > 0) colors.primaryContainer else colors.surfaceContainerHigh,
                ) {
                    Text(
                        text = if (activeCount > 0) stringResource(R.string.preview_active_count, activeCount) else stringResource(R.string.preview_no_active),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeCount > 0) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BitwardenRequestRowCard(
    item: BitwardenLoginRequestUi,
    nowMs: Long,
    busy: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalApprovalMotionEnabled.current
    val motion = LocalApprovalMotion.current
    val remainingMs = (item.expiresAtMs - nowMs).coerceAtLeast(0L)
    val isExpired = nowMs >= item.expiresAtMs
    val isUrgent = !isExpired && remainingMs <= ApprovalDesignFixtures.BITWARDEN_URGENT_MS
    val progress = computeBitwardenProgress(item.createdAtMs, item.expiresAtMs, remainingMs)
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

    val expiredDescription = stringResource(R.string.preview_timed_out)
    val countdownText = if (isExpired) expiredDescription else formatCountdown(remainingMs)
    val remainingDescription = stringResource(R.string.preview_remaining, countdownText)
    val polygon = when {
        isExpired -> MaterialShapes.Circle
        isUrgent -> MaterialShapes.Cookie7Sided
        else -> MaterialShapes.Clover4Leaf
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ApprovalTestTags.bwRequestRow(item.id))
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onClickLabel = stringResource(R.string.preview_check_phrase),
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
                        text = item.device.ifBlank { stringResource(R.string.preview_device_unknown) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface.copy(alpha = if (enabled) 1f else 0.56f),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = item.ip.ifBlank { stringResource(R.string.preview_unknown_ip) },
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = formatShortClock(item.createdAtMs),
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
                    text = if (isExpired) stringResource(R.string.preview_expired_phrase) else stringResource(R.string.preview_full_phrase),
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
    val remainingDescription = stringResource(R.string.preview_remaining, countdownText)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ApprovalTestTags.BW_PHRASE_STAGE),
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
                            text = stringResource(R.string.preview_phrase),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = titleColor,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = when {
                                expired -> stringResource(R.string.preview_expired_request)
                                confirmed -> stringResource(R.string.preview_matched)
                                else -> stringResource(R.string.preview_match_hint)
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

            // Keep the verification phrase in its original order even on an RTL device.
            Text(
                text = phrase,
                modifier = Modifier.fillMaxWidth().testTag(ApprovalTestTags.BW_PHRASE_TEXT),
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
            .testTag(ApprovalTestTags.BW_MATCH_CHECKBOX)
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
                    text = stringResource(R.string.preview_match),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = (if (checked && enabled) colors.onPrimaryContainer else colors.onSurface)
                        .copy(alpha = if (enabled) 1f else 0.45f),
                )
                Text(
                    text = stringResource(R.string.preview_confirm_hint),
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
            .testTag(ApprovalTestTags.BW_EXPIRED_BANNER),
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
                Text(stringResource(R.string.preview_refresh), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun ApprovalSectionHeader(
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

internal data class ApprovalDetailCell(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val supporting: String? = null,
    val tabular: Boolean = false,
)

internal data class ApprovalDetailPairRow(
    val primary: ApprovalDetailCell,
    val secondary: ApprovalDetailCell? = null,
)

/**
 * Compact pure-solid detail surface:
 * displays paired metadata side-by-side at normal font scale and stacks vertically under large fonts
 * (>= 1.3x) or narrow viewports so every value stays complete without crowding or overflow.
 */
@Composable
internal fun ApprovalCompactDetailCard(
    rows: List<ApprovalDetailPairRow>,
) {
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackPairs = maxWidth < 312.dp || fontScale >= 1.3f
        val flattened = if (stackPairs) {
            rows.flatMap { row -> listOfNotNull(row.primary, row.secondary) }
        } else {
            emptyList()
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (stackPairs) {
                flattened.forEachIndexed { index, cell ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = staticGroupedShape(index = index, count = flattened.size, outer = 18.dp, inner = 5.dp),
                        color = approvalRaisedCardColor(),
                    ) {
                        ApprovalDetailCellContent(
                            cell = cell,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            } else {
                rows.forEachIndexed { index, row ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = staticGroupedShape(index = index, count = rows.size, outer = 18.dp, inner = 5.dp),
                        color = approvalRaisedCardColor(),
                    ) {
                        if (row.secondary == null) {
                            ApprovalDetailCellContent(
                                cell = row.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                ApprovalDetailCellContent(
                                    cell = row.primary,
                                    modifier = Modifier.weight(1.35f),
                                )
                                ApprovalDetailCellContent(
                                    cell = row.secondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApprovalDetailCellContent(
    cell: ApprovalDetailCell,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = cell.icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = cell.label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = cell.value,
                style = if (cell.tabular) {
                    MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
            )
            if (!cell.supporting.isNullOrBlank()) {
                Text(
                    text = cell.supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalDecisionButtonBar(
    busy: Boolean,
    approveLabel: String,
    denyLabel: String,
    canApprove: Boolean,
    canDeny: Boolean,
    approveTag: String,
    denyTag: String,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stack = maxWidth < 320.dp || fontScale >= 1.35f
        val approveButton: @Composable (Modifier) -> Unit = { mod ->
            Button(
                onClick = onApprove,
                enabled = canApprove,
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
                modifier = mod
                    .heightIn(min = 48.dp)
                    .testTag(approveTag),
            ) {
                if (busy) {
                    ApprovalExpressiveSpinner(
                        color = LocalContentColor.current,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = approveLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        val denyButton: @Composable (Modifier) -> Unit = { mod ->
            FilledTonalButton(
                onClick = onDeny,
                enabled = canDeny,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.errorContainer,
                    contentColor = colors.onErrorContainer,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
                modifier = mod
                    .heightIn(min = 48.dp)
                    .testTag(denyTag),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = denyLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (stack) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                approveButton(Modifier.fillMaxWidth())
                denyButton(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                denyButton(Modifier.weight(1f))
                approveButton(Modifier.weight(1.3f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalErrorBanner(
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
                    Text(stringResource(R.string.preview_retry), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalEmptyBlock(
    icon: ImageVector,
    title: String,
    subtitle: String,
    busy: Boolean,
    onRefresh: () -> Unit,
    tag: String,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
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
                    Text(stringResource(R.string.preview_refresh), style = MaterialTheme.typography.labelLarge)
                }
                if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
                    FilledTonalButton(
                        onClick = onSecondaryAction,
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(secondaryActionLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalUnavailableBlock(
    title: String,
    message: String,
    tag: String,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(22.dp),
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ApprovalShapedBadge(
                icon = Icons.Rounded.Lock,
                polygon = MaterialShapes.SoftBurst,
                containerColor = colors.error.copy(alpha = 0.16f),
                contentColor = colors.error,
                size = 52.dp,
                iconSize = 24.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onErrorContainer,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onErrorContainer.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun computeBitwardenProgress(
    createdAtMs: Long,
    expiresAtMs: Long,
    remainingMs: Long,
): Float {
    val totalMs = (expiresAtMs - createdAtMs).takeIf { it > 0L }
        ?: ApprovalDesignFixtures.BITWARDEN_LIFETIME_MS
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
