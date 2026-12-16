package takagi.ru.monica.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.*
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.*
import java.io.File
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class ApiKeyFlowTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: PasswordDatabase
    private lateinit var passwords: PasswordViewModel
    private val editors = mutableListOf<ApiKeyEditorViewModel>()
    private var hideIme: () -> Unit = {}

    @Before fun setup() {
        runBlocking {
            check(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is
                takagi.ru.monica.security.SecureStartupResult.Ready)
        }
        SessionManager.markUnlocked()
        database = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        passwords = PasswordViewModel(PasswordRepository(database.passwordEntryDao(), categoryDao = database.categoryDao()),
            SecurityManager(context), customFieldRepository = CustomFieldRepository(database.customFieldDao()),
            strings = AppLocaleStringResolver(context))
    }

    @After fun cleanup() {
        passwords.viewModelScope.cancel()
        editors.forEach { it.viewModelScope.cancel() }
        database.close()
        SessionManager.markLocked()
    }

    @Test fun passwordCreationMenuOpensApiKeyForm() {
        compose.setContent { TestTheme {
            AddEditPasswordScreen(viewModel = passwords, passwordId = null,
                onSwitchToWifi = {}, onNavigateBack = {})
        } }
        val config = android.content.res.Configuration(context.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
        compose.onNodeWithContentDescription(context.createConfigurationContext(config).getString(R.string.entry_type_chip_content_description))
            .performClick()
        compose.onNodeWithText("API Key").assertIsDisplayed()
        capture("type-menu.png")
        compose.onNodeWithText("API Key").performClick()
        compose.onNodeWithTag("password_editor_title").assertIsDisplayed()
        compose.onNodeWithTag("template_field_key").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("password_editor_save").assertIsDisplayed()
        capture("new-entry.png")
    }

    @Test fun createReopenCopyAndEditPreserveKeyAndAllFiveFields() {
        var savedId: Long? = null
        var phase by mutableIntStateOf(0)
        val editor = ApiKeyEditorViewModel().also(editors::add)
        val edit = ApiKeyEditorViewModel().also(editors::add)
        var detail: PasswordEntry? = null
        var fields: List<CustomField> = emptyList()
        compose.setContent { TestTheme {
            key(phase) {
                when (phase) {
                    1 -> PasswordDetailScreen(passwords, passwordId = requireNotNull(savedId),
                        biometricEnabled = false, onNavigateBack = {}, onEditPassword = { phase = 2 })
                    else -> ApiKeyScreen(passwords, onBack = {}, passwordId = if (phase == 2) savedId else null,
                        onSaved = { savedId = it }, editor = if (phase == 2) edit else editor)
                }
            }
        } }
        input("password_editor_title", "Claude 官方")
        input("template_website", "https://console.anthropic.com")
        input("template_field_key", "sk-api-fixture-13579")
        input("template_field_url", "https://api.anthropic.com/v1")
        input("password_content_notes", "个人开发\n测试环境")
        compose.onNodeWithTag("template_field_key").performScrollTo().assert(hasPassword())
        hideKeyboard()
        compose.onNodeWithTag("password_editor_favorite").performClick()
        capture("filled-editor.png")
        compose.onNodeWithTag("password_editor_save").performClick()
        compose.waitUntil(20_000) { savedId != null }
        runBlocking {
            val stored = requireNotNull(database.passwordEntryDao().getPasswordEntryById(savedId!!))
            assertTrue(stored.isApiKeyEntry())
            assertFalse(stored.password.contains("sk-api-fixture"))
            assertTrue(stored.isFavorite)
            detail = passwords.getPasswordEntryById(savedId!!)
            fields = passwords.getCustomFieldsByEntryIdSync(savedId!!)
            assertEquals("sk-api-fixture-13579", detail!!.password)
            assertEquals("https://api.anthropic.com/v1", fields.first { it.title == ApiKeyEntryFields.API_URL }.value)
            assertEquals("https://console.anthropic.com", detail!!.website)
            assertEquals("个人开发\n测试环境", detail!!.notes)
        }
        compose.runOnIdle { phase = 1 }
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("api_key_detail_secret").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("api_key_detail_secret").assertTextEquals("••••••••••••••••")
        compose.onNodeWithText("sk-api-fixture-13579").assertDoesNotExist()
        clickDetail("api_key_detail_secret_copy")
        compose.runOnIdle {
            val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip!!
            assertEquals("sk-api-fixture-13579", clip.getItemAt(0).text.toString())
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                assertTrue(clip.description.extras!!.getBoolean("android.content.extra.IS_SENSITIVE"))
            }
        }
        clickDetail("api_key_detail_secret_reveal")
        compose.onNodeWithTag("api_key_detail_secret").assertTextEquals("sk-api-fixture-13579")
        clickDetail("api_key_detail_secret_reveal")
        capture("detail.png")
        compose.runOnIdle { phase = 2 }
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag("template_field_key") and hasText("sk-api-fixture-13579")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("template_field_key").performScrollTo().assert(hasPassword())
        compose.onNodeWithTag("template_field_key").assertTextContains("sk-api-fixture-13579")
        compose.onNodeWithTag("password_editor_favorite").assertIsSelected()
        compose.onNodeWithTag("template_field_url").performScrollTo().performTextClearance()
        input("password_editor_title", "Claude 备用", clear = true)
        savedId = null
        compose.onNodeWithTag("password_editor_save").performClick()
        compose.waitUntil(20_000) { savedId != null }
        runBlocking {
            val updated = requireNotNull(passwords.getPasswordEntryById(savedId!!))
            assertEquals("Claude 备用", updated.title)
            assertEquals("sk-api-fixture-13579", updated.password)
            assertEquals("https://console.anthropic.com", updated.website)
            assertTrue(passwords.getCustomFieldsByEntryIdSync(savedId!!).none { it.title == ApiKeyEntryFields.API_URL })
        }
    }

    @Test fun missingRequiredKeyStaysInEditorAndDarkLargeTextRemainsUsable() {
        val editor = ApiKeyEditorViewModel().also(editors::add)
        var saved = false
        compose.setContent { TestTheme(large = true) {
            ApiKeyScreen(passwords, onBack = {}, onSaved = { saved = true }, editor = editor)
        } }
        compose.onNodeWithTag("password_editor_save").performClick()
        assertFalse(saved)
        compose.onNodeWithTag("template_field_key").assertExists()
        input("password_editor_title", "我的中转站")
        input("template_field_url", "local-service")
        compose.onNodeWithTag("password_editor_save").performClick()
        assertFalse(saved)
        compose.onNodeWithTag("template_field_url").performScrollTo().assertIsDisplayed()
        hideKeyboard()
        capture("dark-large-validation.png")
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithTag("password_editor_heading").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
        compose.onNodeWithTag("password_editor_save").assertIsDisplayed()
    }

    @Test fun multipleKeysStayOrderedMaskedAndIndividuallyEditable() {
        var phase by mutableIntStateOf(0)
        var savedId by mutableStateOf<Long?>(null)
        var editing: Long? = null
        compose.setContent { TestTheme {
            key(phase) {
                if (phase == 1 || phase == 3) {
                    PasswordDetailScreen(passwords, passwordId = requireNotNull(savedId),
                        biometricEnabled = false, onNavigateBack = {}, onEditPassword = {})
                } else {
                    ApiKeyScreen(passwords, onBack = {}, passwordId = editing, onSaved = { savedId = it })
                }
            }
        } }
        fun waitFor(tag: String) = compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        fun saveAndOpen(next: Int) {
            hideKeyboard()
            compose.onNodeWithTag("password_editor_save").performClick()
            compose.waitUntil(20_000) { savedId != null }
            compose.runOnIdle { phase = next }
            waitFor("api_key_detail_secret_2")
        }
        waitFor("password_editor_title")
        input("password_editor_title", "Synthetic keys")
        input("template_field_key", "first-fixture")
        for (index in 2..3) {
            compose.onNodeWithTag("api_key_add").performScrollTo().performClick()
            compose.onNodeWithTag("password_editor_save").assertIsNotEnabled()
            compose.onNodeWithTag("template_field_key_$index").performScrollTo().assert(hasPassword())
                .performTextReplacement("  fixture-$index  ")
        }
        input("template_field_url", "localhost:8080")
        saveAndOpen(1)
        compose.onNodeWithTag("api_key_detail_secret_2").assertTextEquals("••••••••••••••••")
        clickDetail("api_key_detail_secret_2_reveal")
        compose.onNodeWithTag("api_key_detail_secret_2").assertTextEquals("  fixture-2  ")
        compose.onNodeWithTag("api_key_detail_secret").assertTextEquals("••••••••••••••••")
        clickDetail("api_key_detail_secret_2_copy")
        compose.runOnIdle {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals("  fixture-2  ", clipboard.primaryClip!!.getItemAt(0).text.toString())
        }
        val original = runBlocking { passwords.getRawActivePasswordEntries() }
        assertEquals(3, original.size)
        assertEquals(1, original.map { it.passwordGroupId }.distinct().size)
        assertTrue(original.all { it.isApiKeyEntry() && !it.password.contains("fixture") })
        compose.runOnIdle { editing = savedId; savedId = null; phase = 2 }
        waitFor("template_field_key_3")
        removeKey("template_field_key_2_remove")
        compose.onNodeWithTag("template_field_key_2").assertTextContains("  fixture-3  ")
        compose.onNodeWithTag("template_field_key_3").assertDoesNotExist()
        compose.onNodeWithTag("template_field_url").assertTextContains("localhost:8080")
        saveAndOpen(3)
        clickDetail("api_key_detail_secret_2_reveal")
        compose.onNodeWithTag("api_key_detail_secret_2").assertTextEquals("  fixture-3  ")
        compose.onNodeWithTag("api_key_detail_secret_3").assertDoesNotExist()
        val remaining = runBlocking { passwords.getRawActivePasswordEntries() }
        assertEquals(2, remaining.size)
        assertEquals(original.sortedBy { it.id }.let { listOf(it.first().id, it.last().id) }, remaining.map { it.id }.sorted())
    }

    @Test fun appendToSingleKeyThenRemoveFirstPreservesSharedFields() {
        var editId by mutableStateOf<Long?>(null)
        var savedId by mutableStateOf<Long?>(null)
        var revision by mutableIntStateOf(0)
        compose.setContent { TestTheme {
            key(revision) {
                ApiKeyScreen(passwords, onBack = {}, passwordId = editId, onSaved = { savedId = it })
            }
        } }
        fun save(): Long {
            hideKeyboard()
            compose.onNodeWithTag("password_editor_save").assertIsEnabled().performClick()
            compose.waitUntil(20_000) { savedId != null }
            return requireNotNull(savedId)
        }
        fun reopen(id: Long, tag: String) {
            compose.runOnIdle { editId = id; savedId = null; revision++ }
            compose.waitUntil(20_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        }
        input("password_editor_title", "Single API fixture")
        input("template_field_key", "original-fixture")
        input("template_field_url", "localhost:9000")
        val firstId = save()
        reopen(firstId, "template_field_key")
        compose.onNodeWithTag("api_key_add").performScrollTo().performClick()
        input("template_field_key_2", "added-fixture")
        assertEquals(firstId, save())
        reopen(firstId, "template_field_key_2")
        compose.onNodeWithTag("template_field_key").assertTextContains("original-fixture")
        compose.onNodeWithTag("template_field_key_2").assertTextContains("added-fixture")
        removeKey("template_field_key_remove")
        val lastId = save()
        assertNotEquals(firstId, lastId)
        assertEquals(lastId, runBlocking { passwords.getRawActivePasswordEntries() }.single().id)
        reopen(lastId, "template_field_key")
        compose.onNodeWithTag("template_field_key").assertTextContains("added-fixture")
        compose.onNodeWithTag("template_field_key_2").assertDoesNotExist()
        compose.onNodeWithTag("template_field_url").assertTextContains("localhost:9000")
    }

    @Test fun lockClearsSecretDraftAndPreventsSave() {
        val editor = ApiKeyEditorViewModel().also(editors::add)
        var saved = false
        compose.setContent { TestTheme {
            ApiKeyScreen(passwords, onBack = {}, onSaved = { saved = true }, editor = editor)
        } }
        input("password_editor_title", "Local AI")
        input("template_field_key", "synthetic-lock-test")
        compose.onNodeWithTag("api_key_add").performScrollTo().performClick()
        input("template_field_key_2", "synthetic-second-key")
        compose.runOnIdle { SessionManager.markLocked() }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("template_field_key").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("password_editor_save").assertDoesNotExist()
        compose.onNodeWithTag("template_field_key_2").assertDoesNotExist()
        assertFalse(saved)
    }

    private fun removeKey(tag: String) {
        val button = compose.onNodeWithTag(tag)
        val editor = compose.onNode(hasTestTag("password_content_editor") or hasTestTag("password_classic_editor"))
        compose.bringAboveFloatingActions(button, editor)
        button.assertIsDisplayed().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("api_key_confirm_remove").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("api_key_confirm_remove").performClick()
    }

    private fun clickDetail(tag: String) {
        val button = compose.onNodeWithTag(tag)
        compose.bringAboveFloatingActions(button, compose.onNode(hasScrollToIndexAction()))
        button.assertIsDisplayed().performClick()
    }

    private fun input(tag: String, value: String, clear: Boolean = false) {
        if (tag == "password_content_notes") {
            closeFocusedKeyboard()
            val list = compose.onNode(hasTestTag("password_content_editor") or hasTestTag("password_classic_editor"))
            list.performScrollToNode(hasTestTag("password_content_add"))
            compose.bringAboveFloatingActions(compose.onNodeWithTag("password_content_add"), list)
            compose.onNodeWithTag("password_content_add").performClick()
            compose.onNodeWithTag("password_content_choose_NOTES").performScrollTo().performClick()
        }
        val node = compose.onNodeWithTag(tag).performScrollTo()
        if (clear) node.performTextClearance()
        node.performTextInput(value)
    }

    private fun hasPassword() = SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Password)

    private fun hideKeyboard() {
        compose.runOnIdle { hideIme() }
        closeFocusedKeyboard()
        compose.waitForIdle()
    }

    @Composable private fun TestTheme(large: Boolean = false, content: @Composable () -> Unit) {
        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        SideEffect { hideIme = { focusManager.clearFocus(); keyboard?.hide() } }
        val host = LocalContext.current
        val baseConfiguration = LocalConfiguration.current
        val localized = remember(host, baseConfiguration) {
            val config = android.content.res.Configuration(baseConfiguration).apply {
                setLocale(Locale.SIMPLIFIED_CHINESE)
            }
            val res = host.createConfigurationContext(config).resources
            object : android.content.ContextWrapper(host) {
                override fun getResources() = res
                override fun getAssets() = res.assets
            }
        }
        CompositionLocalProvider(LocalContext provides localized,
            androidx.compose.ui.platform.LocalResources provides localized.resources,
            androidx.compose.ui.platform.LocalConfiguration provides localized.resources.configuration,
            LocalDensity provides Density(LocalDensity.current.density, if (large) 1.5f else 1f)) {
            if (large) MaterialTheme(colorScheme = darkColorScheme(), content = content)
            else MaterialTheme(content = content)
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val target = File(context.getExternalFilesDir("api-key-verification"), name)
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().let { bitmap ->
            target.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
