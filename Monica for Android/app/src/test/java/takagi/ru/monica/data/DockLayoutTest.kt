package takagi.ru.monica.data

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.DockEntry.*

class DockLayoutTest {
    @Test fun refreshIsOptionalAndOnlyRestoredOnSteam() {
        val layout = DockLayout().add(STEAM)
        assertEquals(listOf(null, null), layout.slots(STEAM))
        val edited = layout.assign(STEAM, 0, SEARCH).assign(STEAM, 1, STEAM_REFRESH)
        val encoded = edited.encodeSlots() + ";NOTES:STEAM_REFRESH,"
        val restored = DockLayout.restore(edited.dock.map { it.tab }, encoded, false)
        assertEquals(listOf(SEARCH, STEAM_REFRESH), restored.slots(STEAM))
        assertNull(restored.slots(NOTES).first())
        assertEquals(listOf(STEAM), DockEntry.pages.filter { it.acceptsAction(STEAM_REFRESH) })
        assertFalse(STEAM_REFRESH in restored.unused)
    }

    @Test fun oldAuthenticatorKeepsItsPasskeyButtonWhileNewLayoutsStartWithFourPages() {
        val layout = DockLayout()
        assertEquals(listOf(PASSWORDS, AUTHENTICATOR, CARD_WALLET, NOTES), layout.dock)
        assertTrue(PASSKEY in layout.unused)
        val old = DockLayout.restore(layout.dock.map { it.tab }, null, true)
        assertEquals(listOf(null, PASSKEY), old.slots(AUTHENTICATOR))
        assertTrue(old.autoHide)
        assertEquals(listOf(TOP, RECENT), old.slots(PASSWORDS))
    }

    @Test fun assigningTheOtherSlotSwapsAndMovingBetweenPagesReleasesTheOldSlot() {
        val swapped = DockLayout().assign(PASSWORDS, 1, TOP)
        assertEquals(listOf(RECENT, TOP), swapped.slots(PASSWORDS))
        val moved = swapped.assign(AUTHENTICATOR, 1, PASSKEY).assign(NOTES, 0, PASSKEY)
        assertEquals(NOTES, moved.owner(PASSKEY))
        assertNull(moved.slots(AUTHENTICATOR)[1])
        assertEquals(moved, moved.add(PASSKEY))
    }

    @Test fun pausedSlotsSurviveRestartAndRestoreOnlyFreePages() {
        val layout = DockLayout().assign(NOTES, 0, STEAM).assign(NOTES, 1, PASSKEY)
            .assign(PASSWORDS, 0, NOTES)
        assertTrue(layout.slots(NOTES).all { it == null })
        assertTrue(STEAM in layout.unused)
        val restored = DockLayout.restore(layout.dock.map { it.tab }, layout.encodeSlots(), false)
        val promoted = restored.add(STEAM).assign(PASSWORDS, 0, null).add(NOTES)
        assertEquals(listOf(null, PASSKEY), promoted.slots(NOTES))
        assertNull(promoted.owner(STEAM))
    }

    @Test fun actionsAreRestrictedAndLastPageCannotBeRemoved() {
        val only = DockLayout(listOf(NOTES))
        assertEquals(only, only.hide(NOTES))
        for (item in listOf(NOTES, VAULT_V2, TOP, RECENT)) {
            assertThrows(IllegalArgumentException::class.java) { only.assign(NOTES, 0, item) }
        }
        assertEquals(listOf(TOP, RECENT), only.add(VAULT_V2).slots(VAULT_V2))
    }

    @Test fun invalidBackupCannotCreateCyclesOrDuplicates() {
        val layout = DockLayout.restore(listOf(NOTES.tab, PASSWORDS.tab, STEAM.tab),
            "NOTES:TOP,PASSKEY;PASSWORDS:PASSKEY,STEAM;STEAM:VAULT_V2,UNKNOWN", false)
        assertEquals(listOf(null, PASSKEY), layout.slots(NOTES))
        assertTrue(layout.slots(PASSWORDS).all { it == null })
        assertTrue(layout.slots(STEAM).all { it == null })
        assertEquals(listOf(PASSWORDS), DockLayout.restore(emptyList(), "", true).dock)
    }

    @Test fun searchIsSharedAcrossSearchablePagesAndSwapsWithinOnePage() {
        var layout = DockLayout(DockEntry.pages)
        for (page in DockEntry.pages - GENERATOR) layout = layout.assign(page, 1, SEARCH)
        layout = layout.assign(PASSWORDS, 0, SEARCH)
        assertEquals(listOf(SEARCH, TOP), layout.slots(PASSWORDS))
        assertThrows(IllegalArgumentException::class.java) { layout.assign(GENERATOR, 0, SEARCH) }
        val restored = DockLayout.restore(layout.dock.map { it.tab }, layout.encodeSlots() + ";GENERATOR:SEARCH,", false)
        assertNull(restored.slots(GENERATOR)[0])
        for (page in DockEntry.pages - GENERATOR) assertEquals(layout.slots(page), restored.slots(page))
    }
}
