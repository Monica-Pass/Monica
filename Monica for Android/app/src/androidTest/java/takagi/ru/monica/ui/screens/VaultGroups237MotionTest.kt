package takagi.ru.monica.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.KeePassStorageLocation
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.data.MdbxUnlockMethod
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.KeePassUriPermissionState

class VaultGroups237MotionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun stableWindow() {
        compose.awaitVaultPortraitHost()
    }

    private fun string(resId: Int): String = compose.activity.getString(resId)

    private fun parseProgress(tag: String): Float {
        return compose.onNodeWithTag(tag)
            .fetchSemanticsNode()
            .config[VaultMotionProgress]
    }

    @Test
    fun localVaultSpringsAnimateEvenWhenGlobalLookaheadReduceAnimationsIsTrue() {
        val animationsEnabled = mutableStateOf(true)
        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides animationsEnabled.value,
                ) {
                    Column {
                        DatabaseManagementExpandableSection(
                            title = "Crypto",
                            toggleModifier = Modifier.testTag("decoupled_toggle"),
                            bodyModifier = Modifier.testTag("decoupled_body"),
                        ) {
                            Box(Modifier.fillMaxWidth().height(140.dp).testTag("decoupled_inner"))
                        }
                        Text("Below", Modifier.testTag("decoupled_below"))
                    }
                }
            }
        }

        val collapsedTop = compose.onNodeWithTag("decoupled_below").fetchSemanticsNode().boundsInRoot.top
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("decoupled_toggle").performClick()
        compose.mainClock.advanceTimeBy(80)

        val midProgress = parseProgress("decoupled_toggle")
        val midTop = compose.onNodeWithTag("decoupled_below").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Local vault springs must animate under LocalReduceAnimations=true (progress=$midProgress)", midProgress > 0.05f && midProgress < 0.95f)
        assertTrue("Following sibling must move smoothly on intermediate frames", midTop > collapsedTop + 4f)

        compose.mainClock.advanceTimeBy(1_200)
        val expandedTop = compose.onNodeWithTag("decoupled_below").fetchSemanticsNode().boundsInRoot.top
        assertTrue(expandedTop > midTop + 4f)

        // Turning off LocalExpansionAnimationsEnabled snaps immediately.
        compose.runOnIdle { animationsEnabled.value = false }
        compose.onNodeWithTag("decoupled_toggle").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(collapsedTop, compose.onNodeWithTag("decoupled_below").fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.onNodeWithTag("decoupled_inner").assertDoesNotExist()
    }

    @Test
    fun keePassCreateRisingSheetEntersThroughIntermediateFramesAndUnmountsFormImmediatelyOnBack() {
        var isFormOpen by mutableStateOf(false)
        var sessionId by mutableLongStateOf(0L)
        var dismissedCount = 0

        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides true,
                ) {
                    KeePassCreateMotionHost(
                        isFormPage = isFormOpen,
                        formSessionId = sessionId,
                        launchedFromSheet = true,
                        managerContent = {
                            Box(Modifier.fillMaxSize().testTag("manager_root")) {
                                Button(
                                    onClick = {
                                        sessionId++
                                        isFormOpen = true
                                    },
                                    modifier = Modifier.testTag("open_create_btn"),
                                ) {
                                    Text("Open Create")
                                }
                            }
                        },
                        formContent = {
                            CreateKeePassDatabaseScreen(
                                onDismiss = {
                                    dismissedCount++
                                    isFormOpen = false
                                },
                                onGenerateKeyFile = { _, done -> done(false) },
                                onCreate = { _, _, _, _, _, _, _ -> },
                            )
                        },
                    )
                }
            }
        }

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("open_create_btn").performClick()
        compose.mainClock.advanceTimeBy(64)

        val enterProgress = parseProgress("keepass_create_motion_surface")
        assertTrue("Rising sheet must render intermediate enter progress (got $enterProgress)", enterProgress > 0.05f && enterProgress < 0.96f)
        // Receding manager is removed from accessibility while form is open.
        compose.onNodeWithTag("open_create_btn").assertDoesNotExist()

        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithTag("keepass_create_page").assertIsDisplayed()

        // Enter sensitive inputs into the real production form.
        compose.onNodeWithText(string(R.string.database_name)).performTextInput("VaultAlpha")
        compose.onNodeWithText(string(R.string.database_password)).performTextInput("Secret#123")
        compose.mainClock.advanceTimeBy(64)

        // Dismiss via top bar back button: form must unmount on frame 0 while veil glides out.
        compose.onNodeWithContentDescription(string(R.string.go_back)).performClick()
        compose.mainClock.advanceTimeByFrame()

        assertEquals(1, dismissedCount)
        compose.onNodeWithTag("keepass_create_page").assertDoesNotExist()
        compose.onNodeWithTag("keepass_create_motion_surface").assertDoesNotExist()
        compose.onNodeWithText("VaultAlpha").assertDoesNotExist()
        compose.onNodeWithTag("open_create_btn").assertIsDisplayed()

        compose.mainClock.advanceTimeBy(48)
        val veilProgress = parseProgress("keepass_create_motion_veil")
        assertTrue("Subtle exit veil must animate smoothly on return (got $veilProgress)", veilProgress > 0.02f && veilProgress < 0.95f)

        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithTag("keepass_create_motion_veil").assertDoesNotExist()

        // Re-entering with incremented sessionId must mount a fresh empty form.
        compose.onNodeWithTag("open_create_btn").performClick()
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithTag("keepass_create_page").assertIsDisplayed()
        compose.onNodeWithText("VaultAlpha").assertDoesNotExist()
    }

    @Test
    fun keePassCreateRisingSheetSnapsImmediatelyWithoutVeilOnLockAndReducedMotion() {
        var isFormOpen by mutableStateOf(true)
        var forceImmediate by mutableStateOf(false)
        var animationsEnabled by mutableStateOf(true)

        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides animationsEnabled,
                ) {
                    KeePassCreateMotionHost(
                        isFormPage = isFormOpen,
                        formSessionId = 1L,
                        forceImmediateDismiss = forceImmediate,
                        managerContent = { Text("ManagerList", Modifier.testTag("lock_manager")) },
                        formContent = { Text("SensitiveForm", Modifier.testTag("lock_form")) },
                    )
                }
            }
        }

        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithTag("lock_form").assertIsDisplayed()

        // Lock dismiss must snap immediately with zero exit veil.
        compose.runOnIdle {
            forceImmediate = true
            isFormOpen = false
        }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("lock_form").assertDoesNotExist()
        compose.onNodeWithTag("keepass_create_motion_veil").assertDoesNotExist()
        compose.onNodeWithTag("lock_manager").assertIsDisplayed()

        // Reduced motion enter/exit also skips exit veil.
        compose.runOnIdle {
            animationsEnabled = false
            forceImmediate = false
            isFormOpen = true
        }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("lock_form").assertIsDisplayed()

        compose.runOnIdle { isFormOpen = false }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("keepass_create_motion_veil").assertDoesNotExist()
        compose.onNodeWithTag("lock_manager").assertIsDisplayed()
    }

    @Test
    fun keePassSourceSheetOverlayHandoffFiresCreateAndBlocksClicksWhenNonInteractive() {
        var visible by mutableStateOf(true)
        var interactive by mutableStateOf(true)
        val events = mutableListOf<String>()

        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides true,
                ) {
                    val colors = MaterialTheme.colorScheme
                    DatabaseManagementSourceActionSheetOverlay(
                        visible = visible,
                        interactive = interactive,
                        title = string(R.string.storage_location),
                        sources = listOf(
                            DatabaseManagementSourceActionItem(
                                title = string(R.string.mdbx_ui_local_databases),
                                subtitle = "1",
                                icon = Icons.Default.Storage,
                                iconContainerColor = colors.primaryContainer,
                                iconContentColor = colors.onPrimaryContainer,
                                onOpen = { events += "local_open" },
                                onCreate = { events += "local_create" },
                                testTagPrefix = "keepass_local",
                            ),
                            DatabaseManagementSourceActionItem(
                                title = "WebDAV",
                                subtitle = "0",
                                icon = Icons.Default.CloudSync,
                                iconContainerColor = colors.secondaryContainer,
                                iconContentColor = colors.onSecondaryContainer,
                                onOpen = { events += "webdav_open" },
                                onCreate = { events += "webdav_create" },
                                testTagPrefix = "keepass_webdav",
                            ),
                            DatabaseManagementSourceActionItem(
                                title = "OneDrive",
                                subtitle = "0",
                                icon = Icons.Default.Cloud,
                                iconContainerColor = colors.tertiaryContainer,
                                iconContentColor = colors.onTertiaryContainer,
                                onOpen = { events += "onedrive_open" },
                                onCreate = { events += "onedrive_create" },
                                testTagPrefix = "keepass_onedrive",
                            ),
                        ),
                        onDismiss = { events += "dismiss" },
                    )
                }
            }
        }

        compose.onNodeWithTag("keepass_local_sheet_create").performClick()
        assertEquals(listOf("dismiss", "local_create"), events)

        // During Rising Sheet handoff, the overlay stays visible but non-interactive.
        compose.runOnIdle { interactive = false }
        compose.waitForIdle()
        compose.onNodeWithTag("keepass_local_sheet_create").assertDoesNotExist()
        compose.onNodeWithTag("keepass_source_sheet_overlay").assertExists()

        compose.runOnIdle { visible = false }
        compose.waitForIdle()
        compose.onNodeWithTag("keepass_source_sheet_overlay").assertDoesNotExist()
    }

    @Test
    fun keePassManagementCardExpansionMovesSiblingInLockstepAndShieldsCollapse() {
        val db1 = LocalKeePassDatabase(
            id = 1L,
            name = "Personal Vault",
            filePath = "/synthetic/personal.kdbx",
            storageLocation = KeePassStorageLocation.INTERNAL,
            isDefault = true,
        )
        val db2 = LocalKeePassDatabase(
            id = 2L,
            name = "Work Vault",
            filePath = "/synthetic/work.kdbx",
            storageLocation = KeePassStorageLocation.INTERNAL,
        )
        val browsed = mutableListOf<Long>()
        val detailed = mutableListOf<Long>()

        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides true,
                ) {
                    KeePassExpressiveManagementDashboard(
                        allDatabases = listOf(db1, db2),
                        selectedSource = null,
                        onSelectSource = {},
                        verificationStates = emptyMap(),
                        uriPermissionStates = emptyMap(),
                        permissionResolver = { KeePassUriPermissionState.READ_WRITE },
                        onReorder = {},
                        onOpenNativeManager = { browsed += it.id },
                        onOpenDatabaseDetail = { detailed += it.id },
                        onSyncRemote = {},
                        onResolveConflict = {},
                        onRepairPermission = {},
                        onSetDefault = {},
                        onRequestDelete = {},
                        onCreateForSource = {},
                        onOpenForSource = {},
                        onOpenAddSheet = {},
                        listState = rememberLazyListState(),
                    )
                }
            }
        }

        val initialGap = compose.onNodeWithTag("keepass_database_2").fetchSemanticsNode().boundsInRoot.top -
            compose.onNodeWithTag("keepass_database_1").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("Initial spacing between cards must be positive", initialGap >= 0f)

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("keepass_database_toggle_1").performClick()
        compose.mainClock.advanceTimeBy(80)

        val midProgress = parseProgress("keepass_database_toggle_1")
        assertTrue("Card expansion must render intermediate frames (got $midProgress)", midProgress > 0.05f && midProgress < 0.95f)
        val midGap = compose.onNodeWithTag("keepass_database_2").fetchSemanticsNode().boundsInRoot.top -
            compose.onNodeWithTag("keepass_database_1").fetchSemanticsNode().boundsInRoot.bottom
        assertEquals("Sibling card must track expanding card in exact pixel lockstep without overlap", initialGap, midGap, 2f)

        compose.mainClock.advanceTimeBy(1_200)
        // Expanded actions work normally.
        compose.onNodeWithTag("keepass_card_browse_1").performClick()
        compose.onNodeWithTag("keepass_card_details_1").performClick()
        assertEquals(listOf(1L), browsed)
        assertEquals(listOf(1L), detailed)

        // Collapsing immediately shields collapsing body from accessibility & touch while gliding shut.
        compose.onNodeWithTag("keepass_database_toggle_1").performClick()
        compose.mainClock.advanceTimeBy(64)
        val collapseProgress = parseProgress("keepass_database_toggle_1")
        assertTrue("Card collapse must animate smoothly (got $collapseProgress)", collapseProgress > 0.05f && collapseProgress < 0.95f)
        compose.onNodeWithTag("keepass_card_browse_1").assertDoesNotExist()
        val collapseGap = compose.onNodeWithTag("keepass_database_2").fetchSemanticsNode().boundsInRoot.top -
            compose.onNodeWithTag("keepass_database_1").fetchSemanticsNode().boundsInRoot.bottom
        assertEquals("Sibling card must track collapsing card in exact pixel lockstep", initialGap, collapseGap, 2f)

        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithTag("keepass_database_body_1").assertDoesNotExist()
    }

    @Test
    fun mdbxManagementCardExpansionMovesSiblingInLockstepAndShieldsCollapse() {
        val db1 = LocalMdbxDatabase(id = 10L, name = "MDBX Primary", filePath = "/synthetic/primary.mdbx", isDefault = true)
        val db2 = LocalMdbxDatabase(id = 20L, name = "MDBX Backup", filePath = "/synthetic/backup.mdbx")
        val opened = mutableListOf<Long>()

        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides true,
                ) {
                    MdbxExpressiveManagementDashboard(
                        allDatabases = listOf(db1, db2),
                        localDatabases = listOf(db1, db2),
                        webDavDatabases = emptyList(),
                        oneDriveDatabases = emptyList(),
                        selectedSource = null,
                        onSelectSource = {},
                        listState = rememberLazyListState(),
                        conflictCounts = emptyMap(),
                        diagnostics = emptyMap(),
                        onReorder = {},
                        onSync = {},
                        onSetDefault = {},
                        onDelete = {},
                        onMigrate = {},
                        onOpenDetails = { opened += it.id },
                        onOpenConflicts = {},
                        onOpenHealth = {},
                        onOpenSnapshots = {},
                        onOpenCommitHistory = {},
                        onOpenNative = {},
                        onCreateForSource = {},
                        onOpenForSource = {},
                        onOpenAddSheet = {},
                    )
                }
            }
        }

        val initialGap = compose.onNodeWithTag("mdbx_database_20").fetchSemanticsNode().boundsInRoot.top -
            compose.onNodeWithTag("mdbx_database_10").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(initialGap >= 0f)

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("mdbx_database_toggle_10").performClick()
        compose.mainClock.advanceTimeBy(80)

        val midProgress = parseProgress("mdbx_database_toggle_10")
        assertTrue("MDBX card expansion must animate smoothly (got $midProgress)", midProgress > 0.05f && midProgress < 0.95f)
        val midGap = compose.onNodeWithTag("mdbx_database_20").fetchSemanticsNode().boundsInRoot.top -
            compose.onNodeWithTag("mdbx_database_10").fetchSemanticsNode().boundsInRoot.bottom
        assertEquals("MDBX sibling card must glide in lockstep without overlap", initialGap, midGap, 2f)

        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText(string(R.string.mdbx_ui_database_information)).performClick()
        assertEquals(listOf(10L), opened)

        compose.onNodeWithTag("mdbx_database_toggle_10").performClick()
        compose.mainClock.advanceTimeBy(64)
        compose.onNodeWithText(string(R.string.mdbx_ui_database_information)).assertDoesNotExist()
        val collapseGap = compose.onNodeWithTag("mdbx_database_20").fetchSemanticsNode().boundsInRoot.top -
            compose.onNodeWithTag("mdbx_database_10").fetchSemanticsNode().boundsInRoot.bottom
        assertEquals("MDBX sibling card must track collapse in lockstep", initialGap, collapseGap, 2f)

        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithTag("mdbx_database_body_10").assertDoesNotExist()
    }

    @Test
    fun keePassAdvancedCryptoExpansionRevealsRealOptionsAndShieldsCollapse() {
        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides true,
                ) {
                    CreateKeePassDatabaseScreen(
                        onDismiss = {},
                        onGenerateKeyFile = { _, done -> done(false) },
                        onCreate = { _, _, _, _, _, _, _ -> },
                    )
                }
            }
        }

        compose.onNodeWithTag("keepass_create_advanced_toggle").performScrollTo()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("keepass_create_advanced_toggle").performClick()
        compose.mainClock.advanceTimeBy(80)

        val midProgress = parseProgress("keepass_create_advanced_toggle")
        assertTrue("Advanced crypto section must animate smoothly (got $midProgress)", midProgress > 0.05f && midProgress < 0.95f)

        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText(string(R.string.local_keepass_kdbx_version)).assertExists()
        compose.onNodeWithText(string(R.string.local_keepass_transform_rounds)).assertExists()

        // Collapse immediately shields inner fields from semantics and unmounts on settle.
        compose.onNodeWithTag("keepass_create_advanced_toggle").performClick()
        compose.mainClock.advanceTimeBy(64)
        compose.onNodeWithText(string(R.string.local_keepass_transform_rounds)).assertDoesNotExist()

        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithTag("keepass_create_advanced_body").assertDoesNotExist()
    }

    @Test
    fun mdbxUnlockMethodExpansionAnimatesSelectsAndCollapsesCleanly() {
        var method by mutableStateOf(MdbxUnlockMethod.MASTER_PASSWORD)

        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides true,
                ) {
                    MdbxUnlockMethodSection(
                        unlockMethod = method,
                        onUnlockMethodChange = { method = it },
                        includeDeviceKey = true,
                    )
                }
            }
        }

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("mdbx_unlock_method_toggle").performClick()
        compose.mainClock.advanceTimeBy(80)

        val midProgress = parseProgress("mdbx_unlock_method_toggle")
        assertTrue("MDBX unlock method section must animate smoothly (got $midProgress)", midProgress > 0.05f && midProgress < 0.95f)

        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithTag("mdbx_unlock_option_KEY_FILE").performClick()
        assertEquals(MdbxUnlockMethod.KEY_FILE, method)

        compose.mainClock.advanceTimeBy(64)
        // Collapsing immediately shields option rows from duplicate activation.
        compose.onNodeWithTag("mdbx_unlock_option_DEVICE_KEY").assertDoesNotExist()

        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithTag("mdbx_unlock_method_body").assertDoesNotExist()
    }

    @Test
    fun tigaSelectorRemovesBottomDescriptionAndAnimatesPaletteUnderMainActivityLocals() {
        var mode by mutableStateOf(MdbxTigaMode.SKY)
        var detents = 0

        compose.setContent {
            MonicaTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides true,
                ) {
                    MdbxTigaModeSelector(
                        selectedMode = mode,
                        onModeChange = { mode = it },
                        onDetent = { detents++ },
                    )
                }
            }
        }

        // Accepted Group 7 design removes the bottom description sentence.
        compose.onNodeWithText(string(R.string.mdbx_tiga_sky_desc)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.mdbx_tiga_multi_desc)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.mdbx_tiga_power_desc)).assertDoesNotExist()

        fun currentModeColor(): Int {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithTag("tiga_selected_mode").performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
                it(layouts)
            }
            return layouts.single().layoutInput.style.color.toArgb()
        }

        val skyColor = currentModeColor()
        assertEquals(0xFF7140C5.toInt(), skyColor)

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("tiga_mode_POWER").performClick()
        compose.mainClock.advanceTimeBy(140)
        assertEquals(MdbxTigaMode.POWER, mode)
        assertEquals(1, detents)
        compose.onNodeWithTag("tiga_selected_mode").assertTextEquals(MdbxTigaMode.POWER.label)

        val midColor = currentModeColor()
        assertNotEquals("Palette must animate smoothly instead of snapping under LocalReduceAnimations=true", skyColor, midColor)
        assertNotEquals("Palette must still be mid-transition at 140ms of 360ms tween", 0xFFAD2343.toInt(), midColor)

        compose.mainClock.advanceTimeBy(400)
        assertEquals(0xFFAD2343.toInt(), currentModeColor())
        assertFalse(mode == MdbxTigaMode.GLITTER)
    }
}
