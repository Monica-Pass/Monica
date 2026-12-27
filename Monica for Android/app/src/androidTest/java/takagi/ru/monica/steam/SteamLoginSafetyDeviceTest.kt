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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import takagi.ru.monica.steam.ui.SteamLoginChallengeUi
import takagi.ru.monica.steam.ui.SteamQrLoginChallengeUi
import takagi.ru.monica.steam.service.SteamLoginImportService
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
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
                        SteamAddAccountMethod.LOGIN, SteamAddAccountMethod.QR_LOGIN -> SteamLoginImportDialog(
                            pendingChallenge = null, busy = false, onCancelLogin = {}, availableCodeAccounts = emptyList(),
                            onImportLocal = { _, _, _ -> error("Unexpected save") }, onConfirm = { error("Unexpected consent") },
                            onDismissRequest = back, onBeginLogin = { _, _, _, _ -> error("Unexpected login") },
                            onRestart = if (selected.value == SteamAddAccountMethod.QR_LOGIN) {
                                { error("Unexpected QR request") }
                            } else null,
                            onSubmitLoginCode = { error("Unexpected submission") }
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
        var cancellations = 0
        val qr = mutableStateOf<SteamQrLoginChallengeUi?>(null)
        compose.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalDensity provides Density(LocalDensity.current.density, if (screen.value == "transfer") 1.3f else 1f)
            ) {
                MonicaTheme(darkTheme = screen.value == "transfer") {
                    when (screen.value) {
                        "qr" -> SteamLoginImportDialog(
                            pendingQrChallenge = qr.value, pendingChallenge = null, busy = busy.value,
                            onCancelLogin = { cancellations++; qr.value = null }, availableCodeAccounts = emptyList(),
                            onImportLocal = { _, _, _ -> error("Unexpected save") }, onConfirm = { error("Unexpected consent") },
                            onBeginLogin = { _, _, _, _ -> error("Unexpected login") },
                            onDismissRequest = { screen.value = "closed" },
                            onRestart = { requests++; qr.value = SteamQrLoginChallengeUi("synthetic", "https://example.invalid/") },
                            onSubmitLoginCode = { error("Unexpected submission") }
                        )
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
        compose.runOnIdle {
            assertEquals("closed", screen.value)
            assertEquals(0, requests)
            assertEquals(1, cancellations)
            screen.value = "qr"
            busy.value = true
        }
        compose.onNodeWithText("生成二维码").assertIsNotEnabled()
        compose.runOnIdle { busy.value = false }
        compose.onNodeWithText("生成二维码").performClick()
        compose.onNodeWithContentDescription("Steam 登录二维码").assertIsDisplayed()
        capture("generated", "重新生成二维码")
        compose.onNodeWithContentDescription("第三方登录风险").performClick()
        compose.onNodeWithText("确定").performClick()
        compose.onNodeWithContentDescription("Steam 登录二维码").assertIsDisplayed()
        compose.onNodeWithTag("field_qr").performClick()
        compose.onNodeWithContentDescription("Steam 登录二维码").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, requests)
            assertEquals(2, cancellations)
            screen.value = "transfer"
        }
        compose.onNodeWithText("76561198000000001", substring = true).assertIsDisplayed()
        capture("transfer", "添加或迁移")
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(0, confirmations); screen.value = "transfer" }
        compose.onNodeWithText("添加或迁移").performClick()
        compose.onNodeWithText("添加或迁移").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, confirmations) }
    }

    @Test fun passwordHelpPreservesInputAndChallengesRequireFreshConfirmation() {
        val config = Configuration(compose.activity.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
        val localized = compose.activity.createConfigurationContext(config)
        val challenge = mutableStateOf<SteamLoginChallengeUi?>(null)
        val busy = mutableStateOf(false)
        val reduced = mutableStateOf(false)
        var confirmed: String? = null
        var submissions = 0
        compose.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalExpansionAnimationsEnabled provides !reduced.value,
            ) {
                MonicaTheme(darkTheme = false) {
                    SteamLoginImportDialog(
                        pendingChallenge = challenge.value, busy = busy.value, availableCodeAccounts = emptyList(),
                        onCancelLogin = { error("Unexpected cancellation") }, onDismissRequest = { error("Unexpected dismissal") },
                        onImportLocal = { _, _, _ -> error("Unexpected import") },
                        onBeginLogin = { name, password, remark, entry ->
                            assertEquals("player", name)
                            assertEquals("synthetic", password)
                            assertEquals("note", remark)
                            assertEquals(null, entry)
                            submissions++
                            challenge.value = SteamLoginChallengeUi("first", "12345", 3, "Guard", true, true, false)
                        },
                        onSubmitLoginCode = { submissions++ },
                        onConfirm = { confirmed = it; busy.value = true },
                    )
                }
            }
        }
        compose.onNodeWithText("登录").assertIsNotEnabled()
        compose.onNodeWithContentDescription("账号").performTextInput("player")
        compose.onNodeWithContentDescription("密码").performTextInput("synthetic")
        compose.onNodeWithContentDescription("备注（可选）").performTextInput("note")
        compose.onNodeWithContentDescription("第三方登录风险").performClick()
        compose.onAllNodes(isDialog()).assertCountEquals(1)
        compose.onNodeWithText("只能保存到本地", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("手动将令牌移到其他库", substring = true).assertIsDisplayed()
        compose.onNodeWithText("确定").performScrollTo().performClick()
        compose.onNodeWithText("player").assertIsDisplayed()
        val password = compose.onNodeWithContentDescription("密码").fetchSemanticsNode().config
        assertTrue(SemanticsProperties.Password in password)
        assertEquals("•".repeat("synthetic".length), password[SemanticsProperties.EditableText].text)
        capture("restored", "Steam 登录")
        compose.onNodeWithText("登录").performScrollTo().performClick()
        compose.onNodeWithText("提交").assertIsNotEnabled()
        capture("verify", "需要 Steam 验证")
        compose.onNodeWithContentDescription("验证码").performTextInput("ABCDE")
        compose.onNodeWithText("提交").assertIsEnabled()
        compose.runOnIdle {
            assertEquals(1, submissions)
            reduced.value = true
            challenge.value = challenge.value!!.copy(pendingSessionId = "second")
        }
        compose.onNodeWithText("提交").assertIsNotEnabled()
        compose.runOnIdle {
            challenge.value = challenge.value!!.copy(confirmationType = SteamLoginImportService.AUTHENTICATOR_CONSENT)
        }
        compose.onNodeWithText("12345", substring = true).assertIsDisplayed()
        compose.onAllNodes(isDialog()).assertCountEquals(1)
        compose.runOnIdle { assertEquals(null, confirmed) }
        compose.onNodeWithText("添加或迁移").performScrollTo().performClick()
        compose.onNodeWithText("添加或迁移").assertIsNotEnabled()
        compose.runOnIdle { assertEquals("second", confirmed) }
    }

    @Test fun localKeyStaysMaskedAndRequiresAnAccountInRtl() {
        val config = Configuration(compose.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag("ar")) }
        val localized = compose.activity.createConfigurationContext(config)
        var saved = false
        compose.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalContext provides localized,
                LocalResources provides localized.resources,
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
                LocalDensity provides Density(LocalDensity.current.density, 1.4f),
            ) {
                MonicaTheme(darkTheme = true) {
                    SteamKeyOnlyImportDialog({ error("Unexpected dismissal") }) { note, account, key ->
                        assertEquals("", note)
                        assertEquals("player", account)
                        assertEquals("sample", key)
                        saved = true
                    }
                }
            }
        }
        val secret = compose.onNodeWithContentDescription(localized.getString(takagi.ru.monica.R.string.steam_key_only_secret_label))
        val account = compose.onNodeWithContentDescription(localized.getString(takagi.ru.monica.R.string.steam_login_account_label))
        val submit = compose.onNodeWithTag("step_primary")
        capture("rtl", localized.getString(takagi.ru.monica.R.string.steam_key_only_title))
        secret.performScrollTo().performTextInput("sample")
        val field = secret.fetchSemanticsNode().config
        assertTrue(SemanticsProperties.Password in field)
        assertEquals("•".repeat(6), field[SemanticsProperties.EditableText].text)
        submit.assertIsNotEnabled()
        account.performScrollTo().performTextInput("player")
        submit.performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(saved) }
    }

    private fun capture(name: String, label: String) {
        val dialog = compose.onNode(isDialog() and hasAnyDescendant(hasText(label)))
        val image = dialog.captureToImage().asAndroidBitmap()
        File(compose.activity.filesDir, "$name.png").outputStream().use {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
