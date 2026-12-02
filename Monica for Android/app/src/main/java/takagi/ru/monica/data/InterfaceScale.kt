package takagi.ru.monica.data

import kotlin.math.roundToInt

object InterfaceScale {
    // Stored values are percentages of Android’s system density, including values saved by older builds.
    const val MIN_PERCENT = 80
    const val DEFAULT_PERCENT = 90
    const val MAX_PERCENT = 120
    const val MIN_DISPLAY_PERCENT = 90
    const val MAX_DISPLAY_PERCENT = 130

    fun normalizeDisplayPercent(percent: Int): Int =
        percent.coerceIn(MIN_DISPLAY_PERCENT, MAX_DISPLAY_PERCENT)

    fun resolveSystemPercent(legacyPercent: Int, displayPercent: Int?): Float =
        displayPercent?.let { normalizeDisplayPercent(it) * DEFAULT_PERCENT / 100f }
            ?: normalizePercent(legacyPercent).toFloat()

    fun displayPercent(systemPercent: Float): Float = systemPercent * 100f / DEFAULT_PERCENT

    fun calculateDensity(baseDensity: Float, percent: Float): Float =
        (baseDensity * percent.coerceIn(MIN_PERCENT.toFloat(), MAX_PERCENT.toFloat()) / 100f).coerceAtLeast(0.1f)

    fun calculateEffectiveDpi(baseDensityDpi: Int, percent: Float): Int =
        (baseDensityDpi.coerceAtLeast(1) * percent / 100f).roundToInt()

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
