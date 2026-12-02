package takagi.ru.monica.ui.cardwallet

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

private data class WalletSelectionScrollAnchor(val key: String, val cardId: Long, val offset: Int)

/** Keep the pressed row, or its regrouped search-result cover, at its previous offset. */
@Composable
internal fun rememberWalletSelectionScrollAnchor(
    listState: LazyListState,
    displayItems: List<WalletStackListEntry>,
    selectionMode: Boolean,
    projectionReady: Boolean
): (String, Long) -> Unit {
    var pendingAnchor by remember { mutableStateOf<WalletSelectionScrollAnchor?>(null) }
    val anchor = pendingAnchor

    SideEffect {
        if (!selectionMode) {
            pendingAnchor = null
        } else if (anchor != null && projectionReady) {
            val index = displayItems.indexOfFirst { it.key == anchor.key }.takeIf { it >= 0 }
                ?: displayItems.indexOfFirst { entry ->
                    entry is WalletStackListEntry.SelectionHeader && entry.cards.any { it.id == anchor.cardId }
                }
            if (index >= 0) listState.requestScrollToItem(index, -anchor.offset)
            pendingAnchor = null
        }
    }

    return remember(listState) {
        { sourceKey: String, cardId: Long ->
            val layoutInfo = listState.layoutInfo
            pendingAnchor = layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == sourceKey }
                // A shorter selected row must not disappear above a partly clipped stack.
                ?.let { WalletSelectionScrollAnchor(sourceKey, cardId, maxOf(it.offset, layoutInfo.viewportStartOffset)) }
        }
    }
}
