@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.steam.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import takagi.ru.monica.R
import takagi.ru.monica.steam.data.SteamAccount
import takagi.ru.monica.ui.components.ExpressiveTopBar
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.password.TopActionsMenuDivider
import takagi.ru.monica.ui.password.TopActionsMenuItem
import takagi.ru.monica.ui.password.TopActionsMenuPopup
import takagi.ru.monica.ui.password.TopMenuQuickAction

@Composable
internal fun SteamCommunityTopBar(
    page: SteamSection,
    onPageChange: (SteamSection) -> Unit,
    pendingCount: Int,
    account: SteamAccount,
    accounts: List<SteamAccount>,
    onAccountChange: (Long) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    onSearchingChange: (Boolean) -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val canOperate = if (page == SteamSection.CONFIRMATIONS) account.canUseConfirmations
        else account.hasSteamCommunitySession
    val motionEnabled = LocalExpansionAnimationsEnabled.current
    val cs = MaterialTheme.colorScheme
    val title = stringResource(page.labelRes)
    ExpressiveTopBar(
        title = "",
        searchQuery = query,
        onSearchQueryChange = onQueryChange,
        isSearchExpanded = canOperate && searching,
        onSearchExpandedChange = { onSearchingChange(canOperate && it) },
        searchHint = stringResource(page.searchHintRes),
        modifier = Modifier.testTag("steam_top_bar"),
        // Fit long localized section names in the space beside the action pill.
        navigationIcon = {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineLarge.copy(lineHeight = 1.2.em),
                fontWeight = FontWeight.Bold,
                color = cs.onBackground,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 12.sp,
                    maxFontSize = MaterialTheme.typography.headlineLarge.fontSize,
                ),
                maxLines = if (' ' in title) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        collapsedTitleEndPadding = if (canOperate) 160.dp else 112.dp,
        searchTransitionMillis = if (motionEnabled) 260 else 0,
        actions = {
            SteamAccountMenu(account, accounts, onAccountChange)
            if (canOperate) {
                IconButton(
                    onClick = { onSearchingChange(true) },
                    modifier = Modifier.testTag("steam_top_search"),
                ) {
                    Icon(Icons.Rounded.Search, stringResource(R.string.search), tint = cs.onSurfaceVariant)
                }
            }
            SteamSectionMenu(page, onPageChange, pendingCount, refreshing, if (canOperate) onRefresh else null)
        },
    )
}

@Composable
private fun SteamSectionMenu(
    page: SteamSection,
    onPageChange: (SteamSection) -> Unit,
    pendingCount: Int,
    refreshing: Boolean,
    onRefresh: (() -> Unit)?,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = if (pendingCount > 0) stringResource(R.string.steam_more_options_with_confirmations, pendingCount)
        else stringResource(R.string.more_options)
    val colors = MaterialTheme.colorScheme
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("steam_top_more").semantics { contentDescription = label },
        ) {
            BadgedBox(badge = { if (pendingCount > 0 && !refreshing) Badge() }) {
                if (refreshing && LocalExpansionAnimationsEnabled.current) {
                    LoadingIndicator(Modifier.size(24.dp))
                } else {
                    Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = colors.onSurfaceVariant)
                }
            }
        }
        TopActionsMenuPopup(
            expanded = expanded,
            onDismiss = { expanded = false },
            modifier = Modifier.testTag("steam_section_menu"),
            quickActions = if (onRefresh == null) emptyList() else listOf(
                TopMenuQuickAction(
                    label = stringResource(R.string.refresh),
                    icon = Icons.Rounded.Refresh,
                    onClick = { expanded = false; onRefresh() },
                    enabled = !refreshing,
                    testTag = "steam_top_refresh",
                ),
            ),
        ) {
            if (onRefresh != null) TopActionsMenuDivider()
            SteamSection.entries.filterNot { it == SteamSection.CODE }.forEach { section ->
                val isCurrent = section == page
                TopActionsMenuItem(
                    text = { Text(stringResource(section.labelRes)) },
                    leadingIcon = { Icon(section.icon, contentDescription = null) },
                    trailingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (section == SteamSection.CONFIRMATIONS && pendingCount > 0) {
                                Badge { Text(pendingCount.toString()) }
                            }
                            if (isCurrent) Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primary)
                        }
                    },
                    onClick = {
                        expanded = false
                        onPageChange(section)
                    },
                    modifier = Modifier.testTag("steam_section_${section.name}").semantics { selected = isCurrent },
                )
            }
        }
    }
}

@Composable
private fun SteamAccountMenu(account: SteamAccount, accounts: List<SteamAccount>, onAccountChange: (Long) -> Unit) {
    var expanded by remember(account.id) { mutableStateOf(false) }
    val currentName = account.menuName()
    val accountLabel = stringResource(R.string.steam_switch_account)
    val colors = MaterialTheme.colorScheme
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("steam_top_account").semantics {
                contentDescription = accountLabel
                stateDescription = currentName
            },
        ) {
            SteamAccountMonogram(currentName, selected = true, size = 32.dp)
        }
        TopActionsMenuPopup(
            expanded = expanded,
            onDismiss = { expanded = false },
            modifier = Modifier.testTag("steam_top_account_menu"),
        ) {
            accounts.forEachIndexed { index, candidate ->
                val isCurrent = candidate.id == account.id
                val name = candidate.menuName()
                TopActionsMenuItem(
                    text = {
                        androidx.compose.foundation.layout.Column {
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val identifier = candidate.accountName.takeUnless { it == name || it.isBlank() }
                                ?: candidate.visibleSteamId
                            if (identifier.isNotBlank() && identifier != name) {
                                Text(identifier, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    },
                    leadingIcon = { SteamAccountMonogram(name, selected = isCurrent, size = 24.dp) },
                    trailingIcon = {
                        if (isCurrent) Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primary)
                    },
                    onClick = {
                        expanded = false
                        if (!isCurrent) onAccountChange(candidate.id)
                    },
                    modifier = Modifier.testTag("steam_top_account_item_$index").semantics { selected = isCurrent },
                )
            }
        }
    }
}

@Composable
private fun SteamAccountMonogram(name: String, selected: Boolean, size: Dp) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialShapes.Cookie9Sided.toShape(),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHighest,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        modifier = Modifier.size(size).clearAndSetSemantics {},
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = name.substring(0, name.offsetByCodePoints(0, 1)).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun SteamAccount.menuName() = displayName.ifBlank { accountName }.ifBlank { visibleSteamId }.ifBlank { "Steam" }
