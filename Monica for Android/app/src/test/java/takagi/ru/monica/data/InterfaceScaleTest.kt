package takagi.ru.monica.data

import org.junit.Assert.assertEquals
import org.junit.Test

class InterfaceScaleTest {
    @Test
    fun storedScaleValuesAreNormalizedToSafeRange() {
        assertEquals(InterfaceScale.DEFAULT_PERCENT, InterfaceScale.normalizePercent(null))
        assertEquals(InterfaceScale.MIN_PERCENT, InterfaceScale.normalizePercent(20))
        assertEquals(93, InterfaceScale.normalizePercent(93))
        assertEquals(InterfaceScale.MAX_PERCENT, InterfaceScale.normalizePercent(180))
    }

    @Test
    fun newDefaultAndAllLegacyDetentsKeepTheirPhysicalScale() {
        assertEquals(90, InterfaceScale.normalizePercent(null))
        assertEquals(100f, InterfaceScale.displayPercent(90), 0f)
        assertEquals(396, InterfaceScale.calculateEffectiveDpi(440, InterfaceScale.DEFAULT_PERCENT))
        for (stored in 80..120) {
            val shown = InterfaceScale.displayPercent(stored)
            assertEquals(stored, InterfaceScale.systemPercent(shown))
            assertEquals(stored, InterfaceScale.systemPercent(kotlin.math.round(shown)))
            assertEquals(3f * stored / 100f, InterfaceScale.calculateDensity(3f, stored), 0f)
        }
    }

    @Test
    fun densityScalingPreservesStoredSizesAndAppliesBoundsPredictably() {
        assertEquals(3f, InterfaceScale.calculateDensity(3f, 100), 0.0001f)
        assertEquals(2.4f, InterfaceScale.calculateDensity(3f, 80), 0.0001f)
        assertEquals(3.6f, InterfaceScale.calculateDensity(3f, 120), 0.0001f)
        assertEquals(2.4f, InterfaceScale.calculateDensity(3f, 20), 0.0001f)
    }

    @Test
    fun wholePercentChoicesAreExactAndLegacyValuesStayUnchanged() {
        for (shown in 90..130) {
            val system = InterfaceScale.resolveSystemPercent(80, shown)
            assertEquals(shown.toFloat(), InterfaceScale.displayPercent(system), .0001f)
            assertEquals(3f * .9f * shown / 100f, InterfaceScale.calculateDensity(3f, system), .0001f)
        }
        for (stored in 80..120) {
            assertEquals(stored.toFloat(), InterfaceScale.resolveSystemPercent(stored, null), 0f)
        }
        assertEquals(81f, InterfaceScale.resolveSystemPercent(120, 10), 0f)
        assertEquals(117f, InterfaceScale.resolveSystemPercent(80, 180), 0f)
    }

    @Test
    fun effectiveDpiMatchesTheAppliedDensityScale() {
        assertEquals(440, InterfaceScale.calculateEffectiveDpi(440, 100))
        assertEquals(352, InterfaceScale.calculateEffectiveDpi(440, 80))
        assertEquals(528, InterfaceScale.calculateEffectiveDpi(440, 120))
    }
}
