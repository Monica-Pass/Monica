package takagi.ru.monica.ui.vaultv2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import takagi.ru.monica.data.PasswordListQuickFilterItem
import takagi.ru.monica.ui.PasswordQuickFilterChipCallbacks
import takagi.ru.monica.ui.PasswordQuickFilterChipItem
import takagi.ru.monica.ui.PasswordQuickFilterChipState
import takagi.ru.monica.ui.screens.NativeTokenListUi
import takagi.ru.monica.ui.shouldShowQuickFilterItem

@Composable
internal fun VaultV2QuickFilterRow(
    nativeTokens: NativeTokenListUi? = null,
    configuredQuickFilterItems: List<PasswordListQuickFilterItem>,
    chipState: PasswordQuickFilterChipState,
    chipCallbacks: PasswordQuickFilterChipCallbacks,
    modifier: Modifier = Modifier,
) {
    val visibleItems = remember(configuredQuickFilterItems, chipState.aggregateVisibleTypes) {
        configuredQuickFilterItems.filter { shouldShowQuickFilterItem(it, chipState.aggregateVisibleTypes) }
    }
    LazyRow(
        modifier = modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(visibleItems, key = { it.name }) { item ->
            VaultV2QuickFilterChip(item, chipState, chipCallbacks)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VaultV2QuickFilterFlow(
    configuredQuickFilterItems: List<PasswordListQuickFilterItem>,
    chipState: PasswordQuickFilterChipState,
    chipCallbacks: PasswordQuickFilterChipCallbacks,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        configuredQuickFilterItems.forEach { item ->
            if (shouldShowQuickFilterItem(item, chipState.aggregateVisibleTypes)) {
                VaultV2QuickFilterChip(item, chipState, chipCallbacks)
            }
        }
    }
}

@Composable
private fun VaultV2QuickFilterChip(
    item: PasswordListQuickFilterItem,
    chipState: PasswordQuickFilterChipState,
    chipCallbacks: PasswordQuickFilterChipCallbacks,
) {
    PasswordQuickFilterChipItem(
        item = item,
        categoryEditMode = false,
        quickFilterFavorite = chipState.favorite,
        onQuickFilterFavoriteChange = chipCallbacks.onFavoriteChange,
        quickFilter2fa = chipState.twoFa,
        onQuickFilter2faChange = chipCallbacks.onTwoFaChange,
        quickFilterNotes = chipState.notes,
        onQuickFilterNotesChange = chipCallbacks.onNotesChange,
        quickFilterPasskey = chipState.passkey,
        onQuickFilterPasskeyChange = chipCallbacks.onPasskeyChange,
        quickFilterBoundNote = chipState.boundNote,
        onQuickFilterBoundNoteChange = chipCallbacks.onBoundNoteChange,
        quickFilterAttachments = chipState.attachments,
        onQuickFilterAttachmentsChange = chipCallbacks.onAttachmentsChange,
        quickFilterUncategorized = chipState.uncategorized,
        onQuickFilterUncategorizedChange = chipCallbacks.onUncategorizedChange,
        quickFilterLocalOnly = chipState.localOnly,
        onQuickFilterLocalOnlyChange = chipCallbacks.onLocalOnlyChange,
        quickFilterManualStackOnly = chipState.manualStackOnly,
        onQuickFilterManualStackOnlyChange = chipCallbacks.onManualStackOnlyChange,
        quickFilterNeverStack = chipState.neverStack,
        onQuickFilterNeverStackChange = chipCallbacks.onNeverStackChange,
        quickFilterUnstacked = chipState.unstacked,
        onQuickFilterUnstackedChange = chipCallbacks.onUnstackedChange,
        aggregateSelectedTypes = chipState.aggregateSelectedTypes,
        aggregateVisibleTypes = chipState.aggregateVisibleTypes,
        onToggleAggregateType = chipCallbacks.onToggleAggregateType,
    )
}
