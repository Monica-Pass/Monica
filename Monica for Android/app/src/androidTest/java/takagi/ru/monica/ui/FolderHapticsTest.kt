package takagi.ru.monica.ui

import android.view.HapticFeedbackConstants.CONTEXT_CLICK
import android.view.HapticFeedbackConstants.LONG_PRESS
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.password.LocalKeePassListInteraction
import takagi.ru.monica.ui.password.design.GroupArt
import takagi.ru.monica.ui.password.design.GroupIcon
import takagi.ru.monica.ui.password.design.GroupIconScreen
import takagi.ru.monica.ui.password.design.PasswordLocation
import takagi.ru.monica.viewmodel.CategoryFilter

class FolderHapticsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val requests = mutableListOf<Int>()
    private var enabled by mutableStateOf(true)
    private var strength by mutableIntStateOf(1)
    private val root = CategoryFilter.KeePassDatabase(42)
    private val parent = CategoryFilter.KeePassGroupFilter(42, "Work")
    private val path = listOf(
        PasswordQuickFolderBreadcrumb("root", "DB", root, false),
        PasswordQuickFolderBreadcrumb("parent", "Work", parent, false),
        PasswordQuickFolderBreadcrumb("leaf", "Team", CategoryFilter.KeePassGroupFilter(42, "Work/Team"), true),
    )

    private fun render(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(
                LocalView provides rememberHapticRecorder(requests),
                LocalHapticFeedbackEnabled provides enabled,
                LocalHapticFeedbackStrength provides strength,
            ) { MaterialTheme(content = content) }
        }
    }

    @Test fun directAndCollapsedLinksFollowCurrentSettingsOncePerTap() {
        var width by mutableStateOf(340.dp)
        val targets = mutableListOf<CategoryFilter>()
        render {
            Column(Modifier.width(width)) {
                PasswordLocation(path, false, { targets.add(it) }, null, null)
            }
        }
        compose.onNodeWithText("DB").performTouchInput { click() }
        compose.onNodeWithText("Work").performTouchInput { click() }
        compose.onNodeWithText("Team").assertHasNoClickAction()
        compose.runOnIdle {
            assertEquals(listOf(root, parent), targets)
            assertEquals(listOf(CONTEXT_CLICK, CONTEXT_CLICK), requests)
            strength = 2
            width = 160.dp
        }
        val more = compose.activity.getString(R.string.password_picker_all_folders)
        compose.onNodeWithContentDescription(more).performTouchInput { click() }
        compose.runOnIdle { assertEquals(3, requests.size) }
        compose.onNodeWithText("Work").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf(root, parent, parent), targets)
            assertEquals(listOf(CONTEXT_CLICK, CONTEXT_CLICK, LONG_PRESS, LONG_PRESS), requests)
            enabled = false
        }
        compose.onNodeWithContentDescription(more).performTouchInput { click() }
        compose.onNodeWithText("DB").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf(root, parent, parent, root), targets)
            assertEquals(4, requests.size)
        }
    }

    @Test fun compactRootAndSyncSeparateLongPressFromClickAndIgnoreBusySync() {
        var busy by mutableStateOf(false)
        var synced = 0
        var target: CategoryFilter? = null
        val nested = listOf(path.first(), path.last().copy(title = "A very long folder name"))
        render {
            Column(Modifier.width(230.dp)) {
                val sync = MdbxPathSyncState(42, 3, busy) { synced++ }
                PasswordLocation(nested, false, { target = it }, sync, null)
            }
        }
        compose.onNodeWithContentDescription("DB").performTouchInput { click() }
        val button = compose.onNodeWithContentDescription(compose.activity.getString(R.string.legacy_ui_sync_mdbx))
        button.performTouchInput { longClick() }
        compose.runOnIdle {
            assertEquals(root, target)
            assertEquals(0, synced)
            assertEquals(listOf(CONTEXT_CLICK, CONTEXT_CLICK), requests)
        }
        button.performTouchInput { click() }
        compose.runOnIdle { busy = true }
        button.performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(1, synced)
            assertEquals(List(3) { CONTEXT_CLICK }, requests)
        }
    }

    @Test fun folderCardOnlyAcknowledgesAuthorizedNavigationAndEditing() {
        var allowed = true
        val actions = mutableListOf<String>()
        val shortcut = PasswordQuickFolderShortcut("work", "Work", "", false, parent, 1)
        render {
            CompositionLocalProvider(LocalKeePassListInteraction provides { allowed }) {
                PasswordQuickFolderShortcutsSection(listOf(shortcut), root, true,
                    groupEditor = { { actions.add("edit") } }, onNavigate = { actions.add("open") })
            }
        }
        val folder = compose.onNodeWithText("Work")
        folder.performTouchInput { click() }
        folder.performTouchInput { longClick() }
        compose.runOnIdle { allowed = false }
        folder.performTouchInput { click() }
        folder.performTouchInput { longClick() }
        compose.runOnIdle {
            assertEquals(listOf("open", "edit"), actions)
            assertEquals(listOf(CONTEXT_CLICK, CONTEXT_CLICK), requests)
        }
    }

    @Test fun iconSelectionAndSourceTabsOnlyAcknowledgeEnabledActions() {
        var importing by mutableStateOf(false)
        val actions = mutableListOf<String>()
        render {
            GroupIconScreen(GroupArt(GroupIcon.Key), emptyMap(), null, importing, false, null,
                onPage = { actions.add(it.name) }, onImport = { actions.add("import") },
                onSelect = { actions.add(it.icon.name) }, onBack = { actions.add("back") })
        }
        compose.onNodeWithTag("icon_World").performTouchInput { click() }
        compose.onNodeWithTag("icons_custom").performTouchInput { click() }
        val library = compose.onNodeWithTag("group_source_Library")
        library.performTouchInput { click() }
        compose.runOnIdle { importing = true }
        library.performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf("World", "Library"), actions)
            assertEquals(List(3) { CONTEXT_CLICK }, requests)
        }
    }
}
