package takagi.ru.monica.ui.vaultv2

import org.junit.Assert.assertEquals
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordListQuickFilterItem
import takagi.ru.monica.data.PasswordPageContentType
import takagi.ru.monica.ui.components.UnifiedCategoryFilterSelection

class VaultV2VisibleListStateTest {

    @Test
    fun `visible list filters content and builds stable section indexes`() {
        val alpha = item("password:1", VaultV2ItemType.PASSWORD, "Alpha", "alpha user")
        val betaNote = item("note:2", VaultV2ItemType.NOTE, "Beta", "beta note")
        val numeric = item("password:3", VaultV2ItemType.PASSWORD, "123", "numeric")

        val result = buildVaultV2VisibleListState(
            allItems = listOf(alpha, betaNote, numeric),
            config = config(displayedTypes = setOf(PasswordPageContentType.PASSWORD)),
        )

        assertEquals(listOf(alpha, numeric), result.filteredItems)
        assertEquals(listOf("A", "#"), result.sectionedItems.map { it.first })
        assertEquals(listOf(0, 1), result.sectionLayouts.map { it.itemStartIndex })
        assertEquals(listOf(1, 3), result.sectionLayouts.map { it.firstItemLazyIndex })
    }

    @Test
    fun `visible list search keeps matching items only`() {
        val alpha = item("password:1", VaultV2ItemType.PASSWORD, "Alpha", "alpha user")
        val beta = item("password:2", VaultV2ItemType.PASSWORD, "Beta", "beta account")

        val result = buildVaultV2VisibleListState(
            allItems = listOf(alpha, beta),
            config = config(
                displayedTypes = setOf(PasswordPageContentType.PASSWORD),
                query = "USER",
            ),
        )

        assertEquals(listOf(alpha), result.filteredItems)
        assertEquals(listOf("A"), result.sectionedItems.map { it.first })
    }

    @Test
    fun `custom category can include descendant category ids`() {
        val parent = passwordItem("password:1", "Parent", categoryId = 10L)
        val child = passwordItem("password:2", "Child", categoryId = 11L)
        val unrelated = passwordItem("password:3", "Other", categoryId = 20L)

        val result = buildVaultV2VisibleListState(
            allItems = listOf(parent, child, unrelated),
            config = config(
                displayedTypes = setOf(PasswordPageContentType.PASSWORD),
                storageSelection = UnifiedCategoryFilterSelection.Custom(10L),
                localCategoryIdsInScope = setOf(10L, 11L)
            )
        )

        assertEquals(listOf(child, parent), result.filteredItems)
    }

    @Test fun tagsIntersectWithEachOtherAndFolderAndQuickFilters() {
        val match = passwordItem("password:1", "Alpha", 10).copy(isFavorite = true)
        val partial = passwordItem("password:2", "Beta", 10).copy(isFavorite = true)
        val otherFolder = passwordItem("password:3", "Gamma", 20).copy(isFavorite = true)
        val otherFavorite = passwordItem("password:4", "Delta", 10)
        val both = listOf("alpha", "work")
        val options = config(setOf(PasswordPageContentType.PASSWORD),
            storageSelection = UnifiedCategoryFilterSelection.Custom(10), localCategoryIdsInScope = setOf(10L))
            .copy(passwordTags = mapOf(1L to both, 2L to listOf("work"), 3L to both, 4L to both),
                selectedTags = both.toSet(), quickFilterFavorite = true)
        val items = listOf(match, partial, otherFolder, otherFavorite)
        assertEquals(listOf(match), buildVaultV2VisibleListState(items, options).filteredItems)
        assertEquals(listOf(match, partial), buildVaultV2VisibleListState(items, options.copy(selectedTags = emptySet())).filteredItems)
    }

    @Test fun nativeTagsFilterKeePassRecordsOnly() {
        val local = passwordItem("password:1", "Local", 10)
        val native = local.copy(key = "native", passwordEntry = local.passwordEntry!!.copy(keepassDatabaseId = 20))
        val options = config(setOf(PasswordPageContentType.PASSWORD)).copy(
            keepassTags = mapOf(1L to listOf("work")), selectedTags = setOf("work"))
        assertEquals(listOf(native), buildVaultV2VisibleListState(listOf(local, native), options).filteredItems)
    }

    @Test fun cachedCandidatesKeepAllSourcesAndApplyLateRemarksPerQuery() {
        val local = passwordItem("password:1", "Alpha", 10)
        val base = requireNotNull(local.passwordEntry)
        val rows = listOf(local,
            local.copy(key = "kdbx", passwordEntry = base.copy(id = -2, keepassDatabaseId = 8)),
            local.copy(key = "mdbx", passwordEntry = base.copy(id = 3, mdbxDatabaseId = 8)),
            local.copy(key = "bitwarden", passwordEntry = base.copy(id = 4, bitwardenVaultId = 8)))
        val filter = config(setOf(PasswordPageContentType.PASSWORD))
        val prepared = prepareVaultV2Candidates(rows, filter)
        assertEquals(4, prepared.size)
        val query = filter.copy(normalizedQuery = "PRIVATE REMARK")
        assertEquals(emptyList<VaultV2Item>(), searchVaultV2Candidates(prepared, query).filteredItems)
        val loaded = query.copy(accountRemarks = mapOf(3L to "private remark"))
        assertEquals(listOf(rows[2]), searchVaultV2Candidates(prepared, loaded).filteredItems)
        assertEquals(4, searchVaultV2Candidates(prepared, filter).filteredItems.size)
    }

    private fun config(
        displayedTypes: Set<PasswordPageContentType>,
        query: String = "",
        storageSelection: UnifiedCategoryFilterSelection = UnifiedCategoryFilterSelection.All,
        localCategoryIdsInScope: Set<Long> = emptySet(),
    ) = VaultV2VisibleListConfig(
        storageSelection = storageSelection,
        localCategoryIdsInScope = localCategoryIdsInScope,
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

    private fun passwordItem(key: String, title: String, categoryId: Long) = VaultV2Item(
        key = key,
        type = VaultV2ItemType.PASSWORD,
        title = title,
        subtitle = "-",
        isFavorite = false,
        sortKey = title,
        searchableValues = listOf(title),
        passwordEntry = PasswordEntry(
            id = key.substringAfter(':').toLong(),
            title = title,
            website = "",
            username = "",
            password = "",
            categoryId = categoryId
        )
    )

    private fun item(
        key: String,
        type: VaultV2ItemType,
        title: String,
        searchText: String,
    ) = VaultV2Item(
        key = key,
        type = type,
        title = title,
        subtitle = "-",
        isFavorite = false,
        sortKey = title,
        searchableValues = listOf(searchText),
    )
}
