package takagi.ru.monica.ui

import android.os.SystemClock
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.database.*
import app.keemobile.kotpass.database.modifiers.modifyParentGroup
import app.keemobile.kotpass.models.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.PasswordDetailScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.viewmodel.PasswordViewModel

/** Same 501-object, already unlocked, actual detail-component measurement as the MDBX regression. */
class KeePassPasswordDetailTimingTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    @get:Rule val compose = createComposeRule()
    @Test fun warmNativeKdbxDetailWithFiveHundredUnrelatedEntries(): Unit = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val file = File(context.filesDir, "detail-compare-${UUID.randomUUID()}.kdbx")
        val target = UUID.randomUUID()
        val created = KeePassDatabase.Ver4x.create("Synthetic detail", Meta(generator = "Detail comparison"),
            Credentials.from(EncryptedValue.fromString(vaultPassword))).modifyParentGroup {
            copy(entries = (0..500).map { i -> Entry(uuid = if (i == 0) target else UUID.randomUUID(), fields = EntryFields.of(
                "Title" to EntryValue.Plain(if (i == 0) "Native source record" else "Unrelated $i"),
                "UserName" to EntryValue.Plain(if (i == 0) "native-user" else "unrelated"),
                "Password" to EntryValue.Encrypted(EncryptedValue.fromString("native-secret")),
                "URL" to EntryValue.Plain("https://native.example"))) })
        }
        file.outputStream().use { created.encode(it) }
        val databaseId = database.localKeePassDatabaseDao().insertDatabase(LocalKeePassDatabase(
            name = "Synthetic detail comparison", filePath = file.name, encryptedPassword = security.encryptData(vaultPassword)))
        check(takagi.ru.monica.security.SecureStorageStartup.prepareWithRetry(context) is takagi.ru.monica.security.SecureStartupResult.Ready)
        val model = withContext(Dispatchers.Main) { PasswordViewModel(
            PasswordRepository(database.passwordEntryDao(), database.categoryDao()), security,
            secureItemRepository = SecureItemRepository(database.secureItemDao()),
            customFieldRepository = CustomFieldRepository(database.customFieldDao()), context = context,
            localKeePassDatabaseDao = database.localKeePassDatabaseDao(), strings = AppLocaleStringResolver(context),
            runStartupMaintenance = false) }
        val visible = mutableStateOf(false)
        try {
            val store = requireNotNull(model.monicaKeePassStore)
            val snapshot = withContext(Dispatchers.IO) { store.refresh(databaseId) }
            val id = snapshot.rows.single { it.keepassEntryUuid == target.toString() }.id
            var started = 0L
            compose.setContent { MonicaTheme {
                if (visible.value) PasswordDetailScreen(model, passwordId = id, biometricEnabled = false,
                    onNavigateBack = { visible.value = false }, onEditPassword = {})
                else Button(modifier = Modifier.testTag("open_kdbx_detail"), onClick = {
                    started = SystemClock.elapsedRealtimeNanos(); visible.value = true
                }) { Text("Open synthetic detail") }
            } }
            repeat(5) { sample ->
                compose.onNodeWithTag("open_kdbx_detail").performClick()
                compose.waitUntil(30000) { compose.onAllNodesWithText("native-user").fetchSemanticsNodes().isNotEmpty() }
                val first = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
                compose.waitUntil(30000) { compose.onAllNodes(hasContentDescription(context.getString(R.string.show)) and
                    hasAnyAncestor(hasTestTag("detail_password_$id"))).fetchSemanticsNodes().isNotEmpty() }
                val ready = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
                compose.onNodeWithText("native-secret").assertDoesNotExist()
                InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
                    putString("stream", "KDBX_DETAIL_UI sample=$sample unrelated=500 firstMs=$first passwordMs=$ready\n")
                })
                compose.runOnIdle { visible.value = false }; compose.waitForIdle()
            }
        } finally {
            compose.runOnIdle { visible.value = false }; compose.waitForIdle()
            withContext(Dispatchers.Main) { model.viewModelScope.coroutineContext[Job]!!.cancelAndJoin() }
            KeePassKdbxService.invalidateProcessCache(databaseId)
            database.localKeePassDatabaseDao().deleteDatabaseById(databaseId)
            file.delete()
            Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked()
        }
    }
}
