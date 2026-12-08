package design.monica.details.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import design.monica.details.model.DesignVariant

// ============================================================================
// Variant 0: 星匣 · Atelier Capsule — Warm Iris & Terracotta
// ============================================================================
private val AtelierLightScheme = lightColorScheme(
    primary = Color(0xFF4F46B5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4E1FF),
    onPrimaryContainer = Color(0xFF150A6A),
    secondary = Color(0xFF5D5B72),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E0F9),
    onSecondaryContainer = Color(0xFF1A192C),
    tertiary = Color(0xFF9C4332),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDAD3),
    onTertiaryContainer = Color(0xFF3E0800),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1B1B22),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1B1B22),
    surfaceVariant = Color(0xFFE5E1EE),
    onSurfaceVariant = Color(0xFF474654),
    outline = Color(0xFF787686),
    outlineVariant = Color(0xFFC9C5D4),
    inverseSurface = Color(0xFF302F38),
    inverseOnSurface = Color(0xFFF3EFFB),
    inversePrimary = Color(0xFFC6C0FF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F2FC),
    surfaceContainer = Color(0xFFEFECF7),
    surfaceContainerHigh = Color(0xFFE9E6F2),
    surfaceContainerHighest = Color(0xFFE3E0EC),
)

private val AtelierDarkScheme = darkColorScheme(
    primary = Color(0xFFC6C0FF),
    onPrimary = Color(0xFF231886),
    primaryContainer = Color(0xFF372E9C),
    onPrimaryContainer = Color(0xFFE4E1FF),
    secondary = Color(0xFFC7C4DD),
    onSecondary = Color(0xFF2F2E42),
    secondaryContainer = Color(0xFF454459),
    onSecondaryContainer = Color(0xFFE3E0F9),
    tertiary = Color(0xFFFFB4A5),
    onTertiary = Color(0xFF5F160A),
    tertiaryContainer = Color(0xFF7D2C1D),
    onTertiaryContainer = Color(0xFFFFDAD3),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF13121A),
    onBackground = Color(0xFFE5E1ED),
    surface = Color(0xFF13121A),
    onSurface = Color(0xFFE5E1ED),
    surfaceVariant = Color(0xFF474654),
    onSurfaceVariant = Color(0xFFC9C5D4),
    outline = Color(0xFF928F9E),
    outlineVariant = Color(0xFF474654),
    inverseSurface = Color(0xFFE5E1ED),
    inverseOnSurface = Color(0xFF302F38),
    inversePrimary = Color(0xFF4F46B5),
    surfaceContainerLowest = Color(0xFF0E0D14),
    surfaceContainerLow = Color(0xFF1B1A23),
    surfaceContainer = Color(0xFF201E28),
    surfaceContainerHigh = Color(0xFF2A2933),
    surfaceContainerHighest = Color(0xFF35333E),
)

// ============================================================================
// Variant 1: 棱镜 · Prism Deck — Mineral Teal & Ochre Slate
// ============================================================================
private val PrismLightScheme = lightColorScheme(
    primary = Color(0xFF006A6B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF9AF0F1),
    onPrimaryContainer = Color(0xFF002020),
    secondary = Color(0xFF4A6363),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCE8E7),
    onSecondaryContainer = Color(0xFF051F1F),
    tertiary = Color(0xFF8B5600),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDDB7),
    onTertiaryContainer = Color(0xFF2C1800),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF3F8F7),
    onBackground = Color(0xFF161D1D),
    surface = Color(0xFFF3F8F7),
    onSurface = Color(0xFF161D1D),
    surfaceVariant = Color(0xFFDAE5E4),
    onSurfaceVariant = Color(0xFF3F4949),
    outline = Color(0xFF6F7979),
    outlineVariant = Color(0xFFBEC9C8),
    inverseSurface = Color(0xFF2B3232),
    inverseOnSurface = Color(0xFFECF2F1),
    inversePrimary = Color(0xFF7CD4D5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF4F3),
    surfaceContainer = Color(0xFFE7EEED),
    surfaceContainerHigh = Color(0xFFE1E8E7),
    surfaceContainerHighest = Color(0xFFDBE2E1),
)

private val PrismDarkScheme = darkColorScheme(
    primary = Color(0xFF7CD4D5),
    onPrimary = Color(0xFF003737),
    primaryContainer = Color(0xFF004F50),
    onPrimaryContainer = Color(0xFF9AF0F1),
    secondary = Color(0xFFB0CCCC),
    onSecondary = Color(0xFF1B3535),
    secondaryContainer = Color(0xFF324B4B),
    onSecondaryContainer = Color(0xFFCCE8E7),
    tertiary = Color(0xFFFFBA66),
    onTertiary = Color(0xFF4A2B00),
    tertiaryContainer = Color(0xFF6A4000),
    onTertiaryContainer = Color(0xFFFFDDB7),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1415),
    onBackground = Color(0xFFDEE4E3),
    surface = Color(0xFF0E1415),
    onSurface = Color(0xFFDEE4E3),
    surfaceVariant = Color(0xFF3F4949),
    onSurfaceVariant = Color(0xFFBEC9C8),
    outline = Color(0xFF899392),
    outlineVariant = Color(0xFF3F4949),
    inverseSurface = Color(0xFFDEE4E3),
    inverseOnSurface = Color(0xFF2B3232),
    inversePrimary = Color(0xFF006A6B),
    surfaceContainerLowest = Color(0xFF090F10),
    surfaceContainerLow = Color(0xFF151C1D),
    surfaceContainer = Color(0xFF1A2223),
    surfaceContainerHigh = Color(0xFF242D2E),
    surfaceContainerHighest = Color(0xFF2F3839),
)

// ============================================================================
// Variant 2: 折页 · Folio Sheet — Royal Cobalt Canvas & Warm Stone Paper
// ============================================================================
private val FolioLightScheme = lightColorScheme(
    primary = Color(0xFF244A94),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E3FF),
    onPrimaryContainer = Color(0xFF001944),
    secondary = Color(0xFF565F73),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE2F9),
    onSecondaryContainer = Color(0xFF131B2D),
    tertiary = Color(0xFFA2453F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDAD6),
    onTertiaryContainer = Color(0xFF410405),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFAF8F4),
    onBackground = Color(0xFF1A1C20),
    surface = Color(0xFFFAF8F4),
    onSurface = Color(0xFF1A1C20),
    surfaceVariant = Color(0xFFE3E1DA),
    onSurfaceVariant = Color(0xFF46474D),
    outline = Color(0xFF76777E),
    outlineVariant = Color(0xFFC7C6C0),
    inverseSurface = Color(0xFF2F3035),
    inverseOnSurface = Color(0xFFF2F0EC),
    inversePrimary = Color(0xFFB0C6FF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F2EC),
    surfaceContainer = Color(0xFFEEECE5),
    surfaceContainerHigh = Color(0xFFE8E5DD),
    surfaceContainerHighest = Color(0xFFE2DFD6),
)

private val FolioDarkScheme = darkColorScheme(
    primary = Color(0xFFB0C6FF),
    onPrimary = Color(0xFF062C6E),
    primaryContainer = Color(0xFF1B3A7A),
    onPrimaryContainer = Color(0xFFD9E3FF),
    secondary = Color(0xFFBEC6DD),
    onSecondary = Color(0xFF283043),
    secondaryContainer = Color(0xFF3E475B),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFFFFB3AC),
    onTertiary = Color(0xFF631614),
    tertiaryContainer = Color(0xFF832D28),
    onTertiaryContainer = Color(0xFFFFDAD6),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E2E7),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE3E2E7),
    surfaceVariant = Color(0xFF45464E),
    onSurfaceVariant = Color(0xFFC6C6CE),
    outline = Color(0xFF909098),
    outlineVariant = Color(0xFF45464E),
    inverseSurface = Color(0xFFE3E2E7),
    inverseOnSurface = Color(0xFF2F3035),
    inversePrimary = Color(0xFF244A94),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF1A1C22),
    surfaceContainer = Color(0xFF1E2027),
    surfaceContainerHigh = Color(0xFF282B33),
    surfaceContainerHighest = Color(0xFF33363F),
)

// ============================================================================
// Variant 3: 密匣 · Obsidian Vault — Deep Botanical Forest & Warm Amber
// ============================================================================
private val ObsidianLightScheme = lightColorScheme(
    primary = Color(0xFF1C623D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFA6F2C2),
    onPrimaryContainer = Color(0xFF002110),
    secondary = Color(0xFF4C6354),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFE9D6),
    onSecondaryContainer = Color(0xFF092014),
    tertiary = Color(0xFF964A16),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDBC7),
    onTertiaryContainer = Color(0xFF331200),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF3F7F2),
    onBackground = Color(0xFF161D18),
    surface = Color(0xFFF3F7F2),
    onSurface = Color(0xFF161D18),
    surfaceVariant = Color(0xFFDCE5DC),
    onSurfaceVariant = Color(0xFF404942),
    outline = Color(0xFF707972),
    outlineVariant = Color(0xFFC0C9C0),
    inverseSurface = Color(0xFF1B241E),
    inverseOnSurface = Color(0xFFEBF3EC),
    inversePrimary = Color(0xFF8AD6A7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF3EC),
    surfaceContainer = Color(0xFFE7EEE6),
    surfaceContainerHigh = Color(0xFFE0E8DF),
    surfaceContainerHighest = Color(0xFFDAE2D9),
)

private val ObsidianDarkScheme = darkColorScheme(
    primary = Color(0xFF8AD6A7),
    onPrimary = Color(0xFF00391E),
    primaryContainer = Color(0xFF00522D),
    onPrimaryContainer = Color(0xFFA6F2C2),
    secondary = Color(0xFFB3CCB9),
    onSecondary = Color(0xFF1E3527),
    secondaryContainer = Color(0xFF354C3D),
    onSecondaryContainer = Color(0xFFCFE9D6),
    tertiary = Color(0xFFFFB68A),
    onTertiary = Color(0xFF532200),
    tertiaryContainer = Color(0xFF753402),
    onTertiaryContainer = Color(0xFFFFDBC7),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0D130F),
    onBackground = Color(0xFFDEE5DE),
    surface = Color(0xFF0D130F),
    onSurface = Color(0xFFDEE5DE),
    surfaceVariant = Color(0xFF404942),
    onSurfaceVariant = Color(0xFFC0C9C0),
    outline = Color(0xFF8A938B),
    outlineVariant = Color(0xFF404942),
    inverseSurface = Color(0xFF1E2A22),
    inverseOnSurface = Color(0xFFEBF3EC),
    inversePrimary = Color(0xFF8AD6A7),
    surfaceContainerLowest = Color(0xFF080E0A),
    surfaceContainerLow = Color(0xFF141B16),
    surfaceContainer = Color(0xFF19211B),
    surfaceContainerHigh = Color(0xFF232B25),
    surfaceContainerHighest = Color(0xFF2D3630),
)

private val ExpressiveTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
)

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

fun colorSchemeFor(variant: DesignVariant, darkTheme: Boolean): ColorScheme = when (variant) {
    DesignVariant.ATELIER_CAPSULE -> if (darkTheme) AtelierDarkScheme else AtelierLightScheme
    DesignVariant.PRISM_DECK -> if (darkTheme) PrismDarkScheme else PrismLightScheme
    DesignVariant.FOLIO_SHEET -> if (darkTheme) FolioDarkScheme else FolioLightScheme
    DesignVariant.OBSIDIAN_VAULT -> if (darkTheme) ObsidianDarkScheme else ObsidianLightScheme
}

@Composable
fun DesignPreviewTheme(
    variant: DesignVariant,
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = colorSchemeFor(variant, darkTheme),
        typography = ExpressiveTypography,
        shapes = ExpressiveShapes,
        content = content,
    )
}
