package takagi.ru.monica.autofill_ng

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.service.autofill.Dataset
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.EditText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.auth.AutofillSessionGrants
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.SettingsManager

/** Real picker Activity, authentication and touch gestures in a disposable application ID. */
class AutofillPickerLandscapeScrollTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val database by lazy { PasswordDatabase.getDatabase(context) }
    private lateinit var security: SecurityManager
    private var scenario: ActivityScenario<AutofillPickerActivityV2>? = null
    private var launchedActivity: AutofillPickerActivityV2? = null
    private val passwordIds = mutableListOf<Long>()
    private val itemIds = mutableListOf<Long>()
    private val prefix = "Scroll-${UUID.randomUUID().toString().take(6)}"
    private val master = "Synthetic-landscape-334!"
    private val selectedPassword = "Synthetic-selected-password!"
    private lateinit var targets: ArrayList<AutofillId>

    @Before fun prepare(): Unit = runBlocking {
        check(context.packageName.matches(Regex("takagi\\.ru\\.monica\\.autofilllandscape(main|fd)334\\.scrollfix")))
        check(arguments.getString("isolatedPackage") == context.packageName)
        check(database.passwordEntryDao().getAllPasswordEntriesSync().isEmpty())
        check(database.secureItemDao().getAllItemsIncludingArchived().first().isEmpty())
        check(database.localKeePassDatabaseDao().getAllDatabases().first().isEmpty())
        check(database.localMdbxDatabaseDao().getAllDatabases().first().isEmpty())
        check(database.bitwardenVaultDao().getAllVaults().isEmpty())
        security = SecurityManager(context)
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(master))
        SessionManager.attachAppContext(context)
        SessionManager.markLocked()
        check(security.unlockVaultWithPassword(master))
        val settings = SettingsManager(context)
        settings.updateLanguage(Language.ENGLISH)
        settings.updateBiometricEnabled(false)
        settings.updateAutofillAuthRequired(true)
        settings.updateAutofillKeepUnlocked(true)
        settings.updateAutoLockMinutes(5)
        settings.updateIconCardsEnabled(false)
        // Synthetic isolated package only; production screenshot policy is unchanged.
        settings.updateScreenshotProtectionEnabled(false)
        SessionManager.updateAutoLockTimeout(5)
        AutofillPreferences(context).setV2DefaultSourceFilter(AutofillPreferences.AutofillDefaultSourceFilter.LOCAL)
        repeat(30) { index ->
            val n = index.toString().padStart(2, '0')
            passwordIds += database.passwordEntryDao().insertPasswordEntry(PasswordEntry(
                title = "$prefix-Password-$n", username = "synthetic-user-$n",
                password = security.encryptData(selectedPassword), website = "https://scroll.example.test", sortOrder = index,
                updatedAt = java.util.Date(1_700_000_000_000L - index * 1_000L)))
            itemIds += database.secureItemDao().insertItem(SecureItem(itemType = ItemType.BANK_CARD,
                title = "$prefix-Card-$n", sortOrder = index, updatedAt = java.util.Date(1_700_000_000_000L - index * 1_000L), itemData = Json.encodeToString(BankCardData(
                    cardNumber = security.encryptData("4111111111111111"), cardholderName = "SYNTHETIC HOLDER",
                    expiryMonth = "12", expiryYear = "2030"))))
            itemIds += database.secureItemDao().insertItem(SecureItem(itemType = ItemType.DOCUMENT,
                title = "$prefix-Document-$n", sortOrder = index, updatedAt = java.util.Date(1_700_000_000_000L - index * 1_000L), itemData = Json.encodeToString(DocumentData(
                    documentType = DocumentType.PASSPORT, documentNumber = security.encryptData("TEST-$n"),
                    fullName = "SYNTHETIC HOLDER"))))
            itemIds += database.secureItemDao().insertItem(SecureItem(itemType = ItemType.BILLING_ADDRESS,
                title = "$prefix-Address-$n", sortOrder = index, updatedAt = java.util.Date(1_700_000_000_000L - index * 1_000L), itemData = Json.encodeToString(BillingAddressData(
                    fullName = "SYNTHETIC HOLDER", streetAddress = "123 Test Street", city = "Test City"))))
        }
        AutofillSessionGrants.clear()
        assertFalse(SessionManager.isUnlocked.value)
    }

    @After fun cleanup(): Unit = runBlocking {
        // Finish directly before ActivityScenario waits for the main queue to idle. A focused
        // off-screen text cursor may keep drawing after a failed search assertion.
        instrumentation.runOnMainSync { launchedActivity?.finish() }
        scenario?.close()
        AutofillSessionGrants.clear()
        if (::security.isInitialized) {
            check(security.unlockVaultWithPassword(master))
            passwordIds.forEach { database.passwordEntryDao().deletePasswordEntryById(it) }
            itemIds.forEach { database.secureItemDao().deleteItemById(it) }
            assertTrue(database.passwordEntryDao().getAllPasswordEntriesSync().isEmpty())
            assertTrue(database.secureItemDao().getAllItemsIncludingArchived().first().isEmpty())
            SecurityManager.clearRuntimeUnlockCache()
        }
    }

    @Test fun landscapeSwipeReachesPasswordsAndReturnsExactFrameworkDataset() {
        launch(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        capture("landscape-before-swipe")
        reach(hasText("$prefix-Password-29"))
        capture("landscape-scrolled-passwords")
        compose.onNodeWithText("$prefix-Password-29").performClick()
        compose.onNodeWithTag("autofill_action_default").performScrollTo().performClick()
        val current = requireNotNull(scenario)
        compose.waitUntil(15_000) { current.state == Lifecycle.State.DESTROYED }
        val result = current.result
        assertEquals(Activity.RESULT_OK, result.resultCode)
        @Suppress("DEPRECATION")
        val dataset = requireNotNull(result.resultData.getParcelableExtra<Dataset>(AutofillManager.EXTRA_AUTHENTICATION_RESULT))
        @Suppress("UNCHECKED_CAST")
        val ids = Dataset::class.java.getMethod("getFieldIds").invoke(dataset) as List<AutofillId>
        @Suppress("UNCHECKED_CAST")
        val values = Dataset::class.java.getMethod("getFieldValues").invoke(dataset) as List<AutofillValue>
        val delivered = ids.zip(values).associate { (id, value) -> id to value.textValue.toString() }
        assertEquals(targets.toSet(), delivered.keys)
        assertEquals("synthetic-user-29", delivered[targets[0]])
        assertEquals(selectedPassword, delivered[targets[1]])
        assertFalse(SessionManager.isUnlocked.value)
    }

    @Test fun landscapeExpandedFiltersWalletTabsAndSearchRemainReachable() {
        launch(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        compose.onNodeWithText("Filter").performClick()
        val localSource = hasText("Monica") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
        reach(localSource)
        compose.onNode(localSource).performClick()
        capture("landscape-filter-expanded")
        reach(hasText("Filter"), upwards = false)
        compose.onNodeWithText("Filter").performClick()
        for ((label, kind) in listOf("Bank Card" to "Card", "Document" to "Document", "Billing Address" to "Address")) {
            val tab = hasText(label, substring = true, ignoreCase = true) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
            reach(hasText("Filter"), upwards = false)
            compose.onNode(tab).performScrollTo().performClick()
            reach(hasText("$prefix-$kind-29"))
            compose.onNodeWithText("$prefix-$kind-29").assertIsDisplayed().performClick()
            // No matching framework fields: wallet entries must retain their existing copy dialog.
            compose.onNodeWithText("Cancel").performClick()
        }
        reach(hasSetTextAction(), upwards = false)
        compose.onNode(hasSetTextAction()).performTextReplacement("$prefix-Address-29")
        hideIme()
        // The query and result have the same text; only the result is a non-editable action.
        reach(hasText("$prefix-Address-29") and hasClickAction() and !hasSetTextAction())
        capture("landscape-wallet-search")
        compose.onNodeWithText("Close").performClick()
        compose.waitUntil(10_000) { requireNotNull(scenario).state == Lifecycle.State.DESTROYED }
        assertEquals(Activity.RESULT_CANCELED, requireNotNull(scenario).result.resultCode)
    }

    @Test fun portraitScrollAndGlobalRelockKeepExistingProtection() {
        launch(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        capture("portrait-controls")
        compose.onNodeWithContentDescription("Add").performClick()
        compose.onNodeWithText(context.getString(R.string.autofill_generate_password)).assertIsDisplayed()
        capture("portrait-add-expanded")
        compose.onNodeWithContentDescription("Add").performClick()
        compose.onNodeWithText(context.getString(R.string.autofill_generate_password)).assertDoesNotExist()
        reach(hasText("$prefix-Password-00"))
        capture("portrait-suggested-passwords")
        compose.onNodeWithText("$prefix-Password-00").performClick()
        compose.onNodeWithTag("autofill_action_default").assertExists()
        compose.onNodeWithTag("autofill_actions_close").performClick()
        reach(hasText("$prefix-Password-29"))
        capture("portrait-scrolled-passwords")
        SecurityManager.clearRuntimeUnlockCache()
        compose.waitUntil(10_000) { requireNotNull(scenario).state == Lifecycle.State.DESTROYED }
        assertEquals(Activity.RESULT_CANCELED, requireNotNull(scenario).result.resultCode)
    }

    private fun launch(orientation: Int) {
        targets = compose.runOnUiThread { arrayListOf(EditText(context).autofillId, EditText(context).autofillId) }
        val args = AutofillPickerActivityV2.Args(applicationId = context.packageName,
            interactionIdentifier = "scroll-${UUID.randomUUID()}", fieldSignatureKey = "synthetic-scroll-field",
            autofillIds = targets, autofillHints = arrayListOf("USERNAME", "PASSWORD"),
            suggestedPasswordIds = passwordIds.take(2).toLongArray(), rememberLastFilled = false)
        scenario = ActivityScenario.launchActivityForResult(AutofillPickerActivityV2.getIntent(context, args))
        scenario!!.onActivity { launchedActivity = it; it.requestedOrientation = orientation }
        compose.waitUntil(20_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
        compose.onNode(hasSetTextAction()).performTextReplacement(master)
        hideIme()
        compose.onNodeWithText("Confirm").performClick()
        // Wait for all asynchronous category loads before taking the initial UI capture.
        compose.waitUntil(20_000) {
            listOf("Password 30", "Bank Card 30", "Document 30", "Billing Address 30").all { label ->
                compose.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    private fun hideIme() {
        scenario!!.onActivity { WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime()) }
        compose.waitForIdle()
    }

    private fun reach(matcher: SemanticsMatcher, upwards: Boolean = true) {
        repeat(45) {
            compose.waitForIdle()
            if (compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() &&
                runCatching { compose.onNode(matcher).assertIsDisplayed() }.isSuccess) return
            // Deliberately use touch swipes rather than semantic scroll-to: fixed headers used to
            // consume the entire viewport and intercept every gesture in short landscape windows.
            compose.onRoot().performTouchInput {
                val x = width * 0.5f
                val upper = height * 0.39f
                val lower = height * 0.88f
                swipe(Offset(x, if (upwards) lower else upper), Offset(x, if (upwards) upper else lower), 180)
            }
        }
        throw AssertionError("Touch scrolling could not reach $matcher")
    }

    private fun capture(name: String) {
        if (arguments.getString("captureScroll") != "true") return
        compose.waitForIdle()
        instrumentation.waitForIdleSync()
        val directory = File(context.filesDir, "landscape-scroll").apply { mkdirs() }
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}
