package takagi.ru.monica.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.ui.components.UnifiedMoveAction
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.viewmodel.CategoryFilter

@RunWith(AndroidJUnit4::class)
class PasswordFilterPanelTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val selectedTypes = mutableStateOf(emptySet<PasswordPageContentType>())
    private val favorite = mutableStateOf(false)
    private val open = mutableStateOf(true)
    private val filter = mutableStateOf<CategoryFilter>(CategoryFilter.All)
    private val hideFolderData = mutableStateOf(false)
    private val scale = mutableStateOf(1f)
    private val dark = mutableStateOf(false)
    private val fontScale = mutableStateOf(1f)
    private val order = mutableStateOf(listOf(PasswordListQuickFilterItem.FAVORITE,
        PasswordListQuickFilterItem.TWO_FA, PasswordListQuickFilterItem.CARD_WALLET,
        PasswordListQuickFilterItem.NOTES, PasswordListQuickFilterItem.PASSKEY))
    private var folderShortcuts = listOf(
        PasswordQuickFolderShortcut("work", "Work", "", false, CategoryFilter.Custom(81), null),
        PasswordQuickFolderShortcut("personal", "Personal", "", false, CategoryFilter.Custom(82), null),
    )
    private var databases: List<LocalKeePassDatabase> = emptyList()
    private val tags = mutableStateOf(emptySet<String>())
    private var restoreMenu: (() -> Unit)? = null

    @After fun restoreCompactMenuPreference() {
        restoreMenu?.invoke()
    }

    private fun show(
        compact: Boolean = false,
        categories: List<Category> = listOf(Category(id = 81, name = "Work")),
        onTransferCategory: ((Category, UnifiedMoveCategoryTarget, UnifiedMoveAction) -> Unit)? = null,
    ) {
        if (compact) {
            val preferences = context.getSharedPreferences(FilterMenuPreferences, android.content.Context.MODE_PRIVATE)
            val previous = preferences.getString(OpenFilterGroupKey, null)
            restoreMenu = { preferences.edit().putString(OpenFilterGroupKey, previous).apply() }
            preferences.edit().remove(OpenFilterGroupKey).apply()
        }
        compose.runOnUiThread {
            compose.activity.setTurnScreenOn(true)
            compose.activity.setShowWhenLocked(true)
            compose.activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(base.density * scale.value, base.fontScale * fontScale.value),
                // The main activity disables shared transitions even when local motion is enabled.
                LocalReduceAnimations provides compact,
            ) {
            MonicaTheme(darkTheme = dark.value) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                Box(Modifier.size(48.dp)) {
                PasswordFilterPanel(open.value, { open.value = false }) {
                PasswordListCategoryChipMenu(
                    compact = compact,
                    hideFolderData = hideFolderData.value,
                    tagMenu = { if (compact) takagi.ru.monica.ui.password.PasswordTagMenu(sequenceOf("blue", "gold"), tags) else null },
                    currentFilter = filter.value,
                    keepassDatabases = databases,
                    mdbxDatabases = emptyList(),
                    bitwardenVaults = emptyList(),
                    configuredQuickFilterItems = order.value,
                    quickFilterFavorite = favorite.value,
                    onQuickFilterFavoriteChange = { favorite.value = it },
                    quickFilter2fa = false,
                    onQuickFilter2faChange = {},
                    quickFilterNotes = false,
                    onQuickFilterNotesChange = {},
                    quickFilterPasskey = false,
                    onQuickFilterPasskeyChange = {},
                    quickFilterBoundNote = false,
                    onQuickFilterBoundNoteChange = {},
                    quickFilterAttachments = false,
                    onQuickFilterAttachmentsChange = {},
                    quickFilterUncategorized = false,
                    onQuickFilterUncategorizedChange = {},
                    quickFilterLocalOnly = false,
                    onQuickFilterLocalOnlyChange = {},
                    quickFilterManualStackOnly = false,
                    onQuickFilterManualStackOnlyChange = {},
                    quickFilterNeverStack = false,
                    onQuickFilterNeverStackChange = {},
                    quickFilterUnstacked = false,
                    onQuickFilterUnstackedChange = {},
                    aggregateSelectedTypes = selectedTypes.value,
                    aggregateVisibleTypes = emptyList(),
                    onToggleAggregateType = { type -> selectedTypes.value = if (type in selectedTypes.value) selectedTypes.value - type else selectedTypes.value + type },
                    quickFolderShortcuts = folderShortcuts,
                    topModulesOrder = listOf(PasswordListTopModule.QUICK_FOLDERS, PasswordListTopModule.QUICK_FILTERS),
                    onTopModulesOrderChange = {},
                    onQuickFilterItemsOrderChange = { order.value = it },
                    launchAnchorBounds = null,
                    onDismiss = { open.value = false },
                    onSelectFilter = { filter.value = it },
                    categories = categories,
                    onMoveCategory = { _, _ -> fail("Expected the unified folder picker") },
                    onMoveCategoryToStorageTarget = { _, _ -> fail("Expected the unified folder picker") },
                    onTransferCategory = onTransferCategory,
                    onRenameCategory = { _, _ -> },
                    onCreateCategory = {},
                )
                }
                }
                }
            }
            }
        }
        compose.waitForIdle()
        if (!compact && compose.onAllNodesWithTag("quick_filter_FAVORITE").fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithText(context.getString(R.string.category_selection_menu_quick_filters)).performClick()
        }
    }

    @Test fun moveLocalFolderToSibling() =
        checkFolderTransfer("Work", "Personal", UnifiedMoveAction.MOVE)

    @Test fun moveNestedLocalFolderToSibling() =
        checkFolderTransfer("Team/Work", "Team/Personal", UnifiedMoveAction.MOVE)

    @Test fun copyLocalFolderToAnotherLevel() =
        checkFolderTransfer("Work", "Team/Personal", UnifiedMoveAction.COPY)

    private fun checkFolderTransfer(sourcePath: String, destinationPath: String, action: UnifiedMoveAction) {
        val source = Category(81, sourcePath)
        val destination = Category(82, destinationPath)
        val categories = listOf(
            source, destination, Category(84, "Team"),
            Category(85, "$sourcePath/Child"), Category(86, "$sourcePath/Child/Leaf"),
        )
        val transfers = mutableListOf<Triple<Category, UnifiedMoveCategoryTarget, UnifiedMoveAction>>()
        if ('/' in sourcePath) filter.value = CategoryFilter.Custom(84)
        show(compact = true, categories = categories) { folder, target, operation ->
            transfers.add(Triple(folder, target, operation))
        }
        compose.onNodeWithText(context.getString(R.string.edit)).performClick()
        compose.onAllNodesWithContentDescription(context.getString(R.string.rename_category)).onFirst().performClick()
        val label = if (action == UnifiedMoveAction.MOVE) R.string.move else R.string.copy
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(context.getString(label)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasText(sourcePath) and hasAnyAncestor(isDialog())).assertExists()
        compose.onNodeWithText(context.getString(label)).performClick()

        val list = hasTestTag("storage_picker_list")
        compose.waitUntil(5_000) { compose.onAllNodes(list).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(list).assertIsDisplayed()
        // Search also matches parent paths, so this checks the entire subtree, even off screen.
        val search = compose.onNodeWithTag("storage_picker_search")
        search.performTextReplacement("Work")
        compose.onNode(hasText(context.getString(R.string.no_results)) and hasAnyAncestor(list)).assertExists()
        search.performTextReplacement("")
        search.performImeAction()
        val peer = hasText("Personal") and hasClickAction()
        compose.onNode(list).performScrollToNode(peer)
        compose.onNode(peer and hasAnyAncestor(list)).assertIsDisplayed().performClick()
        compose.onNodeWithTag("transfer_confirm").assertIsEnabled().performClick()
        compose.runOnIdle {
            val expected = Triple(source, UnifiedMoveCategoryTarget.MonicaCategory(destination.id), action)
            assertEquals(listOf(expected), transfers)
            assertFalse(open.value)
        }
    }

    @Test fun compactMenuRestoresEachGroupAndAllCollapsedAfterDismissal() {
        databases = listOf(LocalKeePassDatabase(id = 1L, name = "Vault 1", filePath = "test-1"))
        show(compact = true)
        fun reopen() {
            compose.runOnIdle { open.value = false }
            compose.onNodeWithTag("password_filter_panel").assertDoesNotExist()
            compose.runOnIdle { open.value = true }
            compose.onNodeWithTag("password_filter_panel").assertIsDisplayed()
        }
        val groups = listOf(
            R.string.keepass_native_groups to "Work",
            R.string.note_tags to "blue",
            R.string.password_picker_filter_database to "Vault 1",
            R.string.category_selection_menu_quick_filters to context.getString(R.string.password_list_quick_filter_favorite),
        )
        compose.onNodeWithText(groups.last().second).assertExists()
        for ((header, option) in groups) {
            compose.onNodeWithText(context.getString(header)).performScrollTo().performClick()
            reopen()
            compose.onNodeWithText(option).assertIsDisplayed()
            if (header == R.string.note_tags) snapshot("restored-tags")
        }
        compose.onNodeWithText(context.getString(groups.last().first)).performScrollTo().performClick()
        reopen()
        compose.onNodeWithTag("compact_database_row").assertIsDisplayed()
        groups.filterNot { it.first == R.string.password_picker_filter_database }.forEach { (_, option) ->
            compose.onNodeWithText(option).assertDoesNotExist()
        }
    }

    @Test fun compactDatabaseGridStaysVisibleWhileCollapsingAndCanReverse() {
        databases = (1..16).map { LocalKeePassDatabase(id = it.toLong(), name = "Vault $it", filePath = "test-$it") }
        show(compact = true)
        val header = compose.onNodeWithText(context.getString(R.string.password_picker_filter_database), useUnmergedTree = true)
        fun toggle() {
            header.performTouchInput { click() }
            compose.mainClock.advanceTimeByFrame()
        }
        fun height() = compose.onNodeWithTag("compact_database_viewport").fetchSemanticsNode().size.height
        val row = compose.onNodeWithTag("compact_database_row", useUnmergedTree = true)
        val gridItem = compose.onNodeWithText("Vault 6", useUnmergedTree = true)
        val collapsed = height()
        compose.mainClock.autoAdvance = false
        try {
            toggle()
            compose.mainClock.advanceTimeBy(64)
            val expanding = height()
            compose.mainClock.advanceTimeBy(1000)
            val expanded = height()
            assertTrue("Expected an intermediate height: $collapsed < $expanding < $expanded",
                expanding in (collapsed + 1) until expanded)
            row.assertDoesNotExist()
            gridItem.assertIsDisplayed()
            toggle()
            compose.mainClock.advanceTimeBy(64)
            assertTrue(height() in (collapsed + 1) until expanded)
            gridItem.assertExists()
            snapshot("compact-database-collapsing")
            toggle()
            compose.mainClock.advanceTimeBy(1000)
            assertEquals(expanded, height())
            toggle()
            compose.mainClock.advanceTimeBy(1000)
            assertEquals(collapsed, height())
            row.assertIsDisplayed()
            gridItem.assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun loadingFoldersKeepsTheDatabaseRowWhereTheUserScrolled() {
        databases = (1..16).map { LocalKeePassDatabase(id = it.toLong(), name = "Vault $it", filePath = "test-$it") }
        filter.value = CategoryFilter.KeePassDatabase(14L)
        hideFolderData.value = true
        show(compact = true)
        compose.onNodeWithText("Vault 14").assertIsSelected()
        val row = compose.onNodeWithTag("compact_database_row")
        row.performScrollToIndex(0)
        val first = compose.onNodeWithText("Vault 1")
        val left = first.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.left

        compose.runOnIdle { hideFolderData.value = false }
        assertEquals(left, first.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.left, 1f)
        compose.onNodeWithText(context.getString(R.string.keepass_native_groups)).performScrollTo().performClick()
        compose.onNodeWithText("Work").assertIsDisplayed()
        compose.runOnIdle { hideFolderData.value = true }
        compose.onNodeWithText("Work").assertDoesNotExist()
        assertEquals(left, first.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.left, 1f)
        compose.runOnIdle { assertEquals(CategoryFilter.KeePassDatabase(14L), filter.value) }
    }

    @Test fun compactDatabasesScrollInOneRowAndExpandToFiveRowsPerPage() {
        databases = (1..16).map { LocalKeePassDatabase(id = it.toLong(), name = "Vault $it", filePath = "test-$it") }
        dark.value = true
        if (compose.activity.resources.configuration.screenHeightDp < 450) scale.value = 0.6f
        show(compact = true)
        val row = compose.onNodeWithTag("compact_database_row")
        // Tap the title itself. The merged row also contains both paging buttons.
        val header = compose.onNodeWithText(context.getString(R.string.password_picker_filter_database), useUnmergedTree = true)
        row.assertIsDisplayed()
        snapshot("database-row")
        row.performScrollToIndex(15)
        compose.onNodeWithText("Vault 14").performClick()
        compose.runOnIdle { assertEquals(CategoryFilter.KeePassDatabase(14L), filter.value) }
        header.performTouchInput { click() }
        row.assertDoesNotExist()
        compose.onNodeWithText("Vault 14").assertIsSelected()
        compose.onNodeWithContentDescription(context.getString(R.string.qs_previous)).performClick()
        compose.onNodeWithText("Vault 7").assertIsDisplayed()
        compose.onNodeWithText("Vault 8").assertIsDisplayed()
        compose.onNodeWithText("Vault 9").assertIsNotDisplayed()
        compose.mainClock.advanceTimeBy(500)
        snapshot("database-five-rows")
        compose.onNodeWithText("Vault 8").performClick()
        compose.runOnIdle { assertEquals(CategoryFilter.KeePassDatabase(8L), filter.value) }
        header.performScrollTo().performTouchInput { click() }
        row.assertIsDisplayed()
        compose.onNodeWithText("Vault 8").assertIsDisplayed().assertIsSelected()
        snapshot("database-selected-row")
    }

    @Test fun compactFolderTilesPairShortNamesAndKeepLongNamesOnOneLine() {
        val names = listOf("bitwarden测试文件夹", "新建分类测试1", "新建文件夹的", "超长文件夹名称".repeat(8), "甲", "乙")
        folderShortcuts = names.mapIndexed { index, name ->
            PasswordQuickFolderShortcut("folder-$index", name, "", false, CategoryFilter.Custom(81L + index), null)
        }
        dark.value = true
        show(compact = true)
        compose.onNodeWithText(context.getString(R.string.keepass_native_groups)).performScrollTo().performClick()
        fun tile(index: Int) = compose.onNodeWithText(names[index])
        fun bounds(index: Int) = tile(index).fetchSemanticsNode().boundsInRoot
        fun checkLabel(index: Int, ellipsis: Boolean) {
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            compose.onNodeWithText(names[index], useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
            val layout = layouts.single()
            assertEquals(1, layout.lineCount)
            assertEquals(ellipsis, layout.isLineEllipsized(0))
        }
        val fullWidth = bounds(0).width
        assertEquals(bounds(1).top, bounds(2).top, 1f)
        assertTrue(bounds(1).width < fullWidth * 0.51f)
        assertEquals(fullWidth, bounds(3).width, 1f)
        for (index in 0..3) checkLabel(index, ellipsis = index == 3)
        val before = bounds(1)
        tile(1).performClick().assertIsSelected()
        assertEquals(before, bounds(1))
        compose.runOnIdle { assertEquals(CategoryFilter.Custom(82), filter.value) }
        snapshot("folder-tiles")
        compose.runOnIdle { fontScale.value = 1.5f }
        assertEquals(fullWidth, bounds(1).width, 1f)
        assertEquals(bounds(4).top, bounds(5).top, 1f)
        checkLabel(1, ellipsis = false)
        checkLabel(3, ellipsis = true)
        snapshot("folder-tiles-large")
    }

    @Test fun expandedFolderHeaderKeepsSmallCornersAndHasNoPressOverlay() {
        dark.value = true
        show(compact = true)
        val header = compose.onNodeWithText(context.getString(R.string.keepass_native_groups))
        header.performScrollTo().performTouchInput { click() }
        compose.onNodeWithText("Work").assertIsDisplayed()
        snapshot("expanded-folders")
        val before = header.captureToImage().asAndroidBitmap()
        val inset = with(compose.density) { 3.dp.roundToPx() }
        assertEquals(before.getPixel(before.width / 2, inset), before.getPixel(inset, inset))
        header.performTouchInput { down(center); advanceEventTime(500) }
        compose.mainClock.advanceTimeBy(500)
        val pressed = header.captureToImage().asAndroidBitmap()
        header.performTouchInput { up() }
        assertTrue("Holding the header must not tint it", before.sameAs(pressed))
        compose.onNodeWithText("Work").assertDoesNotExist()
    }

    @Test fun compactMenuNavigatesPagesFoldersAndCombinesFilters() {
        databases = (1..16).map { LocalKeePassDatabase(id = it.toLong(), name = "Vault $it", filePath = "test-$it") }
        filter.value = CategoryFilter.KeePassDatabase(14L)
        show(compact = true)
        fun choose(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        fun header(id: Int) = choose(context.getString(id))
        snapshot("design-quick")
        header(R.string.password_list_quick_filter_favorite)
        compose.runOnIdle { assertTrue(favorite.value) }
        header(R.string.password_picker_filter_database)
        compose.onNodeWithText("Vault 14").performScrollTo().assertIsDisplayed()
        snapshot("design-databases")
        compose.onNodeWithContentDescription(context.getString(R.string.qs_previous)).performClick()
        // The pager handles horizontal scrolling. Reveal its last row in the outer menu first.
        val vault = compose.onNodeWithText("Vault 7")
        if (!vault.isDisplayed()) {
            compose.onNodeWithTag("filter_scroll_body").performTouchInput { swipeUp() }
        }
        vault.assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(CategoryFilter.KeePassDatabase(7L), filter.value) }
        header(R.string.keepass_native_groups)
        choose("Work")
        compose.runOnIdle { assertEquals(CategoryFilter.Custom(81), filter.value) }
        header(R.string.note_tags)
        choose("blue")
        choose("gold")
        compose.runOnIdle { assertEquals(setOf("blue", "gold"), tags.value); assertTrue(favorite.value) }
        snapshot("design-tags")
        header(R.string.note_all_tags)
        compose.runOnIdle { assertTrue(tags.value.isEmpty()); fontScale.value = 1.5f }
        header(R.string.password_picker_filter_database)
        snapshot("design-large")
        compose.onNodeWithText(context.getString(R.string.edit)).performClick()
        compose.onNodeWithTag("filter_scroll_body").performScrollToKey("FAVORITE")
        val actions = compose.onNodeWithTag("edit_quick_filter_FAVORITE")
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle {
            assertEquals(context.getString(R.string.move_down), actions.single().label)
            assertTrue(actions.single().action())
        }
        compose.runOnIdle { assertEquals(PasswordListQuickFilterItem.TWO_FA, order.value.first()) }
    }

    @Test fun compactShortcutNeighborMovesBeforeDrop() {
        org.junit.Assume.assumeTrue(android.animation.ValueAnimator.areAnimatorsEnabled())
        dark.value = true
        show(compact = true, categories = listOf(Category(81, "Work"), Category(82, "Personal")))
        compose.onNodeWithText(context.getString(R.string.edit)).performClick()
        compose.onNodeWithText("Personal").assertIsDisplayed()
        snapshot("edit-folders")
        compose.onNodeWithTag("filter_scroll_body").performScrollToKey("FAVORITE")
        val tile = compose.onNodeWithTag("edit_quick_filter_FAVORITE")
        val neighbor = compose.onNodeWithTag("edit_quick_filter_TWO_FA")
        val destination = tile.fetchSemanticsNode().boundsInRoot.center
        val start = neighbor.fetchSemanticsNode().boundsInRoot.center
        compose.mainClock.autoAdvance = false
        try {
            tile.performTouchInput {
                down(center)
                advanceEventTime(650)
                moveBy(start - destination, 400)
            }
            val positions = List(12) {
                compose.mainClock.advanceTimeByFrame()
                neighbor.fetchSemanticsNode().boundsInRoot.center.x
            }
            assertTrue("Expected an intermediate position during drag: $positions", positions.any {
                it > minOf(start.x, destination.x) + 1 && it < maxOf(start.x, destination.x) - 1
            })
        } finally {
            tile.performTouchInput { up() }
            compose.mainClock.autoAdvance = true
        }
        compose.waitForIdle()
        assertEquals(destination.x, neighbor.fetchSemanticsNode().boundsInRoot.center.x, 1f)
    }

    @Test fun compactMenuLongPressReordersOnlyVisibleShortcuts() {
        val initial = listOf(PasswordListQuickFilterItem.FAVORITE, PasswordListQuickFilterItem.AUTHENTICATOR,
            PasswordListQuickFilterItem.TWO_FA, PasswordListQuickFilterItem.NOTES,
            PasswordListQuickFilterItem.PASSKEY, PasswordListQuickFilterItem.ATTACHMENTS)
        order.value = initial
        dark.value = true
        show(compact = true)
        fun edit() {
            compose.onNodeWithText(context.getString(R.string.edit)).performClick()
            compose.onNodeWithTag("filter_scroll_body").performScrollToKey("FAVORITE")
        }
        edit()
        compose.onNodeWithContentDescription(context.getString(R.string.move_up)).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.move_down)).assertDoesNotExist()
        val moving = compose.onNodeWithTag("edit_quick_filter_FAVORITE")
        val neighbor = compose.onNodeWithTag("edit_quick_filter_TWO_FA")
        val below = compose.onNodeWithTag("edit_quick_filter_PASSKEY")
        fun SemanticsNodeInteraction.bounds() = fetchSemanticsNode().boundsInRoot
        fun dragTo(target: SemanticsNodeInteraction) {
            val before = order.value
            val distance = target.bounds().center - moving.bounds().center
            moving.performTouchInput {
                down(center)
                advanceEventTime(650)
                moveBy(distance, 400)
            }
            compose.mainClock.advanceTimeBy(300)
            compose.runOnIdle { assertEquals(before, order.value) }
            moving.performTouchInput { up() }
            compose.waitForIdle()
        }
        moving.assertHeightIsEqualTo(48.dp)
        compose.onNodeWithTag("edit_quick_filter_ATTACHMENTS").assertIsDisplayed().assertHeightIsEqualTo(48.dp)
        assertEquals(moving.bounds().top, neighbor.bounds().top, 1f)
        val gap = with(compose.density) { 4.dp.toPx() }
        val horizontalGap = maxOf(moving.bounds().left, neighbor.bounds().left) -
            minOf(moving.bounds().right, neighbor.bounds().right)
        assertEquals(gap, horizontalGap, 1f)
        assertEquals(gap, below.bounds().top - neighbor.bounds().bottom, 2f)
        moving.performTouchInput { click() }
        compose.runOnIdle { assertEquals(initial, order.value) }
        dragTo(neighbor)
        assertEquals(listOf(initial[2], initial[1], initial[0]) + initial.drop(3), order.value)
        assertEquals(below.bounds().center.x, moving.bounds().center.x, 1f)
        dragTo(below)
        val expected = listOf(initial[2], initial[1], initial[3], initial[4], initial[0], initial[5])
        compose.runOnIdle {
            assertEquals(expected, order.value)
            assertFalse(favorite.value)
        }
        compose.onNodeWithText(context.getString(R.string.filter_panel_done)).performClick()
        compose.runOnIdle { open.value = false }
        compose.onNodeWithTag("password_filter_panel").assertDoesNotExist()
        compose.runOnIdle { open.value = true }
        edit()
        compose.onNodeWithTag("filter_scroll_body").performScrollToKey("TWO_FA")
        assertTrue(neighbor.bounds().top < moving.bounds().top)
        assertEquals(below.bounds().top, moving.bounds().top, 1f)
        assertEquals(neighbor.bounds().center.x, below.bounds().center.x, 1f)
        snapshot("drag-sorted")
    }

    private fun snapshot(name: String) {
        val directory = File(context.filesDir, "filter-panel-316").apply { mkdirs() }
        compose.onNodeWithTag("password_filter_panel").captureToImage().asAndroidBitmap().compress(
            Bitmap.CompressFormat.PNG, 100, File(directory, "$name.png").outputStream())
    }
    @Test fun credentialFiltersAreDistinctSelectableAndWrap() {
        order.value = PasswordListQuickFilterItem.DEFAULT_ORDER + listOf(
            PasswordListQuickFilterItem.API_KEY, PasswordListQuickFilterItem.API_TOKEN, PasswordListQuickFilterItem.GPG_KEY)
        show()
        for ((item, type) in listOf(PasswordListQuickFilterItem.API_KEY to PasswordPageContentType.API_KEY,
            PasswordListQuickFilterItem.API_TOKEN to PasswordPageContentType.API_TOKEN,
            PasswordListQuickFilterItem.GPG_KEY to PasswordPageContentType.GPG_KEY)) {
            compose.onNodeWithTag("quick_filter_${item.name}").performScrollTo().performTouchInput { click() }
            compose.runOnIdle { assertTrue(type in selectedTypes.value) }
        }
        snapshot("credential-filters")
        compose.onNodeWithTag("quick_filter_API_KEY").performScrollTo().performTouchInput { click() }
        compose.runOnIdle {
            assertFalse(PasswordPageContentType.API_KEY in selectedTypes.value)
            assertTrue(PasswordPageContentType.API_TOKEN in selectedTypes.value)
        }
    }
    @Test fun editKeepsGeometryAndDragDoesNotToggleFilter() {
        show()
        val item = compose.onNodeWithTag("quick_filter_FAVORITE")
        item.performScrollTo().performTouchInput { click() }
        compose.runOnIdle { assertTrue(favorite.value) }
        assertEquals(item.fetchSemanticsNode().boundsInRoot.top,
            compose.onNodeWithTag("quick_filter_TWO_FA").fetchSemanticsNode().boundsInRoot.top, 1f)
        val before = item.fetchSemanticsNode().boundsInRoot.size
        snapshot("normal")
        compose.onNodeWithText(context.getString(R.string.edit)).performClick()
        val after = item.fetchSemanticsNode().boundsInRoot.size
        assertEquals(before, after)
        item.performScrollTo().performTouchInput { click() }
        compose.runOnIdle { assertTrue(favorite.value) }
        val target = compose.onNodeWithTag("quick_filter_TWO_FA").fetchSemanticsNode().boundsInRoot.center
        val origin = item.fetchSemanticsNode().boundsInRoot.topLeft
        item.performTouchInput {
            down(center)
            advanceEventTime(650)
            moveTo(center)
            moveTo(target - origin, delayMillis = 400)
            advanceEventTime(350)
            up()
        }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(PasswordListQuickFilterItem.TWO_FA, order.value.first())
            assertEquals(PasswordListQuickFilterItem.CARD_WALLET, order.value[2])
            assertTrue(favorite.value)
        }
        snapshot("edited")
        val beforeCancel = item.fetchSemanticsNode().boundsInRoot.topLeft
        val cancelTarget = compose.onNodeWithTag("quick_filter_TWO_FA").fetchSemanticsNode().boundsInRoot.center
        item.performTouchInput {
            down(center)
            advanceEventTime(650)
            moveTo(center)
            moveTo(cancelTarget - beforeCancel, delayMillis = 400)
            cancel()
        }
        compose.waitForIdle()
        assertEquals(beforeCancel, item.fetchSemanticsNode().boundsInRoot.topLeft)
        compose.runOnIdle { assertEquals(PasswordListQuickFilterItem.TWO_FA, order.value.first()) }

        compose.onNodeWithText(context.getString(R.string.filter_panel_done)).performClick()
        item.performScrollTo().performTouchInput { click() }
        compose.runOnIdle { assertFalse(favorite.value) }
    }
    @Test fun scaleAndHeightLimitKeepActionsReachable() {
        show()
        val oldHeight = compose.onNodeWithTag("quick_filter_FAVORITE").fetchSemanticsNode().boundsInRoot.height
        compose.runOnIdle { scale.value = 1.3f; fontScale.value = 1.3f; dark.value = true }
        compose.waitForIdle()
        compose.onNodeWithTag("quick_filter_FAVORITE").performScrollTo()
        val newHeight = compose.onNodeWithTag("quick_filter_FAVORITE").fetchSemanticsNode().boundsInRoot.height
        assertTrue("App density must cross modal boundary", newHeight > oldHeight * 1.2f)
        compose.onNodeWithContentDescription(context.getString(R.string.close)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.filter_title)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.edit)).assertIsDisplayed()
        snapshot("dark-scaled")
        androidx.test.espresso.Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithTag("password_filter_panel").assertDoesNotExist()
    }
    @Test fun databaseExpansionAndCollapseHaveIntermediateFramesAndCanReverse() {
        databases = (1..6).map { LocalKeePassDatabase(id = it.toLong(), name = "Vault $it", filePath = "test-$it") }
        show()
        // The scroll container can clip the lower rows on a short landscape screen.
        fun height() = compose.onNodeWithTag("database_chip_viewport").fetchSemanticsNode().size.height.toFloat()
        fun toggle() { compose.onNodeWithTag("database_expand_toggle").performClick(); compose.mainClock.advanceTimeByFrame() }
        try {
            for (largeFont in listOf(false, true)) {
                compose.runOnIdle { fontScale.value = if (largeFont) 1.5f else 1f; dark.value = largeFont }
                compose.waitForIdle()
                compose.mainClock.autoAdvance = false
                val collapsed = height()
                toggle()
                compose.mainClock.advanceTimeBy(80)
                val expanding = height()
                snapshot("database-expanding-$largeFont")
                compose.mainClock.advanceTimeBy(400)
                val expanded = height()
                assertTrue("Expansion must include an intermediate height: $collapsed < $expanding < $expanded",
                    expanding > collapsed + 1 && expanding < expanded - 1)
                toggle()
                compose.mainClock.advanceTimeBy(80)
                val collapsing = height()
                assertTrue("Collapse must include an intermediate height", collapsing > collapsed + 1 && collapsing < expanded - 1)
                compose.mainClock.advanceTimeBy(400)
                assertEquals(collapsed, height(), 1f)
                toggle()
                compose.mainClock.advanceTimeBy(64)
                toggle()
                compose.mainClock.advanceTimeBy(400)
                assertEquals("Rapid reversal must finish collapsed", collapsed, height(), 1f)
                compose.mainClock.autoAdvance = true
            }
        } finally { compose.mainClock.autoAdvance = true }
    }

    @Test fun databaseRowExpandsWithinHeightLimitAndExitAnimates() {
        databases = (1..16).map { LocalKeePassDatabase(id = it.toLong(), name = "Vault $it", filePath = "test-$it") }
        show()
        val row = compose.onNodeWithTag("database_row")
        compose.onNodeWithTag("database_filter_keepass:16").assertDoesNotExist()
        row.performScrollToKey("keepass:16")
        compose.onNodeWithTag("database_filter_keepass:16").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(CategoryFilter.KeePassDatabase(16L), filter.value) }
        compose.onNodeWithTag("database_expand_toggle").performClick()
        compose.onNodeWithTag("database_expanded").assertExists()
        val maxPixels = 460f * context.resources.displayMetrics.density
        val expandedHeight = compose.onNodeWithTag("password_filter_panel").fetchSemanticsNode().boundsInRoot.height
        assertTrue(expandedHeight <= maxPixels)
        val screenHeight = context.resources.configuration.screenHeightDp
        val contentBudget = (screenHeight - 96).coerceAtLeast(128) - 16
        val density = context.resources.displayMetrics.density
        assertTrue("Respect the available popup height", expandedHeight <= contentBudget * density + 1f)
        assertTrue("Use the available viewport", expandedHeight > minOf(400, contentBudget - 8) * density)
        compose.onNodeWithText(context.getString(R.string.add_category)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.edit)).assertIsDisplayed()
        compose.onNodeWithTag("database_filter_keepass:16").performScrollTo().performClick()
        compose.onNodeWithTag("database_expand_toggle").performScrollTo().performClick()
        row.assertExists()
        snapshot("compact-databases")
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { open.value = false }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("password_filter_panel").assertExists()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag("password_filter_panel").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
    }
    @Test fun lowDensityContentFillsPopupAndDatabaseViewport() {
        databases = (1..16).map { LocalKeePassDatabase(id = it.toLong(), name = "Vault $it", filePath = "test-$it") }
        scale.value = 0.65f
        show()
        for (value in listOf(0.65f, 0.85f, 1f)) {
            compose.runOnIdle { scale.value = value }
            compose.waitForIdle()
            val frame = compose.onNodeWithTag("password_filter_menu_frame").fetchSemanticsNode().boundsInRoot
            val content = compose.onNodeWithTag("password_filter_panel").fetchSemanticsNode().boundsInRoot
            val row = compose.onNodeWithTag("database_row").fetchSemanticsNode().boundsInRoot
            val inset = 12f * context.resources.displayMetrics.density * value
            assertEquals("Content must reach the menu's right edge", frame.right, content.right, 1f)
            assertEquals("No second, narrower content width", frame.width, content.width, 1f)
            assertEquals("Database scroll viewport uses the whole content width", content.right - inset, row.right, 2f)
            assertEquals(content.left + inset, row.left, 2f)
            snapshot("density-${(value * 100).toInt()}")
            compose.onNodeWithTag("database_row").performScrollToKey("keepass:16")
            compose.onNodeWithTag("database_filter_keepass:16").performScrollTo().performClick()
            compose.runOnIdle { assertEquals(CategoryFilter.KeePassDatabase(16L), filter.value) }
        }
    }
    @Test fun databaseHeaderPressStaysInsideRoundedCorners() {
        show()
        val header = compose.onNodeWithTag("database_expand_toggle")
        val before = header.captureToImage().toPixelMap()
        header.performTouchInput { down(center); advanceEventTime(500) }
        compose.mainClock.advanceTimeBy(500)
        val pressed = header.captureToImage().toPixelMap()
        assertEquals("Rounded corner must not receive the rectangular press highlight", before[1, 1], pressed[1, 1])
        assertNotEquals("Press feedback must remain visible inside the header", before[before.width / 2, before.height / 2], pressed[pressed.width / 2, pressed.height / 2])
        snapshot("database-header-pressed")
        header.performTouchInput { cancel() }
    }
    @Test fun browsingLayoutChangesDoNotTranslateChips() {
        show()
        compose.mainClock.autoAdvance = false
        repeat(3) {
            compose.runOnIdle { filter.value = if (it % 2 == 0) CategoryFilter.Local else CategoryFilter.All }
            compose.mainClock.advanceTimeByFrame()
            val slot = compose.onNodeWithTag("quick_filter_FAVORITE").fetchSemanticsNode().boundsInRoot
            val visual = compose.onNodeWithTag("quick_filter_visual_FAVORITE", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(slot.topLeft, visual.topLeft)
        }
        compose.mainClock.autoAdvance = true
    }
    @Test fun databaseSelectionIsAppliedAndPanelStaysOpen() {
        show()
        compose.onNodeWithText(context.getString(R.string.category_selection_menu_local_database)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.category_selection_menu_local_database)).performClick()
        compose.runOnIdle { assertEquals(CategoryFilter.Local, filter.value) }
        compose.onNodeWithTag("password_filter_panel").assertIsDisplayed()
    }
}
