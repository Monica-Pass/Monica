package takagi.ru.monica.ui

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.bitwarden.export.BitwardenJsonLocalMapper
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.PasswordUrlRules
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.screens.PasswordDetailScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.viewmodel.PasswordViewModel
import uniffi.mdbx_ffi.openVault

class PasswordDetailWebsiteDeviceTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    @get:Rule val compose = createComposeRule()

    private val one = "https://one.invalid/login"
    private val two = "https://two.invalid/account"
    private fun row(website: String) = PasswordEntry(title = "Website rows", username = "website-user",
        password = security.encryptData("fixture"), website = website)

    @Test fun localCommaSeparatedLinksOpenIndividually() = runBlocking {
        val id = database.passwordEntryDao().insertPasswordEntry(row("$one, $two"))
        try { withDetail { assertLinks(it, id, listOf(one, two)) } }
        finally { database.passwordEntryDao().deletePasswordEntryById(id) }
    }

    @Test fun bitwardenJsonImportOpensOnlyTheTappedUri() = runBlocking {
        val item = Json.parseToJsonElement("""{"type":1,"name":"Website rows","login":{
          "username":"website-user","password":"fixture","uris":[{"uri":"$one","match":1},{"uri":"$two","match":3}]}}""").jsonObject
        val mapped = BitwardenJsonLocalMapper.fromJson(item, 0, security::encryptData)
        val id = database.passwordEntryDao().insertPasswordEntry(requireNotNull(mapped.password))
        try {
            database.customFieldDao().insertAll(mapped.fields.map { it.copy(entryId = id) })
            withDetail { assertLinks(it, id, listOf(one, two)) }
        } finally { database.passwordEntryDao().deletePasswordEntryById(id) }
    }

    @Test fun nativeMdbxUsesOrderedRulesInsteadOfTheFlatProjection() = runBlocking {
        val commaUrl = "$two?columns=name,email"
        val value = PasswordUrlRules.encode(listOf(one, commaUrl).map { PasswordUrlRules.Rule(it) }, native = true)
        val payload = org.json.JSONObject().put("username", "website-user").put("password_plain", "fixture")
            .put("website", one).put("custom_fields", org.json.JSONArray().put(org.json.JSONObject()
                .put("title", PasswordUrlRules.FIELD).put("value", value))).toString()
        val native = fixture(payload = payload)
        fun storedPayload(): String {
            val vault = openVault(native.file.path, vaultPassword, "website-check")
            return try { readMdbxNativeObject(vault, native.objectId).payload } finally { vault.close() }
        }
        val before = storedPayload()
        val id = database.passwordEntryDao().insertPasswordEntry(row("").copy(mdbxDatabaseId = native.databaseId,
            mdbxFolderId = native.folderId, replicaGroupId = native.objectId))
        try { withDetail { assertLinks(it, id, listOf(one, commaUrl)) } }
        finally { assertEquals(before, storedPayload()) }
    }

    @Test fun nativeKdbxMultilineUrlOpensIndividuallyWithoutTouchingFile() = runBlocking {
        val file = File(context.filesDir, "website-${UUID.randomUUID()}.kdbx")
        val uuid = UUID.randomUUID()
        val kdbx = KeePassDatabase.Ver4x.create("Website fixture", Meta(generator = "Website fixture"),
            Credentials.from(EncryptedValue.fromString(vaultPassword))).modifyParentGroup {
            copy(entries = listOf(Entry(uuid = uuid, fields = EntryFields.of(
                "Title" to EntryValue.Plain("Website rows"), "UserName" to EntryValue.Plain("website-user"),
                "Password" to EntryValue.Encrypted(EncryptedValue.fromString("fixture")),
                "URL" to EntryValue.Plain("$one\r\n$two")))))
        }
        file.outputStream().use { kdbx.encode(it) }
        val before = file.readBytes()
        val dbId = database.localKeePassDatabaseDao().insertDatabase(LocalKeePassDatabase(name = "Website fixture",
            filePath = file.name, encryptedPassword = security.encryptData(vaultPassword)))
        try {
            withDetail { model ->
                val snapshot = withContext(Dispatchers.IO) { requireNotNull(model.monicaKeePassStore).refresh(dbId) }
                assertLinks(model, snapshot.rows.single { it.keepassEntryUuid == uuid.toString() }.id, listOf(one, two))
            }
            assertArrayEquals(before, file.readBytes())
        } finally {
            KeePassKdbxService.invalidateProcessCache(dbId)
            database.localKeePassDatabaseDao().deleteDatabaseById(dbId)
            file.delete()
        }
    }

    private suspend fun withDetail(test: suspend (PasswordViewModel) -> Unit) {
        check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val model = withContext(Dispatchers.Main) {
            PasswordViewModel(PasswordRepository(database.passwordEntryDao(), database.categoryDao(),
                mdbxRepository = MdbxRepositoryFactory.create(context, database, security)), security,
                secureItemRepository = SecureItemRepository(database.secureItemDao()),
                customFieldRepository = CustomFieldRepository(database.customFieldDao()),
                localKeePassDatabaseDao = database.localKeePassDatabaseDao(),
                context = context, strings = AppLocaleStringResolver(context), runStartupMaintenance = false)
        }
        try { test(model) } finally {
            withContext(Dispatchers.Main) { model.viewModelScope.coroutineContext[Job]!!.cancelAndJoin() }
            Mdbx2NativeReadSessions.clear()
            Mdbx2NativeReadSessions.updateForeground(false)
            SessionManager.markLocked()
        }
    }

    private suspend fun assertLinks(model: PasswordViewModel, id: Long, urls: List<String>) {
        val before = database.passwordEntryDao().getPasswordEntryById(id)
        val fields = database.customFieldDao().getFieldsByEntryIdSync(id)
        val visible = mutableStateOf(true)
        compose.setContent { MonicaTheme { if (visible.value) PasswordDetailScreen(model, passwordId = id,
            biometricEnabled = false, onNavigateBack = {}, onEditPassword = {}) } }
        val started = mutableListOf<Intent>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intercept = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult {
                started += Intent(intent)
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(intercept)
        try {
            compose.waitUntil(20_000) { compose.onAllNodesWithText("website-user").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasScrollToIndexAction()).performScrollToKey("websites")
            for (url in urls) {
                // A joined label still contains this fragment: capture the actual old launch as well.
                val partialLabel = hasText(url.substringBefore('?'), substring = true)
                val link = hasClickAction() and hasAnyDescendant(partialLabel)
                compose.onNode(link, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
                compose.runOnIdle {
                    assertEquals(Intent.ACTION_VIEW, started.single().action)
                    assertEquals("Browser must receive only the selected URL", url, started.single().dataString)
                    started.clear()
                }
                compose.onNode(hasAnyAncestor(hasClickAction()) and hasText(url), useUnmergedTree = true).assertExists()
            }
            assertEquals(before, database.passwordEntryDao().getPasswordEntryById(id))
            assertEquals(fields, database.customFieldDao().getFieldsByEntryIdSync(id))
        } finally {
            instrumentation.removeMonitor(intercept)
            compose.runOnIdle { visible.value = false }
            compose.waitForIdle()
        }
    }
}
