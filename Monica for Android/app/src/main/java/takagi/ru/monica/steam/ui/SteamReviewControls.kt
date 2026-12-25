@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.steam.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.steam.network.SteamConfirmation
import takagi.ru.monica.ui.components.ApprovalShapedBadge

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
internal fun SteamReviewBadge(confirmation: SteamConfirmation, selected: Boolean = false) {
    val (container, content) = confirmation.tone()
    val (shape, icon) = when {
        selected -> MaterialShapes.Cookie9Sided to Icons.Rounded.Check
        confirmation.type == "2" -> MaterialShapes.Clover4Leaf to Icons.Rounded.SwapHoriz
        confirmation.type == "3" -> MaterialShapes.Cookie6Sided to Icons.Rounded.Storefront
        else -> MaterialShapes.Cookie9Sided to Icons.Rounded.VerifiedUser
    }
    ApprovalShapedBadge(icon, shape,
        if (selected) MaterialTheme.colorScheme.primary else container,
        if (selected) MaterialTheme.colorScheme.onPrimary else content,
        size = 46.dp, iconSize = 22.dp)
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
internal fun SteamReviewDecisions(allowApproval: Boolean, onDecision: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (approve in listOf(false, true)) {
            val label = stringResource(if (approve) R.string.steam_approve else R.string.steam_reject)
            Button(
                modifier = Modifier.weight(1f).testTag(if (approve) "steam_review_approve" else "steam_review_reject"),
                onClick = { onDecision(approve) },
                enabled = !approve || allowApproval,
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
    Surface(modifier.fillMaxWidth().padding(12.dp).testTag("steam_review_dock"),
        shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 6.dp) {
        BoxWithConstraints(Modifier.padding(8.dp)) {
            val actions: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(count.toString(), Modifier.padding(10.dp), style = MaterialTheme.typography.titleSmall)
                    }
                    IconButton(onClick = if (allSelected) onClear else onSelectAll) {
                        Icon(if (allSelected) Icons.Rounded.Deselect else Icons.Rounded.SelectAll,
                            stringResource(if (allSelected) R.string.deselect_all else R.string.select_all))
                    }
                }
            }
            if (maxWidth < 342.dp || LocalDensity.current.fontScale >= 1.25f) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    actions()
                    SteamReviewDecisions(true, onDecision, Modifier.fillMaxWidth())
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    actions()
                    SteamReviewDecisions(true, onDecision, Modifier.weight(1f))
                }
            }
        }
    }
}
