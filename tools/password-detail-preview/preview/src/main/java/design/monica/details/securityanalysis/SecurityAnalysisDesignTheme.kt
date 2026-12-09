package design.monica.details.securityanalysis

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Palette identity: "Slate Cobalt & Mineral Porcelain"
 * Cool archival slate-indigo structure with high-legibility chromatic strength pigments
 * tuned independently for light mineral surfaces and obsidian-slate dark surfaces.
 */
private val AnalysisLightColorScheme = lightColorScheme(
    primary = Color(0xFF2451A8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E4FF),
    onPrimaryContainer = Color(0xFF0A204E),
    secondary = Color(0xFF475772),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9E3F8),
    onSecondaryContainer = Color(0xFF14223B),
    tertiary = Color(0xFF147B86),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC5F0F5),
    onTertiaryContainer = Color(0xFF00272C),
    error = Color(0xFFC23232),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD8),
    onErrorContainer = Color(0xFF440608),
    background = Color(0xFFF3F5FA),
    onBackground = Color(0xFF131823),
    surface = Color(0xFFF3F5FA),
    onSurface = Color(0xFF131823),
    surfaceVariant = Color(0xFFDCE2EE),
    onSurfaceVariant = Color(0xFF495366),
    outline = Color(0xFF727C90),
    outlineVariant = Color(0xFFC5CDDD),
    inverseSurface = Color(0xFF272D3B),
    inverseOnSurface = Color(0xFFEDF0F7),
    inversePrimary = Color(0xFFA9C3FF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFECEFF6),
    surfaceContainer = Color(0xFFE4E8F2),
    surfaceContainerHigh = Color(0xFFDDE2EE),
    surfaceContainerHighest = Color(0xFFD4DBE9),
)

private val AnalysisDarkColorScheme = darkColorScheme(
    primary = Color(0xFFA2C0FF),
    onPrimary = Color(0xFF062762),
    primaryContainer = Color(0xFF1A3A7A),
    onPrimaryContainer = Color(0xFFD9E4FF),
    secondary = Color(0xFFB5C5E3),
    onSecondary = Color(0xFF1E2D47),
    secondaryContainer = Color(0xFF33435E),
    onSecondaryContainer = Color(0xFFD9E3F8),
    tertiary = Color(0xFF6ED8E3),
    onTertiary = Color(0xFF00363C),
    tertiaryContainer = Color(0xFF0A4F57),
    onTertiaryContainer = Color(0xFFC5F0F5),
    error = Color(0xFFFF8A84),
    onError = Color(0xFF5D0A0C),
    errorContainer = Color(0xFF7F161A),
    onErrorContainer = Color(0xFFFFDAD8),
    background = Color(0xFF0D1119),
    onBackground = Color(0xFFE2E7F3),
    surface = Color(0xFF0D1119),
    onSurface = Color(0xFFE2E7F3),
    surfaceVariant = Color(0xFF3A4354),
    onSurfaceVariant = Color(0xFFA9B4C9),
    outline = Color(0xFF7A869D),
    outlineVariant = Color(0xFF303849),
    inverseSurface = Color(0xFFE2E7F3),
    inverseOnSurface = Color(0xFF232936),
    inversePrimary = Color(0xFF2451A8),
    surfaceContainerLowest = Color(0xFF090C12),
    surfaceContainerLow = Color(0xFF141924),
    surfaceContainer = Color(0xFF1A202E),
    surfaceContainerHigh = Color(0xFF22293A),
    surfaceContainerHighest = Color(0xFF2B3448),
)

@Immutable
internal data class AnalysisTierColor(
    val accent: Color,
    val container: Color,
    val onContainer: Color,
)

@Immutable
internal data class AnalysisStrengthPalette(
    val weak: AnalysisTierColor,
    val medium: AnalysisTierColor,
    val strong: AnalysisTierColor,
    val veryStrong: AnalysisTierColor,
    val cardSurface: Color,
    val nestedSurface: Color,
    val trackSurface: Color,
)

private val LightStrengthPalette = AnalysisStrengthPalette(
    weak = AnalysisTierColor(
        accent = Color(0xFFC93838),
        container = Color(0xFFFDE8E8),
        onContainer = Color(0xFF6D1111),
    ),
    medium = AnalysisTierColor(
        accent = Color(0xFFC87A14),
        container = Color(0xFFFCF0DC),
        onContainer = Color(0xFF5D3400),
    ),
    strong = AnalysisTierColor(
        accent = Color(0xFF147B86),
        container = Color(0xFFDDF3F6),
        onContainer = Color(0xFF063D44),
    ),
    veryStrong = AnalysisTierColor(
        accent = Color(0xFF1E8254),
        container = Color(0xFFDCF3E7),
        onContainer = Color(0xFF083F26),
    ),
    cardSurface = Color(0xFFFFFFFF),
    nestedSurface = Color(0xFFECEFF6),
    trackSurface = Color(0xFFDDE2EE),
)

private val DarkStrengthPalette = AnalysisStrengthPalette(
    weak = AnalysisTierColor(
        accent = Color(0xFFFF7B73),
        container = Color(0xFF421A1B),
        onContainer = Color(0xFFFFC9C5),
    ),
    medium = AnalysisTierColor(
        accent = Color(0xFFF5B74F),
        container = Color(0xFF3B2A10),
        onContainer = Color(0xFFFFE0AA),
    ),
    strong = AnalysisTierColor(
        accent = Color(0xFF56CCD8),
        container = Color(0xFF10343B),
        onContainer = Color(0xFFC1F2F7),
    ),
    veryStrong = AnalysisTierColor(
        accent = Color(0xFF5AD699),
        container = Color(0xFF113525),
        onContainer = Color(0xFFC4F5DA),
    ),
    cardSurface = Color(0xFF151B27),
    nestedSurface = Color(0xFF1E2637),
    trackSurface = Color(0xFF283247),
)

internal val LocalAnalysisStrengthPalette = staticCompositionLocalOf { LightStrengthPalette }

private val AnalysisTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.15).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.05.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.15.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.2.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.35.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.35.sp,
        fontFeatureSettings = "tnum",
    ),
)

private val AnalysisShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
internal fun SecurityAnalysisDesignTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkStrengthPalette else LightStrengthPalette
    CompositionLocalProvider(LocalAnalysisStrengthPalette provides palette) {
        MaterialTheme(
            colorScheme = if (darkTheme) AnalysisDarkColorScheme else AnalysisLightColorScheme,
            typography = AnalysisTypography,
            shapes = AnalysisShapes,
            content = content,
        )
    }
}

/**
 * Grouped Material 3 Expressive list corner shape:
 * outer edges use 22dp radius, internal touching edges use crisp 6dp radius.
 */
internal fun groupedCardShape(index: Int, count: Int): Shape {
    val outer = 22.dp
    val inner = 6.dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(
            topStart = outer,
            topEnd = outer,
            bottomStart = inner,
            bottomEnd = inner,
        )
        index == count - 1 -> RoundedCornerShape(
            topStart = inner,
            topEnd = inner,
            bottomStart = outer,
            bottomEnd = outer,
        )
        else -> RoundedCornerShape(inner)
    }
}
