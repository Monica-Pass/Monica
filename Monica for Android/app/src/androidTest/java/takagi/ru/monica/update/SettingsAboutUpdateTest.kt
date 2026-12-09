package takagi.ru.monica.update

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.screens.SettingsScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.UpdateCheckResult
import takagi.ru.monica.viewmodel.SettingsViewModel

/** The real About rows and dialog, with controlled release replies and no network or installer. */
class SettingsAboutUpdateTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val config = Configuration(context.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
    private val localized = context.createConfigurationContext(config)
    private val model = SettingsViewModel(SettingsManager(context))
    private val store = ViewModelStore().apply { put("about-updates", model) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val responses = List(3) { CompletableDeferred<Result<UpdateCheckResult>>() }
    private val requests = AtomicInteger()
    private val supported = AtomicInteger()
    private val switches = mutableListOf<Boolean>()
    private val controller = AppUpdateController(scope,
        readPreferences = { UpdatePreferencesState(autoCheckEnabled = false) }, writeEnabled = { switches += it },
        writeAttempt = {}, writeSkipped = {}, fetch = { responses[requests.getAndIncrement()].await() },
        download = { _, _ -> error("Unexpected download") }, install = { error("Unexpected installation") })

    @After fun dispose() { compose.runOnIdle { scope.cancel(); store.clear() } }

    private fun display(large: Boolean) {
        compose.setContent {
            val registry = checkNotNull(LocalActivityResultRegistryOwner.current)
            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides registry, LocalContext provides localized,
                LocalConfiguration provides config, LocalAppUpdateController provides controller,
                LocalDensity provides Density(LocalDensity.current.density, if (large) 1.5f else 1f),
                LocalReduceAnimations provides true,
            ) {
                MonicaTheme(darkTheme = !large) {
                    Box(Modifier.width(if (large) 320.dp else 390.dp).fillMaxHeight().testTag("about-test-page")) {
                        SettingsScreen(model, onNavigateBack = {}, onResetPassword = {}, onSecurityQuestions = {},
                            onNavigateToMasterPasswordLocking = {}, onNavigateToSupportAuthor = { supported.incrementAndGet() })
                    }
                    AppUpdateHost(controller, eligible = true, allowAutomatic = false)
                }
            }
        }
    }

    private fun row(id: Int) = compose.onNode(hasText(localized.getString(id)) and hasClickAction())
    private fun SemanticsNodeInteraction.rowHeight() = getUnclippedBoundsInRoot().let { it.bottom - it.top }
    private fun subtitle(text: String) {
        row(R.string.update_check_title).performScrollTo().assert(hasText(text)).assertIsDisplayed()
    }

    @Test fun compactRowsAndManualResultsSurviveClosingTheDialog() {
        display(large = false)
        val check = row(R.string.update_check_title)
        val auto = row(R.string.update_auto_check)
        val support = row(R.string.support_author_title)
        subtitle("点按检查更新")
        compose.onNodeWithText(localized.getString(R.string.settings_support_author_description)).assertDoesNotExist()
        support.performScrollTo().performClick()
        assertEquals(1, supported.get())
        auto.performScrollTo().assertIsOff().performClick().assertIsOn().performClick().assertIsOff()
        compose.runOnIdle { assertEquals(listOf(true, false), switches) }
        assertEquals(0, requests.get())
        assertEquals(support.rowHeight().value, auto.rowHeight().value, 1f)
        assertTrue(auto.rowHeight() >= 48.dp)
        assertTrue(check.rowHeight() > auto.rowHeight())

        val reply = UpdateCheckResult("1.0.334", "V1.0.335", null, "https://example.invalid/release",
            null, null, null, true)
        check.performScrollTo().performClick()
        subtitle(localized.getString(R.string.update_check_checking))
        responses[0].complete(Result.success(reply))
        waitForTag("app-update-later")
        compose.onNodeWithTag("app-update-later").performClick()
        subtitle("发现新版本 1.0.335")
        capture("available")

        check.performClick()
        responses[1].complete(Result.success(reply.copy(isUpdateAvailable = false, latestVersion = "1.0.334")))
        dismissOk()
        subtitle("当前为最新版本")
        check.performClick()
        responses[2].complete(Result.failure(IllegalStateException("Synthetic offline check")))
        dismissOk()
        subtitle(localized.getString(R.string.update_check_failed_title))
        assertEquals(3, requests.get())
    }

    @Test fun narrowLargeTextKeepsTheFullStatusAndSwitchReachable() {
        display(large = true)
        val check = row(R.string.update_check_title)
        check.performScrollTo().performClick()
        responses[0].complete(Result.success(UpdateCheckResult("1.0.334", "1.0.334", null,
            "https://example.invalid/fdroid", null, null, null, false, isFdroid = true)))
        dismissOk()
        subtitle("当前为最新版本")
        row(R.string.update_auto_check).performScrollTo().assertIsOff()
        assertTrue(check.rowHeight() >= row(R.string.update_auto_check).rowHeight())
        capture("current-large")
    }

    private fun waitForTag(tag: String) = compose.waitUntil(10_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    private fun dismissOk() {
        waitForTag("app-update-dialog")
        val ok = compose.onNode(hasText(localized.getString(R.string.ok)) and hasClickAction())
        if (!ok.isDisplayed()) ok.performScrollTo()
        ok.assertIsDisplayed().performClick()
    }
    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureAboutStatus") != "true") return
        // Frame the whole About group above the floating search button.
        row(R.string.preview_features_title).performScrollTo()
        val image = compose.onNodeWithTag("about-test-page").captureToImage().asAndroidBitmap()
        try {
            File(context.filesDir, "about-status-$name.png").outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { image.recycle() }
    }
}
