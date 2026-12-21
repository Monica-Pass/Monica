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

    @Test
    fun nativeTagSearchUsesTheCurrentVaultAfterPasswordRowsAreRebuilt() {
        val rows = listOf(password(1L, "First").copy(keepassDatabaseId = 7),
            password(2L, "Second").copy(keepassDatabaseId = 8))
        val filter = config(setOf(PasswordPageContentType.PASSWORD), "office").copy(
            storageSelection = UnifiedCategoryFilterSelection.KeePassDatabaseFilter(7),
            keepassTags = mapOf(1L to listOf("Office"), 2L to listOf("Office")),
        )
        val matches = buildVaultV2DisplayListState(emptyList(), rows, filter)
        assertEquals(listOf(1L), matches.visibleListState.filteredItems.map { it.passwordEntry?.id })
        val cleared = buildVaultV2DisplayListState(emptyList(), rows, filter.copy(keepassTags = emptyMap()))
        assertEquals(emptyList<VaultV2Item>(), cleared.visibleListState.filteredItems)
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

    private val uuid = "ddc84e7c-8395-44d2-b154-e31518aace98"
    private val login = password(9, "Same title").copy(keepassDatabaseId = 7, keepassEntryUuid = uuid)
    private val nativeKey = firstPasskey.copy(keepassDatabaseId = 7, categoryId = null)
    private val code = item("totp:1", VaultV2ItemType.AUTHENTICATOR, "Issuer").copy(
        totpItem = takagi.ru.monica.data.SecureItem(
            id = 1, itemType = takagi.ru.monica.data.ItemType.TOTP, title = "Issuer",
            itemData = "private payload", keepassDatabaseId = 7, keepassEntryUuid = uuid.uppercase(),
        ),
        searchableValues = listOf("Issuer", "private payload"),
    )

    @Test
    fun `same KDBX entry stays searchable under all its types but is selected once`() {
        val parts = buildVaultV2PasskeyItems(listOf(nativeKey)) { uuid } + code
        val rows = mergeVaultV2ImmediatePasswordItems(parts, buildVaultV2PasswordItems(listOf(login)))
        assertEquals(login, rows.single().passwordEntry)
        assertEquals(1, buildVaultV2BatchMovePlan(rows).totalCount)
        assertFalse("private payload" in rows.single().searchableValues)
        val filter = config(setOf(PasswordPageContentType.PASSKEY), "telegram.org")
            .copy(quickFilterPasskey = true, quickFilter2fa = true, overviewItemType = VaultV2ItemType.PASSKEY)
        assertEquals(rows, buildVaultV2VisibleListState(rows, filter).filteredItems)
        val otp = filter.copy(displayedContentTypes = setOf(PasswordPageContentType.AUTHENTICATOR),
            overviewItemType = VaultV2ItemType.AUTHENTICATOR, normalizedQuery = "issuer")
        assertEquals(rows, buildVaultV2VisibleListState(rows, otp).filteredItems)
        val refreshed = mergeVaultV2ImmediatePasswordItems(rows, buildVaultV2PasswordItems(listOf(login.copy(title = "New"))))
        assertEquals("New", refreshed.single().title)
        assertEquals(2, refreshed.single().keepassParts.size)
        val noLogin = mergeVaultV2ImmediatePasswordItems(refreshed, emptyList())
        assertEquals(code.totpItem, noLogin.single().totpItem)
        assertEquals(nativeKey, noLogin.single().keepassParts.single { it.passkeyEntry != null }.passkeyEntry)
        assertEquals(rows, mergeVaultV2ImmediatePasswordItems(noLogin, buildVaultV2PasswordItems(listOf(login))))
    }

    @Test
    fun `same names across entries and files and missing or ambiguous identities stay separate`() {
        val passwordRows = buildVaultV2PasswordItems(listOf(login))
        val other = login.copy(id = 10, keepassEntryUuid = "f360eaf2-4b82-4c9f-bc87-efcdf9d9febb")
        val key = buildVaultV2PasskeyItems(listOf(nativeKey)) { uuid }
        assertEquals(2, combineKeePassVaultRows(passwordRows + buildVaultV2PasswordItems(listOf(other)) + key + code).size)
        assertEquals(2, combineKeePassVaultRows(buildVaultV2PasswordItems(listOf(login.copy(keepassDatabaseId = 8))) + code).size)
        assertEquals(2, combineKeePassVaultRows(passwordRows + buildVaultV2PasskeyItems(listOf(nativeKey))).size)
        assertEquals(2, combineKeePassVaultRows(passwordRows + key.single().copy(passkeyEntryUuid = "bad")).size)
        assertEquals(3, combineKeePassVaultRows(passwordRows + buildVaultV2PasswordItems(listOf(login.copy(id = 12))) + code).size)
        assertEquals(1, mergeVaultV2ImmediatePasswordItems(key, emptyList()).size)
        assertEquals(1, mergeVaultV2ImmediatePasswordItems(listOf(code), emptyList()).size)
    }

    @Test
    fun `overview finds the merged site once and excludes secrets and locked sources`() {
        val key = buildVaultV2PasskeyItems(listOf(nativeKey)) { uuid }
        val rows = prepareVaultV2Rows(buildVaultV2PasswordItems(listOf(login)) + code + key)
        val source = VaultOverviewSource("keepass:7", "Test", "KeePass")
        prepareOverviewPicker(rows, listOf(source), null, openNative = { null }).use { picker ->
            assertEquals(rows, picker.filter("telegram.org", "all").map { it.item })
            assertEquals(rows, picker.filter("demo", source.key).map { it.item })
            assertEquals(0, picker.filter("private payload", "all").size)
            assertFalse(picker.rows.single().searchText.contains(nativeKey.credentialId))
        }
        prepareOverviewPicker(rows, listOf(source.copy(locked = true)), null, openNative = { null }).use { picker ->
            assertEquals(0, picker.rows.size)
        }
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
