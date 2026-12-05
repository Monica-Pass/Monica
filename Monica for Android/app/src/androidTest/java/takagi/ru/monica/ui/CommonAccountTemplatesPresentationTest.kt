package takagi.ru.monica.ui

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.data.CommonAccountPreferences
import takagi.ru.monica.data.CommonAccountTemplate
import takagi.ru.monica.data.model.BillingAddress
import takagi.ru.monica.data.model.isEmpty
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.screens.CommonAccountTemplatesScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import java.io.File

/** Real UI and encrypted preferences, exclusively in an owned secondary Android user. */
class CommonAccountTemplatesPresentationTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var prefs: CommonAccountPreferences
    private var originalTemplates = emptyList<CommonAccountTemplate>()
    private var originalAddress = BillingAddress()
    private var ready = false
    private var back = false
    private val address = BillingAddress(streetAddress = "12 Example Street", city = "Sample City", postalCode = "100000", country = "Example")
    private val fixtures = listOf(CommonAccountTemplate("fixture-email", "email", content = "sample@example.invalid"),
        CommonAccountTemplate("fixture-phone", "phone", content = "5550100100"),
        CommonAccountTemplate("fixture-name", "name", content = "Sample Person"))

    @Before fun prepare() = runBlocking {
        check(android.os.Process.myUid() / 100000 > 0)
        check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val master = InstrumentationRegistry.getArguments().getString("syntheticMasterPassword")!!
        check(if (security.isMasterPasswordSet()) security.unlockVaultWithPassword(master) else security.setMasterPassword(master))
        SessionManager.attachAppContext(context); SessionManager.markUnlocked()
        prefs = CommonAccountPreferences(context, security)
        originalTemplates = prefs.templatesFlow.first(); originalAddress = prefs.billingAddress.first(); ready = true
        prefs.setTemplates(fixtures); prefs.setBillingAddress(address)
    }
    @After fun restore() = runBlocking {
        if (ready) { prefs.setTemplates(originalTemplates); prefs.setBillingAddress(originalAddress) }
        SessionManager.markLocked()
    }
    private fun show(font: Float = 1f, scale: Float = 1f, rtl: Boolean = false) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density * scale, font),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                MonicaTheme(darkTheme = font > 1f) { CommonAccountTemplatesScreen { back = true } }
            }
        }
        compose.waitUntil { compose.onAllNodesWithTag("billing_address_remove").fetchSemanticsNodes().isNotEmpty() }
    }
    private fun tag(name: String) = compose.onNodeWithTag(name)
    private fun row(name: String): SemanticsNodeInteraction {
        tag("account_templates_list").performScrollToNode(hasTestTag(name))
        return tag(name)
    }
    private fun dialogButton(id: Int) = compose.onNode(hasText(context.getString(id)) and hasClickAction() and hasAnyAncestor(isDialog()))
    private fun capture(name: String) {
        compose.waitForIdle()
        android.os.SystemClock.sleep(300) // Let the platform dialog window transition settle before capture.
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try { File(context.cacheDir, "account-templates-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        finally { bitmap.recycle() }
    }
    @Test fun editKeepsIdentityCancelKeepsOriginalAndDeleteRequiresConfirmation() {
        show(); capture("overview")
        row("account_template_fixture-email").performClick()
        tag("account_template_content").performTextReplacement("edited@example.invalid")
        tag("account_template_save").performScrollTo().performClick()
        compose.waitUntil { runBlocking { prefs.templatesFlow.first().any { it.id == "fixture-email" && it.content == "edited@example.invalid" } } }
        row("account_edit_fixture-email").performClick()
        tag("account_template_content").performTextReplacement("discard@example.invalid")
        compose.onNodeWithText(context.getString(R.string.cancel)).performScrollTo().performClick()
        row("account_delete_fixture-email").performClick(); dialogButton(R.string.cancel).performClick()
        assertEquals("edited@example.invalid", runBlocking { prefs.templatesFlow.first().first { it.id == "fixture-email" }.content })
        row("account_delete_fixture-email").performClick(); dialogButton(R.string.delete).performClick()
        compose.waitUntil { runBlocking { prefs.templatesFlow.first().none { it.id == "fixture-email" } } }
        assertEquals(fixtures.drop(1), runBlocking { prefs.templatesFlow.first() })
    }
    @Test fun createBlankValidationAndFiltersPreserveStoredTypes() {
        show(); tag("account_template_add").performClick(); capture("editor-normal")
        tag("account_template_save").performScrollTo().assertIsNotEnabled()
        tag("account_template_content").performScrollTo().performTextReplacement("new-account")
        tag("account_template_save").performScrollTo().performClick()
        compose.waitUntil { runBlocking { prefs.templatesFlow.first().size == 4 } }
        row("account_filter_1").performClick()
        row("account_template_fixture-email").assertIsDisplayed()
        tag("account_template_fixture-phone").assertDoesNotExist()
        row("account_filter_4").performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.no_results)).assertExists()
        assertEquals(4, runBlocking { prefs.templatesFlow.first().size })
    }
    @Test fun addressEditsSaveCancelAndRemoveUseExistingPreference() {
        show(); tag("billing_address_edit").performClick(); capture("address-editor")
        val street = compose.onNode(hasText(context.getString(R.string.street_address)) and hasSetTextAction())
        street.performTextReplacement("34 New Example Street")
        dialogButton(R.string.cancel).performClick()
        assertEquals(address, runBlocking { prefs.billingAddress.first() })
        tag("billing_address_edit").performClick()
        street.performTextReplacement("34 New Example Street")
        dialogButton(R.string.save).performClick()
        compose.waitUntil { runBlocking { prefs.billingAddress.first().streetAddress == "34 New Example Street" } }
        assertEquals(address.copy(streetAddress = "34 New Example Street"), runBlocking { prefs.billingAddress.first() })
        tag("billing_address_remove").performClick()
        compose.waitUntil { runBlocking { prefs.billingAddress.first().isEmpty() } }
        tag("billing_address_remove").assertDoesNotExist()
        assertEquals(fixtures, runBlocking { prefs.templatesFlow.first() })
    }
    @Test fun largeFontLongValuesScrollWithoutCoveringCreateOrEdit() {
        val long = "long-example-account-".repeat(12)
        runBlocking { prefs.setTemplates(listOf(CommonAccountTemplate("long", "account", content = long)) + fixtures) }
        show(font = 1.5f, scale = 1.3f)
        row("account_template_long")
        compose.onNodeWithText(long, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val layouts = mutableListOf<TextLayoutResult>(); action(layouts)
            assertFalse(layouts.single().hasVisualOverflow)
            assertEquals(1.5f, layouts.single().layoutInput.density.fontScale, .001f)
        }
        row("account_edit_fixture-name").assertIsDisplayed()
        tag("account_template_add").assertIsDisplayed()
        capture("large-dark")
        row("account_edit_fixture-name").performClick()
        tag("account_template_content").performScrollTo().assertTextContains("Sample Person")
        tag("account_template_save").performScrollTo().assertIsDisplayed()
        capture("editor-large-dark")
    }
    @Test fun compactRtlAndEmptyStateKeepCreateAndBackReachable() {
        runBlocking { prefs.setTemplates(emptyList()) }
        show(scale = .9f, rtl = true)
        tag("account_templates_list").performScrollToNode(hasText(context.getString(R.string.common_account_templates_empty_title)))
        tag("account_template_add").assertIsDisplayed()
        capture("empty-rtl")
        compose.onNodeWithContentDescription(context.getString(R.string.go_back)).performClick()
        assertTrue(back)
        assertTrue(runBlocking { prefs.templatesFlow.first().isEmpty() })
        assertEquals(address, runBlocking { prefs.billingAddress.first() })
    }
}
