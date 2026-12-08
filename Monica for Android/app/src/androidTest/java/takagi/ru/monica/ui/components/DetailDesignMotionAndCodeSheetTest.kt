package takagi.ru.monica.ui.components

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.OtpType
import takagi.ru.monica.data.model.PasswordContentBlocks
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.theme.MonicaTheme
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class DetailDesignMotionAndCodeSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun str(id: Int) = context.getString(id)

    @Test
    fun passwordHideRemovesPlaintextOnFrameZeroWhileMenuNeverExposesSecret() {
        val secret = "SuperLong-MultiLine-Secret-998877665544332211-AlphaBetaGamma"
        var visible by mutableStateOf(false)

        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(
                    LocalCompactCredentialFields provides true,
                    LocalExpansionAnimationsEnabled provides true,
                ) {
                    Box(Modifier.fillMaxWidth().padding(16.dp)) {
                        PasswordField(
                            label = str(R.string.password),
                            value = secret,
                            visible = visible,
                            onToggleVisibility = { visible = !visible },
                            context = context,
                            stateKey = "pw-row-1",
                        )
                    }
                }
            }
        }

        // Initially masked: no plaintext in composition.
        compose.onAllNodesWithText(secret).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        compose.onNodeWithText(FIXED_SINGLE_LINE_MASK).assertIsDisplayed()

        // Tap field row to open compact touch menu: popup must NOT expose the secret value.
        compose.onNodeWithTag("compact_credential_field").performTouchInput {
            click(Offset(width * 0.25f, centerY))
        }
        compose.waitForIdle()
        compose.onNodeWithTag("password_field_action_popup").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText(secret).fetchSemanticsNodes().isEmpty())

        // Reveal via menu item.
        compose.onNodeWithText(str(R.string.show_password)).performClick()
        compose.waitForIdle()
        assertTrue(visible)
        compose.onNodeWithText(secret).assertIsDisplayed()

        // Pause autoAdvance to inspect frame 0 immediately after tapping Hide.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(str(R.string.hide)).performClick()
        compose.mainClock.advanceTimeByFrame()
        assertFalse(visible)
        assertTrue(
            "Plaintext must unmount immediately on frame 0 when hidden",
            compose.onAllNodesWithText(secret).fetchSemanticsNodes().isEmpty(),
        )
        compose.onNodeWithText(FIXED_SINGLE_LINE_MASK).assertIsDisplayed()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test
    fun multiAccountPasswordRowsIsolateRevealStateAndClearOnVaultLock() {
        val secretA = "AccountOneSecret-AAAA-1111"
        val secretB = "AccountTwoSecret-BBBB-2222"
        var visibleA by mutableStateOf(false)
        var visibleB by mutableStateOf(false)

        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(LocalCompactCredentialFields provides true) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        SecretLifecycleLockGuard(active = visibleA, sessionKey = 101L) { visibleA = false }
                        PasswordField(
                            label = "Password 1",
                            value = secretA,
                            visible = visibleA,
                            onToggleVisibility = { visibleA = !visibleA },
                            context = context,
                            stateKey = 101L,
                        )
                        SecretLifecycleLockGuard(active = visibleB, sessionKey = 102L) { visibleB = false }
                        PasswordField(
                            label = "Password 2",
                            value = secretB,
                            visible = visibleB,
                            onToggleVisibility = { visibleB = !visibleB },
                            context = context,
                            stateKey = 102L,
                        )
                    }
                }
            }
        }

        compose.runOnIdle { visibleA = true }
        compose.waitForIdle()
        compose.onNodeWithText(secretA).assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText(secretB).fetchSemanticsNodes().isEmpty())

        compose.runOnIdle { SessionManager.markLocked() }
        compose.waitForIdle()
        assertFalse(visibleA)
        assertTrue(compose.onAllNodesWithText(secretA).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun authenticatorCardUsesSharedCompactTouchMenuWithLiveActionsAndHotpRule() {
        val entry = PasswordEntry(
            id = 42L,
            title = "GitHub",
            website = "https://github.com",
            username = "octocat",
            password = "",
        )
        val totpData = TotpData(
            secret = "JBSWY3DPEHPK3PXP",
            issuer = "GitHub",
            accountName = "octocat",
            otpType = OtpType.TOTP,
        )
        val hotpData = totpData.copy(otpType = OtpType.HOTP, counter = 3L)
        var currentData by mutableStateOf(totpData)

        compose.setContent {
            MonicaTheme {
                PasswordAuthenticatorCard(
                    entry = entry,
                    data = currentData,
                    settings = AppSettings(),
                    onEdit = {},
                )
            }
        }

        compose.onNodeWithTag("password_authenticator_card").performTouchInput {
            click(Offset(width * 0.3f, centerY))
        }
        compose.waitForIdle()
        compose.onNodeWithTag("password_field_action_popup").assertIsDisplayed()
        compose.onNodeWithTag("auth_copy_current").assertIsDisplayed()
        compose.onNodeWithTag("auth_copy_next").assertIsDisplayed()
        compose.onNodeWithTag("auth_qr_migrate").assertIsDisplayed()
        compose.onNodeWithTag("auth_qr_current").assertIsDisplayed()

        // Switch to HOTP and verify Next action is omitted while long-press still opens the menu.
        androidx.test.espresso.Espresso.pressBack()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("password_field_action_popup").fetchSemanticsNodes().isEmpty()
        }
        compose.runOnIdle { currentData = hotpData }
        compose.waitForIdle()

        compose.onNodeWithTag("password_authenticator_card").performTouchInput {
            longClick(Offset(width * 0.6f, centerY))
        }
        compose.waitForIdle()
        compose.onNodeWithTag("password_field_action_popup").assertIsDisplayed()
        compose.onNodeWithTag("auth_copy_current").assertIsDisplayed()
        compose.onNodeWithTag("auth_copy_next").assertDoesNotExist()
        compose.onNodeWithTag("auth_qr_migrate").assertIsDisplayed()
        compose.onNodeWithTag("auth_qr_current").assertIsDisplayed()
    }

    @Test
    fun codeViewerBottomSheetHandlesMidFlightQrFormatReversalAndActiveFormatSave() {
        val payload = "MONICA-CODE-2026-9876"
        val savedFormats = mutableListOf<Pair<FieldBarcodeFormat, Bitmap>>()

        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(LocalExpansionAnimationsEnabled provides true) {
                    CodeViewerBottomSheet(
                        sessionKey = "mid-flight-test",
                        title = "Membership Card",
                        value = payload,
                        onDismiss = {},
                        onCustomSaveImage = { fmt, bmp -> savedFormats += fmt to bmp },
                    )
                }
            }
        }

        // Wait for initial QR to settle.
        val qrDesc = str(FieldBarcodeFormat.QR_CODE.labelRes)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(qrDesc).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("qr_content_format_QR_CODE").assertIsSelected()
        compose.onNodeWithTag("qr_content_save_image").assertIsEnabled()

        val initialSheetBottom = compose.onNodeWithTag("content_block_detail_sheet")
            .fetchSemanticsNode().boundsInWindow.bottom

        // Freeze clock to drive mid-flight transition QR -> Code 128 -> reverse back to QR.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("qr_content_format_CODE_128").performClick()
        compose.mainClock.advanceTimeBy(80L)
        compose.mainClock.advanceTimeByFrame()

        // Mid-flight: Save must be disabled so no mismatched bitmap can be exported.
        compose.onNodeWithTag("qr_content_save_image").assertIsNotEnabled()
        val midFlightSheetBottom = compose.onNodeWithTag("content_block_detail_sheet")
            .fetchSemanticsNode().boundsInWindow.bottom
        assertTrue(
            "Sheet bottom edge must stay anchored during mid-flight format switch",
            abs(midFlightSheetBottom - initialSheetBottom) <= 4f,
        )

        // Reverse mid-flight back to QR before Code 128 finishes settling.
        compose.onNodeWithTag("qr_content_format_QR_CODE").performClick()
        compose.mainClock.autoAdvance = true

        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(qrDesc).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("qr_content_format_QR_CODE").assertIsSelected()
        compose.onNodeWithTag("qr_content_save_image").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(1, savedFormats.size)
            assertEquals(FieldBarcodeFormat.QR_CODE, savedFormats[0].first)
            assertEquals(payload, decodeBitmap(savedFormats[0].second).text)
        }

        // Now complete a clean switch to Code 128 and verify active-format decode + save.
        val linearDesc = str(FieldBarcodeFormat.CODE_128.labelRes)
        compose.onNodeWithTag("qr_content_format_CODE_128").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(linearDesc).fetchSemanticsNodes().isNotEmpty()
        }
        val settledLinearBottom = compose.onNodeWithTag("content_block_detail_sheet")
            .fetchSemanticsNode().boundsInWindow.bottom
        assertTrue(
            "Sheet bottom edge must remain anchored after settling on Code 128",
            abs(settledLinearBottom - initialSheetBottom) <= 4f,
        )
        val capturedLinear = compose.onNodeWithContentDescription(linearDesc)
            .performScrollTo()
            .captureToImage()
            .asAndroidBitmap()
        val decodedLinear = decodeBitmap(capturedLinear)
        assertEquals(BarcodeFormat.CODE_128, decodedLinear.barcodeFormat)
        assertEquals(payload, decodedLinear.text)

        compose.onNodeWithTag("qr_content_save_image").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(2, savedFormats.size)
            assertEquals(FieldBarcodeFormat.CODE_128, savedFormats[1].first)
            assertEquals(payload, decodeBitmap(savedFormats[1].second).text)
        }
    }

    @Test
    fun qrContentBlockSheetHandlesUnsupportedCode128AndDismissesOnVaultLock() {
        val block = PasswordContentBlocks.create(PasswordContentBlocks.Kind.QR_CODE)
            .edited("Unicode Ticket", mapOf("content" to "会员通行码-2026"))
        val stored = PasswordContentBlocks.Stored(token = PasswordContentBlocks.token(block.id), block = block)
        var open by mutableStateOf(true)

        compose.setContent {
            MonicaTheme {
                if (open) {
                    PasswordContentBlockDetail(stored = stored, onDismiss = { open = false })
                }
            }
        }

        val qrDesc = str(FieldBarcodeFormat.QR_CODE.labelRes)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(qrDesc).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("qr_content_save_image").assertIsEnabled()

        // Switch to Code 128 on Unicode: must show recoverable error and disable Save.
        compose.onNodeWithTag("qr_content_format_CODE_128").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("qr_content_error").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(str(R.string.field_barcode_linear_failed)).assertIsDisplayed()
        compose.onNodeWithTag("qr_content_save_image").assertIsNotEnabled()

        // Switch back to QR: recovers cleanly.
        compose.onNodeWithTag("qr_content_format_QR_CODE").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(qrDesc).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("qr_content_save_image").assertIsEnabled()

        // Vault lock dismisses sheet immediately.
        compose.runOnIdle { SessionManager.markLocked() }
        compose.waitUntil(5_000) { !open }
        assertFalse(open)
    }

    private fun decodeBitmap(bitmap: Bitmap): com.google.zxing.Result {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)))
    }
}
