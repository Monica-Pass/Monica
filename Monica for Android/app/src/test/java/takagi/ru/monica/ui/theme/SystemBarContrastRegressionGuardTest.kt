package takagi.ru.monica.ui.theme

import takagi.ru.monica.testing.styleItem

import takagi.ru.monica.testing.readSourceText

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemBarContrastRegressionGuardTest {

    @Test
    fun edgeToEdgeSetupDisablesSystemNavigationBarContrastScrim() {
        val base = projectFile("app/src/main/java/takagi/ru/monica/ui/base/BaseMonicaActivity.kt").readSourceText()
        assertTrue(base.contains("enableMonicaEdgeToEdge()"))
        val source = projectFile("app/src/main/java/takagi/ru/monica/ui/base/EdgeToEdge.kt").readSourceText()

        val edgeToEdgeIndex = source.indexOf("enableEdgeToEdge()")
        val systemBarSetupIndex = source.indexOf("window.isNavigationBarContrastEnforced = false")

        assertTrue("Edge-to-edge must be enabled", edgeToEdgeIndex >= 0)
        assertTrue(
            "System bar contrast must be configured after enableEdgeToEdge",
            systemBarSetupIndex > edgeToEdgeIndex
        )
        assertTrue(source.contains("window.isNavigationBarContrastEnforced = false"))
        assertTrue(source.indexOf("window.isStatusBarContrastEnforced = false") > edgeToEdgeIndex)
    }

    @Test
    fun composeThemeKeepsTransparentNavigationBarAcrossThemeChanges() {
        val source = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/theme/Theme.kt"
        ).readSourceText()

        assertTrue(
            source.contains(
                "window.navigationBarColor = android.graphics.Color.TRANSPARENT"
            )
        )
        assertTrue(source.contains("val lightBars = finalColorScheme.background.luminance() >") &&
            source.contains("isAppearanceLightNavigationBars = lightBars"))
        assertTrue(source.contains("window.isNavigationBarContrastEnforced = false"))
    }

    @Test
    fun lightAndDarkThemesDisableNavigationBarContrast() {
        val lightTheme = projectFile("app/src/main/res/values/themes.xml").readSourceText()
        val darkTheme = projectFile("app/src/main/res/values-night/themes.xml").readSourceText()
        assertTrue(lightTheme.styleItem("Theme.Monica", "android:enforceNavigationBarContrast") == "false")
        assertTrue(darkTheme.styleItem("Theme.Monica", "android:enforceNavigationBarContrast") == "false")
    }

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
