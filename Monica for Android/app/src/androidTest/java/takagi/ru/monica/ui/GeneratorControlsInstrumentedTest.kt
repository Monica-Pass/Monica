package takagi.ru.monica.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import org.junit.After
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.model.SshKeyData
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.screens.*
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.GpgKeyGenerator
import takagi.ru.monica.viewmodel.*

/** Real presentation callbacks, synthetic data, and screenshots of all six generator modes. */
class GeneratorControlsInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun openSyntheticSession() {
        check(android.os.Process.myUid() / 100000 > 0)
        SessionManager.attachAppContext(context); SessionManager.markUnlocked()
    }
    @After fun closeSyntheticSession() { SessionManager.markLocked() }

    private fun label(id: Int) = compose.onNodeWithText(context.getString(id))
    private fun click(id: Int) { label(id).performScrollTo().performClick() }
    private fun field(id: Int) = compose.onNode(hasText(context.getString(id)) and hasSetTextAction())
    private fun capture(name: String) {
        val file = context.filesDir.resolve("generator-controls/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun textOptionsKeepTheirBindingsAndEveryModeRemainsReachable() = runBlocking {
        check(android.os.Process.myUid() / 100000 > 0)
        check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val master = InstrumentationRegistry.getArguments().getString("syntheticMasterPassword")!!
        if (!security.isMasterPasswordSet()) security.setMasterPassword(master)
        check(security.unlockVaultWithPassword(master))
        SessionManager.attachAppContext(context); SessionManager.markUnlocked()
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val passwords = PasswordViewModel(PasswordRepository(db.passwordEntryDao(), categoryDao = db.categoryDao()),
            security, customFieldRepository = CustomFieldRepository(db.customFieldDao()), strings = AppLocaleStringResolver(context))
        val generator = GeneratorViewModel()
        var dark by mutableStateOf(false)
        try {
            compose.setContent { MonicaTheme(darkTheme = dark) { GeneratorScreen({}, passwords, viewModel = generator) } }
            compose.waitUntil(10000) { generator.symbolResult.value.isNotEmpty() }
            compose.runOnIdle { generator.updateSelectedGenerator(GeneratorType.SYMBOL) }
            for ((id, state) in listOf(
                R.string.include_uppercase to generator.includeUppercase,
                R.string.include_lowercase to generator.includeLowercase,
                R.string.include_numbers to generator.includeNumbers,
                R.string.include_symbols to generator.includeSymbols,
                R.string.generator_exclude_similar to generator.excludeSimilar,
                R.string.generator_exclude_ambiguous to generator.excludeAmbiguous
            )) {
                val initial = state.value
                click(id)
                compose.runOnIdle { assertEquals(!initial, state.value) }
                click(id)
                compose.runOnIdle { assertEquals(initial, state.value) }
            }
            label(R.string.include_uppercase).performScrollTo()
            capture("symbol-settings")
            compose.runOnIdle { generator.updateIncludeSymbols(true) }
            click(R.string.generator_symbols_setup)
            click(R.string.generator_symbols_mode_whitelist)
            field(R.string.generator_custom_symbols_label).performScrollTo().performTextReplacement("!#")
            compose.runOnIdle {
                assertFalse(generator.useSymbolExclusionMode.value)
                assertEquals("!#", generator.customSymbols.value)
            }
            capture("symbol-whitelist")
            click(R.string.generator_symbols_mode_exclude)
            click(R.string.generator_exclude_amp_bang)
            compose.runOnIdle { assertEquals("&!", generator.excludedSymbols.value) }
            click(R.string.generator_custom_symbols_reset)
            compose.runOnIdle { assertEquals("", generator.excludedSymbols.value) }
            capture("symbol-exclusions")
            click(R.string.generator_symbols_setup)
            compose.runOnIdle { generator.updateSelectedGenerator(GeneratorType.PASSWORD) }
            val first = generator.firstLetterUppercase.value
            click(R.string.generator_first_letter_uppercase)
            compose.runOnIdle { assertEquals(!first, generator.firstLetterUppercase.value) }
            val numbers = generator.includeNumbersInPassword.value
            click(R.string.generator_include_numbers_in_password)
            compose.runOnIdle { assertEquals(!numbers, generator.includeNumbersInPassword.value) }
            val counts = generator.separatorCountsTowardsLength.value
            click(R.string.generator_separator_counts_towards_length)
            compose.runOnIdle { assertEquals(!counts, generator.separatorCountsTowardsLength.value) }
            field(R.string.generator_custom_separator).performScrollTo().performTextReplacement("::")
            compose.runOnIdle { assertEquals("::", generator.customSeparator.value) }
            capture("password-settings")
            compose.runOnIdle { generator.updateSelectedGenerator(GeneratorType.PASSPHRASE) }
            field(R.string.delimiter).performScrollTo().performTextReplacement("/")
            val capital = generator.passphraseCapitalize.value
            click(R.string.capitalize_first_letter)
            val number = generator.passphraseIncludeNumber.value
            click(R.string.add_number_at_end)
            field(R.string.custom_word_optional).performScrollTo().performTextReplacement("Synthetic")
            field(R.string.custom_mnemonic_words_optional).performScrollTo().performTextReplacement("ocean forest river meadow")
            compose.runOnIdle {
                assertEquals("/", generator.passphraseDelimiter.value)
                assertEquals(!capital, generator.passphraseCapitalize.value)
                assertEquals(!number, generator.passphraseIncludeNumber.value)
                assertEquals("Synthetic", generator.passphraseCustomWord.value)
                assertEquals("ocean forest river meadow", generator.passphraseCustomWords.value)
            }
            capture("passphrase-settings")
            compose.runOnIdle { generator.updateSelectedGenerator(GeneratorType.PIN) }
            val slider = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).onFirst()
            slider.performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(6f) }
            compose.waitUntil(5000) { generator.pinResult.value.length == 6 }
            assertTrue(generator.pinResult.value.all(Char::isDigit))
            capture("pin-settings")
            compose.runOnIdle { generator.updateSelectedGenerator(GeneratorType.SSH_KEY) }
            label(R.string.ssh_key_algorithm_label).performScrollTo().assertIsDisplayed()
            capture("ssh-settings")
            compose.runOnIdle { generator.updateSelectedGenerator(GeneratorType.GPG_KEY) }
            compose.onNodeWithTag("gpg_name").performScrollTo().assertIsDisplayed()
            capture("gpg-settings")
            compose.runOnIdle { dark = true; generator.updateSelectedGenerator(GeneratorType.SYMBOL) }
            label(R.string.include_uppercase).performScrollTo()
            capture("symbol-settings-dark")
        } finally {
            passwords.viewModelScope.cancel(); generator.viewModelScope.cancel(); db.close()
            SessionManager.markLocked()
        }
    }

    @Test fun sshSelectorsKeepExactAlgorithmAndSizeCallbacks() {
        var algorithm by mutableStateOf(SshKeyData.ALGORITHM_ED25519)
        var size by mutableIntStateOf(3072)
        compose.setContent { MonicaTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                GeneratorSshKeySection(algorithm, { algorithm = it }, size, { size = it })
            }
        } }
        click(R.string.ssh_key_algorithm_rsa)
        compose.runOnIdle { assertEquals(SshKeyData.ALGORITHM_RSA, algorithm) }
        compose.onNodeWithText("4096 bits").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(4096, size) }
        capture("ssh-rsa-settings")
        click(R.string.ssh_key_algorithm_ed25519)
        label(R.string.ssh_key_size_label).assertDoesNotExist()
        compose.runOnIdle { assertEquals(4096, size) }
    }

    @Test fun sharedGpgFormPreservesValidationPasswordMaskingAndBusyState() {
        val editor = GpgEditorViewModel()
        val completion = CompletableDeferred<GpgKeyGenerator.Key>()
        try {
            compose.setContent { MonicaTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { GpgGenerationForm(editor, showHeading = false) }
            } }
            compose.runOnIdle { editor.email = "invalid address"; editor.generate() }
            label(R.string.gpg_name_invalid).assertExists()
            label(R.string.gpg_email_invalid).assertExists()
            compose.onNodeWithTag("gpg_name").performScrollTo().performTextReplacement("Synthetic User")
            compose.onNodeWithTag("gpg_email").performScrollTo().performTextReplacement("synthetic@example.invalid")
            compose.onNodeWithTag("gpg_passphrase").performScrollTo().performTextReplacement("synthetic secret")
            compose.onNodeWithTag("gpg_passphrase").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
            compose.runOnIdle {
                assertEquals("Synthetic User", editor.name); assertEquals("synthetic@example.invalid", editor.email)
                assertEquals("synthetic secret", editor.passphrase); assertFalse(editor.nameInvalid); assertFalse(editor.emailInvalid)
            }
            click(R.string.ssh_key_algorithm_label)
            compose.onNodeWithText("RSA 4096").performClick()
            click(R.string.gpg_expiry)
            label(R.string.gpg_no_expiry).performClick()
            compose.runOnIdle { assertEquals(4096, editor.bits); assertEquals(0, editor.days) }
            capture("gpg-form")
            compose.runOnIdle { editor.perform { completion.await() } }
            for (tag in listOf("gpg_name", "gpg_email", "gpg_passphrase")) {
                compose.onNodeWithTag(tag).assertIsNotEnabled()
            }
            label(R.string.gpg_expiry).performScrollTo().performTouchInput { click() }
            compose.onNode(isPopup()).assertDoesNotExist()
            compose.runOnIdle { assertEquals(4096, editor.bits); assertEquals(0, editor.days) }
        } finally { editor.viewModelScope.cancel() }
    }

    @Test fun symbolRuleExpansionHasIntermediateFramesAndReducedMotionSettlesImmediately() {
        var expanded by mutableStateOf(false)
        var motion by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalExpansionAnimationsEnabled provides motion) {
                androidx.compose.material3.MaterialTheme {
                    Column(Modifier.width(340.dp)) {
                        GeneratorSymbolRulesCard(
                            includeSymbols = true, expanded = expanded, onToggleExpanded = { expanded = !expanded },
                            useSymbolExclusionMode = false, onUseSymbolExclusionModeChange = {},
                            defaultSymbols = "!@#", excludedSymbolsSet = emptySet(), filteredAllowedSymbols = "!@#",
                            customSymbols = "!@#", onToggleExcludedSymbol = {}, onClearExcludedSymbols = {},
                            onExcludeAmpBang = {}, onCustomSymbolsChange = {}, onResetCustomSymbols = {},
                            index = 0, count = 1, modifier = Modifier.testTag("rules-motion"))
                        androidx.compose.material3.Text("Following control", Modifier.testTag("rules-following"))
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        fun height() = compose.onNodeWithTag("rules-motion").fetchSemanticsNode().boundsInRoot.height
        fun advance(ms: Long) { compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
        val collapsed = height()
        compose.runOnIdle { expanded = true }
        val heights = mutableListOf<Float>()
        repeat(12) {
            advance(32)
            val bounds = compose.onNodeWithTag("rules-motion").fetchSemanticsNode().boundsInRoot
            heights += bounds.height
            assertEquals(bounds.bottom, compose.onNodeWithTag("rules-following").fetchSemanticsNode().boundsInRoot.top, 1f)
        }
        advance(1000)
        val full = height()
        assertTrue("Expansion must produce intermediate heights: $heights", heights.any { it > collapsed + 1 && it < full - 1 })
        compose.runOnIdle { expanded = false }
        advance(96)
        assertTrue(height() > collapsed && height() < full)
        compose.runOnIdle { motion = false }
        advance(32)
        assertEquals(collapsed, height(), 1f)
        compose.runOnIdle { expanded = true }
        advance(32)
        assertEquals(full, height(), 1f)
        context.filesDir.resolve("generator-controls-motion.txt").writeText("expand=$heights; collapsed=$collapsed; full=$full; reduced motion settled immediately")
    }
}
