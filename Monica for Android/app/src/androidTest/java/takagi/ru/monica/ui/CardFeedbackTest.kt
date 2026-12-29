package takagi.ru.monica.ui

import android.app.Application
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.PasswordTags
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.ui.screens.GeneratorScreen
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.*

class CardFeedbackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val requests = mutableListOf<Int>()
    private lateinit var db: PasswordDatabase
    private lateinit var security: SecurityManager
    private lateinit var passwords: PasswordViewModel
    private var enabled by mutableStateOf(true)
    private var mounted by mutableStateOf(true)

    @Before fun prepare() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName)
        check(runBlocking { SecureStorageStartup.prepareForEntry(context) } is SecureStartupResult.Ready)
        security = SecurityManager(context)
        SessionManager.attachAppContext(context)
        SessionManager.markUnlocked()
        db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        passwords = PasswordViewModel(
            PasswordRepository(db.passwordEntryDao(), categoryDao = db.categoryDao()),
            security, customFieldRepository = CustomFieldRepository(db.customFieldDao()),
            strings = AppLocaleStringResolver(context),
        )
        passwords.restoreAuthenticatedUiState()
    }

    @After fun close() {
        if (!::db.isInitialized) return
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { mounted = false }
        compose.waitForIdle()
        passwords.viewModelScope.cancel()
        db.close()
        SessionManager.markLocked()
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            if (mounted) CompositionLocalProvider(
                LocalView provides rememberHapticRecorder(requests),
                LocalHapticFeedbackEnabled provides enabled,
                LocalHapticFeedbackStrength provides 1,
                LocalUiSecurityManager provides security,
            ) { MaterialTheme { content() } }
        }
    }

    private fun expectTaps(count: Int) = compose.runOnIdle {
        assertEquals(List(count) { HapticFeedbackConstants.CONTEXT_CLICK }, requests)
    }

    @Test fun passwordTapKeepsTagInPlaceDuringExitAndLockRemovesIt() {
        val label = "Synthetic tag"
        val entry = PasswordEntry(id = 1, title = "Tagged entry", username = "sample", password = "", website = "")
        runBlocking {
            db.passwordEntryDao().insertPasswordEntry(entry)
            val tag = PasswordTags.put(emptyList(), listOf(label), clearNative = false).single()
            db.customFieldDao().insert(tag.toCustomField(entry.id, 0))
        }
        val settings = SettingsViewModel(SettingsManager(context))
        val local = LocalKeePassViewModel(context.applicationContext as Application, db.localKeePassDatabaseDao(), security)
        try {
            show {
                val nav = rememberNavController()
                NavHost(nav, startDestination = "list", exitTransition = { fadeOut(tween(500)) }) {
                    composable("list") {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            Column {
                                PasswordListContent(
                                    viewModel = passwords, settingsViewModel = settings, securityManager = security,
                                    keepassDatabases = emptyList(), mdbxDatabases = emptyList(), bitwardenVaults = emptyList(),
                                    localKeePassViewModel = local, stackCardMode = StackCardMode.AUTO,
                                    onRenameCategory = {}, onDeleteCategory = {},
                                    onPasswordClick = { nav.navigate("detail") },
                                    onSelectionModeChange = { _, _, _, _, _, _, _, _ -> },
                                )
                            }
                        }
                    }
                    composable("detail") { Text("Detail") }
                }
            }
            compose.waitUntil(15_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
            val title = compose.onNodeWithText(entry.title, useUnmergedTree = true)
            fun tag() = compose.onNodeWithText(label, useUnmergedTree = true)
            title.performTouchInput { down(center); cancel() }
            expectTaps(0)
            val before = tag().fetchSemanticsNode().boundsInRoot
            val titleBefore = title.fetchSemanticsNode().boundsInRoot
            compose.mainClock.autoAdvance = false
            title.performTouchInput { click() }
            repeat(8) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val current = tag().fetchSemanticsNode("Missing tag on exit frame $frame")
                assertEquals("Tag moved on exit frame $frame", before, current.boundsInRoot)
                val heading = compose.onNodeWithText(entry.title, useUnmergedTree = true)
                assertEquals("Title moved on exit frame $frame", titleBefore, heading.fetchSemanticsNode().boundsInRoot)
            }
            compose.onNodeWithText("Detail").assertExists()
            expectTaps(1)
            compose.runOnIdle { SessionManager.markLocked() }
            compose.mainClock.advanceTimeBy(48)
            tag().assertDoesNotExist()
        } finally {
            settings.viewModelScope.cancel()
            local.viewModelScope.cancel()
        }
    }

    @Test fun onlyManualGeneratorActionsRequestFeedback() {
        val generator = GeneratorViewModel()
        var refresh by mutableIntStateOf(0)
        try {
            show {
                GeneratorScreen({}, passwords, externalRefreshRequestKey = refresh,
                    onRefreshRequestConsumed = { refresh = 0 }, viewModel = generator)
            }
            compose.waitUntil(10_000) { generator.symbolResult.value.isNotEmpty() }
            expectTaps(0)
            val fab = compose.onNodeWithContentDescription(context.getString(R.string.regenerate))
            fab.performClick()
            expectTaps(1)
            compose.onNodeWithText(context.getString(R.string.generator_symbol)).performClick()
            expectTaps(2)
            compose.runOnIdle { refresh++ }
            compose.waitUntil(5_000) { refresh == 0 }
            expectTaps(3)
            compose.runOnIdle { enabled = false }
            fab.performClick()
            expectTaps(3)
        } finally {
            generator.viewModelScope.cancel()
        }
    }
}
