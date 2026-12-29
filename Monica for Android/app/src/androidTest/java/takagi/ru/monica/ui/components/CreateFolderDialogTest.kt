package takagi.ru.monica.ui.components

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxEngineType
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.KeePassGroupInfo

class CreateFolderDialogTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chinese by lazy {
        context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        })
    }
    private var created: Triple<Long, String?, String>? = null
    private var dismissed = false
    private val visible = mutableStateOf(true)

    private fun show(target: CreateDialogTarget, large: Boolean = false) {
        val databases = (1L..40L).map { LocalKeePassDatabase(it, if (it == 11L) "Studio 11 · Design & Research" else "Studio $it", "synthetic") }
        val groups = flowOf(listOf(
            KeePassGroupInfo("Projects", "Projects", "a"),
            KeePassGroupInfo("Team A", "Projects/Team%20A", "b", parentUuid = "a"),
            KeePassGroupInfo("Archive", "Archive", "c"),
        ))
        val folders = flowOf(listOf(
            MdbxStoredFolderEntry("a", null, "Work", "", 0),
            MdbxStoredFolderEntry("b", "a", "Email", "", 0),
            MdbxStoredFolderEntry("c", null, "Home", "", 0),
            MdbxStoredFolderEntry("d", "c", "Email", "", 0),
        ))
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalContext provides chinese,
                LocalResources provides chinese.resources,
                LocalDensity provides Density(density.density, if (large) 1.5f else 1f),
            ) {
                MonicaTheme(darkTheme = !large) {
                    CreateCategoryDialog(
                        visible = visible.value, onDismiss = { dismissed = true },
                        categories = listOf(Category(1, "Home")), keepassDatabases = databases,
                        mdbxDatabases = listOf(LocalMdbxDatabase(22, "Family", "synthetic", engineType = MdbxEngineType.RUST_MDBX2.name)),
                        bitwardenVaults = listOf(BitwardenVault(33, "fixture@example.invalid", displayName = "Personal")),
                        getKeePassGroups = { groups }, getMdbxFolders = { folders },
                        initialTarget = target, initialKeePassDbId = 11, initialKeePassParentPath = "Projects/Team%20A",
                        initialLocalParentPath = "Home", initialMdbxDbId = 22, initialMdbxParentFolderId = "b",
                        onCreateCategoryWithName = { created = Triple(0L, null, it) },
                        onCreateBitwardenFolder = { id, name -> created = Triple(id, null, name) },
                        onCreateKeePassGroup = { id, parent, name -> created = Triple(id, parent, name) },
                        onCreateMdbxProject = { id, parent, name -> created = Triple(id, parent, name) },
                    )
                }
            }
        }
    }

    private fun field(suffix: String) = compose.onNodeWithTag("create_folder_$suffix")

    private fun enter(suffix: String, value: String) {
        val input = if (suffix == "query") compose.onNodeWithTag("storage_picker_search") else field(suffix)
        input.performClick()
        input.performTextReplacement(value)
        input.performImeAction()
    }

    private fun confirmLocation() = compose.onNodeWithTag("storage_picker_confirm").performClick()

    private fun capture(label: String) {
        val node = if (label == "form" || label == "large") field("dialog") else {
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle) and
                hasAnyDescendant(hasTestTag("create_folder_location_sheet")))
        }
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(context.cacheDir, "create-$label.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun switchingDatabaseClearsParentAndPreservesTypedName() {
        show(CreateDialogTarget.KeePass)
        field("submit").assertIsNotEnabled()
        enter("name", "  Design  ")
        field("parent").assertTextContains("Team A", substring = true)
        capture("form")
        field("source").performClick()
        capture("sources")
        enter("query", "studio 40")
        compose.onNodeWithText("Studio 40").performClick()
        confirmLocation()
        field("parent").assertTextContains(chinese.getString(R.string.root_directory))
        field("submit").performClick()
        compose.runOnIdle { assertEquals(Triple(40L, null, "Design"), created) }
    }

    @Test fun matchingCollapsedMdbxChildUsesNativeId() {
        show(CreateDialogTarget.Mdbx)
        enter("name", "Accounts")
        field("parent").assertTextContains("Work / Email").performClick()
        capture("folders")
        enter("query", "home/email")
        compose.onNodeWithText("Email").performClick()
        confirmLocation()
        field("submit").performClick()
        compose.runOnIdle { assertEquals(Triple(22L, "d", "Accounts"), created) }
    }

    @Test fun largeTextLocalNameIsNormalizedAndActionsRemainVisible() {
        show(CreateDialogTarget.Local, large = true)
        enter("name", " / ")
        field("submit").assertIsNotEnabled()
        enter("name", " Personal / Email ")
        capture("large")
        field("submit").assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(Triple(0L, null, "Home/Personal/Email"), created) }
    }

    @Test fun backFromParentRetainsEncodedKeePassPath() {
        show(CreateDialogTarget.KeePass)
        enter("name", "Email")
        field("parent").performClick()
        compose.onNodeWithText("Archive").performClick()
        pressBack()
        field("parent").assertTextContains("Team A", substring = true)
        field("submit").performClick()
        compose.runOnIdle { assertEquals(Triple(11L, "Projects/Team%20A", "Email"), created) }
    }

    @Test fun hidingWhileChoosingLocationDiscardsDraft() {
        show(CreateDialogTarget.KeePass)
        enter("name", "Draft")
        field("parent").performClick()
        field("location_sheet").assertIsDisplayed()
        compose.runOnIdle { visible.value = false }
        field("location_sheet").assertDoesNotExist()
        field("dialog").assertDoesNotExist()
        compose.runOnIdle { visible.value = true }
        field("submit").assertIsNotEnabled()
        compose.onNodeWithText("Draft").assertDoesNotExist()
        compose.runOnIdle { assertNull(created) }
    }

    @Test fun directCreateUsesLatestTextWithoutOpeningPicker() {
        show(CreateDialogTarget.Bitwarden)
        enter("name", "Draft")
        enter("name", "Final")
        field("submit").assertIsEnabled().performTouchInput { click() }
        compose.runOnIdle { assertEquals(Triple(33L, null, "Final"), created) }
    }

    @Test fun bitwardenHasNoParentAndCancelDiscardsDraft() {
        show(CreateDialogTarget.Bitwarden)
        field("parent").assertDoesNotExist()
        enter("name", "Draft")
        compose.onNodeWithText(chinese.getString(R.string.cancel)).performClick()
        compose.runOnIdle {
            assertEquals(true, dismissed)
            assertNull(created)
        }
    }
}
