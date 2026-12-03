package takagi.ru.monica.autofill_ng

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.suggestions.CommonInfoTestActivity
import takagi.ru.monica.ui.screens.AutofillSettingsV2Screen
import takagi.ru.monica.ui.screens.Setting

class UnifiedFillNotificationSettingsTest {
    @get:Rule val compose = createAndroidComposeRule<CommonInfoTestActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences by lazy { AutofillPreferences(context) }
    // Seed the persisted legacy keys without going through the new coupled setter.
    @Suppress("UNCHECKED_CAST")
    private val store by lazy {
        AutofillPreferences.Companion::class.java.getDeclaredMethod("getDataStore", Context::class.java)
            .apply { isAccessible = true }.invoke(AutofillPreferences.Companion, context) as DataStore<Preferences>
    }
    private val active = booleanPreferencesKey("active_fill_notification_enabled")
    private val live = booleanPreferencesKey("developer_browser_fill_notification")
    private lateinit var original: Preferences

    @Before fun save() = runBlocking { original = store.data.first() }
    @After fun restore(): Unit = runBlocking {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { CommonInfoTestActivity.content = {} }
        store.edit { values ->
            for (key in listOf(active, live)) original[key]?.let { values[key] = it } ?: values.remove(key)
        }
    }

    @Test fun eitherLegacyOptInSurvivesAndDisablingCannotReenableFromTheOtherKey() = runBlocking {
        for (oldActive in listOf(null, false, true)) for (oldLive in listOf(null, false, true)) {
            store.edit { values ->
                if (oldActive == null) values.remove(active) else values[active] = oldActive
                if (oldLive == null) values.remove(live) else values[live] = oldLive
            }
            val expected = oldActive == true || oldLive == true
            assertEquals(expected, preferences.isActiveFillNotificationEnabled.first())
            assertEquals(expected, preferences.liveNotificationFill.first())
            preferences.setActiveFillNotificationEnabled(false)
            assertFalse(AutofillPreferences(context).liveNotificationFill.first())
            assertEquals(false, store.data.first()[active])
            assertEquals(false, store.data.first()[live])
            preferences.setLiveNotificationFill(true)
            assertTrue(AutofillPreferences(context).isActiveFillNotificationEnabled.first())
            assertEquals(true, store.data.first()[active])
            assertEquals(true, store.data.first()[live])
        }
    }

    @Test fun oneLargeFontSettingAndOneSearchEntryControlBothLegacyOptions(): Unit = runBlocking {
        store.edit { it[active] = true; it[live] = false }
        assertEquals(1, Setting.entries.count { it.titleRes == R.string.live_notification_fill })
        assertTrue(Setting.entries.none { it.titleRes == R.string.autofill_active_fill_notification_title })
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            CommonInfoTestActivity.content = {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.7f)) {
                    Box(Modifier.width(320.dp).fillMaxHeight()) {
                        MaterialTheme { AutofillSettingsV2Screen({}, {}, {}) }
                    }
                }
            }
        }
        val title = context.getString(R.string.live_notification_fill)
        val row = compose.onNode(hasText(title) and isToggleable())
        row.performScrollTo().assertIsDisplayed().assertIsOn()
        compose.onAllNodes(hasText(title) and isToggleable()).assertCountEquals(1)
        row.performClick()
        compose.waitUntil(5000) { runBlocking { !preferences.liveNotificationFill.first() } }
        assertEquals(false, store.data.first()[active])
        assertEquals(false, store.data.first()[live])
        compose.activityRule.scenario.recreate()
        row.performScrollTo().assertIsDisplayed().assertIsOff()
    }
}
