package takagi.ru.monica.ime

import kotlin.math.abs

internal fun imeNumberForLetter(letter: Char): String? =
    "qwertyuiop".indexOf(letter.lowercaseChar()).takeIf { it >= 0 }
        ?.let { "1234567890"[it].toString() }

/** Require a deliberate upward flick; sideways motion and tiny tap drift remain ordinary taps. */
internal fun isImeNumberSwipe(horizontalTravel: Float, upwardTravel: Float, threshold: Float): Boolean =
    horizontalTravel.isFinite() && upwardTravel.isFinite() && threshold > 0 &&
        upwardTravel >= threshold && upwardTravel >= abs(horizontalTravel) * 1.5f
