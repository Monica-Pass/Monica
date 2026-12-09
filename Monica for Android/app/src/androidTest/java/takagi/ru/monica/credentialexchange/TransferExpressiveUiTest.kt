package takagi.ru.monica.credentialexchange

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.content.res.Configuration
import android.graphics.Bitmap
import android.view.ContextThemeWrapper
import androidx.compose.runtime.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.transfer.DatabaseExportJobs
import takagi.ru.monica.ui.screens.ExportDataScreen
import takagi.ru.monica.ui.screens.ImportDataScreen
import takagi.ru.monica.ui.theme.MonicaTheme

/** Actual production pages with synthetic storage, including compact screens and large text. */
class TransferExpressiveUiTest {
    @get:Rule val compose = createComposeRule()
    private val visible = mutableStateOf(true)
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private fun text(id: Int) = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
        setLocale(Locale.ENGLISH)
    }).getString(id)

    private fun screen(dark: Boolean, large: Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            val activity = LocalContext.current
            val baseConfiguration = LocalConfiguration.current
            val configuration = remember(baseConfiguration, large) { Configuration(baseConfiguration).apply {
                setLocale(Locale.ENGLISH); fontScale = if (large) 1.5f else 1f
            } }
            val localized = remember(activity, configuration) { ContextThemeWrapper(activity, 0).apply { applyOverrideConfiguration(configuration) } }
            CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides configuration,
                LocalResources provides localized.resources,
                LocalDensity provides Density(LocalDensity.current.density, configuration.fontScale)) {
                if (visible.value) MonicaTheme(darkTheme = dark) {
                    val background = MaterialTheme.colorScheme.background.toArgb()
                    SideEffect { (activity as? Activity)?.window?.setBackgroundDrawable(ColorDrawable(background)) }
                    content()
                }
            }
        }
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        // Dialog window alpha runs outside the Compose test clock.
        android.os.SystemClock.sleep(300)
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            val folder = File(context.filesDir, "transfer-expressive-captures").apply { mkdirs() }
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally { bitmap.recycle() }
    }
    private fun withFixture(block: (TransferFixture) -> Unit) = runBlocking {
        assertTrue(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        val fixture = TransferFixture()
        try { block(fixture) } finally {
            compose.runOnUiThread { visible.value = false }
            compose.waitForIdle()
            DatabaseExportJobs.dismiss()
            fixture.close()
        }
    }
    @Test fun importLightFormatsAndBackRemainUsable() = importPage(false, false)
    @Test fun importDarkLargeFormatsAndBackRemainUsable() = importPage(true, true)
    private fun importPage(dark: Boolean, large: Boolean) = withFixture {
        var back = false
        var imports = 0
        screen(dark, large) {
            ImportDataScreen(onNavigateBack = { back = true }, onImport = { imports++; Result.success(0) },
                onImportAegis = { imports++; Result.success(0) },
                onImportEncryptedAegis = { _, _ -> imports++; Result.success(0) },
                onImportSteamMaFile = { imports++; Result.success(0) },
                onImportZip = { _, _, _ -> imports++; Result.success(0) })
        }
        val suffix = if (dark) "dark-large" else "light"
        capture("import-$suffix")
        // Ordinary builds offer provider transfer; F-Droid starts directly at file import.
        if (compose.onAllNodesWithText(text(R.string.exchange_files)).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText(text(R.string.exchange_files)).performClick()
        }
        compose.onNodeWithText(text(R.string.start_import)).assertIsDisplayed().assertIsNotEnabled()
        capture("import-files-$suffix")
        compose.onNodeWithText(text(R.string.import_type_monica_backup_title)).performScrollTo().performClick()
        capture("import-formats-$suffix")
        compose.onNodeWithText(text(R.string.import_type_stratum_title)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.import_type_stratum_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.start_import)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(text(R.string.go_back)).performClick()
        compose.runOnIdle { assertTrue(back); assertEquals(0, imports) }
    }
    @Test fun exportLightFormatsAndCancelRemainUsable() = exportPage(false, false)
    @Test fun exportDarkLargeFormatsAndCancelRemainUsable() = exportPage(true, true)
    private fun exportPage(dark: Boolean, large: Boolean) = withFixture {
        var writes = 0
        screen(dark, large) {
            ExportDataScreen(onNavigateBack = {}, onExportZip = { _, _, _, _, _ -> writes++; Result.success("") },
                onExportKdbx = { _, _, _, _ -> writes++; Result.success("") },
                onLoadSteamMaFileCandidates = { Result.success(emptyList()) },
                onExportSteamMaFile = { _, _, _, _ -> writes++; Result.success("") })
        }
        val suffix = if (dark) "dark-large" else "light"
        compose.onNodeWithTag("database_export_start").assertIsDisplayed().assertIsEnabled()
        capture("export-$suffix")
        compose.onNodeWithText(text(R.string.transfer_zip_title)).performScrollTo().performClick()
        capture("export-formats-$suffix")
        compose.onNodeWithText(text(R.string.steam_mafile_export_title)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("database_export_start").assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.steam_mafile_export_title)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.export_option_kdbx)).performScrollTo().performClick()
        compose.onNodeWithTag("database_export_start").performClick()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(2)
        compose.onAllNodes(hasSetTextAction()).assertAll(
            SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Password))
        capture("export-password-$suffix")
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.runOnIdle { assertEquals(0, writes) }
    }
    @Test fun encryptedPasswordErrorAndCancelRemainUsableAtLargeText() = withFixture {
        var password by mutableStateOf("")
        var showing by mutableStateOf(true)
        var confirmations = 0
        screen(dark = true, large = true) {
            if (showing) takagi.ru.monica.ui.screens.EncryptedImportPasswordDialog(
                importType = "monica_zip", password = password,
                passwordError = text(R.string.import_data_password_incorrect_retry),
                isImporting = false, onPasswordChange = { password = it },
                onDismiss = { showing = false }, onConfirm = { confirmations++ })
        }
        compose.onNode(hasSetTextAction()).performClick().performTextInput("Synthetic password")
        compose.onNode(hasSetTextAction()).assert(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Password))
        compose.onNodeWithText(text(R.string.import_data_password_incorrect_retry)).performScrollTo().assertIsDisplayed()
        capture("password-error-dark-large")
        compose.onNodeWithText(text(R.string.cancel)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertFalse(showing); assertEquals(0, confirmations) }
    }

    @Test fun keepassKeyFileOnlyImportAndVisibilityRemainUsable() = withFixture {
        var password by mutableStateOf("")
        var passwordVisible by mutableStateOf(false)
        var picked by mutableStateOf(false)
        var confirmations = 0
        screen(dark = false, large = true) {
            takagi.ru.monica.ui.screens.KdbxImportPasswordDialog(
                password = password, passwordVisible = passwordVisible,
                keyFileName = if (picked) "Synthetic.keyx" else "", hasKeyFile = picked,
                isImporting = false, onPasswordChange = { password = it },
                onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                onPickKeyFile = { picked = true }, onDismiss = {}, onConfirm = { confirmations++ })
        }
        val secret = compose.onNode(hasSetTextAction())
        secret.performClick().performTextInput("Synthetic key password")
        secret.assert(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Password))
        fun renderedPassword(): String {
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            secret.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) {
                assertTrue(it(layouts))
            }
            return layouts.single().layoutInput.text.text
        }
        assertNotEquals("Synthetic key password", renderedPassword())
        compose.onNodeWithContentDescription(text(R.string.show_password)).performClick()
        compose.runOnIdle { assertTrue(passwordVisible) }
        assertEquals("Synthetic key password", renderedPassword())
        compose.onNodeWithContentDescription(text(R.string.hide_password)).performClick()
        compose.runOnIdle { assertFalse(passwordVisible) }
        assertNotEquals("Synthetic key password", renderedPassword())
        secret.performTextClearance()
        compose.onNodeWithText(text(R.string.import_data_btn)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(text(R.string.local_keepass_select_key_file)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.import_data_btn)).assertIsEnabled()
        capture("keepass-keyfile-large")
        compose.onNodeWithText(text(R.string.import_data_btn)).performClick()
        compose.runOnIdle { assertTrue(picked); assertEquals("", password); assertEquals(1, confirmations) }
    }

}
