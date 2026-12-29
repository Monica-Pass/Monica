package takagi.ru.monica.ui.components

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.bitwarden.*
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.KeePassGroupInfo

/** Real picker windows with synthetic destinations; no user databases are opened. */
class StoragePickerPresentationTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val selected = mutableStateOf<List<StorageTarget>>(listOf(StorageTarget.MonicaLocal(1)))
    private val clicked = mutableListOf<StorageTarget>()
    private var confirmed: List<StorageTarget>? = null
    private var dismissed = false
    private val keepass = listOf(LocalKeePassDatabase(11, "Travel KeePass", "synthetic"))
    private val mdbx = listOf(LocalMdbxDatabase(22, "Family MDBX", "synthetic", engineType = MdbxEngineType.RUST_MDBX2.name))
    private val vaults = listOf(BitwardenVault(33, "fixture@example.invalid", displayName = "Work Bitwarden"))

    private fun show(
        locked: Set<String> = emptySet(), forceMulti: Boolean = false, toggle: Boolean = true,
        local: Boolean = true, confirm: Boolean = false,
        dbs: List<LocalKeePassDatabase> = keepass, categories: List<Category> = listOf(Category(1, "Personal"), Category(2, "Projects")),
        groups: List<KeePassGroupInfo> = listOf(KeePassGroupInfo("Travel", "Travel", "11111111-1111-1111-1111-111111111111")),
        mdbxFolders: List<MdbxStoredFolderEntry> = listOf(MdbxStoredFolderEntry("family", null, "Family", "Family", 0)),
        font: Float = 1f, scale: Float = 1f, dark: Boolean = false, rtl: Boolean = false,
        reduceMotion: Boolean = false,
    ): Float {
        var density = 0f
        val groupFlow = flowOf(groups)
        val bitwardenFlow = flowOf(listOf(BitwardenFolder(vaultId = 33, bitwardenFolderId = "office", name = "Office", revisionDate = "test")))
        val mdbxFlow = flowOf(mdbxFolders)
        compose.setContent {
            val base = LocalDensity.current
            density = base.density * scale
            CompositionLocalProvider(LocalDensity provides Density(density, font),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                // Match MainActivity: shared transitions stay off even when local motion is enabled.
                LocalReduceAnimations provides true,
                LocalExpansionAnimationsEnabled provides !reduceMotion) {
                MonicaTheme(darkTheme = dark) {
                    MultiStorageTargetPickerBottomSheet(
                        visible = true, selectedTargets = selected.value, lockedTargetKeys = locked,
                        categories = categories, keepassDatabases = dbs, mdbxDatabases = mdbx, bitwardenVaults = vaults,
                        getBitwardenFolders = { bitwardenFlow },
                        getKeePassGroups = { groupFlow },
                        getMdbxFolders = { mdbxFlow },
                        onDismiss = { dismissed = true }, onSelectedTargetsChange = { selected.value = it },
                        onTargetClicked = { clicked += it }, forceMultiSelectionMode = forceMulti,
                        showSelectionModeToggle = toggle, showMonicaLocal = local,
                        confirmButtonText = if (confirm) context.getString(R.string.confirm) else null,
                        onConfirmSelection = if (confirm) ({ confirmed = it }) else null,
                    )
                }
            }
        }
        compose.waitUntil { compose.onAllNodesWithText(context.getString(R.string.vault_select_storage))
            .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        return density
    }

    private fun row(text: String): SemanticsNodeInteraction {
        val list = hasScrollToIndexAction()
        val item = hasText(text) and hasClickAction() and !hasSetTextAction()
        compose.onNode(list).performScrollToNode(item)
        return compose.onNode(item and hasAnyAncestor(list)).assertIsDisplayed()
    }

    private fun chooseSource(name: String) {
        compose.onNodeWithTag("storage_picker_sources").performClick()
        row(name).performClick()
        if (compose.onAllNodesWithTag("storage_picker_folders").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("storage_picker_folders").performClick()
        }
    }

    private fun search(query: String) {
        compose.onNodeWithTag("storage_picker_search").performTextReplacement(query)
        compose.onNodeWithTag("storage_picker_search").performImeAction()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try { File(context.cacheDir, "storage-picker-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        } } finally { bitmap.recycle() }
    }

    @Test fun browserExpandsAndCollapsesWhileSheetTitleStaysStill() {
        show()
        checkBrowserMotion(compose.onNodeWithText(context.getString(R.string.vault_select_storage)), "browser")
        compose.runOnIdle { assertEquals(listOf(StorageTarget.MonicaLocal(1)), selected.value) }
    }

    @Test fun moveAndCopyUseTheSameDatabaseRevealWithoutShiftingConfirmation() {
        compose.setContent {
            CompositionLocalProvider(LocalReduceAnimations provides true, LocalExpansionAnimationsEnabled provides true) {
                MonicaTheme {
                    UnifiedMoveToCategoryBottomSheet(
                        visible = true, onDismiss = {}, allowCopy = true,
                        categories = listOf(Category(4, "Destination")),
                        keepassDatabases = keepass, mdbxDatabases = mdbx, bitwardenVaults = vaults,
                        getBitwardenFolders = { flowOf(emptyList()) }, getKeePassGroups = { flowOf(emptyList()) },
                        onTargetSelected = { _, _ -> fail("Browsing must not confirm a transfer") },
                    )
                }
            }
        }
        compose.waitUntil { compose.onAllNodesWithTag("transfer_confirm")
            .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        val confirm = compose.onNodeWithTag("transfer_confirm")
        checkBrowserMotion(confirm, "move")
        confirm.assertIsNotEnabled()
        row("Destination").performClick()
        compose.onNodeWithTag("transfer_action_copy").performClick()
        checkBrowserMotion(confirm, "copy")
        confirm.assertIsEnabled()
    }

    private fun checkBrowserMotion(anchor: SemanticsNodeInteraction, prefix: String) {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val viewport = compose.onNodeWithTag("storage_picker_database_viewport")
        val folders = compose.onNodeWithTag("storage_picker_folder_viewport")
        val collapsedButton = compose.onNodeWithTag("storage_picker_sources")
        val expandedButton = compose.onNodeWithTag("storage_picker_folders")
        val search = compose.onNodeWithTag("storage_picker_search")
        val restingViewport = folders.fetchSemanticsNode().positionInRoot
        val restingY = anchor.fetchSemanticsNode().positionInRoot.y
        val buttonBounds = collapsedButton.fetchSemanticsNode().boundsInRoot
        val searchBounds = search.fetchSemanticsNode().boundsInRoot

        fun assertExpansionFrame(height: Int) {
            val position = viewport.fetchSemanticsNode().positionInRoot
            assertEquals(restingViewport.x, position.x, 1f)
            assertEquals(restingViewport.y, position.y, 1f)
            assertEquals(restingViewport.y + height, folders.fetchSemanticsNode().positionInRoot.y, 1f)
            assertEquals(restingY, anchor.fetchSemanticsNode().positionInRoot.y, 1f)
            assertEquals(searchBounds, search.fetchSemanticsNode().boundsInRoot)
            compose.onAllNodes(hasScrollToIndexAction()).assertCountEquals(1)
        }

        viewport.assertDoesNotExist()
        capture("$prefix-resting")
        compose.mainClock.autoAdvance = false
        try {
            collapsedButton.performClick()
            compose.mainClock.advanceTimeBy(48)
            val enteringHeight = viewport.fetchSemanticsNode().size.height
            assertExpansionFrame(enteringHeight)
            assertEquals(buttonBounds, expandedButton.fetchSemanticsNode().boundsInRoot)
            collapsedButton.assertDoesNotExist()
            capture("$prefix-database-entering")
            compose.mainClock.advanceTimeBy(48)
            val laterHeight = viewport.fetchSemanticsNode().size.height
            assertExpansionFrame(laterHeight)
            compose.mainClock.advanceTimeBy(1_000)
            val fullHeight = viewport.fetchSemanticsNode().size.height
            assertTrue("Expected successive expansion frames: $enteringHeight, $laterHeight, $fullHeight",
                enteringHeight in 1 until laterHeight && laterHeight < fullHeight)
            folders.assertDoesNotExist()
            capture("$prefix-database-open")

            expandedButton.performClick()
            compose.mainClock.advanceTimeBy(48)
            val returningHeight = viewport.fetchSemanticsNode().size.height
            assertTrue("Expected intermediate collapse height: $returningHeight", returningHeight in 1 until fullHeight)
            assertExpansionFrame(returningHeight)
            assertEquals(buttonBounds, collapsedButton.fetchSemanticsNode().boundsInRoot)
            expandedButton.assertDoesNotExist()
            capture("$prefix-folder-returning")
            compose.mainClock.advanceTimeBy(48)
            val smallerHeight = viewport.fetchSemanticsNode().size.height
            assertTrue("Database viewport should keep shrinking", smallerHeight < returningHeight)
            assertExpansionFrame(smallerHeight)

            // Reopening mid-collapse continues from the partial height.
            collapsedButton.performClick()
            compose.mainClock.advanceTimeByFrame()
            val reversedHeight = viewport.fetchSemanticsNode().size.height
            assertTrue("Expected a continuous reversal: $smallerHeight, $reversedHeight",
                reversedHeight in 1 until fullHeight)
            compose.mainClock.advanceTimeBy(1_000)
            expandedButton.performClick()
            compose.mainClock.advanceTimeBy(1_000)
            viewport.assertDoesNotExist()
            assertEquals(restingViewport, folders.fetchSemanticsNode().positionInRoot)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun reducedMotionReplacesTheBrowserPageInOneFrame() {
        show(reduceMotion = true)
        val list = compose.onNodeWithTag("storage_picker_list")
        val restingPosition = list.fetchSemanticsNode().positionInRoot
        val viewport = compose.onNodeWithTag("storage_picker_database_viewport")
        val fullHeight = compose.onNodeWithTag("storage_picker_folder_viewport").fetchSemanticsNode().size.height
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("storage_picker_sources").performClick()
            compose.mainClock.advanceTimeByFrame()
            assertEquals(restingPosition, list.fetchSemanticsNode().positionInRoot)
            assertEquals(fullHeight, viewport.fetchSemanticsNode().size.height)
            compose.onNodeWithTag("storage_picker_folders").assertExists()
            compose.onNodeWithTag("storage_picker_sources").assertDoesNotExist()
            compose.onAllNodes(hasScrollToIndexAction()).assertCountEquals(1)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun singleSelectionReplacesExistingTargetThenSelectsNativeFolder() {
        show(locked = setOf(StorageTarget.MonicaLocal(1).stableKey))
        capture("single")
        chooseSource("Travel KeePass")
        compose.runOnIdle { assertEquals(listOf(StorageTarget.KeePass(11, null)), selected.value) }
        row("Travel").performClick()
        compose.runOnIdle {
            assertEquals(listOf(StorageTarget.KeePass(11, "Travel")), selected.value)
            assertEquals(listOf(StorageTarget.KeePass(11, "Travel")), clicked)
        }
        chooseSource("Work Bitwarden")
        row("Office").performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.Bitwarden(33, "office")), selected.value) }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil { dismissed }
        assertNull(confirmed)
    }

    @Test fun multipleSelectionProtectsExistingCopyAndPreservesOtherSources() {
        val original = StorageTarget.MonicaLocal(1)
        show(locked = setOf(original.stableKey), forceMulti = true, confirm = true)
        chooseSource(context.getString(R.string.vault_monica_only))
        row("Projects").performClick()
        compose.runOnIdle { assertEquals(listOf(original), selected.value) }
        chooseSource("Family MDBX")
        row("Family").performClick()
        compose.runOnIdle { assertEquals(setOf(original, StorageTarget.Mdbx(22, "family")), selected.value.toSet()) }
        capture("multi")
        chooseSource("Family MDBX")
        compose.runOnIdle { assertEquals(listOf(original), selected.value) }
        compose.onNodeWithText(context.getString(R.string.confirm)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(original), confirmed) }
    }

    @Test fun duplicateKeePassPathsRemainVisibleAndSelectable() {
        selected.value = listOf(StorageTarget.KeePass(11, null))
        show(groups = listOf(
            KeePassGroupInfo("Travel", "Travel", "11111111-1111-1111-1111-111111111111"),
            KeePassGroupInfo("Travel", "Travel", "22222222-2222-2222-2222-222222222222")))
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Travel"))
        compose.onAllNodes(hasText("Travel") and !hasSetTextAction()).assertCountEquals(2)
        compose.onAllNodes(hasText("Travel") and !hasSetTextAction())[1].performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.KeePass(11, "Travel")), selected.value) }
    }

    @Test fun nestedLocalFoldersShowLeafAndParentAndMatchParentSearch() {
        show(
            categories = listOf(
                Category(1, "Personal"),
                Category(2, "Work/Email"),
                Category(3, "Personal/Email"),
            ),
        )
        compose.onAllNodes(hasText("Email") and !hasSetTextAction()).assertCountEquals(2)
        compose.onAllNodes(hasText("|- Email", substring = true)).assertCountEquals(0)
        compose.onAllNodes(hasText("Work") and !hasSetTextAction()).assertCountEquals(1)
        search("Work")
        compose.onAllNodes(hasText("Email") and !hasSetTextAction()).assertCountEquals(1)
        row("Email").performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.MonicaLocal(2)), selected.value) }
        search("Personal")
        compose.onAllNodes(hasText("Email") and !hasSetTextAction()).assertCountEquals(1)
        row("Email").performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.MonicaLocal(3)), selected.value) }
    }

    @Test fun nestedKeePassGroupsShowLeafParentAndPreservePathIdentity() {
        selected.value = listOf(StorageTarget.KeePass(11, null))
        show(
            groups = listOf(
                KeePassGroupInfo("Shared", "Work/Shared", "11111111-1111-1111-1111-111111111111", depth = 1),
                KeePassGroupInfo("Shared", "Home/Shared", "22222222-2222-2222-2222-222222222222", depth = 1),
            ),
        )
        compose.onAllNodes(hasText("Shared") and !hasSetTextAction()).assertCountEquals(2)
        compose.onAllNodes(hasText("Work") and !hasSetTextAction()).assertCountEquals(1)
        compose.onAllNodes(hasText("Home") and !hasSetTextAction()).assertCountEquals(1)
        search("Home > Shared")
        compose.onAllNodes(hasText("Shared") and !hasSetTextAction()).assertCountEquals(1)
        row("Shared").performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.KeePass(11, "Home/Shared")), selected.value) }
    }

    @Test fun nestedMdbxFoldersHandleParentsOrphansCyclesAndPreserveFolderId() {
        selected.value = listOf(StorageTarget.Mdbx(22))
        show(
            mdbxFolders = listOf(
                MdbxStoredFolderEntry("family", null, "Family", "Family", 0),
                MdbxStoredFolderEntry("family-archive", "family", "Archive", "Family/Archive", 1),
                MdbxStoredFolderEntry("work", null, "Work", "Work", 0),
                MdbxStoredFolderEntry("work-archive", "work", "Archive", "Work/Archive", 1),
                MdbxStoredFolderEntry("orphan", "missing-parent", "Orphan", "Orphan", 2),
                MdbxStoredFolderEntry("cyc-a", "cyc-b", "Cycle A", "Cycle A", 3),
                MdbxStoredFolderEntry("cyc-b", "cyc-a", "Cycle B", "Cycle B", 4),
            ),
        )
        search("Orphan")
        row("Orphan").performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.Mdbx(22, "orphan")), selected.value) }
        search("Work/Archive")
        compose.onAllNodes(hasText("Archive") and !hasSetTextAction()).assertCountEquals(1)
        row("Archive").performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.Mdbx(22, "work-archive")), selected.value) }
    }

    @Test fun copyOnlyModeKeepsTheOnlyAllowedAction() {
        var received: UnifiedMoveAction? = null
        compose.setContent { MonicaTheme {
            UnifiedMoveToCategoryBottomSheet(true, {}, categories = listOf(Category(4, "Copy destination")),
                keepassDatabases = emptyList(), bitwardenVaults = emptyList(),
                getBitwardenFolders = { flowOf(emptyList()) }, getKeePassGroups = { flowOf(emptyList()) },
                allowMove = false, allowCopy = true,
                onTargetSelected = { target, action ->
                    assertEquals(UnifiedMoveCategoryTarget.MonicaCategory(4), target)
                    received = action
                })
        } }
        compose.waitUntil { compose.onAllNodesWithTag("transfer_confirm").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        compose.onNodeWithText(context.getString(R.string.move)).assertDoesNotExist()
        row("Copy destination").performClick()
        compose.onNodeWithTag("transfer_confirm").performClick()
        compose.runOnIdle { assertEquals(UnifiedMoveAction.COPY, received) }
    }

    @Test fun returningToSingleRetainsFirstTargetAndAllowsReplacingIt() {
        selected.value = listOf(StorageTarget.MonicaLocal(1), StorageTarget.KeePass(11, "Travel"))
        show()
        compose.onNodeWithText(context.getString(R.string.single_select)).performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.MonicaLocal(1)), selected.value) }
        chooseSource("Family MDBX")
        compose.runOnIdle { assertEquals(listOf(StorageTarget.Mdbx(22)), selected.value) }
        compose.onNodeWithText(context.getString(R.string.multi_select)).performClick()
        chooseSource("Work Bitwarden")
        compose.runOnIdle { assertEquals(setOf(StorageTarget.Mdbx(22), StorageTarget.Bitwarden(33, null)), selected.value.toSet()) }
    }

    @Test fun forcedMultiWithoutToggleOrLocalDoesNotExposeAnExtraMode() {
        selected.value = listOf(StorageTarget.KeePass(11, null))
        show(forceMulti = true, toggle = false, local = false)
        compose.onNodeWithText(context.getString(R.string.single_select)).assertDoesNotExist()
        compose.onNodeWithTag("storage_picker_sources").performClick()
        compose.onNodeWithText(context.getString(R.string.vault_monica_only)).assertDoesNotExist()
        row("Work Bitwarden").performClick()
        compose.onNodeWithTag("storage_picker_folders").performClick()
        compose.runOnIdle { assertEquals(setOf(StorageTarget.KeePass(11, null), StorageTarget.Bitwarden(33, null)), selected.value.toSet()) }
    }

    @Test fun largeFontAndInterfaceScaleKeepLongNamesAndConfirmationReachable() = longList(1.5f, 1.3f, true, false)
    @Test fun compactRtlKeepsLongNamesAndConfirmationReachable() = longList(1f, 0.9f, false, true)

    @Test fun searchingFortyDatabasesKeepsFolderSelectionAndBackReturnsToFolders() {
        val databases = (1L..40L).map { LocalKeePassDatabase(it, "Vault $it", "synthetic") }
        show(confirm = true, dbs = databases)
        row("Projects").performClick()
        compose.onNodeWithTag("storage_picker_sources").performClick()
        search("vAuLt 40")
        compose.runOnIdle { assertEquals(listOf(StorageTarget.MonicaLocal(2)), selected.value) }
        capture("database-search")
        row("Vault 40").performClick()
        compose.onNodeWithTag("storage_picker_search").assert(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("")))
        row("Travel").performClick()
        search("Travel")
        compose.onNodeWithTag("storage_picker_sources").performClick()
        search("no matching database")
        compose.onNodeWithText(context.getString(R.string.no_results)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.KeePass(40, "Travel")), selected.value); assertNull(confirmed) }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithTag("storage_picker_sources").assertIsDisplayed()
        compose.onNodeWithTag("storage_picker_search").assertTextContains("Travel")
        compose.runOnIdle { assertFalse(dismissed) }
        compose.onNodeWithTag("storage_picker_confirm").performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.KeePass(40, "Travel")), confirmed) }
    }

    @Test fun multipleDatabaseSearchKeepsSelectionsAcrossDifferentQueries() {
        show(forceMulti = true, confirm = true,
            dbs = (1L..40L).map { LocalKeePassDatabase(it, "Vault $it", "synthetic") })
        compose.onNodeWithTag("storage_picker_sources").performClick()
        search("Vault 35")
        row("Vault 35").performClick()
        compose.onNodeWithTag("storage_picker_folders").assertIsDisplayed()
        search("Vault 36")
        row("Vault 36").performClick()
        compose.runOnIdle { assertEquals(setOf(StorageTarget.MonicaLocal(1), StorageTarget.KeePass(35, null),
            StorageTarget.KeePass(36, null)), selected.value.toSet()) }
        compose.onNodeWithTag("storage_picker_folders").performClick()
        search("Travel")
        compose.onAllNodes(hasText("Travel") and !hasSetTextAction()).assertCountEquals(2)
        capture("multi-search-groups")
        compose.onAllNodes(hasText("Travel") and !hasSetTextAction())[0].performClick()
        compose.onNodeWithTag("storage_picker_confirm").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(setOf(StorageTarget.MonicaLocal(1), StorageTarget.KeePass(35, "Travel"),
            StorageTarget.KeePass(36, null)), confirmed!!.toSet()) }
    }

    @Test fun moveSearchMatchesParentPathAndConfirmsItsOriginalIdentity() {
        var received: UnifiedMoveCategoryTarget? = null
        compose.setContent { MonicaTheme {
            UnifiedMoveToCategoryBottomSheet(true, {},
                categories = (1L..80L).map { Category(it, "Branch $it/Destination") },
                keepassDatabases = emptyList(), bitwardenVaults = emptyList(),
                getBitwardenFolders = { flowOf(emptyList()) }, getKeePassGroups = { flowOf(emptyList()) },
                onTargetSelected = { target, _ -> received = target })
        } }
        compose.waitUntil { compose.onAllNodesWithTag("transfer_confirm").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        search("Branch 75")
        row("Destination").performClick()
        search("not a folder")
        compose.onNodeWithText(context.getString(R.string.no_results)).assertIsDisplayed()
        compose.onNodeWithTag("transfer_confirm").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(UnifiedMoveCategoryTarget.MonicaCategory(75), received) }
    }

    @Test fun movingDeepFolderAtLargeScaleKeepsIdentityAndConfirmationVisible() {
        val folder = "Destination with a complete readable name"
        val parent = (1..10).joinToString("/") { "Level $it" }
        var received: UnifiedMoveCategoryTarget? = null
        var operation: UnifiedMoveAction? = null
        var density = 0f
        compose.setContent {
            density = LocalDensity.current.density * 1.3f
            CompositionLocalProvider(LocalDensity provides Density(density, 1.5f)) {
                MonicaTheme(darkTheme = true) {
                    UnifiedMoveToCategoryBottomSheet(true, {},
                        categories = listOf(Category(99, "$parent/$folder")),
                        keepassDatabases = keepass, mdbxDatabases = mdbx, bitwardenVaults = vaults,
                        getBitwardenFolders = { flowOf(emptyList()) }, getKeePassGroups = { flowOf(emptyList()) },
                        allowCopy = true, onTargetSelected = { target, action -> received = target; operation = action })
                }
            }
        }
        compose.waitUntil { compose.onAllNodesWithTag("transfer_confirm").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        row(folder)
        compose.onNodeWithText(folder, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val layouts = mutableListOf<TextLayoutResult>(); action(layouts)
            val layout = layouts.single()
            assertEquals(1.5f, layout.layoutInput.density.fontScale, .001f)
            assertEquals(density, layout.layoutInput.density.density, .001f)
            assertFalse(layout.hasVisualOverflow)
        }
        row(folder).performClick()
        compose.onNodeWithTag("transfer_action_copy").performClick()
        capture("move-deep-large")
        compose.onNodeWithTag("transfer_confirm").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(UnifiedMoveCategoryTarget.MonicaCategory(99), received)
            assertEquals(UnifiedMoveAction.COPY, operation)
        }
    }

    private fun longList(font: Float, scale: Float, dark: Boolean, rtl: Boolean) {
        // Force wrapping even on a wide MuMu viewport at the compact density.
        val name = "Synthetic shared database with a long complete display name ".repeat(3).trim()
        val density = show(confirm = true, font = font, scale = scale, dark = dark, rtl = rtl,
            dbs = listOf(LocalKeePassDatabase(11, name, "synthetic")),
            categories = (1L..80L).map { Category(it, "Folder $it with a readable full name") })
        val modes = listOf(R.string.single_select, R.string.multi_select).map {
            compose.onNodeWithText(context.getString(it))
        }
        assertEquals(modes[0].fetchSemanticsNode().boundsInRoot.width,
            modes[1].fetchSemanticsNode().boundsInRoot.width, 2f)
        capture(if (rtl) "modes-compact-rtl" else "modes-large-dark")
        for (label in listOf(R.string.single_select, R.string.multi_select)) {
            compose.onNodeWithText(context.getString(label), useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                    val layouts = mutableListOf<TextLayoutResult>(); action(layouts)
                    assertTrue("Mode label must not break into a tall narrow column", layouts.single().lineCount <= 2)
                    val layout = layouts.single()
                    assertFalse("Mode overflow: ${layout.layoutInput.text}, size=${layout.size}, " +
                        "width=${layout.didOverflowWidth}, height=${layout.didOverflowHeight}, " +
                        "lines=${layout.lineCount}, lastBottom=${layout.getLineBottom(layout.lineCount - 1)}", layout.hasVisualOverflow)
                }
        }
        compose.onNodeWithTag("storage_picker_sources").performClick()
        row(name).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val layouts = mutableListOf<TextLayoutResult>(); action(layouts)
            val layout = layouts.single()
            assertEquals(font, layout.layoutInput.density.fontScale, .001f)
            assertEquals(density, layout.layoutInput.density.density, .001f)
            // RTL paragraphs may retain a wider constraint than the measured text node.
            // Verify real glyph bounds and complete character coverage instead.
            assertEquals(layout.layoutInput.text.length, layout.getLineEnd(layout.lineCount - 1, visibleEnd = false))
            for (line in 0 until layout.lineCount) {
                assertFalse(layout.isLineEllipsized(line))
                assertTrue("Left glyph bound: ${layout.getLineLeft(line)}", layout.getLineLeft(line) >= -1f)
                assertTrue("Right glyph bound: ${layout.getLineRight(line)} > ${layout.size.width}", layout.getLineRight(line) <= layout.size.width + 1f)
                assertTrue(layout.getLineTop(line) >= -1f)
                assertTrue(layout.getLineBottom(line) <= layout.size.height + 1f)
            }
            assertTrue(layout.lineCount > 1)
        }
        capture(if (rtl) "compact-rtl" else "large-dark")
        compose.onNodeWithTag("storage_picker_folders").performClick()
        search("Folder 80")
        row("Folder 80 with a readable full name").performClick()
        capture(if (rtl) "folders-compact-rtl" else "folders-large-dark")
        compose.onNodeWithText(context.getString(R.string.confirm)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(StorageTarget.MonicaLocal(80)), confirmed) }
    }
}
