package takagi.ru.monica.ui.cardwallet

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.WalletStack

class WalletSelectionStackOrderTest {
    private fun cards(vararg ids: Long) = ids.map { id -> WalletListItem(
        id, WalletListItemType.BANK_CARD,
        SecureItem(id = id, itemType = ItemType.BANK_CARD, title = "Fixture $id", itemData = "{}")
    ) }
    private val stacks = listOf(WalletStack("a", listOf(1, 2), 2), WalletStack("b", listOf(3, 4), 4))
    private fun rows(cards: List<WalletListItem>, expanded: Set<String> = emptySet()) =
        prepareWalletSelectionEntries(projectWalletStacks(cards, stacks, selectionMode = true), cards, expanded)

    @Test fun longDisclosureKeepsOnlyViewportRowsUntilSettledWithoutDroppingMembers() {
        val ids = (1L..1000L).toList()
        val cards = cards(*ids.toLongArray())
        val stack = WalletStack("long", ids.dropLast(1), 1)
        val projection = projectWalletStacks(cards, listOf(stack), selectionMode = true)
        for (open in listOf(emptySet(), setOf("long"))) {
            val moving = prepareWalletSelectionEntries(projection, cards, open, setOf("long"), 12)
            assertEquals(ids.take(12) + ids.last(), moving.filterIsInstance<WalletStackListEntry.Single>().map { it.card.id })
            assertEquals(stack.memberIds, (moving.first() as WalletStackListEntry.SelectionHeader).cards.map { it.id })
        }
        val settled = prepareWalletSelectionEntries(projection, cards, setOf("long"))
        assertEquals(ids, settled.filterIsInstance<WalletStackListEntry.Single>().map { it.card.id })
    }

    @Test fun collapseRetainsMembersCoverAndPartialSelectionWhileHidingOnlyTheRows() {
        val cards = cards(1, 2, 3, 4, 5)
        val before = projectWalletStacks(cards, stacks, selectionMode = true)
        val after = prepareWalletSelectionEntries(before, cards, setOf("b"))
        assertEquals(listOf("stack:a", "stack:b", "card:3", "card:4", "card:5"), after.map { it.key })
        val header = after.first() as WalletStackListEntry.SelectionHeader
        assertEquals(listOf(1L, 2L), header.cards.map { it.id })
        assertEquals(2L, header.cover!!.id)
        assertEquals(setOf(1L, 2L, 5L), toggleWalletSelectionGroup(setOf(1L, 5L), header))
        assertEquals(before, prepareWalletSelectionEntries(before, cards, setOf("a", "b")))
    }

    @Test fun closedStacksMoveInBothDirectionsAndUpdateBeforeTheAsyncProjection() {
        val cards = cards(1, 2, 3, 4, 5)
        val before = rows(cards)
        val moved = reorderWalletSelectionCards(cards, before[0], before[1])
        assertEquals(listOf(3L, 4L, 1L, 2L, 5L), moved.map { it.id })
        val immediate = prepareWalletSelectionEntries(before, moved, emptySet())
        assertEquals(listOf("stack:b", "stack:a", "card:5"), immediate.map { it.key })
        assertEquals(immediate, rows(moved))
        assertEquals(cards, reorderWalletSelectionCards(moved, immediate[1], immediate[0]))
        assertEquals(listOf(1L, 2L), stacks[0].memberIds)
        assertEquals(2L, stacks[0].coverId)
    }

    @Test fun filteredDragPreservesHiddenSlotsAndPersistedMembership() {
        val visible = cards(2, 4, 5)
        val entries = rows(visible)
        val moved = reorderWalletSelectionCards(visible, entries[0], entries[1])
        assertEquals(listOf(4L, 2L, 5L), moved.map { it.id })
        assertEquals(listOf(1L, 4L, 3L, 2L, 5L, 6L),
            mergeVisibleWalletOrder(listOf(1L, 2L, 3L, 4L, 5L, 6L), moved.map { it.id }))
        assertEquals(listOf(3L, 4L), stacks[1].memberIds)
    }

    @Test fun singleCardsAndExpandedOrCollapsedStacksMoveAcrossOneAnother() {
        val cards = cards(1, 2, 5, 3, 4, 6)
        val entries = rows(cards, setOf("b"))
        val first = entries.first { it.key == "stack:a" }
        val second = entries.first { it.key == "stack:b" }
        val single = entries.first { it.key == "card:5" }
        assertEquals(listOf("stack:a", "card:5", "stack:b", "card:3", "card:4", "card:6"), entries.map { it.key })
        assertEquals(listOf(5L, 1L, 2L, 3L, 4L, 6L), reorderWalletSelectionCards(cards, first, single).map { it.id })
        assertEquals(listOf(5L, 1L, 2L, 3L, 4L, 6L), reorderWalletSelectionCards(cards, single, first).map { it.id })
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), reorderWalletSelectionCards(cards, single, second).map { it.id })
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), reorderWalletSelectionCards(cards, second, single).map { it.id })
        assertSame(cards, reorderWalletSelectionCards(cards, entries.first { it.key == "card:3" }, single))
    }

    @Test fun interleavedStoredMembersDoNotMakeDraggingJumpPastUnrelatedCards() {
        val cards = cards(5, 1, 6, 3, 2, 4)
        val entries = rows(cards)
        val moved = reorderWalletSelectionCards(cards, entries[0], entries[1])
        assertEquals(listOf("stack:a", "card:5", "card:6", "stack:b"), rows(moved).map { it.key })
        assertEquals(listOf(1L, 2L, 5L, 6L, 3L, 4L), moved.map { it.id })
        assertEquals(cards.map { it.id }.toSet(), moved.map { it.id }.toSet())
    }

    @Test fun staleOrOverlappingGroupsCannotPartiallyMove() {
        val cards = cards(1, 2, 3, 4, 5)
        val entries = rows(cards)
        val stale = (entries[0] as WalletStackListEntry.SelectionHeader).copy(cards = cards(1, 7))
        assertSame(cards, reorderWalletSelectionCards(cards, stale, entries.last()))
        assertSame(cards, reorderWalletSelectionCards(cards, entries[0], entries[0]))
        assertSame(cards, reorderWalletSelectionCards(cards, null, entries[1]))
    }
}
