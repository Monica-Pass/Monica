package takagi.ru.monica.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.TonalPalette
import takagi.ru.monica.R
import takagi.ru.monica.data.ColorScheme as Preset

/** Pigments are shared between day and night; the last seed gives the painting its canvas hue. */
internal enum class MonetPalette(
    val preset: Preset,
    val titleRes: Int,
    private val primary: Long,
    private val secondary: Long,
    private val tertiary: Long,
    private val canvas: Long,
) {
    WaterLilies(Preset.WATER_LILIES, R.string.water_lilies_scheme, 0xFF527C80, 0xFF717F68, 0xFFA9718E, 0xFF708D89),
    Sunrise(Preset.IMPRESSION_SUNRISE, R.string.impression_sunrise_scheme, 0xFFB6684F, 0xFF60798D, 0xFFB48B57, 0xFF74869C),
    Bridge(Preset.JAPANESE_BRIDGE, R.string.japanese_bridge_scheme, 0xFF617C49, 0xFF468478, 0xFFA08055, 0xFF83906B),
    Haystacks(Preset.HAYSTACKS, R.string.haystacks_scheme, 0xFFA27737, 0xFFA36854, 0xFF8A748F, 0xFFAA9271),
    Cathedral(Preset.ROUEN_CATHEDRAL, R.string.rouen_cathedral_scheme, 0xFFA37085, 0xFF81768D, 0xFFAA8667, 0xFFA2838E),
    Parliament(Preset.PARLIAMENT_FOG, R.string.parliament_fog_scheme, 0xFF806D9B, 0xFF648393, 0xFFB78474, 0xFF8C819E);

    private val light by lazy { build(dark = false, oled = false) }
    private val night by lazy { build(dark = true, oled = false) }
    private val black by lazy { build(dark = true, oled = true) }

    fun colors(dark: Boolean, oled: Boolean): ColorScheme = when {
        !dark -> light
        oled -> black
        else -> night
    }

    private fun build(dark: Boolean, oled: Boolean): ColorScheme {
        val pigment = Hct.fromInt(canvas.toInt())
        // Pale surfaces take less pigment; shadows can carry more without looking saturated.
        val paper = TonalPalette.fromHueAndChroma(pigment.hue, pigment.chroma * if (dark) 1.0 else 0.62)
        fun tone(value: Int) = Color(paper.tone(value))
        val neutral = paper.tone(50).toLong() and 0xFFFFFFFFL
        val base = generateCustomMaterialColorScheme(dark, primary, secondary, tertiary, neutral, canvas)
        val background = if (oled) Color.Black else tone(if (dark) 9 else 95)
        val low = if (oled) 16 else if (dark) 14 else 92
        return base.copy(
            background = background,
            surface = background,
            surfaceDim = if (oled) Color.Black else if (dark) background else tone(87),
            surfaceBright = if (dark) tone(29) else tone(98),
            surfaceContainerLowest = tone(if (oled) 8 else if (dark) 5 else 99),
            surfaceContainerLow = tone(low),
            surfaceContainer = tone(if (oled) 19 else if (dark) 17 else 90),
            surfaceContainerHigh = tone(if (oled) 22 else if (dark) 20 else 88),
            surfaceContainerHighest = tone(if (oled) 25 else if (dark) 24 else 87),
        )
    }

    companion object {
        fun forPreset(preset: Preset): MonetPalette? = entries.firstOrNull { it.preset == preset }
    }
}
