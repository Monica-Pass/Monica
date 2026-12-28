package takagi.ru.monica.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TotpCountdownVibrationGateTest {

    @Test
    fun multipleExpiringCardsProduceOnlyOnePulsePerWallClockSecond() {
        val gate = TotpCountdownVibrationGate()

        assertTrue(gate.shouldVibrate(100, 0L, listOf(5, 5, 5)))
        assertFalse(gate.shouldVibrate(100, 0L, listOf(5, 4, 3)))
        assertTrue(gate.shouldVibrate(101, 1000L, listOf(4, 4)))
    }

    @Test
    fun nonExpiringAndHotpOnlyPagesDoNotVibrate() {
        val gate = TotpCountdownVibrationGate()

        assertFalse(gate.shouldVibrate(200, 0L, emptyList()))
        assertFalse(gate.shouldVibrate(201, 1000L, listOf(6, 17, 30)))
        assertFalse(gate.shouldVibrate(202, 2000L, listOf(0)))
    }

    @Test
    fun skippedNonExpiringSecondDoesNotConsumeTheNextExpiringPulse() {
        val gate = TotpCountdownVibrationGate()

        assertFalse(gate.shouldVibrate(300, 0L, listOf(8)))
        assertTrue(gate.shouldVibrate(300, 0L, listOf(5)))
    }

    @Test
    fun lateFirstTickSkipsTheNearbyBoundaryAndResumesOnTheNextBeat() {
        val gate = TotpCountdownVibrationGate()
        assertTrue(gate.shouldVibrate(100, 980L, listOf(5)))
        assertFalse(gate.shouldVibrate(101, 1_010L, listOf(4)))
        // A list update must not replay a skipped beat late in the same second.
        assertFalse(gate.shouldVibrate(101, 1_960L, listOf(4, 4)))
        assertTrue(gate.shouldVibrate(102, 2_010L, listOf(3)))
    }

    @Test
    fun normalCountdownKeepsFiveBeatsEvenWithManyCards() {
        val gate = TotpCountdownVibrationGate()
        for (second in 25L..29L) {
            val remaining = List(100) { 30 - second.toInt() }
            assertTrue(gate.shouldVibrate(second, second * 1000, remaining))
            assertFalse(gate.shouldVibrate(second, second * 1000 + 900, remaining))
        }
        assertFalse(gate.shouldVibrate(30, 30_000L, listOf(30)))
    }

    @Test
    fun clockChangeCannotBypassMinimumInterval() {
        val gate = TotpCountdownVibrationGate()
        assertTrue(gate.shouldVibrate(100, 0L, listOf(5)))
        assertFalse(gate.shouldVibrate(130, 749L, listOf(5)))
        assertTrue(gate.shouldVibrate(99, 750L, listOf(1)))
    }
}
