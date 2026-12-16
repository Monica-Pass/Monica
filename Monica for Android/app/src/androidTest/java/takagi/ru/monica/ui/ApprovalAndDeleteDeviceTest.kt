package takagi.ru.monica.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.ui.BitwardenApprovalAccount
import takagi.ru.monica.bitwarden.ui.BitwardenApprovalStages
import takagi.ru.monica.bitwarden.ui.BitwardenApprovalUiState
import takagi.ru.monica.bitwarden.ui.BitwardenStep
import takagi.ru.monica.bitwarden.ui.LoginRequestItem
import takagi.ru.monica.notifications.LoginService
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.WarningAmber
import takagi.ru.monica.ui.common.dialog.VerificationAction
import takagi.ru.monica.ui.common.dialog.VerificationDialog
import takagi.ru.monica.ui.components.LocalLoginApprovalDismiss
import takagi.ru.monica.ui.components.LoginApprovalSheet
import takagi.ru.monica.ui.theme.MonicaTheme

class ApprovalAndDeleteDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<String>()

    @Test
    fun darkBitwardenReview() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(targetContext.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        }
        val localized = targetContext.createConfigurationContext(configuration)
        val request = fixtureRequest()
        compose.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides configuration,
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalDensity provides Density(LocalDensity.current.density, 1f),
            ) {
                MonicaTheme(darkTheme = true) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                        Box(contentAlignment = Alignment.BottomCenter) {
                            Surface(
                                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().testTag("approval_sheet"),
                                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shadowElevation = 6.dp,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        Modifier.padding(top = 10.dp, bottom = 6.dp).size(34.dp, 4.dp)
                                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f), CircleShape),
                                    )
                                    Box(Modifier.padding(horizontal = 14.dp)) {
                                        RequestStages(request, BitwardenStep.Review(request.id))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText(localized.getString(R.string.bw_login_requests_review_title)).assertIsDisplayed()
        compose.onNodeWithText(request.phrase).assertIsDisplayed()
        compose.onNodeWithText(request.device).assertIsDisplayed()
        compose.onNodeWithText(request.ip).assertIsDisplayed()
        compose.onNodeWithTag("bw_request_match").assertIsDisplayed().assertIsOff()
        compose.onNodeWithTag("bw_request_approve").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithTag("bw_request_deny").assertIsDisplayed().assertIsEnabled()
        val bitmap = compose.onNodeWithTag("approval_sheet").captureToImage().asAndroidBitmap()
        File(targetContext.filesDir, "bitwarden.png").outputStream().use { output ->
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
        assertEvents()
    }

    @Test
    fun approvalRequiresMatchingThePhrase() {
        openRequest()
        val approve = compose.onNodeWithTag("bw_request_approve")
        val match = compose.onNodeWithTag("bw_request_match")
        approve.assertIsNotEnabled()
        match.performScrollTo().assertIsOff().performClick()
        match.assertIsOn()
        approve.assertIsEnabled()
        match.performClick()
        approve.assertIsNotEnabled()
        match.performClick()
        assertEvents()
        approve.performScrollTo().assertIsEnabled().performClick()
        assertEvents("approve")
    }

    @Test
    fun denialWorksWithoutMatchingThePhrase() {
        openRequest()
        compose.onNodeWithTag("bw_request_match").assertIsOff()
        compose.onNodeWithTag("bw_request_deny").performScrollTo().assertIsEnabled().performClick()
        assertEvents("deny")
    }

    @Test
    fun closingReviewDismissesWithoutResponding() {
        openRequest()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.close))
            .performScrollTo().assertIsDisplayed().performClick()
        assertEvents("dismiss")
    }

    @Test
    fun deleteRequiresNonEmptyPasswordAndConfirmsOnce() {
        showDeleteDialog()
        val password = compose.onNodeWithTag("delete_password")
        val confirm = compose.onNodeWithTag("delete_confirm")
        confirm.assertIsNotEnabled()
        password.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
            .performTextInput("fixture")
        confirm.assertIsEnabled()
        password.performTextClearance()
        confirm.assertIsNotEnabled()
        password.performTextInput("fixture")
        password.performImeAction()
        assertEvents()
        confirm.assertIsEnabled().performClick()
        assertEvents("confirm")
    }

    @Test
    fun cancelDismissesEvenWhenDeleteIsEnabled() {
        showDeleteDialog(initialPassword = "fixture")
        compose.onNodeWithTag("delete_confirm").assertIsEnabled()
        compose.onNodeWithTag("delete_cancel").assertIsEnabled().performClick()
        assertEvents("dismiss")
    }

    @Test
    fun biometricRequestDoesNotConfirmDeletion() {
        showDeleteDialog()
        compose.onNodeWithTag("delete_biometric").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag("delete_confirm").assertIsNotEnabled()
        assertEvents("biometric")
    }

    @Test
    fun busyDeleteDisablesVerificationButAllowsCancel() {
        showDeleteDialog(initialPassword = "fixture", busy = true)
        compose.onNodeWithTag("delete_password").assertIsNotEnabled()
        compose.onNodeWithTag("delete_biometric").assertIsNotEnabled()
        compose.onNodeWithTag("delete_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("delete_cancel").assertIsEnabled().performClick()
        assertEvents("dismiss")
    }

    private fun fixtureRequest(): LoginRequestItem {
        val now = System.currentTimeMillis()
        return LoginRequestItem(
            id = "fixture-request",
            device = "Chrome · Windows 11",
            ip = "192.0.2.10",
            createdAt = now,
            expiresAt = now + 300_000L,
            phrase = "maple-lake-amber-cloud-river",
        )
    }

    @Composable
    private fun RequestStages(request: LoginRequestItem, initialStep: BitwardenStep) {
        var step by remember { mutableStateOf(initialStep) }
        val state = remember(request) {
            BitwardenApprovalUiState(
                account = BitwardenApprovalAccount("tester@example.invalid", "vault.example.invalid"),
                requests = listOf(request),
                busy = false,
                error = null,
            )
        }
        BitwardenApprovalStages(
            state = state,
            step = step,
            onStepChange = { step = it },
            onRefresh = { events += "refresh" },
            onDismiss = LocalLoginApprovalDismiss.current ?: { events += "dismiss" },
            onRespond = { item, approved ->
                assertSame(request, item)
                events += if (approved) "approve" else "deny"
            },
        )
    }

    private fun openRequest() {
        val request = fixtureRequest()
        compose.setContent {
            MaterialTheme {
                LoginApprovalSheet(LoginService.Bitwarden, onDismiss = { events += "dismiss" }) {
                    RequestStages(request, BitwardenStep.Requests)
                }
            }
        }
        val serviceName = compose.activity.getString(LoginService.Bitwarden.label)
        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, serviceName),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        compose.onNodeWithTag("bw_request_review_${request.id}")
            .performScrollTo().assertIsDisplayed().performClick()
    }

    private fun showDeleteDialog(initialPassword: String = "", busy: Boolean = false) {
        compose.setContent {
            MaterialTheme {
                var password by remember { mutableStateOf(initialPassword) }
                VerificationDialog(
                    action = VerificationAction(Icons.Rounded.WarningAmber, Icons.Rounded.DeleteOutline, "Delete", destructive = true),
                    title = "Delete fixture",
                    target = "Fixture entry",
                    message = null,
                    requirePassword = true,
                    password = password,
                    error = null,
                    busy = busy,
                    biometricAvailable = true,
                    motionEnabled = false,
                    closing = false,
                    onClosed = {},
                    onPasswordChange = { password = it },
                    onBiometric = { events += "biometric" },
                    onDismiss = { events += "dismiss" },
                    onConfirm = { events += "confirm" },
                )
            }
        }
    }

    private fun assertEvents(vararg expected: String) {
        compose.runOnIdle { assertEquals(expected.toList(), events) }
    }
}
