package takagi.ru.monica.ui.cardwallet

/** Collapse only hides member rows; headers retain the entire visible selection group. */
internal fun prepareWalletSelectionEntries(
    entries: List<WalletStackListEntry>,
    cards: List<WalletListItem>,
    expandedStackIds: Set<String>,
    transitioning: Set<String> = emptySet(),
    transitionRowLimit: Int = Int.MAX_VALUE
): List<WalletStackListEntry> {
    val counts = mutableMapOf<String, Int>()
    return orderWalletIndependentEntries(entries, cards).mapNotNull { entry ->
        when (entry) {
            is WalletStackListEntry.SelectionHeader -> entry.copy(collapsed = entry.stack != null && entry.stack.id !in expandedStackIds)
            is WalletStackListEntry.Single -> {
                val id = entry.selectionStackId
                when {
                    id == null -> entry
                    // Near zero height a lazy list would otherwise compose the entire stack in one frame.
                    id in transitioning -> {
                        val n = counts.getOrDefault(id, 0)
                        counts[id] = n + 1
                        entry.takeIf { n < transitionRowLimit }
                    }
                    id in expandedStackIds -> entry
                    else -> null
                }
            }
            is WalletStackListEntry.Stack -> entry
        }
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
