package takagi.ru.monica.steam

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.steam.ui.SteamAddAccountDialog
import takagi.ru.monica.steam.ui.SteamAddAccountMethod
import takagi.ru.monica.steam.ui.SteamAuthenticatorConsentDialog
import takagi.ru.monica.steam.ui.SteamLoginImportDialog
import takagi.ru.monica.steam.ui.SteamMaFileImportDialog
import takagi.ru.monica.steam.ui.SteamKeyOnlyImportDialog
import takagi.ru.monica.steam.ui.SteamQrLoginImportDialog
import takagi.ru.monica.ui.theme.MonicaTheme

class SteamLoginSafetyDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @org.junit.Before fun prepareSecureStore() = kotlinx.coroutines.runBlocking {
        val context = compose.activity.applicationContext
        check(takagi.ru.monica.security.SecureStorageStartup.prepareWithRetry(context) is
            takagi.ru.monica.security.SecureStartupResult.Ready)
    }

    @Test fun pickerRoutesToAllFourDialogsAndDismissesWithoutSelecting() {
        val config = Configuration(compose.activity.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        }
        val localized = compose.activity.createConfigurationContext(config)
        val owner = compose.activity
        val selected = mutableStateOf<SteamAddAccountMethod?>(null)
        val large = mutableStateOf(false)
        var dismissed = false
        val back = { selected.value = null }
        compose.setContent {
            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides owner,
                LocalConfiguration provides config,
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalDensity provides Density(LocalDensity.current.density, if (large.value) 1.5f else 1f)
            ) {
                MonicaTheme(darkTheme = large.value) {
                    when (selected.value) {
                        null -> SteamAddAccountDialog(
                            onChoose = { selected.value = it }, onDismiss = { dismissed = true }
                        )
                        SteamAddAccountMethod.MAFILE -> SteamMaFileImportDialog(back) { _, _, _, _, _ ->
                            error("Unexpected file import")
                        }
                        SteamAddAccountMethod.KEY_ONLY -> SteamKeyOnlyImportDialog(back) { _, _, _ ->
                            error("Unexpected key import")
                        }
                        SteamAddAccountMethod.LOGIN -> SteamLoginImportDialog(
                            pendingChallenge = null, busy = false, onLocal = back, availableCodeAccounts = emptyList(),
                            onDismissRequest = back, onBeginLogin = { _, _, _, _ -> error("Unexpected login") },
                            onSubmitLoginCode = { error("Unexpected submission") }
                        )
                        SteamAddAccountMethod.QR_LOGIN -> SteamQrLoginImportDialog(
                            pendingQrChallenge = null, pendingChallenge = null, busy = false,
                            onLocal = back, availableCodeAccounts = emptyList(), onDismissRequest = back,
                            onRestart = { error("Unexpected QR request") }, onSubmitLoginCode = { error("Unexpected submission") }
                        )
                    }
                }
            }
        }
        val title = "添加 Steam 账号"
        compose.onNodeWithText(title).assertIsDisplayed()
        compose.mainClock.advanceTimeBy(1000)
        capture("add", title)
        for ((option, destination) in listOf(
            "导入 maFile" to "未选择 maFile",
            "仅使用密钥导入验证码" to "仅导入 Steam 验证码",
            "登录 Steam" to "Steam 登录",
            "二维码登录 Steam" to "生成二维码"
        )) {
            compose.onNodeWithText(option).performClick()
            compose.mainClock.advanceTimeBy(1000)
            compose.onNodeWithText(destination).assertIsDisplayed()
            if (option == "登录 Steam") {
                compose.onNodeWithContentDescription("第三方登录风险").assertIsDisplayed()
                capture("password", destination)
            }
            compose.onNodeWithText("取消").performClick()
            compose.onNodeWithText(title).assertIsDisplayed()
        }
        compose.runOnIdle { large.value = true }
        compose.mainClock.advanceTimeBy(1000)
        capture("large", title)
        compose.onNodeWithText("取消").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertTrue(dismissed); assertEquals(null, selected.value) }
    }

    @Test fun qrHelpAndLocalCodesRequireNoOnlineRequestAndConsentIsExplicit() {
        val config = Configuration(compose.activity.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        }
        val localized = compose.activity.createConfigurationContext(config)
        val screen = mutableStateOf("qr")
        val busy = mutableStateOf(false)
        var requests = 0
        var confirmations = 0
        compose.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalDensity provides Density(LocalDensity.current.density, if (screen.value == "transfer") 1.3f else 1f)
            ) {
                MonicaTheme(darkTheme = screen.value == "transfer") {
                    when (screen.value) {
                        "qr" -> SteamQrLoginImportDialog(
                            pendingQrChallenge = null, pendingChallenge = null, busy = busy.value,
                            onLocal = { screen.value = "local" }, availableCodeAccounts = emptyList(),
                            onDismissRequest = {}, onRestart = { requests++ }, onSubmitLoginCode = { requests++ }
                        )
                        "local" -> SteamKeyOnlyImportDialog({ screen.value = "qr" }) { _, _, _ -> error("Unexpected save") }
                        "transfer" -> SteamAuthenticatorConsentDialog(
                            steamId = "76561198000000001", busy = busy.value,
                            onConfirm = { confirmations++; busy.value = true }, onDismiss = { screen.value = "qr" }
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("生成二维码").assertIsDisplayed()
        capture("login", "生成二维码")
        compose.onNodeWithContentDescription("第三方登录风险").performClick()
        compose.onNodeWithText("临时限制账号", substring = true).assertIsDisplayed()
        capture("risk", "第三方登录风险")
        compose.onNodeWithText("仅导入验证码").performClick()
        compose.onNodeWithText("仅导入 Steam 验证码").assertIsDisplayed()
        capture("local", "仅导入 Steam 验证码")
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(0, requests); busy.value = true }
        compose.onNodeWithText("生成二维码").assertIsNotEnabled()
        compose.runOnIdle { busy.value = false; screen.value = "transfer" }
        compose.onNodeWithText("76561198000000001", substring = true).assertIsDisplayed()
        capture("transfer", "添加或迁移")
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(0, confirmations); screen.value = "transfer" }
        compose.onNodeWithText("添加或迁移").performClick()
        compose.onNodeWithText("添加或迁移").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, confirmations) }
    }

    private fun capture(name: String, label: String) {
        val dialog = compose.onNode(isDialog() and hasAnyDescendant(hasText(label)))
        val image = dialog.captureToImage().asAndroidBitmap()
        File(compose.activity.filesDir, "$name.png").outputStream().use {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
