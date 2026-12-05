package takagi.ru.monica.ime

import org.junit.Assert.*
import org.junit.Test

class ImeKeySwipeTest {
    @Test fun onlyTopRowLettersHaveNumberAlternatesRegardlessOfCase() {
        "qwertyuiop".zip("1234567890").forEach { (letter, number) ->
            assertEquals(number.toString(), imeNumberForLetter(letter))
            assertEquals(number.toString(), imeNumberForLetter(letter.uppercaseChar()))
        }
        "asdfghjklzxcvbnm1234567890!?".forEach { assertNull(imeNumberForLetter(it)) }
    }

    @Test fun numberFlickRequiresUpwardDistanceAndVerticalIntent() {
        assertTrue(isImeNumberSwipe(0f, 24f, 24f))
        assertTrue(isImeNumberSwipe(-12f, 32f, 24f))
        assertTrue(isImeNumberSwipe(12f, 32f, 24f))
        assertFalse(isImeNumberSwipe(0f, 23.9f, 24f))
        assertFalse(isImeNumberSwipe(0f, -40f, 24f))
        assertFalse(isImeNumberSwipe(40f, 30f, 24f))
        assertFalse(isImeNumberSwipe(-40f, 30f, 24f))
    }

    @Test fun densityScaledThresholdsPreserveTheSameGestureBoundary() {
        listOf(1f, 1.75f, 2.625f, 3.5f).forEach { scale ->
            assertTrue(isImeNumberSwipe(8f * scale, 26f * scale, 24f * scale))
            assertFalse(isImeNumberSwipe(8f * scale, 20f * scale, 24f * scale))
        }
        assertFalse(isImeNumberSwipe(Float.NaN, 40f, 24f))
        assertFalse(isImeNumberSwipe(0f, Float.POSITIVE_INFINITY, 24f))
        assertFalse(isImeNumberSwipe(0f, 40f, 0f))
    }
}
