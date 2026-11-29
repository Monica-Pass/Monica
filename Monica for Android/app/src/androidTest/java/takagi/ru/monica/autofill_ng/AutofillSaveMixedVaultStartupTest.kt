package takagi.ru.monica.autofill_ng

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.security.BoundedSecureDataRead
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.SettingsManager
import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.database.Credentials
import app.keemobile.kotpass.database.KeePassDatabase
import app.keemobile.kotpass.database.encode
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.openVault

/** Real Activity + two BW registrations/mirrors, three real KDBX files/mirrors and four MDBX files. */
class AutofillSaveMixedVaultStartupTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    @get:Rule val compose = createEmptyComposeRule()

    private suspend fun mixed(block: suspend () -> Unit) {
        val prefix = "save-mixed-${UUID.randomUUID()}"
        val bw = mutableListOf<Long>()
        val kp = mutableListOf<Long>()
        val files = mutableListOf<File>()
        val rows = mutableListOf<Long>()
        val preferences = AutofillPreferences(context)
        val previousScope = preferences.saveCheckScope.first()
        val previousDefault = preferences.v2DefaultScope.first()
        preferences.setSaveCheckScope(AutofillSaveScope())
        preferences.setV2DefaultScope(AutofillScope.All)
        val settings = SettingsManager(context)
        settings.updateBiometricEnabled(false)
        settings.updateAutofillKeepUnlocked(false)
        try {
            repeat(2) { i ->
                val id = database.bitwardenVaultDao().insert(BitwardenVault(email="$prefix-$i@example.invalid", accountKey="$prefix-$i"))
                bw += id
                rows += database.passwordEntryDao().insertPasswordEntry(PasswordEntry(title="$prefix BW $i",
                    username=security.encryptData("native-user"), password=security.encryptData("synthetic"),
                    website="https://native.example", bitwardenVaultId=id, bitwardenCipherId=UUID.randomUUID().toString()))
            }
            repeat(3) { i ->
                val file = File(File(context.filesDir,"keepass").apply { mkdirs() }, "$prefix-$i.kdbx").also(files::add)
                file.outputStream().use { output ->
                    KeePassDatabase.Ver4x.create("Synthetic", app.keemobile.kotpass.models.Meta(generator="Autofill test"), Credentials.from(EncryptedValue.fromString("Synthetic-KDBX!")))
                        .encode(output)
                }
                val id = database.localKeePassDatabaseDao().insertDatabase(LocalKeePassDatabase(name="$prefix KDBX $i",
                    filePath=file.name, encryptedPassword=security.encryptData("Synthetic-KDBX!")))
                kp += id
                rows += database.passwordEntryDao().insertPasswordEntry(PasswordEntry(title="$prefix KDBX $i",
                    username=security.encryptData("native-user"), password=security.encryptData("synthetic"),
                    website="https://native.example", keepassDatabaseId=id, keepassEntryUuid=UUID.randomUUID().toString()))
            }
            repeat(4) {
                val f=fixture()
                val vault=openVault(f.file.path,vaultPassword,"mixed-save-fixture")
                try { vault.executeWriteOperation(UUID.randomUUID().toString(),"synthetic",(1 until 100).map { index ->
                    MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(),f.folderId,"login","Synthetic $index",LOGIN)
                }) } finally { vault.close() }
            }
            SessionManager.markUnlocked()
            block()
        } finally {
            preferences.setSaveCheckScope(previousScope)
            preferences.setV2DefaultScope(previousDefault)
            rows.forEach { database.openHelper.writableDatabase.execSQL("DELETE FROM password_entries WHERE id = ?",arrayOf(it)) }
            bw.forEach { database.bitwardenVaultDao().deleteById(it) }
            kp.forEach { database.localKeePassDatabaseDao().deleteDatabaseById(it) }
            files.forEach { it.delete() }
        }
    }

    private fun intent() = Intent(context,AutofillSaveTransparentActivity::class.java).apply {
        putExtra(AutofillSaveTransparentActivity.EXTRA_USERNAME,"new-synthetic-user")
        putExtra(AutofillSaveTransparentActivity.EXTRA_PASSWORD,"Synthetic-new-save!")
        putExtra(AutofillSaveTransparentActivity.EXTRA_WEBSITE,"https://new-save.example")
    }

    @Test fun mixedVaultsMeasureActualActivityToEditor() = runBlocking { mixed {
        repeat(3) { round ->
            val start=SystemClock.elapsedRealtime()
            ActivityScenario.launch<AutofillSaveTransparentActivity>(intent()).use {
                compose.waitUntil(15_000) { compose.onAllNodesWithTag("password_editor_heading").fetchSemanticsNodes().isNotEmpty() }
                report("round=$round activityToEditorMs=${SystemClock.elapsedRealtime()-start}")
                compose.onNodeWithTag("password_editor_save").assertExists()
            }
        }
    } }

    @Test fun waitingNativeReaderDoesNotHideNewEntryAction() = runBlocking { mixed {
        val entered=CountDownLatch(1);val release=CountDownLatch(1)
        val worker=CoroutineScope(Dispatchers.Default).async {
            BoundedSecureDataRead.readChecked(timeoutMillis=20_000,isCurrent={true}) {
                entered.countDown();check(release.await(15,TimeUnit.SECONDS));true
            }
        }
        check(entered.await(3,TimeUnit.SECONDS))
        try {
            val start = SystemClock.elapsedRealtime()
            ActivityScenario.launch<AutofillSaveTransparentActivity>(intent()).use {
                compose.waitUntil(3_000) { compose.onAllNodesWithText(AppLocaleStringResolver(context).get(R.string.autofill_save_as_new)).fetchSemanticsNodes().isNotEmpty() }
                report("blockedWorker firstActionMs=${SystemClock.elapsedRealtime()-start}")
                compose.onNodeWithTag("autofill_save_scan_progress").assertIsDisplayed()
                val selectedAt = SystemClock.elapsedRealtime()
                compose.onNodeWithText(AppLocaleStringResolver(context).get(R.string.autofill_save_as_new)).performClick()
                compose.waitUntil(3_000) { compose.onAllNodesWithTag("password_editor_heading").fetchSemanticsNodes().isNotEmpty() }
                report("blockedWorker clickToEditorMs=${SystemClock.elapsedRealtime()-selectedAt}")
                assertEquals("The native worker is still blocked; the editor must not depend on it",1L,release.count)
                compose.onNodeWithTag("password_editor_save").assertExists()
                release.countDown()
                worker.await()
                compose.waitForIdle()
                compose.onNodeWithTag("password_editor_heading").assertExists()
                compose.onNodeWithTag("autofill_save_scan_progress").assertDoesNotExist()
            }
        } finally { release.countDown();worker.await() }
    } }

    @Test fun selectedLocalScopeDoesNotWaitForNativeReader() = runBlocking { mixed {
        AutofillPreferences(context).setSaveCheckScope(AutofillSaveScope(false, setOf("local")))
        val entered = CountDownLatch(1); val release = CountDownLatch(1)
        val worker = CoroutineScope(Dispatchers.Default).async {
            BoundedSecureDataRead.readChecked(timeoutMillis = 20_000, isCurrent = { true }) {
                entered.countDown(); check(release.await(15, TimeUnit.SECONDS)); true
            }
        }
        check(entered.await(3, TimeUnit.SECONDS))
        try {
            ActivityScenario.launch<AutofillSaveTransparentActivity>(intent()).use {
                compose.waitUntil(3_000) { compose.onAllNodesWithTag("password_editor_heading").fetchSemanticsNodes().isNotEmpty() }
                assertEquals(1L, release.count)
                compose.onNodeWithTag("autofill_save_scan_progress").assertDoesNotExist()
            }
        } finally { release.countDown(); worker.await() }
    } }

    private fun report(text:String) = InstrumentationRegistry.getInstrumentation().sendStatus(2,Bundle().apply {
        putString("stream","SAVE_MIXED332 $text\n")
    })
}
