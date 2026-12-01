package takagi.ru.monica.ui.screens

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.suggestions.CommonInfoTestActivity

class OpenSourceLicensesScreenTest {
    @get:Rule val compose = createAndroidComposeRule<CommonInfoTestActivity>()
    private var backs = 0
    private val links = mutableListOf<String>()

    private fun show(dark: Boolean = true, scale: Float = 1f, tag: String = "zh-CN") {
        val config = Configuration(compose.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        val localized = compose.activity.createConfigurationContext(config)
        compose.runOnUiThread {
            CommonInfoTestActivity.content = {
                CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides config,
                    LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                        Box(Modifier.width(360.dp)) { OpenSourceLicensesScreen({ backs++ }, { links.add(it) }) }
                    }
                }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("licenses-search").fetchSemanticsNodes().isNotEmpty() }
    }

    @After fun clear() { compose.runOnUiThread { CommonInfoTestActivity.content = {} } }

    @Test fun packagedCatalogHasUniqueEntriesAndCompleteOfflineLegalTexts() {
        val entries = loadOpenSourceLibraries(compose.activity)
        assertTrue(entries.size >= 30)
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
        entries.forEach {
            assertTrue(it.name, it.text.length > 500)
            assertTrue(it.name, it.url.startsWith("https://") || it.url.startsWith("http://"))
            assertTrue(it.name, it.author.isNotBlank())
        }
        assertTrue(entries.single { it.id == "stratum" }.text.contains("GNU GENERAL PUBLIC LICENSE"))
        assertTrue(entries.single { it.id == "imagetoolbox" }.text.contains("Apache License"))
        assertTrue(entries.single { it.id == "kotpass" }.text.contains("Denis T."))
    }

    @Test fun searchOpensFullLicenseAndBackPreservesQuery() {
        show()
        capture("dark-list")
        compose.onNodeWithTag("licenses-search").performTextReplacement("Stratum")
        compose.onNodeWithTag("library-stratum").performClick()
        compose.onNodeWithTag("license-full-text").assertTextContains("GNU GENERAL PUBLIC LICENSE", substring = true)
        capture("dark-detail")
        compose.onNodeWithTag("license-project").performClick()
        compose.runOnIdle { assertEquals(listOf("https://github.com/stratumauth/app/tree/v1.4.0/icons"), links) }
        compose.onNodeWithTag("licenses-back").performClick()
        compose.onNodeWithTag("licenses-search").assertTextContains("Stratum")
        compose.onNodeWithTag("licenses-back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }

    @Test fun emptySearchRecoversAndAuthorSearchIncludesAttribution() {
        show(dark = false, tag = "en")
        compose.onNodeWithTag("licenses-search").performTextReplacement("does-not-exist-xyz")
        compose.onNodeWithText("No matching libraries").assertIsDisplayed()
        compose.onNodeWithTag("licenses-search").performTextReplacement("T8RIN")
        compose.onNodeWithTag("library-imagetoolbox").performClick()
        compose.onNodeWithTag("license-full-text").assertTextContains("ab763ce76effd13ae3b8c7cfea37835eb9e0f8b9", substring = true)
        compose.onNodeWithTag("license-full-text").assertTextContains("END OF TERMS AND CONDITIONS", substring = true)
    }

    @Test fun largeTextLightListAndDetailRemainScrollable() {
        show(dark = false, scale = 1.5f)
        compose.onNodeWithTag("licenses-search").performTextReplacement("Kotpass")
        capture("large-light-list")
        compose.onNodeWithTag("library-kotpass").performClick()
        compose.onNodeWithTag("license-full-text").performScrollTo().assertIsDisplayed()
        capture("large-light-detail")
        compose.onNodeWithTag("licenses-back").performClick()
        compose.onNodeWithTag("licenses-search").assertTextContains("Kotpass")
    }

    @Test fun dialogLicenseEntryIsReachableAtLargeText() {
        var opened = 0
        val config = Configuration(compose.activity.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
        compose.runOnUiThread {
            CommonInfoTestActivity.content = {
                CompositionLocalProvider(LocalContext provides compose.activity.createConfigurationContext(config),
                    LocalConfiguration provides config, LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                    MaterialTheme { VersionInfoDialog("1.0.333", {}, {}, { opened++ }) }
                }
            }
        }
        compose.onNodeWithTag("version-open-licenses").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, opened) }
    }

    private fun capture(name: String) {
        val bitmap = compose.onNodeWithTag("open-source-licenses").captureToImage().asAndroidBitmap()
        File(compose.activity.filesDir, "licenses-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
