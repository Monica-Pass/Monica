package takagi.ru.monica.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.PasswordDetailScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.PasswordViewModel
import uniffi.mdbx_ffi.MdbxTigaMode
import uniffi.mdbx_ffi.openVault

/** Presentation may hide compatibility metadata; viewing must never clean up stored fields. */
class PasswordDetailInternalFieldsTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    @get:Rule val compose = createComposeRule()

    @Test fun localDetailHidesRepeatedCompatibilityFieldsWithoutChangingStoredFields() = verify(false)
    @Test fun nativeDetailHidesRepeatedCompatibilityFieldsWithoutChangingPayload() = verify(true)

    private fun verify(native: Boolean): Unit = runBlocking {
        check(takagi.ru.monica.security.SecureStorageStartup.prepareWithRetry(context) is
            takagi.ru.monica.security.SecureStartupResult.Ready)
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val payload = """{"username":"synthetic-user","password_plain":"synthetic-secret","custom_fields":[
            {"title":"MonicaId","value":"75"},{"title":"MonicaId","value":"75"},
            {"title":"LoginType","value":"PASSWORD"},{"title":"LoginType","value":"PASSWORD"},
            {"title":"MonicaLocalId","value":"75"},{"title":"MonicaLoginType","value":"PASSWORD"},
            {"title":"User field","value":"first"},{"title":"User field","value":"second"},
            {"title":"User field","value":"second"},
            {"title":"MonicaFutureExtension","value":"retained"},
            {"title":"Protected user field","value":"never-visible","is_protected":true}]}"""
        val f = if (native) fixture(payload = payload, mode = MdbxTigaMode.MULTI) else null
        fun nativePayload(): String? = f?.let {
            val vault = openVault(it.file.path, vaultPassword, "internal-field-proof")
            try { readMdbxNativeObject(vault, it.objectId).payload } finally { vault.close() }
        }
        val beforePayload = nativePayload()
        val id = database.passwordEntryDao().insertPasswordEntry(PasswordEntry(
            title = "Synthetic fields", username = "synthetic-user", website = "",
            password = security.encryptData("synthetic-secret"), mdbxDatabaseId = f?.databaseId,
            mdbxFolderId = f?.folderId, replicaGroupId = f?.objectId))
        if (!native) {
            val array = org.json.JSONObject(payload).getJSONArray("custom_fields")
            database.customFieldDao().insertAll((0 until array.length()).map { i ->
                val field = array.getJSONObject(i)
                CustomField(entryId = id, title = field.getString("title"), value = field.getString("value"),
                    isProtected = field.optBoolean("is_protected"), sortOrder = i)
            })
        }
        val beforeFields = database.customFieldDao().getFieldsByEntryIdSync(id)
        val repository = PasswordRepository(database.passwordEntryDao(), database.categoryDao(),
            mdbxRepository = MdbxRepositoryFactory.create(context, database, security))
        val model = withContext(Dispatchers.Main) {
            PasswordViewModel(repository, security, customFieldRepository = CustomFieldRepository(database.customFieldDao()),
                context = context, strings = AppLocaleStringResolver(context), runStartupMaintenance = false)
        }
        val visible = mutableStateOf(true)
        try {
            compose.setContent { MonicaTheme {
                if (visible.value) PasswordDetailScreen(model, passwordId = id, biometricEnabled = false,
                    onNavigateBack = {}, onEditPassword = {})
            } }
            compose.waitUntil(15000) { compose.onAllNodesWithText("synthetic-user").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("User field"))
            for (title in listOf("MonicaId", "LoginType", "MonicaLocalId", "MonicaLoginType"))
                compose.onAllNodesWithText(title).assertCountEquals(0)
            compose.onAllNodesWithText("User field").assertCountEquals(3)
            compose.onAllNodesWithText("second").assertCountEquals(2)
            compose.onNodeWithText("MonicaFutureExtension").assertExists()
            compose.onNodeWithText("never-visible").assertDoesNotExist()
            assertEquals(beforeFields, database.customFieldDao().getFieldsByEntryIdSync(id))
        } finally {
            compose.runOnIdle { visible.value = false }
            compose.waitForIdle()
            withContext(Dispatchers.Main) { model.viewModelScope.coroutineContext[Job]!!.cancelAndJoin() }
            Mdbx2NativeReadSessions.clear()
            assertEquals(beforePayload, nativePayload())
            if (!native) database.passwordEntryDao().deletePasswordEntryById(id)
            Mdbx2NativeReadSessions.updateForeground(false)
            SessionManager.markLocked()
        }
    }
}
