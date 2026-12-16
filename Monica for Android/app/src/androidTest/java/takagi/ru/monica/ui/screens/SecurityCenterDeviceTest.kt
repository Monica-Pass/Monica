package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordStrengthDistribution
import takagi.ru.monica.data.SecurityAnalysisData
import takagi.ru.monica.security.reviewDomain
import takagi.ru.monica.ui.theme.MonicaTheme

class SecurityCenterDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun sitesShowsConfusableCharactersAndEncodedDomain() {
        val saved = "ex\u0430mple.test"
        val encoded = "xn--exmple-4nf.test"
        val analysis = SecurityAnalysisData(
            securityScore = 86,
            analysisProgress = 100,
            passwordStrengthDistribution = PasswordStrengthDistribution(
                weak = 2, medium = 5, strong = 12, veryStrong = 8,
            ),
            domainReviews = listOf(requireNotNull(reviewDomain(saved))),
            domainReviewEntryIds = setOf(42L),
        )
        compose.setContent {
            MonicaTheme {
                SecurityAnalysisScreen(
                    analysisData = analysis,
                    autoAnalysisEnabled = true,
                    onStartAnalysis = {},
                    onAutoAnalysisEnabledChange = {},
                    onNavigateBack = {},
                    onNavigateToPassword = {},
                    onSelectScope = {},
                )
            }
        }

        compose.onNodeWithText("86").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.security_accounts_need_attention, 1), substring = true).performScrollTo()
            .assertIsDisplayed()
        val sites = compose.onNodeWithTag("issue_SITES")
        sites.assert(hasText(context.getString(R.string.center_sites)) and hasText("1"))
        capture("center.png")
        sites.performScrollTo().assertIsDisplayed().performClick()

        compose.onNodeWithText(context.getString(R.string.center_mixed)).assertIsDisplayed()
        val site = compose.onNodeWithTag("site_0")
        site.assert(hasText(saved) and hasText(encoded))
        compose.onNodeWithText("U+0430").assertDoesNotExist()
        site.performScrollTo().assertIsDisplayed().performClick()

        compose.onNodeWithText("U+0430", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("U+0061", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("example.test", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText(saved, useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithText(encoded, useUnmergedTree = true).assertCountEquals(2)
        capture("domains.png")
    }

    private fun capture(filename: String) {
        if (InstrumentationRegistry.getArguments().getString("capture") != "true") return
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(context.filesDir, filename).outputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
    }
}
