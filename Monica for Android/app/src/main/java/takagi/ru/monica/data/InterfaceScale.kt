package takagi.ru.monica.data

import kotlin.math.roundToInt

object InterfaceScale {
    // Stored values are percentages of Android’s system density, including values saved by older builds.
    const val MIN_PERCENT = 80
    const val DEFAULT_PERCENT = 90
    const val MAX_PERCENT = 120

    fun normalizePercent(percent: Int?): Int =
        (percent ?: DEFAULT_PERCENT).coerceIn(MIN_PERCENT, MAX_PERCENT)

    /** Percent shown in the UI, relative to Monica's default size. */
    fun displayPercent(systemPercent: Int): Float = normalizePercent(systemPercent) * 100f / DEFAULT_PERCENT

    fun systemPercent(displayPercent: Float): Int =
        normalizePercent((displayPercent * DEFAULT_PERCENT / 100f).roundToInt())

    fun calculateDensity(baseDensity: Float, percent: Int): Float =
        (baseDensity * normalizePercent(percent) / 100f)
            .coerceAtLeast(0.1f)

    fun calculateEffectiveDpi(baseDensityDpi: Int, percent: Int): Int =
        (baseDensityDpi.coerceAtLeast(1) *
            normalizePercent(percent) / 100f)
            .roundToInt()
}
