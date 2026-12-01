package takagi.ru.monica.ui.cardwallet

/** Collapse only hides member rows; headers retain the entire visible selection group. */
internal fun prepareWalletSelectionEntries(
    entries: List<WalletStackListEntry>,
    cards: List<WalletListItem>,
    collapsedStackIds: Set<String>
): List<WalletStackListEntry> = orderWalletIndependentEntries(entries, cards).mapNotNull { entry ->
    when (entry) {
        is WalletStackListEntry.SelectionHeader -> entry.copy(collapsed = entry.stack?.id in collapsedStackIds)
        is WalletStackListEntry.Single -> entry.takeUnless { it.selectionStackId in collapsedStackIds }
        is WalletStackListEntry.Stack -> entry
    }
}

/** Move whole visible groups and independent cards in the same persisted card order.
 * A group is anchored at its first visible member, even when its other members are
 * interleaved in storage. Never insert after its last member: that could jump past
 * unrelated groups. Hidden filter slots are retained by mergeVisibleWalletOrder.
 */
internal fun reorderWalletSelectionCards(
    cards: List<WalletListItem>,
    from: WalletStackListEntry?,
    to: WalletStackListEntry?
): List<WalletListItem> {
    fun ids(entry: WalletStackListEntry?): Set<Long> = when (entry) {
        is WalletStackListEntry.Single -> if (entry.selectionStackId == null) setOf(entry.card.id) else emptySet()
        is WalletStackListEntry.SelectionHeader -> if (entry.stack != null) entry.cards.mapTo(hashSetOf()) { it.id } else emptySet()
        else -> emptySet()
    }
    val movingIds = ids(from)
    val targetIds = ids(to)
    val currentIds = cards.mapTo(hashSetOf()) { it.id }
    if (movingIds.isEmpty() || targetIds.isEmpty() || movingIds.any { it in targetIds } ||
        !currentIds.containsAll(movingIds) || !currentIds.containsAll(targetIds)
    ) return cards
    val fromIndex = cards.indexOfFirst { it.id in movingIds }
    val toIndex = cards.indexOfFirst { it.id in targetIds }
    val moving = cards.filter { it.id in movingIds }
    val remaining = cards.filterNot { it.id in movingIds }.toMutableList()
    val targetIndex = remaining.indexOfFirst { it.id in targetIds }
    if (fromIndex < toIndex) {
        val target = remaining.filter { it.id in targetIds }
        val result = remaining.filterNot { it.id in targetIds }.toMutableList()
        result.addAll(targetIndex, target + moving)
        return result
    }
    remaining.addAll(targetIndex, moving)
    return remaining
}
