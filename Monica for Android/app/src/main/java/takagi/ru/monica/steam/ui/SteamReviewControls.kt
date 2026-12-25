@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.steam.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import takagi.ru.monica.R
import takagi.ru.monica.steam.network.SteamConfirmation
import takagi.ru.monica.ui.accountsync.ApprovalMorphingBadge
import takagi.ru.monica.ui.components.ApprovalShapedBadge
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

@Composable
private fun SteamConfirmation.tone(): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when (type) {
        "2" -> colors.secondaryContainer to colors.onSecondaryContainer
        "3" -> colors.primaryContainer to colors.onPrimaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
}

@Composable
internal fun SteamReviewBadge(
    confirmation: SteamConfirmation,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val (container, content) = confirmation.tone()
    val (shape, icon) = when (confirmation.type) {
        "2" -> MaterialShapes.Clover4Leaf to Icons.Rounded.SwapHoriz
        "3" -> MaterialShapes.Cookie6Sided to Icons.Rounded.Storefront
        else -> MaterialShapes.SoftBurst to Icons.Rounded.VerifiedUser
    }
    ApprovalMorphingBadge(
        icon = if (selected) Icons.Rounded.Check else icon,
        active = selected,
        inactivePolygon = shape,
        activePolygon = MaterialShapes.Cookie9Sided,
        activeContainer = MaterialTheme.colorScheme.primary,
        activeContent = MaterialTheme.colorScheme.onPrimary,
        inactiveContainer = container,
        inactiveContent = content,
        modifier = modifier,
        size = 46.dp,
        iconSize = 22.dp,
    )
}

@Composable
internal fun SteamReviewEmptyState(
    unavailableReason: String?,
    hasSearchQuery: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val unavailable = unavailableReason != null
    val emptyQueue = !unavailable && !hasSearchQuery
    Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("steam_review_empty"),
            shape = RoundedCornerShape(28.dp),
            color = if (unavailable) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(68.dp),
                    shape = if (unavailable) MaterialShapes.Cookie7Sided.toShape() else MaterialShapes.Clover4Leaf.toShape(),
                    color = if (unavailable) colors.tertiaryContainer else colors.secondaryContainer,
                    contentColor = if (unavailable) colors.onTertiaryContainer else colors.onSecondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (emptyQueue && refreshing && localExpressiveMotionEnabled()) {
                            LoadingIndicator(Modifier.size(28.dp), color = colors.onSecondaryContainer)
                        } else {
                            val icon = when {
                                unavailable -> Icons.Rounded.Lock
                                hasSearchQuery -> Icons.Rounded.SearchOff
                                refreshing -> Icons.Rounded.Refresh
                                else -> Icons.Rounded.DoneAll
                            }
                            Icon(icon, null, Modifier.size(30.dp))
                        }
                    }
                }
                val title = when {
                    unavailable -> R.string.steam_confirmations_label
                    hasSearchQuery -> R.string.no_results
                    refreshing -> R.string.loading
                    else -> R.string.steam_no_confirmations
                }
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                if (unavailableReason != null) {
                    Text(unavailableReason, style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                }
                if (emptyQueue) {
                    FilledTonalButton(
                        onClick = onRefresh,
                        enabled = !refreshing,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("steam_review_empty_refresh"),
                    ) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.refresh))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SteamReviewActionDialog(
    accountLabel: String,
    confirmations: List<SteamConfirmation>,
    approve: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 460.dp).fillMaxWidth().testTag("steam_review_action_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ApprovalShapedBadge(
                        icon = if (approve) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                        polygon = if (approve) MaterialShapes.Clover4Leaf else MaterialShapes.Cookie7Sided,
                        containerColor = if (approve) colors.primaryContainer else colors.errorContainer,
                        contentColor = if (approve) colors.onPrimaryContainer else colors.onErrorContainer,
                        size = 46.dp, iconSize = 23.dp,
                    )
                    Text(
                        stringResource(if (approve) R.string.steam_approve_confirmation_title else R.string.steam_reject_confirmation_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(accountLabel, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.steam_confirmation_count, confirmations.size),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        confirmations.forEachIndexed { index, confirmation ->
                            if (index > 0) HorizontalDivider(color = colors.outlineVariant)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(confirmation.headline.ifBlank { confirmation.id }, style = MaterialTheme.typography.titleSmall)
                                if (confirmation.summary.isNotBlank()) {
                                    Text(confirmation.summary, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val stacked = maxWidth < 260.dp || LocalDensity.current.fontScale >= 1.25f
                    val buttonModifier = if (stacked) Modifier.fillMaxWidth() else Modifier
                    val confirm: @Composable () -> Unit = {
                        Button(
                            onClick = onConfirm,
                            modifier = buttonModifier.testTag("steam_review_action_confirm"),
                            shape = RoundedCornerShape(18.dp),
                            colors = if (approve) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(
                                containerColor = colors.error, contentColor = colors.onError),
                        ) { Text(stringResource(if (approve) R.string.steam_approve else R.string.steam_reject)) }
                    }
                    val cancel: @Composable () -> Unit = {
                        TextButton(onClick = onDismiss, modifier = buttonModifier) { Text(stringResource(R.string.cancel)) }
                    }
                    if (stacked) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            confirm()
                            cancel()
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically) {
                            cancel()
                            confirm()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SteamReviewMetadata(confirmation: SteamConfirmation) {
    val (container, content) = confirmation.tone()
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (confirmation.typeName.isNotBlank()) {
            Surface(Modifier.weight(1f, fill = false), shape = CircleShape, color = container, contentColor = content) {
                Text(confirmation.typeName, Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (confirmation.creationTime > 0) {
            Icon(Icons.Rounded.Schedule, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(android.text.format.DateUtils.getRelativeTimeSpanString(confirmation.creationTime * 1000L,
                System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString(),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun SteamReviewHint(@StringRes message: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.Shield, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(message), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SteamReviewDecisions(
    allowApproval: Boolean,
    onDecision: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (approve in listOf(false, true)) {
            val label = stringResource(if (approve) R.string.steam_approve else R.string.steam_reject)
            Button(
                modifier = Modifier.weight(1f).testTag(if (approve) "steam_review_approve" else "steam_review_reject"),
                onClick = { onDecision(approve) },
                enabled = enabled && (!approve || allowApproval),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                shape = if (approve) RoundedCornerShape(6.dp, 26.dp, 26.dp, 6.dp)
                    else RoundedCornerShape(26.dp, 6.dp, 6.dp, 26.dp),
                colors = if (approve) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(
                    containerColor = colors.errorContainer, contentColor = colors.onErrorContainer),
            ) {
                Icon(if (approve) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(label)
            }
        }
    }
}

@Composable
internal fun SteamReviewDock(
    count: Int,
    allSelected: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onDecision: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = localExpressiveMotionEnabled()
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = count > 0,
        modifier = modifier,
        enter = if (motionEnabled) {
            slideInVertically(motion.defaultSpatialSpec()) { it / 2 } + fadeIn(motion.fastEffectsSpec())
        } else EnterTransition.None,
        exit = if (motionEnabled) {
            slideOutVertically(motion.fastSpatialSpec()) { it / 2 } + fadeOut(motion.fastEffectsSpec())
        } else ExitTransition.None,
    ) {
        val lastCount = remember { mutableIntStateOf(count) }
        if (count > 0) SideEffect { lastCount.intValue = count }
        SteamReviewDockContent(
            count = if (count > 0) count else lastCount.intValue,
            enabled = count > 0,
            allSelected = allSelected,
            onClear = onClear,
            onSelectAll = onSelectAll,
            onDecision = onDecision,
        )
    }
}

@Composable
private fun SteamReviewDockContent(
    count: Int,
    enabled: Boolean,
    allSelected: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onDecision: (Boolean) -> Unit,
) {
    Surface(Modifier.fillMaxWidth().padding(12.dp).testTag("steam_review_dock"),
        shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 6.dp) {
        BoxWithConstraints(Modifier.padding(8.dp)) {
            val actions: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClear, enabled = enabled) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(count.toString(), Modifier.padding(10.dp), style = MaterialTheme.typography.titleSmall)
                    }
                    IconButton(onClick = if (allSelected) onClear else onSelectAll, enabled = enabled) {
                        Icon(if (allSelected) Icons.Rounded.Deselect else Icons.Rounded.SelectAll,
                            stringResource(if (allSelected) R.string.deselect_all else R.string.select_all))
                    }
                }
            }
            if (maxWidth < 342.dp || LocalDensity.current.fontScale >= 1.25f) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    actions()
                    SteamReviewDecisions(true, onDecision, Modifier.fillMaxWidth(), enabled = enabled)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    actions()
                    SteamReviewDecisions(true, onDecision, Modifier.weight(1f), enabled = enabled)
                }
            }
        }
    }
}
