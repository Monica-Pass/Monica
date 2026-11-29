package takagi.ru.monica.ui

import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.MainActivity
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.*
import takagi.ru.monica.utils.SettingsManager
import uniffi.mdbx_ffi.*
import uniffi.mdbx_ffi.MdbxTigaMode
import java.util.UUID

/** Real phone list -> MainActivity route -> detail. No replacement host or prewarmed first click. */
class MdbxMainNavigationTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun actualListNavigationKeepsWarmHandleAndReadsCurrentNativeContent(): Unit = runBlocking {
        check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        val settings = SettingsManager(context)
        settings.updateQuickSetupCompleted(true)
        settings.updateLanguage(Language.ENGLISH)
        settings.updateBiometricEnabled(false)
        settings.updateAutoLockMinutes(5)
        settings.updateVaultOverviewEnabled(false)
        settings.updatePasswordGroupMode("none")
        settings.updateIconCardsEnabled(false)
        BottomNavContentTab.entries.forEach { settings.updateBottomNavVisibility(it, it == BottomNavContentTab.PASSWORDS) }
        val title = "MDBX navigation fixture"
        // Other integration tests may retain detached KDBX mirrors. Keep this native object distinct.
        val payload = LOGIN.replace("https://native.example", "https://navigation.example.test").dropLast(1) + ",\"password_group_id\":\"navigation-group\"}"
        val f = fixture(payload = payload, mode = MdbxTigaMode.MULTI)
        val peer = openVault(f.file.path, vaultPassword, "navigation-fixture")
        try { peer.executeWriteOperation(UUID.randomUUID().toString(), "unrelated", listOf(
            MdbxWriteCommand.UpdateEntry(f.objectId, f.folderId, "login", title, payload)
        ) + (0 until 40).map { index ->
            MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "ZZ unrelated $index", LOGIN)
        }) } finally { peer.close() }
        val id = database.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = title,
            username = "native-user", website = "https://navigation.example.test", password = "",
            mdbxDatabaseId = f.databaseId, mdbxFolderId = f.folderId, replicaGroupId = f.objectId))
        val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
        SessionManager.markLocked()
        fun waitFor(matcher: SemanticsMatcher) {
            try {
                compose.waitUntil(30_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
            } catch (error: Throwable) {
                InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
                    putString("stream", "SYNTHETIC_NAV_FAILURE " + matcher.description + "\n" + compose.onRoot().printToString().take(20_000))
                })
                throw error
            }
        }
        fun detailReady() = hasContentDescription(context.getString(R.string.show)) and
            hasAnyAncestor(hasTestTag("detail_password_$id"))
        fun clickListCard() {
            // The merged tree can fold this text into the outer collapse-groups target.
            // Tap the actual visible title in the unmerged tree, like a user's finger.
            val cardTitle = hasText(title) and hasAnyAncestor(hasTestTag("keepass-retained-list"))
            compose.waitUntil(30_000) {
                compose.onAllNodes(cardTitle, useUnmergedTree = true).fetchSemanticsNodes().size == 1
            }
            compose.onNode(cardTitle, useUnmergedTree = true).assertIsDisplayed().performTouchInput { click() }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("Batch328-synthetic-master!")
            compose.onNode(hasSetTextAction()).performImeAction()
            waitFor(hasText(title))
            // List construction may have opened the vault; explicitly test a cold handle too.
            Mdbx2NativeReadSessions.clear()
            var previous: MdbxVault? = null
            val retained = mutableListOf<Boolean>()
            repeat(3) { sample ->
                waitFor(hasText(title))
                val started = SystemClock.elapsedRealtimeNanos()
                clickListCard()
                waitFor(detailReady())
                val elapsed = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
                compose.onNodeWithTag("detail_password_$id").assertIsDisplayed()
                compose.onAllNodesWithText("native-secret").assertCountEquals(0)
                // The timing ends at selected content. Let group reads finish before comparing idle
                // handles: backing out during disclosure must cancel/close that in-flight handle.
                compose.waitUntil(30_000) {
                    compose.onAllNodesWithText(context.getString(R.string.mdbx_detail_group_loading)).fetchSemanticsNodes().isEmpty()
                }
                compose.onAllNodesWithText(context.getString(R.string.mdbx_detail_group_incomplete)).assertCountEquals(0)
                // Borrow metadata only, after measurement; the first click has no artificial warmup.
                val current = sessions.withNativeReadVault(f.databaseId) { _, vault -> vault }
                if (previous != null) retained += previous === current
                previous = current
                InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
                    putString("stream", "MDBX_MAIN_NAV sample=$sample cold=${sample == 0} contentMs=$elapsed retained=${retained.lastOrNull()}\n")
                })
                Espresso.pressBack()
                // The outgoing detail title and the list card share text. Wait for route removal,
                // otherwise the next click can hit the disappearing title instead of the list.
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag("detail_password_$id").fetchSemanticsNodes().isEmpty()
                }
            }
            assertTrue("Real navigation must reuse the still-authorized native connection", retained.all { it })
            // Returning from the real editor must re-read the saved object, not the route's old snapshot.
            clickListCard()
            waitFor(detailReady())
            compose.onNodeWithContentDescription(context.getString(R.string.edit)).performClick()
            val username = hasSetTextAction() and hasText("native-user")
            waitFor(username)
            compose.onNode(username).performScrollTo().performTextReplacement("edited-native-user")
            Espresso.closeSoftKeyboard()
            compose.onNodeWithTag("password_editor_save").assertIsEnabled().performClick()
            waitFor(hasText("edited-native-user") and !hasSetTextAction())
            waitFor(detailReady())
            sessions.withNativeReadVault(f.databaseId) { _, vault ->
                assertTrue(readMdbxNativeObject(vault, f.objectId).payload.contains("edited-native-user"))
            }
            compose.onNodeWithContentDescription(context.getString(R.string.edit)).performClick()
            waitFor(hasSetTextAction() and hasText("edited-native-user"))
            compose.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
            waitFor(detailReady())
            compose.onNodeWithText("edited-native-user").assertIsDisplayed()
            Espresso.pressBack()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("detail_password_$id").fetchSemanticsNodes().isEmpty() }
            // An externally modified object must not be served from a stale presentation cache.
            replace(f, payload = payload.replace("native-user", "external-native-user"))
            clickListCard()
            waitFor(hasText("external-native-user"))
            compose.runOnIdle { SessionManager.markLocked(); Mdbx2NativeReadSessions.clear() }
            waitFor(hasSetTextAction())
            compose.onAllNodesWithText("external-native-user").assertCountEquals(0)
        }
    }
}
