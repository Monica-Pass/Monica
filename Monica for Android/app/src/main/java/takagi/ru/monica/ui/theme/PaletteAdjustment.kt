package takagi.ru.monica.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.utilities.Hct
import takagi.ru.monica.data.PaletteStyle
import takagi.ru.monica.data.PaletteTuning

/** Adjust resolved roles, so wallpaper, custom seeds and authored presets all retain their surface hierarchy. */
internal fun tunePalette(base: ColorScheme, tuning: PaletteTuning): ColorScheme {
    if (tuning == PaletteTuning.Default) return base
    val level = tuning.contrast.coerceIn(-100, 100) / 100.0
    val paper = Hct.fromInt(base.surface.toArgb()).tone
    val direction = if (paper < 50) 1 else -1
    val primarySeed = tuning.primary?.let(Hct::fromInt)

    fun pigment(color: Color, delta: Double = 0.0, primary: Boolean = false): Color {
        if (delta == 0.0 && tuning.style == PaletteStyle.ORIGINAL && !tuning.invert && !(primary && primarySeed != null)) return color
        val original = Hct.fromInt(color.toArgb())
        val seed = if (primary && primarySeed != null && original.chroma > 3) primarySeed else original
        val hue = if (tuning.invert) Hct.fromInt(seed.toInt() xor 0x00FFFFFF).hue else seed.hue
        val chroma = when (tuning.style) {
            PaletteStyle.ORIGINAL -> seed.chroma
            PaletteStyle.SOFT -> seed.chroma * .52
            PaletteStyle.VIVID -> seed.chroma * 1.55
            PaletteStyle.MONO -> 0.0
        }
        return Color(Hct.from(hue, chroma, (original.tone + delta).coerceIn(0.0, 100.0)).toInt())
    }
    fun layer(color: Color): Color {
        val distance = Hct.fromInt(color.toArgb()).tone - paper
        return pigment(color, distance * .38 * level)
    }
    val bg = pigment(base.background)
    val surface = pigment(base.surface)
    val low = layer(base.surfaceContainerLow)
    val mid = layer(base.surfaceContainer)
    val high = layer(base.surfaceContainerHigh)
    val highest = layer(base.surfaceContainerHighest)
    val lowest = layer(base.surfaceContainerLowest)
    val variant = layer(base.surfaceVariant)
    val surfaces = listOf(surface, low, mid, high, highest, lowest)
    val minimum = (4.5 + 2.5 * level.coerceAtLeast(0.0)).toFloat()
    fun ink(color: Color, fills: List<Color>, primary: Boolean = false): Color {
        val brighter = color.luminance() > fills.first().luminance()
        val initial = pigment(color, (if (brighter) 1 else -1) * level * 16, primary)
        return readableOn(initial, fills, minimum)
    }
    fun accent(color: Color, primary: Boolean = false) =
        readableOn(pigment(color, direction * level * 12, primary), listOf(surface), 4.5f)
    val p = accent(base.primary, true); val s = accent(base.secondary); val t = accent(base.tertiary)
    val pc = layer(base.primaryContainer).let { if (primarySeed == null) it else pigment(base.primaryContainer, primary = true) }
    val sc = layer(base.secondaryContainer); val tc = layer(base.tertiaryContainer)
    val inv = pigment(base.inverseSurface)
    val pf = pigment(base.primaryFixed, primary = true); val pd = pigment(base.primaryFixedDim, primary = true)
    val sf = pigment(base.secondaryFixed); val sd = pigment(base.secondaryFixedDim)
    val tf = pigment(base.tertiaryFixed); val td = pigment(base.tertiaryFixedDim)
    return base.copy(
        primary = p, onPrimary = ink(base.onPrimary, listOf(p), true), surfaceTint = p,
        primaryContainer = pc, onPrimaryContainer = ink(base.onPrimaryContainer, listOf(pc), true),
        secondary = s, onSecondary = ink(base.onSecondary, listOf(s)),
        secondaryContainer = sc, onSecondaryContainer = ink(base.onSecondaryContainer, listOf(sc)),
        tertiary = t, onTertiary = ink(base.onTertiary, listOf(t)),
        tertiaryContainer = tc, onTertiaryContainer = ink(base.onTertiaryContainer, listOf(tc)),
        background = bg, onBackground = ink(base.onBackground, listOf(bg)),
        surface = surface, onSurface = ink(base.onSurface, surfaces),
        surfaceContainer = mid, surfaceContainerLow = low, surfaceContainerHigh = high,
        surfaceContainerLowest = lowest, surfaceContainerHighest = highest,
        surfaceBright = layer(base.surfaceBright), surfaceDim = layer(base.surfaceDim),
        surfaceVariant = variant, onSurfaceVariant = ink(base.onSurfaceVariant, surfaces + variant),
        outline = pigment(base.outline, direction * level * 10), outlineVariant = layer(base.outlineVariant),
        inverseSurface = inv, inverseOnSurface = ink(base.inverseOnSurface, listOf(inv)),
        inversePrimary = ink(base.inversePrimary, listOf(inv), true),
        primaryFixed = pf, primaryFixedDim = pd, onPrimaryFixed = ink(base.onPrimaryFixed, listOf(pf,pd), true),
        onPrimaryFixedVariant = ink(base.onPrimaryFixedVariant, listOf(pf,pd), true),
        secondaryFixed = sf, secondaryFixedDim = sd, onSecondaryFixed = ink(base.onSecondaryFixed, listOf(sf,sd)),
        onSecondaryFixedVariant = ink(base.onSecondaryFixedVariant, listOf(sf,sd)),
        tertiaryFixed = tf, tertiaryFixedDim = td, onTertiaryFixed = ink(base.onTertiaryFixed, listOf(tf,td)),
        onTertiaryFixedVariant = ink(base.onTertiaryFixedVariant, listOf(tf,td)),
        // Error roles, security indicators and scrims retain their meaning even in monochrome.
    )
}

private fun readableOn(ink: Color, fills: List<Color>, minimum: Float): Color {
    val backgrounds = fills.map { it.luminance() }
    fun contrast(c: Color): Float {
        val luminance = c.luminance()
        return backgrounds.minOf { (maxOf(luminance, it) + .05f) / (minOf(luminance, it) + .05f) }
    }
    if (contrast(ink) >= minimum) return ink
    val end = if (contrast(Color.Black) >= contrast(Color.White)) Color.Black else Color.White
    if (contrast(end) <= minimum) return end
    var lo = 0f; var hi = 1f
    repeat(9) {
        val mid = (lo + hi) / 2
        if (contrast(lerp(ink, end, mid)) >= minimum) hi = mid else lo = mid
    }
    return lerp(ink, end, hi)
}
