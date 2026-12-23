@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.steamdesign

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
import design.monica.details.R
import takagi.ru.monica.ui.components.ExpressiveTopBar
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.password.TopActionsMenuDivider
import takagi.ru.monica.ui.password.TopActionsMenuItem
import takagi.ru.monica.ui.password.TopActionsMenuPopup
import takagi.ru.monica.ui.password.TopMenuQuickAction

@Composable
internal fun SteamPreviewTopBar(
    page: SteamPage,
    onPageChange: (SteamPage) -> Unit,
    pendingCount: Int,
    account: Int,
    onAccountChange: (Int) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    onSearchingChange: (Boolean) -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val canOperate = account != 2
    val motionEnabled = LocalExpansionAnimationsEnabled.current
    val cs = MaterialTheme.colorScheme
    val title = stringResource(page.title)
    ExpressiveTopBar(
        title = "",
        searchQuery = query,
        onSearchQueryChange = onQueryChange,
        isSearchExpanded = canOperate && searching,
        onSearchExpandedChange = { onSearchingChange(canOperate && it) },
        searchHint = stringResource(page.searchHint),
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
            SteamAccountMenu(account, onAccountChange)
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
    page: SteamPage,
    onPageChange: (SteamPage) -> Unit,
    pendingCount: Int,
    refreshing: Boolean,
    onRefresh: (() -> Unit)?,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = stringResource(R.string.rail_more_options)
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
                    onClick = onRefresh,
                    enabled = !refreshing,
                    testTag = "steam_top_refresh",
                ),
            ),
        ) {
            if (onRefresh != null) TopActionsMenuDivider()
            SteamPage.entries.forEach { section ->
                val isCurrent = section == page
                TopActionsMenuItem(
                    text = { Text(stringResource(section.title)) },
                    leadingIcon = { Icon(section.icon, contentDescription = null) },
                    trailingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (section == SteamPage.Confirmations && pendingCount > 0) {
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
private fun SteamAccountMenu(account: Int, onAccountChange: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val currentName = steamPreviewAccounts[account]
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
            steamPreviewAccounts.forEachIndexed { index, name ->
                val isCurrent = index == account
                TopActionsMenuItem(
                    text = { Text(name) },
                    leadingIcon = { SteamAccountMonogram(name, selected = isCurrent, size = 24.dp) },
                    trailingIcon = {
                        if (isCurrent) Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primary)
                    },
                    onClick = {
                        expanded = false
                        onAccountChange(index)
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
                text = name.take(1).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
