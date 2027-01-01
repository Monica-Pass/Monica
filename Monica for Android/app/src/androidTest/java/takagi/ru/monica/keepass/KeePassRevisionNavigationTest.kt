package takagi.ru.monica.keepass

import android.app.Application
import app.keemobile.kotpass.database.modifiers.modifyParentGroup
import app.keemobile.kotpass.models.EntryFields
import app.keemobile.kotpass.models.EntryValue
import java.util.UUID
import android.os.Bundle
import android.os.SystemClock.elapsedRealtime
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.LocalAnimatedVisibilityScope
import takagi.ru.monica.ui.PasswordListContent
import takagi.ru.monica.ui.navigation.easyNotesScreenEnter
import takagi.ru.monica.ui.navigation.easyNotesScreenExit
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.ui.screens.AddEditPasswordScreen
import takagi.ru.monica.ui.screens.PasswordDetailScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.*

class KeePassRevisionNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun editedRowIsVisibleOnReturnWithSmartGrouping() = verifyReturn(StackCardMode.AUTO, "smart")

    @Test fun expandedRootUsesOnlyTheSavedRevision() = verifyReturn(StackCardMode.ALWAYS_EXPANDED, "none")

    private fun verifyReturn(mode: StackCardMode, grouping: String) = runBlocking {
        val count = InstrumentationRegistry.getArguments().getString("kdbxRows")?.toInt() ?: 300
        require(count in 1..5000)
        KeePassDeleteInvestigationTest().scenario(databaseTransform = { database ->
            if (count == 300) database else database.modifyParentGroup {
                copy(entries = List(count) { index ->
                    entries.getOrNull(index) ?: entries.first().let { source ->
                        source.copy(uuid = UUID.randomUUID(), fields = EntryFields.of(
                            "Title" to EntryValue.Plain("Synthetic $index"),
                            "UserName" to EntryValue.Plain("user-$index"),
                            "Password" to requireNotNull(source.fields["Password"]),
                        ))
                    }
                })
            }
        }) { model, _, id, _, _ ->
            val runner = InstrumentationRegistry.getInstrumentation()
            val context = runner.targetContext
            val security = SecurityManager(context)
            val libraries = LocalKeePassViewModel(context.applicationContext as Application,
                PasswordDatabase.getDatabase(context).localKeePassDatabaseDao(), security)
            val settings = SettingsViewModel(SettingsManager(context))
            val visible = mutableStateOf(true)
            val returned = AtomicLong()
            val clicked = AtomicLong()
            val foreground = Mdbx2NativeReadSessions.isForeground
            Mdbx2NativeReadSessions.updateForeground(true)
            val hold = model.holdNativeKeePassRead(id)
            try {
                withContext(Dispatchers.Main) {
                    val filter = PasswordViewModel::class.java.getDeclaredField("_categoryFilter")
                    filter.isAccessible = true
                    @Suppress("UNCHECKED_CAST")
                    (filter.get(model) as MutableStateFlow<CategoryFilter>).value = CategoryFilter.KeePassDatabase(id)
                }
                val rows = withTimeout(30000) { model.passwordEntries.first { it.size == count } }
                val target = rows.single { it.title == "Synthetic 0" }
                lateinit var nav: NavHostController
                compose.setContent {
                    if (visible.value) MonicaTheme {
                        nav = rememberNavController()
                        NavHost(nav, startDestination = "list", enterTransition = { easyNotesScreenEnter() },
                            exitTransition = { easyNotesScreenExit() }, popEnterTransition = { easyNotesScreenEnter() },
                            popExitTransition = { easyNotesScreenExit() }) {
                            composable("list") {
                                CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                    PasswordListContent(viewModel = model, settingsViewModel = settings,
                                        securityManager = security, keepassDatabases = libraries.allDatabases.collectAsState().value,
                                        mdbxDatabases = emptyList(), bitwardenVaults = emptyList(), localKeePassViewModel = libraries,
                                        stackCardMode = mode, groupMode = grouping,
                                        onRenameCategory = {}, onDeleteCategory = {},
                                        onPasswordClick = { row ->
                                            clicked.set(row.id)
                                            nav.navigate("detail")
                                        },
                                        onSelectionModeChange = { _, _, _, _, _, _, _, _ -> })
                                }
                            }
                            composable("detail") {
                                PasswordDetailScreen(model, passwordId = clicked.get(), biometricEnabled = false,
                                    onNavigateBack = { nav.popBackStack() }, onEditPassword = {})
                            }
                            composable("edit") {
                                AddEditPasswordScreen(model, localKeePassViewModel = libraries, passwordId = target.id,
                                    onNavigateBack = { returned.set(elapsedRealtime()); check(nav.popBackStack()) })
                            }
                        }
                    }
                }
                fun waitForRow(title: String) {
                    compose.waitUntil(20000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
                    compose.onNodeWithText(title).assertIsDisplayed()
                }
                waitForRow(target.title)
                repeat(3) { round ->
                    val title = "Synthetic 0 edited $round"
                    compose.runOnIdle { nav.navigate("edit") }
                    compose.waitUntil(20000) { compose.onAllNodesWithTag("password_editor_title").fetchSemanticsNodes().isNotEmpty() }
                    compose.onNodeWithTag("password_editor_title").performTextReplacement(title)
                    val save = requireNotNull(compose.onNodeWithTag("password_editor_save").assertIsEnabled()
                        .fetchSemanticsNode().config[SemanticsActions.OnClick].action)
                    returned.set(0)
                    clicked.set(0)
                    val started = elapsedRealtime()
                    compose.runOnUiThread { assertTrue(save()) }
                    compose.waitUntil(20000) { returned.get() > 0 }
                    waitForRow(title)
                    val ready = elapsedRealtime()
                    compose.onNodeWithText(title).performClick()
                    compose.runOnIdle { assertEquals(target.id, clicked.get()) }
                    val detailPassword = hasContentDescription(context.getString(takagi.ru.monica.R.string.show)) and
                        hasAnyAncestor(hasTestTag("detail_password_${target.id}"))
                    compose.waitUntil(20000) { compose.onAllNodes(detailPassword).fetchSemanticsNodes().isNotEmpty() }
                    compose.onNode(detailPassword).assertIsDisplayed()
                    compose.onAllNodesWithText(title).onFirst().assertIsDisplayed()
                    compose.onNodeWithText("secret-0").assertDoesNotExist()
                    val detailReady = elapsedRealtime()
                    val committed = requireNotNull(model.monicaKeePassStore).presentationSnapshots.value.getValue(id)
                    val root = committed.scopeRows(KeePassPasswordNativeScope(id))
                    val matchMode = settings.settings.value.passwordWebsiteStackMatchMode
                    val prepared = committed.projectsFor(root, matchMode)
                    if (mode == StackCardMode.ALWAYS_EXPANDED && count in 9..384) {
                        val items = requireNotNull(prepared) { "Expanded root was not prepared" }.values.flatten()
                        assertEquals(count, items.size)
                        assertEquals(title, items.single { it.id == target.id }.title)
                        assertNull(committed.projectsFor(root.toList(), matchMode))
                        assertNull(committed.projectsFor(root, if (matchMode == "strict") "relaxed" else "strict"))
                    } else {
                        assertNull(prepared)
                    }
                    compose.runOnIdle { check(nav.popBackStack()) }
                    waitForRow(title)
                    runner.sendStatus(2, Bundle().apply {
                        putString("stream", "KDBX_NAV rows=$count round=$round saveMs=${returned.get() - started} " +
                            "returnToRowMs=${ready - returned.get()} totalMs=${ready - started} detailMs=${detailReady - ready}\n")
                    })
                }
            } finally {
                compose.runOnIdle { visible.value = false }
                compose.waitForIdle()
                hold.close()
                settings.viewModelScope.cancel()
                libraries.viewModelScope.cancel()
                if (!foreground) Mdbx2NativeReadSessions.updateForeground(false)
            }
        }
    }
}
