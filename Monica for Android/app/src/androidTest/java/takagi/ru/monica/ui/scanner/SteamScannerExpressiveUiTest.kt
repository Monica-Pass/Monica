package takagi.ru.monica.ui.scanner

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.security.*
import takagi.ru.monica.steam.data.*
import takagi.ru.monica.steam.ui.*

/** Disposable app only: real account load/picker/persistence and gallery result callback. */
class SteamScannerExpressiveUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Before fun prepare() {
        check(InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName)
        check(context.packageName.endsWith(".scrollfix"))
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
        runBlocking { check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready) }
    }

    @Test fun portraitAccountPickerPreservesChosenAccountForGalleryResult() = verify(false, 1f)
    @Test fun landscapeNormalAccountPickerRemainsReachable() = verify(true, 1f)
    @Test fun landscapeLargeRtlAccountPickerRemainsReachable() = verify(true, 2f, rtl = true)

    private fun verify(landscape: Boolean, font: Float, rtl: Boolean = false) {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = if (landscape)
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(10000) { compose.activity.resources.configuration.orientation ==
            if (landscape) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT }
        val repository = SteamAccountRepository(SteamDatabase.getDatabase(context).steamAccountDao(), SecurityManager(context))
        val originalSource = readSteamStorageSource(context)
        val originalAccount = readLastSteamQrAccountId(context)
        val ids = mutableListOf<Long>()
        var visible by mutableStateOf(true)
        var received: Pair<String, Long?>? = null
        val file = File(context.cacheDir, "scanner-steam-synthetic.png")
        val bitmap = QrScannerFixtures.Frame().code(QrScannerFixtures.STEAM).bitmap()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }; bitmap.recycle()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? =
                if (intent.action == Intent.ACTION_GET_CONTENT) Instrumentation.ActivityResult(Activity.RESULT_OK,
                    Intent().setData(Uri.fromFile(file))) else null
        }
        try {
            saveSteamStorageSource(context, SteamStorageSource.Local)
            runBlocking {
                repeat(24) { n ->
                    ids += repository.insertCopy(SteamAccount(0,"synthetic-$n","scanner-fixture-$n","Synthetic account $n",
                        "android:fixture","c3ludGhldGlj",null,null,null,null,null,null,"{}",false,n,1,1),null)
                }
            }
            compose.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density,font),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    MaterialTheme(colorScheme = if (landscape) darkColorScheme() else lightColorScheme()) {
                        if (visible) SteamQrScannerScreen(ids.first(), { value,id -> received=value to id; visible=false }, { visible=false })
                    }
                }
            }
            compose.waitUntil(10000) { compose.onAllNodesWithText("Synthetic account 0").fetchSemanticsNodes().isNotEmpty() }
            val selected = compose.onNodeWithText("Synthetic account 0")
            if (!selected.isDisplayed()) selected.performScrollTo()
            capture(if (landscape) "steam-landscape-$font-${if (rtl) "rtl" else "ltr"}" else "steam-portrait")
            selected.performClick()
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
                .performScrollToNode(hasText("Synthetic account 23"))
            compose.onNodeWithText("Synthetic account 23").assertIsDisplayed().performClick()
            compose.waitUntil(5000) { readLastSteamQrAccountId(context) == ids.last() }
            compose.onNodeWithText("Synthetic account 23").assertIsDisplayed()
            instrumentation.addMonitor(monitor)
            val gallery = compose.onNodeWithText(context.getString(R.string.steam_qr_album_select))
            if (!gallery.isDisplayed()) gallery.performScrollTo()
            gallery.performClick()
            compose.waitUntil(15000) { received != null }
            assertEquals(QrScannerFixtures.STEAM to ids.last(), received)
        } finally {
            instrumentation.removeMonitor(monitor)
            compose.runOnIdle { visible = false };compose.waitForIdle()
            runBlocking { ids.forEach { repository.delete(it) } }
            saveSteamStorageSource(context,originalSource)
            saveLastSteamQrAccountId(context,originalAccount)
            file.delete()
        }
    }
    private fun capture(name: String) {
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: error("No screenshot")
        File(context.filesDir,"scanner-m3e-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }
}
