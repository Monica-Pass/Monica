package takagi.ru.monica.localization

import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.R
import takagi.ru.monica.data.model.PasswordContentBlocks
import takagi.ru.monica.data.model.PasswordQrTemplate
import takagi.ru.monica.ui.components.LocalQrTemplateActions
import takagi.ru.monica.ui.components.PasswordQrCodeDetailSheet
import takagi.ru.monica.ui.components.QrTemplateActions
import takagi.ru.monica.ui.screens.rememberScreenStrings
import takagi.ru.monica.ui.theme.MonicaTheme

@RunWith(AndroidJUnit4::class)
class ConfigurationStringsInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun resources(locale: Locale): Resources {
        val activity = compose.activity
        val configuration = Configuration(activity.resources.configuration).apply { setLocale(locale) }
        return activity.createConfigurationContext(configuration).resources
    }

    @Composable
    private fun WithResources(resources: Resources, content: @Composable () -> Unit) {
        // Deliberately keep the same Activity / LocalContext when the resource override changes.
        CompositionLocalProvider(
            LocalConfiguration provides resources.configuration,
            LocalResources provides resources,
            content = content,
        )
    }

    @Test fun alreadyRegisteredCallbackAndCachedLabelUseTheNewLanguage() {
        val en = resources(Locale.ENGLISH)
        val zh = resources(Locale.SIMPLIFIED_CHINESE)
        var active by mutableStateOf(en)
        lateinit var retained: () -> String
        lateinit var nullableFeedback: () -> String
        var registrations = 0
        val id = R.string.security_analysis
        assertNotEquals(en.getString(id), zh.getString(id))
        compose.setContent {
            WithResources(active) {
                val strings = rememberScreenStrings()
                val cachedLabel = remember(strings) { strings.get(id) }
                DisposableEffect(Unit) {
                    registrations++
                    retained = { strings.get(id) }
                    nullableFeedback = { strings.get(R.string.webdav_restore_failed, null) }
                    onDispose { }
                }
                Text(cachedLabel)
            }
        }
        compose.onNodeWithText(en.getString(id)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(en.getString(id), retained()); active = zh }
        compose.onNodeWithText(zh.getString(id)).assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(zh.getString(id), retained())
            assertEquals(zh.getString(R.string.webdav_restore_failed, null as Any?), nullableFeedback())
            assertEquals(1, registrations)
        }
    }

    @Test fun openQrTemplateErrorRetranslatesWithoutReadingThePasswordAgain() {
        val en = resources(Locale.ENGLISH)
        val zh = resources(Locale.SIMPLIFIED_CHINESE)
        var active by mutableStateOf(en)
        val reads = AtomicInteger()
        val actions = QrTemplateActions(
            read = { reads.incrementAndGet(); PasswordQrTemplate.Values(emptyMap()) },
            save = { error("A read-only error must never save") },
            forEntry = { error("Unexpected item change") },
        )
        val block = PasswordContentBlocks.create(PasswordContentBlocks.Kind.QR_CODE)
            .edited("Ticket", mapOf("mode" to "template", "templateVersion" to "1", "content" to "%PASSWORD%"))
        val stored = PasswordContentBlocks.Stored(PasswordContentBlocks.token(block.id), block)
        val oldMessage = en.getString(R.string.qr_template_field_error, "PASSWORD")
        val newMessage = zh.getString(R.string.qr_template_field_error, "PASSWORD")
        assertNotEquals(oldMessage, newMessage)
        compose.setContent {
            WithResources(active) {
                CompositionLocalProvider(LocalQrTemplateActions provides actions) {
                    MonicaTheme { PasswordQrCodeDetailSheet(stored = stored, block = block, onDismiss = {}) }
                }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(oldMessage).fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle { assertEquals(1, reads.get()); active = zh }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(newMessage).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(newMessage).assertIsDisplayed()
        compose.onNodeWithText(oldMessage).assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, reads.get()) }
    }
}
