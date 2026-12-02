package takagi.ru.monica.ui.password

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.utils.SettingsManager

/** Run seed on the prior APK, then verify after an in-place install with the same application ID. */
class RetiredPasswordAggregationUpgradeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings = SettingsManager(context)
    private val marker get() = context.filesDir.resolve("retired-aggregation-upgrade-note-id")

    private fun phase(name: String) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("aggregationUpgrade") == name)
        check(context.packageName.endsWith(".livetap"))
    }

    @Test fun seedPreviousVersion() = runBlocking {
        phase("before")
        check(!marker.exists())
        val saved = settings.exportPageAdjustmentSettings().copy(
            passwordPageAggregateEnabled = true,
            passwordPageVisibleContentTypes = listOf("PASSWORD", "NOTE"),
            addButtonBehaviorMode = "EXPANDABLE_MENU",
            addButtonMenuOrder = listOf("NOTE", "PASSWORD", "AUTHENTICATOR", "BANK_CARD"),
            addButtonMenuEnabledActions = listOf("NOTE", "PASSWORD"))
        settings.importPageAdjustmentSettings(saved)
        assertTrue(settings.exportPageAdjustmentSettings().passwordPageAggregateEnabled)
        val dao = PasswordDatabase.getDatabase(context).secureItemDao()
        val id = dao.insertItem(SecureItem(itemType = ItemType.NOTE, title = "Upgrade fixture", itemData = """{"content":"synthetic note"}"""))
        marker.writeText(id.toString())
    }

    @Test fun verifyUpgradeAndLegacyRestore() = runBlocking {
        phase("after")
        val id = marker.readText().toLong()
        val dao = PasswordDatabase.getDatabase(context).secureItemDao()
        val original = checkNotNull(dao.getItemById(id))
        assertEquals("Upgrade fixture", original.title)
        assertEquals("""{"content":"synthetic note"}""", original.itemData)
        val upgraded = settings.exportPageAdjustmentSettings()
        assertFalse(upgraded.passwordPageAggregateEnabled)
        assertEquals("EXPANDABLE_MENU", upgraded.addButtonBehaviorMode)
        assertEquals(listOf("NOTE", "PASSWORD"), upgraded.addButtonMenuEnabledActions)
        assertEquals(listOf("PASSWORD", "NOTE"), upgraded.passwordPageVisibleContentTypes)
        settings.importPageAdjustmentSettings(upgraded.copy(passwordPageAggregateEnabled = true))
        assertEquals(upgraded, settings.exportPageAdjustmentSettings())
        assertEquals(original, dao.getItemById(id))
        val stale = sanitizeSelectedPasswordPageTypes(PASSWORD_TAB_CONTENT_TYPES, setOf(PasswordPageContentType.NOTE))
        assertTrue(stale.isEmpty())
        assertTrue(PasswordPageContentType.PASSWORD in resolvePasswordPageDisplayedTypes(PASSWORD_TAB_CONTENT_TYPES, stale))
        assertTrue(PasswordPageContentType.NOTE in resolvePasswordPageVisibleTypes(true, PasswordPageContentType.DEFAULT_VISIBLE_TYPES))
    }
}
