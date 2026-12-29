package takagi.ru.monica.ui.vaultv2

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultV2BreadcrumbNavigationGuardTest {

    @Test
    fun `vault breadcrumbs navigate directly instead of opening the category picker`() {
        val pane = source("ui/vaultv2/VaultV2Pane.kt")
        val location = source("ui/password/design/PasswordLocation.kt")
        val statusBar = pane
            .substringAfter("internal fun VaultV2QuickStatusBar(")
            .substringBefore("internal fun VaultV2ItemCard(")

        assertTrue(statusBar.contains("currentFilter: CategoryFilter"))
        assertTrue(statusBar.contains("onNavigateFilter: (CategoryFilter) -> Unit"))
        assertFalse(statusBar.contains("onOpenStorageFilter"))
        assertTrue(statusBar.contains("PasswordQuickFolderBreadcrumbBanner("))
        assertTrue(statusBar.contains("onNavigate = onNavigateFilter"))
        assertTrue(statusBar.contains("PasswordLocation(location, slow, onNavigateFilter,"))
        assertTrue(location.contains("target in groups && !target.isCurrent"))
        assertTrue(location.contains("onNavigate(target.targetFilter)"))
        assertTrue(pane.contains("IconButton(onClick = hapticClick { isStorageFilterSheetVisible = true })"))
    }

    @Test
    fun `vault status bar uses the same filter navigation path as quick folder chips`() {
        val pane = source("ui/vaultv2/VaultV2Pane.kt")
        val call = pane
            .substringAfter("VaultV2QuickStatusBar(")
            .substringBefore("val contentPullOffset")

        assertTrue(call.contains("currentFilter = categoryMenuFilter"))
        assertTrue(call.contains("onNavigateFilter = navigateCategoryFilter"))
        assertTrue(pane.contains("onNavigateFilter = navigateCategoryFilter"))
    }

    private fun source(relativePath: String): String {
        var directory = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (
            directory.parentFile != null &&
            !File(directory, "settings.gradle").exists() &&
            !File(directory, "settings.gradle.kts").exists()
        ) {
            directory = directory.parentFile!!.canonicalFile
        }
        return File(
            directory,
            "app/src/main/java/takagi/ru/monica/$relativePath"
        ).readText()
    }
}
