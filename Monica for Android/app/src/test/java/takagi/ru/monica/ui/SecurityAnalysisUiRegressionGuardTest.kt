package takagi.ru.monica.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.CompromisedPassword
import takagi.ru.monica.data.DuplicatePasswordGroup
import takagi.ru.monica.data.DuplicateUrlGroup
import takagi.ru.monica.data.InactivePasskeyAccount
import takagi.ru.monica.data.No2FAAccount
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecurityAnalysisData
import takagi.ru.monica.security.DomainReview
import takagi.ru.monica.ui.screens.affectedAccountCount

class SecurityAnalysisUiRegressionGuardTest {

    @Test
    fun pageKeepsLoadingInsideTheScoreCardWithoutATopProgressBar() {
        val source = centerSource()

        assertTrue(source.contains("HeroCard(state, onScan)"))
        assertTrue(source.contains("ScoreMedallion(state.score, state.scanning"))
        assertTrue(source.substringAfter("private fun ScoreMedallion(").substringBefore("private fun StrengthCard(").contains("LoadingIndicator("))
        assertFalse(source.contains("LinearProgressIndicator("))
        assertFalse(source.contains("Brush.linearGradient"))
        assertFalse(source.contains("Brush.sweepGradient"))
    }

    @Test
    fun securityCenterShowsAffectedAccountSummaryAndListsSuspiciousSitesFirst() {
        val source = screenSource()
        val center = centerSource()

        assertTrue(source.contains("SecurityCenterScreen(state,"))
        assertTrue(source.contains("analysisData.affectedAccountCount()"))
        assertTrue(source.contains("R.string.security_accounts_need_attention, count"))
        assertTrue(source.contains("R.string.security_no_accounts_need_attention"))
        assertTrue(source.contains("reviewTitle = reviewTitle"))
        assertTrue(center.contains("IssueGroup(state, onIssue)"))
        assertTrue(center.contains("Text(state.reviewTitle,"))
        assertTrue(center.contains("state.issues.forEachIndexed"))
        val issues = source.substringAfter("issues = listOf(").trimStart()
        assertTrue(issues.startsWith("CenterIssue(SecurityIssueType.SITES.name,"))
        assertTrue(source.contains("SecurityIssueType.SITES -> DomainReviews(analysisData.domainReviews,"))
    }

    @Test
    fun affectedAccountsCountEachEntryIdOnceAcrossAllFiveCategories() {
        val shared = PasswordEntry(id = 1, title = "Test", website = "", username = "", password = "")
        val data = SecurityAnalysisData(
            duplicatePasswords = listOf(DuplicatePasswordGroup("group", 2, listOf(shared, shared.copy(id = 2)))),
            duplicateUrls = listOf(DuplicateUrlGroup("example.test", 2, listOf(shared, shared.copy(id = 3)))),
            compromisedPasswords = listOf(
                CompromisedPassword(shared.copy(title = "Renamed"), 2),
                CompromisedPassword(shared.copy(id = 4), 7),
            ),
            no2FAAccounts = listOf(No2FAAccount(shared.copy(id = 5), "example.test", supports2FA = true)),
            inactivePasskeyAccounts = listOf(InactivePasskeyAccount(shared.copy(id = 6), "example.test")),
        )

        assertEquals(6, data.affectedAccountCount())
    }

    @Test
    fun unsupportedTwoFactorAndStandaloneDomainReviewsDoNotAddAccounts() {
        val entry = PasswordEntry(id = 1, title = "Test", website = "", username = "", password = "")
        val data = SecurityAnalysisData(
            no2FAAccounts = listOf(No2FAAccount(entry, "example.test", supports2FA = false)),
            domainReviews = listOf(DomainReview("a.test", "b.test", "a.test")),
        )

        assertEquals(0, SecurityAnalysisData().affectedAccountCount())
        assertEquals(0, data.affectedAccountCount())
    }

    @Test
    fun duplicateGroupsAreCollapsedByDefaultAndUseCompactEntryRows() {
        val source = screenSource()

        assertTrue(source.contains("CollapsibleSecurityGroupCard"))
        assertTrue(source.contains("initiallyExpanded = false"))
        assertTrue(source.contains("MonicaExpandableContent(expanded = expanded)"))
        assertTrue(source.contains("SecurityDetailEntryRow"))
        assertFalse(source.contains("private fun SecurityDetailEntryCard"))
    }

    @Test
    fun detailGroupsUseFilledM3CardsAndPasswordEntriesResolveTheirOwnIcons() {
        val source = screenSource()

        assertTrue(source.contains("SecurityPasswordEntryIcon(entry = entry)"))
        assertTrue(source.contains("containerColor = MaterialTheme.colorScheme.surfaceVariant"))
        assertFalse(source.contains("OutlinedCard("))
    }

    private fun centerSource(): String = projectFile(
        "app/src/main/java/takagi/ru/monica/ui/securitycenter/SecurityCenterScreen.kt"
    ).readText()

    private fun screenSource(): String = projectFile(
        "app/src/main/java/takagi/ru/monica/ui/screens/SecurityAnalysisScreen.kt"
    ).readText()

    private fun projectFile(relativePath: String): File {
        var directory = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (
            directory.parentFile != null &&
            !File(directory, "settings.gradle").exists() &&
            !File(directory, "settings.gradle.kts").exists()
        ) {
            directory = directory.parentFile!!.canonicalFile
        }
        return File(directory, relativePath)
    }
}
