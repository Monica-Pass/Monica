package takagi.ru.monica.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import takagi.ru.monica.navigation.monicaDestination as composable
import takagi.ru.monica.navigation.LocalCommitOnlyBack
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.ProjectCredentialGroup
import takagi.ru.monica.navigation.Screen
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.navigation.easyNotesScreenEnter
import takagi.ru.monica.ui.navigation.easyNotesScreenExit
import takagi.ru.monica.ui.screens.*
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.PasswordViewModel
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavHostController
import takagi.ru.monica.credentialexchange.TransferFixture

class PasswordDetailReturnTest {
    @get:Rule val compose = createComposeRule()

    @Test fun extensionsCanEnableAndDisableBackPreviews() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = takagi.ru.monica.utils.SettingsManager(context)
        val initial = runBlocking { store.settingsFlow.first() }
        assertFalse(AppSettings().predictiveBackEnabled)
        try {
            compose.setContent {
                val settings by store.settingsFlow.collectAsState(initial)
                val scope = rememberCoroutineScope()
                MaterialTheme {
                    ExtensionsScreen(onNavigateBack = {}, predictiveBackEnabled = settings.predictiveBackEnabled,
                        onPredictiveBackChange = { enabled -> scope.launch { store.updatePredictiveBack(enabled) } })
                }
            }
            val row = compose.onNodeWithText(context.getString(R.string.predictive_back)).performScrollTo()
            if (android.os.Build.VERSION.SDK_INT < 34) { row.assertIsNotEnabled(); return }
            if (initial.predictiveBackEnabled) row.performClick()
            row.assertIsOff().performClick()
            compose.waitUntil(5000) { compose.onAllNodes(isOn() and hasText(context.getString(R.string.predictive_back))).fetchSemanticsNodes().isNotEmpty() }
            assertTrue(runBlocking { store.settingsFlow.first().predictiveBackEnabled })
            row.performClick()
            compose.waitUntil(5000) { compose.onAllNodes(isOff() and hasText(context.getString(R.string.predictive_back))).fetchSemanticsNodes().isNotEmpty() }
            assertFalse(runBlocking { store.settingsFlow.first().predictiveBackEnabled })
        } finally { runBlocking { store.updatePredictiveBack(initial.predictiveBackEnabled) } }
    }

    @Test fun detailBackPreviewsListCancelsThenCommitsOnce() = checkTrip(Trip.DETAIL_GESTURE)

    @Test fun disabledBackDoesNotMountTheListBeforeCommit() = checkTrip(Trip.COMMIT_ONLY)

    private enum class Trip { COMMIT_ONLY, DETAIL_GESTURE, BACK, BITWARDEN_BACK, SAVE, CHANGE, FIELD, REMOVE, PREVIEW_REMOVE, LOCK, VAULT_LOCK }
    @Test fun twoBackTripsShowTheWholeGroupOnTheFirstReturningFrame() = checkTrip(Trip.BACK)
    @Test fun unlockedBitwardenAlsoReturnsWithoutAnEmptyFrame() = checkTrip(Trip.BITWARDEN_BACK)
    @Test fun savedTitleReturnsFromStorage() = checkTrip(Trip.SAVE)
    @Test fun changedRowsDoNotReplayTheOldDetail() = checkTrip(Trip.CHANGE)
    @Test fun changedCustomFieldsAloneDiscardTheOldDetail() = checkTrip(Trip.FIELD)
    @Test fun deletedItemReturnsToTheList() = checkTrip(Trip.REMOVE)
    @Test fun removingDetailDuringBackPreviewDoesNotPopEditorOnCancel() = checkTrip(Trip.PREVIEW_REMOVE)
    @Test fun appLockAndUnlockWhileEditingDiscardsTheDetail() = checkTrip(Trip.LOCK)
    @Test fun aBitwardenLockAloneDiscardsTheDetail() = checkTrip(Trip.VAULT_LOCK)

    private fun checkTrip(trip: Trip) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking { assertTrue(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is
            takagi.ru.monica.security.SecureStartupResult.Ready) }
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val security = SecurityManager(context)
        val wasUnlocked = SessionManager.isUnlocked.value
        SessionManager.markUnlocked()
        val fields = db.customFieldDao()
        val blocked = AtomicReference<CompletableDeferred<Unit>?>(null)
        val heldReads = AtomicInteger()
        val coldSibling = CompletableDeferred<Unit>()
        var siblingId = -1L
        val dao = object : CustomFieldDao by fields {
            override suspend fun getFieldsByEntryIdSync(entryId: Long): List<CustomField> {
                if (entryId == siblingId) coldSibling.await()
                blocked.get()?.let { heldReads.incrementAndGet(); it.await() }
                return fields.getFieldsByEntryIdSync(entryId)
            }
        }
        val model = PasswordViewModel(PasswordRepository(db.passwordEntryDao()), security,
            customFieldRepository = CustomFieldRepository(dao), strings = AppLocaleStringResolver(context))
        val group = java.util.UUID.randomUUID().toString()
        val bw = if (trip == Trip.BITWARDEN_BACK || trip == Trip.VAULT_LOCK) TransferFixture() else null
        val vault = bw?.let { fixture -> runBlocking {
            val id = fixture.bitwarden().databaseId
            db.bitwardenVaultDao().insert(requireNotNull(fixture.db.bitwardenVaultDao().getVaultById(id)))
            id
        } }
        val title = "Return fixture"
        val ids = runBlocking { ProjectCredentialGroup.rows(listOf(
            ProjectCredentialGroup.Group(username = "First synthetic"),
            ProjectCredentialGroup.Group(username = "Second synthetic", otp = "JBSWY3DPEHPK3PXP"),
        )).map { row ->
            val id = db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = title, username = row.username,
                password = security.encryptData("fixture"), website = "", passwordGroupId = group,
                bitwardenVaultId = vault, bitwardenCipherId = vault?.let { java.util.UUID.randomUUID().toString() },
                authenticatorKey = row.otp.takeIf { it.isNotBlank() }?.let(security::encryptData).orEmpty()))
            fields.insert(CustomField(entryId = id, title = ProjectCredentialGroup.FIELD, value = row.metadata.forProject(group).raw.toString()))
            id
        } }
        siblingId = ids.last()
        val detailMounted = AtomicBoolean()
        lateinit var nav: NavHostController
        lateinit var activity: ComponentActivity
        try {
            compose.setContent {
                nav = rememberNavController()
                activity = LocalActivity.current as ComponentActivity
                CompositionLocalProvider(LocalCommitOnlyBack provides nav.takeIf { trip == Trip.COMMIT_ONLY },
                    LocalUiSecurityManager provides security,
                    LocalPasswordEditorOpenings provides rememberPasswordEditorOpenings(),
                    LocalDensity provides Density(LocalDensity.current.density * 0.7f)) {
                    MaterialTheme {
                        NavHost(nav, "list") {
                            composable("list") {
                                TextButton(onClick = { nav.navigate(Screen.PasswordDetail.createRoute(ids.first())) }) { Text("Open return fixture") }
                            }
                            composable(Screen.PasswordDetail.route, enterTransition = { easyNotesScreenEnter() },
                                exitTransition = { easyNotesScreenExit() }, popEnterTransition = { easyNotesScreenEnter() }) {
                                DisposableEffect(Unit) { detailMounted.set(true); onDispose { detailMounted.set(false) } }
                                // The test dispatcher can resume a suspended Room read on its worker.
                                PasswordDetailDestination(model, ids.first(), onUnavailable = {
                                    activity.runOnUiThread { nav.popBackStack() }
                                }, redirect = { false }) { read ->
                                    PasswordDetailScreen(model, passwordId = ids.first(), biometricEnabled = false, initialSnapshot = read,
                                        onNavigateBack = { nav.popBackStack() }, onEditPassword = { id -> nav.navigate(Screen.AddEditPassword.createRoute(id)) })
                                }
                            }
                            composable(Screen.AddEditPassword.route, arguments = listOf(navArgument("initialType") {
                                type = NavType.StringType; nullable = true; defaultValue = null
                            }), enterTransition = { easyNotesScreenEnter() }, exitTransition = { easyNotesScreenExit() },
                                popExitTransition = { easyNotesScreenExit() }) {
                                AddEditPasswordScreen(model, passwordId = ids.first(), onSaveCompleted = { nav.passwordDetailWasSaved() },
                                    onNavigateBack = { nav.popBackStack() })
                            }
                        }
                    }
                }
            }
            val first = hasTestTag("detail_account_${ids.first()}")
            val second = hasTestTag("detail_account_${ids.last()}")
            val owned = hasTestTag("password_authenticator_card") and hasAnyAncestor(second)
            compose.onNodeWithText("Open return fixture").performClick()
            compose.waitUntil(20000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithText(title).onFirst().assertIsDisplayed()
            compose.onNode(hasTestTag("password_authenticator_card") and hasAnyAncestor(first)).assertDoesNotExist()
            coldSibling.complete(Unit)
            compose.waitUntil(20000) { compose.onAllNodes(owned).fetchSemanticsNodes().isNotEmpty() }
            fun capture(label: String) {
                if (trip != Trip.BACK || InstrumentationRegistry.getArguments().getString("captureEditor") != "true") return
                java.io.File(context.filesDir, "detail-return-$label.png").outputStream().use {
                    compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            if (trip == Trip.DETAIL_GESTURE || trip == Trip.COMMIT_ONLY) {
                val dispatcher = activity.onBackPressedDispatcher
                val detail = compose.runOnIdle { nav.currentBackStackEntry }
                for (edge in listOf(BackEventCompat.EDGE_LEFT, BackEventCompat.EDGE_RIGHT)) {
                    compose.runOnUiThread {
                        dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, edge))
                        dispatcher.dispatchOnBackProgressed(BackEventCompat(100f, 100f, .5f, edge))
                    }
                    if (trip == Trip.COMMIT_ONLY) {
                        compose.waitForIdle()
                        compose.onNodeWithText("Open return fixture").assertDoesNotExist()
                        compose.onNode(owned).assertIsDisplayed()
                    } else compose.waitUntil(5000) { compose.onAllNodesWithText("Open return fixture").fetchSemanticsNodes().isNotEmpty() }
                    compose.runOnIdle { assertSame(detail, nav.currentBackStackEntry) }
                    if (edge == BackEventCompat.EDGE_LEFT) {
                        compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
                        compose.waitForIdle()
                        compose.onNodeWithText("Open return fixture").assertDoesNotExist()
                        compose.onNode(owned).assertIsDisplayed()
                        compose.runOnIdle { assertSame(detail, nav.currentBackStackEntry) }
                    } else {
                        compose.runOnUiThread { dispatcher.onBackPressed() }
                        compose.waitForIdle()
                        compose.onNodeWithText("Open return fixture").assertIsDisplayed()
                        compose.onNode(owned).assertDoesNotExist()
                        compose.runOnIdle { assertEquals("list", nav.currentDestination?.route) }
                    }
                }
                return
            }
            capture("before")
            val top = compose.onNode(owned).fetchSemanticsNode().boundsInRoot.top
            val account = compose.onNode(second).fetchSemanticsNode().boundsInRoot
            fun checkAccountLayout(): Float {
                compose.onNode(first).assertIsDisplayed()
                val bounds = compose.onNode(second).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                val code = compose.onNode(owned).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                // The whole page scales in. Its code must not move relative to the account card.
                assertEquals("Code shifted within its account", top - account.top,
                    (code.top - bounds.top) * account.width / bounds.width, 1f)
                return bounds.width
            }
            repeat(2) { cycle ->
                compose.onAllNodesWithContentDescription(context.getString(R.string.edit)).onFirst().performClick()
                compose.waitUntil(20000) { !detailMounted.get() &&
                    compose.onAllNodes(hasTestTag("password_editor_save") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
                if (trip == Trip.PREVIEW_REMOVE) {
                    val dispatcher = activity.onBackPressedDispatcher
                    val editor = compose.runOnIdle { requireNotNull(nav.currentBackStackEntry) }
                    compose.runOnUiThread {
                        dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT))
                        dispatcher.dispatchOnBackProgressed(BackEventCompat(100f, 100f, .5f, BackEventCompat.EDGE_LEFT))
                    }
                    compose.waitUntil(15000) { compose.onAllNodes(owned).fetchSemanticsNodes().isNotEmpty() }
                    runBlocking {
                        val dao = db.passwordEntryDao()
                        dao.deletePasswordEntry(requireNotNull(dao.getPasswordEntryById(ids.first())))
                    }
                    compose.waitUntil(15000) { compose.onAllNodes(first).fetchSemanticsNodes().isEmpty() }
                    compose.onNode(owned).assertDoesNotExist()
                    compose.runOnIdle { assertSame(editor, nav.currentBackStackEntry) }
                    compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
                    compose.waitForIdle()
                    compose.onNodeWithTag("password_content_editor").assertIsDisplayed()
                    compose.runOnIdle { assertSame(editor, nav.currentBackStackEntry) }
                    compose.runOnUiThread { dispatcher.onBackPressed() }
                    compose.waitUntil(15000) { compose.onAllNodesWithText("Open return fixture").fetchSemanticsNodes().isNotEmpty() }
                    compose.runOnIdle { assertEquals("list", nav.currentDestination?.route) }
                    return
                }
                if (trip == Trip.SAVE) {
                    compose.onNodeWithTag("password_content_editor").performScrollToNode(hasTestTag("password_editor_title"))
                    compose.onNodeWithTag("password_editor_title").performTextReplacement("Saved return")
                    compose.onNodeWithTag("password_editor_save").performClick()
                    compose.waitUntil(20000) { compose.onAllNodesWithText("Saved return").fetchSemanticsNodes().isNotEmpty() &&
                        compose.onAllNodes(owned).fetchSemanticsNodes().isNotEmpty() }
                    compose.onNodeWithText(title).assertDoesNotExist()
                    assertEquals("Saved return", runBlocking { db.passwordEntryDao().getPasswordEntryById(ids.first())?.title })
                    return
                }
                if (trip in setOf(Trip.REMOVE, Trip.CHANGE, Trip.FIELD, Trip.LOCK, Trip.VAULT_LOCK)) {
                    val state = compose.runOnIdle { ViewModelProvider(nav.getBackStackEntry(Screen.PasswordDetail.route))[PasswordDetailEntryState::class.java] }
                    assertNotNull("Only a complete detail is eligible", compose.runOnIdle { state.resume(ids.first()).getOrNull() })
                    runBlocking {
                        val row = requireNotNull(db.passwordEntryDao().getPasswordEntryById(ids.first()))
                        when (trip) {
                            Trip.REMOVE -> db.passwordEntryDao().deletePasswordEntry(row)
                            Trip.CHANGE -> db.passwordEntryDao().updatePasswordEntry(row.copy(title = "Changed outside editor"))
                            Trip.FIELD -> fields.insert(CustomField(entryId = row.id, title = "External field", value = "External value"))
                            Trip.VAULT_LOCK -> takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(context).forceLock(requireNotNull(vault))
                            Trip.LOCK -> { SessionManager.markLocked(); SessionManager.markUnlocked() }
                            else -> Unit
                        }
                    }
                    compose.waitUntil(15000) { compose.runOnIdle { state.resume(ids.first()).getOrNull() == null } }
                    blocked.set(CompletableDeferred())
                    compose.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }
                    compose.waitUntil(15000) { compose.onAllNodesWithTag("password_content_editor").fetchSemanticsNodes().isEmpty() }
                    compose.onNode(first).assertDoesNotExist()
                    blocked.getAndSet(null)?.complete(Unit)
                    if (trip == Trip.CHANGE) {
                        compose.waitUntil(20000) { compose.onAllNodesWithText("Changed outside editor").fetchSemanticsNodes().isNotEmpty() &&
                            compose.onAllNodes(owned).fetchSemanticsNodes().isNotEmpty() }
                    } else if (trip == Trip.FIELD) {
                        compose.waitUntil(20000) { compose.onAllNodes(owned).fetchSemanticsNodes().isNotEmpty() }
                        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("External value"))
                        compose.onNodeWithText("External value").assertIsDisplayed()
                    } else compose.waitUntil(15000) { compose.onAllNodesWithText("Open return fixture").fetchSemanticsNodes().isNotEmpty() }
                    return
                }
                val reads = heldReads.get()
                blocked.set(CompletableDeferred())
                compose.mainClock.autoAdvance = false
                try {
                    if (cycle == 0) compose.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
                    else {
                        val dispatcher = activity.onBackPressedDispatcher
                        compose.runOnUiThread {
                            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT))
                            dispatcher.dispatchOnBackProgressed(BackEventCompat(24f, 100f, .4f, BackEventCompat.EDGE_LEFT))
                        }
                        compose.mainClock.advanceTimeBy(64)
                        compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
                        compose.mainClock.advanceTimeBy(400)
                        compose.onNodeWithTag("password_content_editor").assertIsDisplayed()
                        compose.runOnUiThread {
                            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT))
                            dispatcher.dispatchOnBackProgressed(BackEventCompat(90f, 100f, .8f, BackEventCompat.EDGE_LEFT))
                            dispatcher.onBackPressed()
                        }
                    }
                    var ticks = 0
                    while (!detailMounted.get() && ticks++ < 6) {
                        compose.onNodeWithTag("password_content_editor").assertIsDisplayed()
                        compose.mainClock.advanceTimeByFrame()
                    }
                    assertTrue("Back must return even while reads are paused", detailMounted.get())
                    val firstWidth = checkAccountLayout()
                    compose.mainClock.advanceTimeBy(64)
                    val middleWidth = checkAccountLayout()
                    if (cycle == 0) {
                        assertTrue("Detail must scale in: $firstWidth -> $middleWidth -> ${account.width}",
                            firstWidth < middleWidth && middleWidth < account.width)
                        capture("back-middle")
                    }
                    compose.mainClock.advanceTimeBy(240)
                    compose.onNodeWithTag("password_content_editor").assertDoesNotExist()
                    assertEquals(account.width, checkAccountLayout(), 1f)
                    assertEquals("Code moved on Back #${cycle + 1}", top, compose.onNode(owned).fetchSemanticsNode().boundsInRoot.top, 1f)
                    compose.waitUntil(10000) { heldReads.get() > reads }
                    capture(if (cycle == 0) "toolbar" else "gesture")
                } finally { blocked.getAndSet(null)?.complete(Unit); compose.mainClock.autoAdvance = true }
            }
        } finally {
            coldSibling.complete(Unit)
            blocked.getAndSet(null)?.complete(Unit)
            model.viewModelScope.cancel()
            if (!wasUnlocked) SessionManager.markLocked()
            db.close()
            bw?.let { runBlocking { it.close() } }
        }
    }
}
