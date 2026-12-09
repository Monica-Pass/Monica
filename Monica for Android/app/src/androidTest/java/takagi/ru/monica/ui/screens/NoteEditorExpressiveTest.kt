package takagi.ru.monica.ui.screens

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import takagi.ru.monica.R
import takagi.ru.monica.attachments.EmbeddedWalletEditorResult
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.EmbeddedWalletContent
import takagi.ru.monica.notes.domain.NoteContentCodec
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.ui.LocalUiSecurityManager
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.NoteEditorViewModel
import takagi.ru.monica.viewmodel.NoteViewModel

/** Real editor and persistence; synthetic entries in a secondary user or explicit disposable package. */
@RunWith(AndroidJUnit4::class)
class NoteEditorExpressiveTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var fixture: TransferFixture
    private lateinit var notes: NoteViewModel
    private lateinit var editor: NoteEditorViewModel
    private var visible by mutableStateOf(true)
    private var editingId by mutableStateOf(-1L)
    private var returned = false
    private var embeddedResult: EmbeddedWalletEditorResult? = null
    private var hostView: android.view.View? = null

    @Before fun prepare() = runBlocking {
        compose.runOnUiThread {
            compose.activity.enableEdgeToEdge()
            compose.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        val disposablePackage = context.packageName.startsWith("takagi.ru.monica.autofilllandscape") &&
            context.packageName.endsWith(".scrollfix") &&
            InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName
        check(disposablePackage || (context.packageName.contains(".cxfperf328") &&
            android.os.Process.myUid() / 100000 > 0))
        check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        fixture = TransferFixture()
        val syntheticPassword = "Synthetic-NoteEditor-Dec04-Only!"
        if (!fixture.security.isMasterPasswordSet()) check(fixture.security.setMasterPassword(syntheticPassword))
        check(fixture.security.unlockVaultWithPassword(syntheticPassword))
        notes = NoteViewModel(fixture.secureItems, context = context,
            localKeePassDatabaseDao = fixture.db.localKeePassDatabaseDao(), securityManager = fixture.security,
            strings = AppLocaleStringResolver(context))
        editor = NoteEditorViewModel(persistDrafts = false)
    }

    @After fun cleanup() {
        if (::notes.isInitialized) notes.viewModelScope.cancel()
        if (::editor.isInitialized) editor.viewModelScope.cancel()
        if (::fixture.isInitialized) runBlocking { fixture.close() }
    }

    private fun closeKeyboard() {
        Espresso.closeSoftKeyboard()
        compose.waitUntil(5_000) {
            hostView?.let { ViewCompat.getRootWindowInsets(it)?.isVisible(WindowInsetsCompat.Type.ime()) } != true
        }
        InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5_000)
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)
    private fun field(placeholder: Int) = compose.onNode(hasSetTextAction() and hasText(text(placeholder)))
    private fun screenshot(name: String) {
        val folder = File(context.cacheDir, "note-editor-evidence").apply { mkdirs() }
        compose.onRoot().captureToImage().asAndroidBitmap().let { bitmap ->
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun show(dark: Boolean = false, large: Boolean = false,
                     snapshot: EmbeddedWalletContent.Snapshot? = null, chinese: Boolean = false) {
        compose.setContent {
            val density = LocalDensity.current
            val activityContext = LocalContext.current
            hostView = LocalView.current
            val baseConfiguration = LocalConfiguration.current
            val localized = remember(activityContext, baseConfiguration, chinese) {
                if (chinese) android.view.ContextThemeWrapper(activityContext, 0).apply {
                    applyOverrideConfiguration(Configuration(baseConfiguration).apply {
                        setLocale(Locale.SIMPLIFIED_CHINESE)
                    })
                } else activityContext
            }
            CompositionLocalProvider(LocalContext provides localized,
                LocalUiSecurityManager provides fixture.security,
                LocalDensity provides Density(density.density, if (large) 1.5f else density.fontScale)) {
                MonicaTheme(darkTheme = dark) {
                    Surface(Modifier.fillMaxSize()) {
                        if (visible) AddEditNoteScreen(noteId = editingId, onNavigateBack = {
                            returned = true; visible = false
                        }, initialStorageExplicit = true, viewModel = notes, editorViewModel = editor,
                            embeddedDraft = snapshot,
                            onEmbeddedSave = if (snapshot != null) ({ result -> embeddedResult = result }) else null)
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.waitUntil(20_000) { editor.uiState.value.hasAppliedInitialStorage }
    }

    @Test fun newNoteSavesTitleBodyTagsAndFavoriteAndReopens() {
        show()
        val title = "${fixture.prefix}-saved"
        field(R.string.title).performTextInput(title)
        field(R.string.note_placeholder).performTextInput("# Synthetic note\n- [ ] Read it")
        field(R.string.note_tags_placeholder).performScrollTo().performTextInput("work, 测试")
        closeKeyboard()
        compose.onNodeWithContentDescription(text(R.string.favorite)).performClick()
        compose.onNodeWithContentDescription(text(R.string.save)).performClick()
        compose.waitUntil(15_000) { returned }
        val saved = runBlocking {
            withTimeout(15_000) {
                fixture.db.secureItemDao().getAllItems().first { items -> items.any { it.title == title } }
                    .single { it.title == title }
            }
        }
        val loaded = runBlocking { notes.getNoteById(saved.id) }!!
        val data = NoteContentCodec.decodeFromItem(loaded)
        assertEquals("# Synthetic note\n- [ ] Read it", data.content)
        assertEquals(listOf("work", "测试"), data.tags)
        assertTrue(loaded.isFavorite)
        compose.runOnIdle { editingId = saved.id; visible = true }
        compose.waitUntil(15_000) { editor.uiState.value.currentNote?.id == saved.id }
        compose.onNode(hasSetTextAction() and hasText(title)).assertExists()
        assertEquals(data.content, editor.uiState.value.contentField.text)
        screenshot("saved-reopened")
    }

    @Test fun previewTaskAndFullscreenKeepTextSelectionAndEmbeddedMetadata() {
        val snapshot = EmbeddedWalletContent.create(SecureItem(itemType = ItemType.NOTE,
            title = "${fixture.prefix}-embedded", itemData = """{"content":"Alpha\n- [ ] Task","tags":["work"],"isMarkdown":true,"future":7}"""))
        show(snapshot = snapshot)
        compose.waitUntil(10_000) { editor.uiState.value.contentField.text.startsWith("Alpha") }
        compose.onNode(hasSetTextAction() and hasText("Alpha\n- [ ] Task"))
            .performTextInputSelection(TextRange(0, 5))
        compose.onNodeWithContentDescription("Bold").performClick()
        assertEquals("**Alpha**\n- [ ] Task", editor.uiState.value.contentField.text)
        closeKeyboard()
        compose.onNodeWithText(text(R.string.note_mode_preview)).performScrollTo().performClick()
        compose.waitUntil { editor.uiState.value.isMarkdownPreview }
        compose.onNode(isToggleable() and isOff()).performClick()
        assertEquals("**Alpha**\n- [x] Task", editor.uiState.value.contentField.text)
        compose.onNode(isToggleable()).assertIsOn()
        compose.onNodeWithContentDescription(text(R.string.legacy_ui_fullscreen_edit)).performClick()
        compose.onNodeWithContentDescription(text(R.string.legacy_ui_fullscreen_exit)).assertIsDisplayed()
        compose.onNode(isToggleable()).assertIsOn()
        screenshot("fullscreen-preview")
        compose.onNodeWithText(text(R.string.note_mode_edit)).performClick()
        compose.onNode(hasSetTextAction() and hasText("**Alpha**\n- [x] Task")).assertExists()
        Espresso.pressBack()
        compose.onNodeWithContentDescription(text(R.string.legacy_ui_fullscreen_edit)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.save)).performClick()
        compose.waitUntil(10_000) { embeddedResult != null }
        assertEquals(7, embeddedResult!!.snapshot.itemData["future"]!!.jsonPrimitive.int)
        assertEquals("work", embeddedResult!!.snapshot.itemData["tags"]!!.jsonArray.single().jsonPrimitive.content)
        assertEquals("**Alpha**\n- [x] Task", embeddedResult!!.snapshot.itemData["content"]!!.jsonPrimitive.content)
    }

    @Test fun allFormattingActionsRemainReachableAndKeepTheirTextRules() {
        val expected = linkedMapOf(MarkdownEditorAction.List to "- alpha", MarkdownEditorAction.Checkbox to "[ ] alpha",
            MarkdownEditorAction.Heading to "# alpha", MarkdownEditorAction.Bold to "**alpha**",
            MarkdownEditorAction.Italic to "*alpha*", MarkdownEditorAction.Underline to "_alpha_",
            MarkdownEditorAction.Strike to "~~alpha~~", MarkdownEditorAction.Quote to "> alpha",
            MarkdownEditorAction.CodeBlock to "```\nalpha\n```", MarkdownEditorAction.Image to "alpha")
        var last: MarkdownEditorAction? = null
        var content = TextFieldValue("alpha", TextRange(0, 5))
        compose.setContent { MonicaTheme { MarkdownQuickToolbar(onAction = {
            last = it; content = applyMarkdownAction(content, it)
        }) } }
        expected.forEach { (action, result) ->
            compose.runOnIdle { content = TextFieldValue("alpha", TextRange(0, 5)); last = null }
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(action.name))
            compose.onNodeWithContentDescription(action.name).assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(action, last); assertEquals(result, content.text) }
        }
    }

    @Test fun customFieldEntryKeepsValuesAndDeleteConfirmation() {
        show()
        field(R.string.title).performTextInput("${fixture.prefix}-field")
        closeKeyboard()
        compose.onNodeWithText(text(R.string.custom_field_add)).performScrollTo().performClick()
        compose.waitUntil { editor.uiState.value.customFields.size == 1 }
        field(R.string.custom_field_name_placeholder).performScrollTo().performTextInput("Reference")
        compose.onNode(hasSetTextAction() and hasText(text(R.string.custom_field_value)))
            .performScrollTo().performTextInput("synthetic-value")
        closeKeyboard()
        assertEquals("Reference", editor.uiState.value.customFields.single().title)
        assertEquals("synthetic-value", editor.uiState.value.customFields.single().value)
        compose.onNodeWithContentDescription(text(R.string.collapse)).performScrollTo().performClick()
        screenshot("custom-field")
        compose.onNodeWithContentDescription(text(R.string.delete)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        assertEquals(1, editor.uiState.value.customFields.size)
        compose.onNodeWithContentDescription(text(R.string.delete)).performClick()
        compose.onNodeWithText(text(R.string.delete)).performClick()
        compose.waitUntil { editor.uiState.value.customFields.isEmpty() }
    }

    @Test fun imagePickerCancelAndBackDoNotCreateANote() {
        show()
        field(R.string.title).performTextInput("${fixture.prefix}-cancel")
        closeKeyboard()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription("Image"))
        compose.onNodeWithContentDescription("Image").performClick()
        compose.onNodeWithText(text(R.string.gallery)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.camera)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        assertTrue(editor.uiState.value.noteImagePaths.isEmpty())
        compose.onNodeWithContentDescription(text(R.string.back)).performClick()
        assertTrue(returned)
        assertTrue(runBlocking { fixture.db.secureItemDao().getAllItems().first().none { it.title.startsWith(fixture.prefix) } })
    }

    @Test fun keyboardKeepsTheBodyAndFormattingToolbarUsable() {
        show()
        field(R.string.note_placeholder).performClick().performTextInput("Synthetic keyboard text")
        compose.waitUntil(10_000) {
            val view = hostView ?: return@waitUntil false
            val insets = ViewCompat.getRootWindowInsets(view) ?: return@waitUntil false
            val keyboardHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val toolbarBottom = compose.onNodeWithContentDescription("Bold").fetchSemanticsNode().boundsInWindow.bottom
            insets.isVisible(WindowInsetsCompat.Type.ime()) && keyboardHeight > 100 * view.resources.displayMetrics.density &&
                toolbarBottom <= view.rootView.height - keyboardHeight
        }
        compose.onNodeWithContentDescription("Bold").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(editor.uiState.value.contentField.text.contains("Synthetic keyboard text"))
        assertTrue(editor.uiState.value.contentField.text.contains("**"))
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(300, 5_000)
        assertTrue(hostView?.let {
            ViewCompat.getRootWindowInsets(it)?.isVisible(WindowInsetsCompat.Type.ime())
        } == true)
        val keyboardTop = hostView!!.rootView.height - ViewCompat.getRootWindowInsets(hostView!!)!!
            .getInsets(WindowInsetsCompat.Type.ime()).bottom
        assertTrue(compose.onNodeWithContentDescription("Bold").fetchSemanticsNode().boundsInWindow.bottom <= keyboardTop)
        assertTrue(compose.onNodeWithContentDescription(text(R.string.save)).fetchSemanticsNode().boundsInWindow.bottom <= keyboardTop)
        val bitmap = automation.takeScreenshot()
        val folder = File(context.cacheDir, "note-editor-evidence").apply { mkdirs() }
        File(folder, "keyboard-toolbar.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        closeKeyboard()
        compose.onNodeWithContentDescription(text(R.string.save)).assertIsDisplayed()
    }

    @Test fun chineseDarkEmptyEditorRetainsAccessibleActions() {
        show(dark = true, chinese = true)
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(3)
        val tabs = compose.onAllNodes(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab))
        tabs.assertCountEquals(2)
        tabs[0].assertHeightIsAtLeast(48.dp)
        tabs[1].assertHeightIsAtLeast(48.dp)
        screenshot("chinese-dark-empty")
    }

    @Test fun largeTextLightEditorKeepsPreviewAndSaveReachable() {
        show(large = true)
        field(R.string.title).performTextInput("${fixture.prefix}-large")
        field(R.string.note_placeholder).performTextInput("# A long synthetic heading\nA readable body.")
        closeKeyboard()
        compose.onNodeWithText(text(R.string.note_mode_preview)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(text(R.string.save)).assertIsDisplayed()
        screenshot("large-light-preview")
        compose.onNodeWithContentDescription(text(R.string.legacy_ui_fullscreen_edit)).performClick()
        compose.onNodeWithContentDescription(text(R.string.legacy_ui_fullscreen_exit)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.note_mode_edit)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.note_mode_preview)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.save)).assertIsDisplayed()
        screenshot("large-fullscreen-preview")
    }
}
