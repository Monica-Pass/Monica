package takagi.ru.monica.ui

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.InterfaceScale
import takagi.ru.monica.utils.SettingsManager

class InterfaceScalePersistenceTest {
    @Test fun legacyReadRetainsAllSizesAndNewWholePercentsRoundTrip() = runBlocking {
        val manager = SettingsManager(InstrumentationRegistry.getInstrumentation().targetContext)
        val original = manager.settingsFlow.first()
        try {
            for (old in 80..120) {
                manager.updateInterfaceScalePercent(old)
                val read = withTimeout(5_000) { manager.settingsFlow.first {
                    it.interfaceScalePercent == old && it.interfaceScaleDisplayPercent == null
                } }
                assertNull(read.interfaceScaleDisplayPercent)
                assertEquals(old.toFloat(), InterfaceScale.resolveSystemPercent(read.interfaceScalePercent, read.interfaceScaleDisplayPercent), 0f)
            }
            for (shown in 90..130) {
                manager.updateInterfaceScaleDisplayPercent(shown)
                val read = withTimeout(5_000) { manager.settingsFlow.first {
                    it.interfaceScaleDisplayPercent == shown
                } }
                assertEquals(shown, read.interfaceScaleDisplayPercent)
                assertEquals(120, read.interfaceScalePercent)
                assertEquals(shown.toFloat(), InterfaceScale.displayPercent(InterfaceScale.resolveSystemPercent(read.interfaceScalePercent, read.interfaceScaleDisplayPercent)), .0001f)
            }
        } finally {
            manager.updateInterfaceScalePercent(original.interfaceScalePercent)
            original.interfaceScaleDisplayPercent?.let { manager.updateInterfaceScaleDisplayPercent(it) }
        }
    }
}
