package takagi.ru.monica

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.autofill_ng.AutofillFlowInstrumentedTest
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.*
import takagi.ru.monica.ui.securitycenter.PasskeyOverviewCard
import java.io.File
import java.util.UUID

class P1DeviceTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var security: SecurityManager

    @Before fun unlockIsolatedFixture() {
        Assume.assumeTrue(context.packageName in setOf("takagi.ru.monica.identitymain334.m3e",
            "takagi.ru.monica.fdroid.rustlab010212.pickertest") &&
            InstrumentationRegistry.getArguments().getString("identityTaskPackage") == "true")
        security = SecurityManager(context)
        val fixture = AutofillFlowInstrumentedTest.MASTER_PASSWORD
        if (!security.isMasterPasswordSet()) security.setMasterPassword(fixture)
        check(security.unlockVaultWithPassword(fixture))
        SessionManager.attachAppContext(context)
        SessionManager.updateAutoLockTimeout(5)
        SessionManager.markUnlocked()
    }

    @Test fun encryptedDraftRejectsStaleEditorsAndExpiredOrLockedReads() {
        val slot = UUID.randomUUID().toString()
        val file = File(context.noBackupFilesDir, "edit-" + recoveryDigest(slot))
        val form = RecoveryForm("test", "private-draft-content", true, emptyList(), passwords = listOf("example-only"))
        fun editor() = EditorRecoveryStore(context, slot, security)
        try {
            val a = editor(); val b = editor()
            assertFalse(a.open()); assertFalse(b.open())
            a.save("one", form)
            assertTrue(file.readText().startsWith("MDK|"))
            assertFalse(file.readText().contains(form.text))
            assertTrue(runCatching { b.save("two", form) }.isFailure)
            val reopened = editor(); assertTrue(reopened.open())
            assertEquals(form.passwords, reopened.read()!!.form.passwords)
            reopened.discard(); reopened.save("three", form)
            a.clear(); assertEquals("three", reopened.read()!!.revision)
            file.writeText(security.encryptData(Json.encodeToString(RecoveryEnvelope(slot, "old", 1, form))))
            val old = editor(); assertTrue(old.open()); assertNull(old.read()); assertFalse(file.exists())
            old.save("four", form)
            SessionManager.markLocked()
            assertTrue(runCatching { old.read() }.isFailure)
            assertTrue(file.exists())
        } finally { file.delete() }
    }

    @Test fun verificationCannotApplyDraftFromAnotherRevision() {
        val slot = UUID.randomUUID().toString()
        val store = EditorRecoveryStore(context, slot, security)
        val form = RecoveryForm("test", "original", false, emptyList())
        assertFalse(store.open())
        store.save("older", form)
        val applied = java.util.concurrent.atomic.AtomicBoolean()
        try {
            ui.setContent {
                MaterialTheme {
                    EditorRecovery(slot, "newer", true, security, { true }, { form }, { applied.set(true) })
                }
            }
            val restore = ui.activity.getString(R.string.note_draft_restore_action)
            ui.waitUntil(10000) { ui.onAllNodesWithText(restore).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText(restore).performClick()
            ui.onNodeWithTag("delete_password").performTextInput(AutofillFlowInstrumentedTest.MASTER_PASSWORD)
            ui.onNodeWithTag("delete_confirm").performClick()
            val conflict = ui.activity.getString(R.string.recovery_conflict)
            ui.waitUntil(20000) { ui.onAllNodesWithText(conflict).fetchSemanticsNodes().isNotEmpty() }
            assertFalse(applied.get())
            assertEquals("older", store.read()!!.revision)
        } finally { store.clear() }
    }

    @Test fun inventoryLoadsVisibleAlgorithmsThenDisappearsOnLock() {
        val dao = PasswordDatabase.getDatabase(context).passkeyDao()
        val row = PasskeyEntry(credentialId = UUID.randomUUID().toString(), rpId = "p1.example.test", rpName = "Test",
            userId = "AQ", userName = "test", userDisplayName = "Test", publicKey = "", privateKeyAlias = "")
        val id = runBlocking { dao.insertCopy(row) }
        try {
            ui.setContent { MaterialTheme { PasskeyOverviewCard(SecurityAnalysisScopeOption.local()) } }
            ui.onNodeWithTag("center_passkeys").performClick()
            ui.waitUntil(15000) { ui.onAllNodesWithText(row.getAlgorithmName(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            ui.runOnIdle { SessionManager.markLocked() }
            ui.onNodeWithTag("center_passkeys").assertDoesNotExist()
        } finally { runBlocking { dao.deleteByRecordId(id) } }
    }

    @Test fun partialTransferExpandsWithoutClaimingUnknownWrites() {
        val result = ImportResultSummary(1, 1, 0, false, breakdown = listOf(
            ImportCount(R.string.backup_content_passwords, 2, 1, skipped = 1), ImportCount(R.string.attachments, 3, null)))
        ui.setContent { MaterialTheme { TransferSummary(result) } }
        ui.onNodeWithText(ui.activity.getString(R.string.details)).performClick()
        ui.onNodeWithText("1 / 2").assertExists()
        ui.onNodeWithText("— / 3").assertExists()
    }
}
