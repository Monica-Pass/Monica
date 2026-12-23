package takagi.ru.monica.passkey

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.ui.theme.MonicaTheme

class PasskeyAuthAppearanceTest {
    @get:Rule val ui = createComposeRule()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val entry = PasskeyEntry(credentialId = "fixture", rpId = "accounts.example.invalid",
        rpName = "Example", userId = "", userDisplayName = "Personal account", userName = "test@example.invalid",
        publicKey = "", privateKeyAlias = "", useCount = 3)

    @Test fun emblemMovesOnlyDuringActivePhasesWithMotionEnabled() {
        var phase by mutableStateOf(PasskeyAuthPhase.Ready)
        var reduced by mutableStateOf(false)
        ui.mainClock.autoAdvance = false
        ui.setContent {
            MonicaTheme(darkTheme = phase == PasskeyAuthPhase.SigningIn, oledPureBlackEnabled = true) {
                PasskeyAuthScreen(entry, phase, reduced, {}, {}, {})
            }
        }
        fun frame() = ui.onNodeWithTag("passkey-phase-emblem").captureToImage().asAndroidBitmap()
        fun verifyFrames(expectMotion: Boolean) {
            val before = frame()
            ui.mainClock.advanceTimeBy(240)
            assertEquals(!expectMotion, before.sameAs(frame()))
        }
        verifyFrames(false)
        for (active in listOf(PasskeyAuthPhase.Verifying, PasskeyAuthPhase.SigningIn)) {
            ui.runOnIdle { phase = active }
            ui.mainClock.advanceTimeBy(400)
            verifyFrames(true)
        }
        ui.runOnIdle { reduced = true }
        ui.mainClock.advanceTimeBy(400)
        verifyFrames(false)
        ui.mainClock.autoAdvance = true
        ui.onNodeWithText(ctx.getString(R.string.passkey_signing_in))
            .performScrollTo().assertIsDisplayed().assertIsNotEnabled()
    }

    @Test fun compactHeightAndLargeTypeKeepIdentityAndActionsReachable() {
        val origin = "https://login.${entry.rpId}:8443"
        var confirmed = 0
        var fallback = 0
        var cancelled = 0
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.8f)) {
                MonicaTheme(darkTheme = true) {
                    Box(Modifier.size(320.dp, 340.dp)) {
                        PasskeyAuthScreen(entry, PasskeyAuthPhase.Ready, true,
                            { confirmed++ }, { cancelled++ }, { fallback++ }, delegatedOrigin = origin)
                    }
                }
            }
        }
        ui.onNodeWithText(entry.rpId).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText(origin).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText(entry.userName, substring = true).performScrollTo().assertIsDisplayed()
        listOf(R.string.passkey_auth_confirm, R.string.use_master_password, R.string.cancel).forEach {
            ui.onNodeWithText(ctx.getString(it)).performScrollTo().assertIsDisplayed().performClick()
        }
        ui.runOnIdle { assertEquals(listOf(1, 1, 1), listOf(confirmed, fallback, cancelled)) }
    }
}
