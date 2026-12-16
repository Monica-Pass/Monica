package takagi.ru.monica.ui.vaultv2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordListQuickFilterItem
import takagi.ru.monica.data.PasswordPageContentType
import takagi.ru.monica.ui.components.UnifiedCategoryFilterSelection

class VaultV2DisplayListStateTest {

    @Test
    fun `display state merges current passwords and builds visible sections together`() {
        val stalePassword = buildVaultV2PasswordItems(
            listOf(password(id = 1L, title = "Old title"))
        ).single()
        val note = item(
            key = "note:9",
            type = VaultV2ItemType.NOTE,
            title = "Reference"
        )

        val result = buildVaultV2DisplayListState(
            computedItems = listOf(stalePassword, note),
            currentPasswordEntries = listOf(password(id = 1L, title = "New title")),
            config = config(displayedTypes = PasswordPageContentType.entries.toSet())
        )

        assertEquals(listOf("password:1", "note:9"), result.allItemsRaw.map { it.key })
        assertEquals("New title", result.allItemsRaw.first().title)
        assertEquals(listOf("N", "R"), result.visibleListState.sectionedItems.map { it.first })
    }

    @Test
    fun `display state applies filters after immediate password replacement`() {
        val stalePassword = buildVaultV2PasswordItems(
            listOf(password(id = 1L, title = "Old title"))
        ).single()

        val result = buildVaultV2DisplayListState(
            computedItems = listOf(stalePassword),
            currentPasswordEntries = listOf(password(id = 1L, title = "Updated account")),
            config = config(
                displayedTypes = setOf(PasswordPageContentType.PASSWORD),
                query = "updated"
            )
        )

        assertEquals(listOf("password:1"), result.visibleListState.filteredItems.map { it.key })
        assertFalse(result.visibleListState.filteredItems.any { it.title == "Old title" })
    }

    private val firstPasskey = PasskeyEntry(
        id = 11, credentialId = "credential-a", rpId = "telegram.org", rpName = "Telegram",
        userId = "user", userName = "demo", userDisplayName = "Demo",
        publicKey = "", privateKeyAlias = "", categoryId = 1,
    )

    @Test
    fun `same account passkeys remain distinct as notes change or are cleared`() {
        val second = firstPasskey.copy(id = 12, credentialId = "credential-b")
        val folder = UnifiedCategoryFilterSelection.Custom(1)
        for (notes in listOf("", "mobile")) {
            val entries = listOf(firstPasskey.copy(notes = notes), second.copy(notes = notes))
            assertEquals(entries, visiblePasskeys(entries, folder).map { it.passkeyEntry })
        }
        val edited = listOf(firstPasskey, second.copy(notes = "mobile"))
        assertEquals(edited, visiblePasskeys(edited, folder).map { it.passkeyEntry })
        assertEquals(listOf(edited.last()), visiblePasskeys(edited, folder, "mobile").map { it.passkeyEntry })
    }

    @Test
    fun `folder filters and selection distinguish stored copies of the same credential`() {
        val otherFolder = firstPasskey.copy(id = 12, categoryId = 2, credentialId = "credential-b")
        val otherVault = firstPasskey.copy(id = 13, categoryId = null, keepassDatabaseId = 7)
        val entries = listOf(firstPasskey, otherFolder, otherVault, firstPasskey)
        val rows = visiblePasskeys(entries, UnifiedCategoryFilterSelection.All)
        assertEquals(listOf(firstPasskey, otherFolder, otherVault), rows.map { it.passkeyEntry })
        assertEquals(listOf(firstPasskey), visiblePasskeys(entries, UnifiedCategoryFilterSelection.Custom(1)).map { it.passkeyEntry })
        assertEquals(listOf(otherFolder), visiblePasskeys(entries, UnifiedCategoryFilterSelection.Custom(2)).map { it.passkeyEntry })
        val selected = expandVaultV2ProjectSelection(listOf(rows.last()), rows)
        assertEquals(listOf(otherVault), buildVaultV2BatchMovePlan(selected).aggregateSelection.passkeys)
    }

    private fun visiblePasskeys(
        entries: List<PasskeyEntry>,
        selection: UnifiedCategoryFilterSelection,
        query: String = "",
    ) = buildVaultV2DisplayListState(
        computedItems = buildVaultV2PasskeyItems(entries),
        currentPasswordEntries = emptyList(),
        config = config(setOf(PasswordPageContentType.PASSKEY), query).copy(storageSelection = selection),
    ).visibleListState.filteredItems

    private fun config(
        displayedTypes: Set<PasswordPageContentType>,
        query: String = "",
    ) = VaultV2VisibleListConfig(
        storageSelection = UnifiedCategoryFilterSelection.All,
        displayedContentTypes = displayedTypes,
        configuredQuickFilterItems = PasswordListQuickFilterItem.DEFAULT_ORDER,
        quickFilterFavorite = false,
        quickFilter2fa = false,
        quickFilterNotes = false,
        quickFilterPasskey = false,
        quickFilterBoundNote = false,
        quickFilterAttachments = false,
        activeAttachmentParentIds = emptySet(),
        quickFilterUncategorized = false,
        quickFilterLocalOnly = false,
        quickFilterManualStackOnly = false,
        quickFilterNeverStack = false,
        quickFilterUnstacked = false,
        manualStackGroupByEntryId = emptyMap(),
        noStackEntryIds = emptySet(),
        normalizedQuery = query,
        isArchiveView = false,
    )

    private fun password(id: Long, title: String) = PasswordEntry(
        id = id,
        title = title,
        website = "example.com",
        username = "user",
        password = "secret"
    )

    private fun item(
        key: String,
        type: VaultV2ItemType,
        title: String,
    ) = VaultV2Item(
        key = key,
        type = type,
        title = title,
        subtitle = "-",
        isFavorite = false,
        sortKey = title,
        searchableValues = listOf(title)
    )
}
