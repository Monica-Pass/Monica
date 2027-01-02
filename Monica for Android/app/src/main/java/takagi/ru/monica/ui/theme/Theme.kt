package takagi.ru.monica.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ColorScheme as MaterialColorScheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import takagi.ru.monica.data.ColorScheme
import takagi.ru.monica.data.PaletteTuning

// ============================================
// 📱 默认配色方案 (Material Design 3 默认紫色)
// ============================================
private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80
)

private val LightColorScheme = lightColorScheme(
    primary = Purple40,
    secondary = PurpleGrey40,
    tertiary = Pink40
)

// ============================================
// 🎨 海洋蓝 (Ocean Blue) - Material Design 3
// ============================================
private val OceanBlueLightColorScheme = lightColorScheme(
    primary = OceanBluePrimary,
    onPrimary = OceanBlueOnPrimary,
    primaryContainer = OceanBluePrimaryContainer,
    onPrimaryContainer = OceanBlueOnPrimaryContainer,
    
    secondary = OceanBlueSecondary,
    onSecondary = OceanBlueOnSecondary,
    secondaryContainer = OceanBlueSecondaryContainer,
    onSecondaryContainer = OceanBlueOnSecondaryContainer,
    
    tertiary = OceanBlueTertiary,
    onTertiary = OceanBlueOnTertiary,
    tertiaryContainer = OceanBlueTertiaryContainer,
    onTertiaryContainer = OceanBlueOnTertiaryContainer,
    
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    
    surface = OceanBlueSurface,
    onSurface = OceanBlueOnSurface,
    surfaceVariant = OceanBlueSurfaceVariant,
    onSurfaceVariant = OceanBlueOnSurfaceVariant,
    
    background = OceanBlueBackground,
    onBackground = OceanBlueOnBackground,
    
    outline = OceanBlueOutline,
    outlineVariant = OceanBlueOutlineVariant
)

private val OceanBlueDarkColorScheme = darkColorScheme(
    primary = OceanBluePrimaryDark,
    onPrimary = OceanBlueOnPrimaryDark,
    primaryContainer = OceanBluePrimaryContainerDark,
    onPrimaryContainer = OceanBlueOnPrimaryContainerDark,
    
    secondary = OceanBlueSecondaryDark,
    onSecondary = OceanBlueOnSecondaryDark,
    secondaryContainer = OceanBlueSecondaryContainerDark,
    onSecondaryContainer = OceanBlueOnSecondaryContainerDark,
    
    tertiary = OceanBlueTertiaryDark,
    onTertiary = OceanBlueOnTertiaryDark,
    tertiaryContainer = OceanBlueTertiaryContainerDark,
    onTertiaryContainer = OceanBlueOnTertiaryContainerDark,
    
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    
    surface = OceanBlueSurfaceDark,
    onSurface = OceanBlueOnSurfaceDark,
    surfaceVariant = OceanBlueSurfaceVariantDark,
    onSurfaceVariant = OceanBlueOnSurfaceVariantDark,
    
    background = OceanBlueBackgroundDark,
    onBackground = OceanBlueOnBackgroundDark,
    
    outline = OceanBlueOutlineDark,
    outlineVariant = OceanBlueOutlineVariantDark
)

// ============================================
// 🌅 日落橙 (Sunset Orange) - Material Design 3
// ============================================
private val SunsetOrangeLightColorScheme = lightColorScheme(
    primary = SunsetOrangePrimary,
    onPrimary = SunsetOrangeOnPrimary,
    primaryContainer = SunsetOrangePrimaryContainer,
    onPrimaryContainer = SunsetOrangeOnPrimaryContainer,
    
    secondary = SunsetOrangeSecondary,
    onSecondary = SunsetOrangeOnSecondary,
    secondaryContainer = SunsetOrangeSecondaryContainer,
    onSecondaryContainer = SunsetOrangeOnSecondaryContainer,
    
    tertiary = SunsetOrangeTertiary,
    onTertiary = SunsetOrangeOnTertiary,
    tertiaryContainer = SunsetOrangeTertiaryContainer,
    onTertiaryContainer = SunsetOrangeOnTertiaryContainer,
    
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    
    surface = SunsetOrangeSurface,
    onSurface = SunsetOrangeOnSurface,
    surfaceVariant = SunsetOrangeSurfaceVariant,
    onSurfaceVariant = SunsetOrangeOnSurfaceVariant,
    
    background = SunsetOrangeBackground,
    onBackground = SunsetOrangeOnBackground,
    
    outline = SunsetOrangeOutline,
    outlineVariant = SunsetOrangeOutlineVariant
)

private val SunsetOrangeDarkColorScheme = darkColorScheme(
    primary = SunsetOrangePrimaryDark,
    onPrimary = SunsetOrangeOnPrimaryDark,
    primaryContainer = SunsetOrangePrimaryContainerDark,
    onPrimaryContainer = SunsetOrangeOnPrimaryContainerDark,
    
    secondary = SunsetOrangeSecondaryDark,
    onSecondary = SunsetOrangeOnSecondaryDark,
    secondaryContainer = SunsetOrangeSecondaryContainerDark,
    onSecondaryContainer = SunsetOrangeOnSecondaryContainerDark,
    
    tertiary = SunsetOrangeTertiaryDark,
    onTertiary = SunsetOrangeOnTertiaryDark,
    tertiaryContainer = SunsetOrangeTertiaryContainerDark,
    onTertiaryContainer = SunsetOrangeOnTertiaryContainerDark,
    
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    
    surface = SunsetOrangeSurfaceDark,
    onSurface = SunsetOrangeOnSurfaceDark,
    surfaceVariant = SunsetOrangeSurfaceVariantDark,
    onSurfaceVariant = SunsetOrangeOnSurfaceVariantDark,
    
    background = SunsetOrangeBackgroundDark,
    onBackground = SunsetOrangeOnBackgroundDark,
    
    outline = SunsetOrangeOutlineDark,
    outlineVariant = SunsetOrangeOutlineVariantDark
)

// ============================================
// 🌲 森林绿 (Forest Green) - Material Design 3
// ============================================
private val ForestGreenLightColorScheme = lightColorScheme(
    primary = ForestGreenPrimary,
    onPrimary = ForestGreenOnPrimary,
    primaryContainer = ForestGreenPrimaryContainer,
    onPrimaryContainer = ForestGreenOnPrimaryContainer,
    
    secondary = ForestGreenSecondary,
    onSecondary = ForestGreenOnSecondary,
    secondaryContainer = ForestGreenSecondaryContainer,
    onSecondaryContainer = ForestGreenOnSecondaryContainer,
    
    tertiary = ForestGreenTertiary,
    onTertiary = ForestGreenOnTertiary,
    tertiaryContainer = ForestGreenTertiaryContainer,
    onTertiaryContainer = ForestGreenOnTertiaryContainer,
    
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    
    surface = ForestGreenSurface,
    onSurface = ForestGreenOnSurface,
    surfaceVariant = ForestGreenSurfaceVariant,
    onSurfaceVariant = ForestGreenOnSurfaceVariant,
    
    background = ForestGreenBackground,
    onBackground = ForestGreenOnBackground,
    
    outline = ForestGreenOutline,
    outlineVariant = ForestGreenOutlineVariant
)

private val ForestGreenDarkColorScheme = darkColorScheme(
    primary = ForestGreenPrimaryDark,
    onPrimary = ForestGreenOnPrimaryDark,
    primaryContainer = ForestGreenPrimaryContainerDark,
    onPrimaryContainer = ForestGreenOnPrimaryContainerDark,
    
    secondary = ForestGreenSecondaryDark,
    onSecondary = ForestGreenOnSecondaryDark,
    secondaryContainer = ForestGreenSecondaryContainerDark,
    onSecondaryContainer = ForestGreenOnSecondaryContainerDark,
    
    tertiary = ForestGreenTertiaryDark,
    onTertiary = ForestGreenOnTertiaryDark,
    tertiaryContainer = ForestGreenTertiaryContainerDark,
    onTertiaryContainer = ForestGreenOnTertiaryContainerDark,
    
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    
    surface = ForestGreenSurfaceDark,
    onSurface = ForestGreenOnSurfaceDark,
    surfaceVariant = ForestGreenSurfaceVariantDark,
    onSurfaceVariant = ForestGreenOnSurfaceVariantDark,
    
    background = ForestGreenBackgroundDark,
    onBackground = ForestGreenOnBackgroundDark,
    
    outline = ForestGreenOutlineDark,
    outlineVariant = ForestGreenOutlineVariantDark
)

// ============================================
// 💜 科技紫 (Tech Purple) - Material Design 3
// ============================================
private val TechPurpleLightColorScheme = lightColorScheme(
    primary = TechPurplePrimary,
    onPrimary = TechPurpleOnPrimary,
    primaryContainer = TechPurplePrimaryContainer,
    onPrimaryContainer = TechPurpleOnPrimaryContainer,
    
    secondary = TechPurpleSecondary,
    onSecondary = TechPurpleOnSecondary,
    secondaryContainer = TechPurpleSecondaryContainer,
    onSecondaryContainer = TechPurpleOnSecondaryContainer,
    
    tertiary = TechPurpleTertiary,
    onTertiary = TechPurpleOnTertiary,
    tertiaryContainer = TechPurpleTertiaryContainer,
    onTertiaryContainer = TechPurpleOnTertiaryContainer,
    
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    
    surface = TechPurpleSurface,
    onSurface = TechPurpleOnSurface,
    surfaceVariant = TechPurpleSurfaceVariant,
    onSurfaceVariant = TechPurpleOnSurfaceVariant,
    
    background = TechPurpleBackground,
    onBackground = TechPurpleOnBackground,
    
    outline = TechPurpleOutline,
    outlineVariant = TechPurpleOutlineVariant
)

private val TechPurpleDarkColorScheme = darkColorScheme(
    primary = TechPurplePrimaryDark,
    onPrimary = TechPurpleOnPrimaryDark,
    primaryContainer = TechPurplePrimaryContainerDark,
    onPrimaryContainer = TechPurpleOnPrimaryContainerDark,
    
    secondary = TechPurpleSecondaryDark,
    onSecondary = TechPurpleOnSecondaryDark,
    secondaryContainer = TechPurpleSecondaryContainerDark,
    onSecondaryContainer = TechPurpleOnSecondaryContainerDark,
    
    tertiary = TechPurpleTertiaryDark,
    onTertiary = TechPurpleOnTertiaryDark,
    tertiaryContainer = TechPurpleTertiaryContainerDark,
    onTertiaryContainer = TechPurpleOnTertiaryContainerDark,
    
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    
    surface = TechPurpleSurfaceDark,
    onSurface = TechPurpleOnSurfaceDark,
    surfaceVariant = TechPurpleSurfaceVariantDark,
    onSurfaceVariant = TechPurpleOnSurfaceVariantDark,
    
    background = TechPurpleBackgroundDark,
    onBackground = TechPurpleOnBackgroundDark,
    
    outline = TechPurpleOutlineDark,
    outlineVariant = TechPurpleOutlineVariantDark
)

// ============================================
// 🐍 黑曼巴 (Black Mamba - Kobe Lakers) - Material Design 3
// ============================================
private val BlackMambaLightColorScheme = lightColorScheme(
    primary = BlackMambaPrimary,
    onPrimary = BlackMambaOnPrimary,
    primaryContainer = BlackMambaPrimaryContainer,
    onPrimaryContainer = BlackMambaOnPrimaryContainer,
    
    secondary = BlackMambaSecondary,
    onSecondary = BlackMambaOnSecondary,
    secondaryContainer = BlackMambaSecondaryContainer,
    onSecondaryContainer = BlackMambaOnSecondaryContainer,
    
    tertiary = BlackMambaTertiary,
    onTertiary = BlackMambaOnTertiary,
    tertiaryContainer = BlackMambaTertiaryContainer,
    onTertiaryContainer = BlackMambaOnTertiaryContainer,
    
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    
    surface = BlackMambaSurface,
    onSurface = BlackMambaOnSurface,
    surfaceVariant = BlackMambaSurfaceVariant,
    onSurfaceVariant = BlackMambaOnSurfaceVariant,
    
    background = BlackMambaBackground,
    onBackground = BlackMambaOnBackground,
    
    outline = BlackMambaOutline,
    outlineVariant = BlackMambaOutlineVariant
)

private val BlackMambaDarkColorScheme = darkColorScheme(
    primary = BlackMambaPrimaryDark,
    onPrimary = BlackMambaOnPrimaryDark,
    primaryContainer = BlackMambaPrimaryContainerDark,
    onPrimaryContainer = BlackMambaOnPrimaryContainerDark,
    
    secondary = BlackMambaSecondaryDark,
    onSecondary = BlackMambaOnSecondaryDark,
    secondaryContainer = BlackMambaSecondaryContainerDark,
    onSecondaryContainer = BlackMambaOnSecondaryContainerDark,
    
    tertiary = BlackMambaTertiaryDark,
    onTertiary = BlackMambaOnTertiaryDark,
    tertiaryContainer = BlackMambaTertiaryContainerDark,
    onTertiaryContainer = BlackMambaOnTertiaryContainerDark,
    
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    
    surface = BlackMambaSurfaceDark,
    onSurface = BlackMambaOnSurfaceDark,
    surfaceVariant = BlackMambaSurfaceVariantDark,
    onSurfaceVariant = BlackMambaOnSurfaceVariantDark,
    
    background = BlackMambaBackgroundDark,
    onBackground = BlackMambaOnBackgroundDark,
    
    outline = BlackMambaOutlineDark,
    outlineVariant = BlackMambaOutlineVariantDark
)

// ============================================
// 🕴️ 小黑紫 (Grey Style - Cai Xukun) - Material Design 3
// ============================================
private val GreyStyleLightColorScheme = lightColorScheme(
    primary = GreyStylePrimary,
    onPrimary = GreyStyleOnPrimary,
    primaryContainer = GreyStylePrimaryContainer,
    onPrimaryContainer = GreyStyleOnPrimaryContainer,
    
    secondary = GreyStyleSecondary,
    onSecondary = GreyStyleOnSecondary,
    secondaryContainer = GreyStyleSecondaryContainer,
    onSecondaryContainer = GreyStyleOnSecondaryContainer,
    
    tertiary = GreyStyleTertiary,
    onTertiary = GreyStyleOnTertiary,
    tertiaryContainer = GreyStyleTertiaryContainer,
    onTertiaryContainer = GreyStyleOnTertiaryContainer,
    
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    
    surface = GreyStyleSurface,
    onSurface = GreyStyleOnSurface,
    surfaceVariant = GreyStyleSurfaceVariant,
    onSurfaceVariant = GreyStyleOnSurfaceVariant,
    
    background = GreyStyleBackground,
    onBackground = GreyStyleOnBackground,
    
    outline = GreyStyleOutline,
    outlineVariant = GreyStyleOutlineVariant
)

private val GreyStyleDarkColorScheme = darkColorScheme(
    primary = GreyStylePrimaryDark,
    onPrimary = GreyStyleOnPrimaryDark,
    primaryContainer = GreyStylePrimaryContainerDark,
    onPrimaryContainer = GreyStyleOnPrimaryContainerDark,
    
    secondary = GreyStyleSecondaryDark,
    onSecondary = GreyStyleOnSecondaryDark,
    secondaryContainer = GreyStyleSecondaryContainerDark,
    onSecondaryContainer = GreyStyleOnSecondaryContainerDark,
    
    tertiary = GreyStyleTertiaryDark,
    onTertiary = GreyStyleOnTertiaryDark,
    tertiaryContainer = GreyStyleTertiaryContainerDark,
    onTertiaryContainer = GreyStyleOnTertiaryContainerDark,
    
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    
    surface = GreyStyleSurfaceDark,
    onSurface = GreyStyleOnSurfaceDark,
    surfaceVariant = GreyStyleSurfaceVariantDark,
    onSurfaceVariant = GreyStyleOnSurfaceVariantDark,
    
    background = GreyStyleBackgroundDark,
    onBackground = GreyStyleOnBackgroundDark,
    
    outline = GreyStyleOutlineDark,
    outlineVariant = GreyStyleOutlineVariantDark
)

// ============================================
// 🐱 Catppuccin (Plus)
// ============================================
private val CatLatteLightColorScheme = lightColorScheme(
    primary = CatLattePrimary,
    onPrimary = CatLatteOnPrimary,
    primaryContainer = CatLattePrimaryContainer,
    onPrimaryContainer = CatLatteOnPrimaryContainer,
    secondary = CatLatteSecondary,
    onSecondary = CatLatteOnSecondary,
    secondaryContainer = CatLatteSecondaryContainer,
    onSecondaryContainer = CatLatteOnSecondaryContainer,
    tertiary = CatLatteTertiary,
    onTertiary = CatLatteOnTertiary,
    tertiaryContainer = CatLatteTertiaryContainer,
    onTertiaryContainer = CatLatteOnTertiaryContainer,
    background = CatLatteBackground,
    onBackground = CatLatteOnBackground,
    surface = CatLatteSurface,
    onSurface = CatLatteOnSurface,
    surfaceVariant = CatLatteSurfaceVariant,
    onSurfaceVariant = CatLatteOnSurfaceVariant,
    outline = CatLatteOutline,
    outlineVariant = CatLatteOutlineVariant,
)

private val CatLatteDarkColorScheme = darkColorScheme(
    primary = CatLattePrimaryDark,
    onPrimary = CatLatteOnPrimaryDark,
    primaryContainer = CatLattePrimaryContainerDark,
    onPrimaryContainer = CatLatteOnPrimaryContainerDark,
    secondary = CatLatteSecondaryDark,
    onSecondary = CatLatteOnSecondaryDark,
    secondaryContainer = CatLatteSecondaryContainerDark,
    onSecondaryContainer = CatLatteOnSecondaryContainerDark,
    tertiary = CatLatteTertiaryDark,
    onTertiary = CatLatteOnTertiaryDark,
    tertiaryContainer = CatLatteTertiaryContainerDark,
    onTertiaryContainer = CatLatteOnTertiaryContainerDark,
    background = CatLatteBackgroundDark,
    onBackground = CatLatteOnBackgroundDark,
    surface = CatLatteSurfaceDark,
    onSurface = CatLatteOnSurfaceDark,
    surfaceVariant = CatLatteSurfaceVariantDark,
    onSurfaceVariant = CatLatteOnSurfaceVariantDark,
    outline = CatLatteOutlineDark,
    outlineVariant = CatLatteOutlineVariantDark,
)

private val CatFrappeLightColorScheme = lightColorScheme(
    primary = CatFrappePrimaryLight,
    onPrimary = CatFrappeOnPrimaryLight,
    primaryContainer = CatFrappePrimaryContainerLight,
    onPrimaryContainer = CatFrappeOnPrimaryContainerLight,
    secondary = CatFrappeSecondaryLight,
    onSecondary = CatFrappeOnSecondaryLight,
    secondaryContainer = CatFrappeSecondaryContainerLight,
    onSecondaryContainer = CatFrappeOnSecondaryContainerLight,
    tertiary = CatFrappeTertiaryLight,
    onTertiary = CatFrappeOnTertiaryLight,
    tertiaryContainer = CatFrappeTertiaryContainerLight,
    onTertiaryContainer = CatFrappeOnTertiaryContainerLight,
    background = CatFrappeBackgroundLight,
    onBackground = CatFrappeOnBackgroundLight,
    surface = CatFrappeSurfaceLight,
    onSurface = CatFrappeOnSurfaceLight,
    surfaceVariant = CatFrappeSurfaceVariantLight,
    onSurfaceVariant = CatFrappeOnSurfaceVariantLight,
    outline = CatFrappeOutlineLight,
    outlineVariant = CatFrappeOutlineVariantLight,
)

private val CatFrappeDarkColorScheme = darkColorScheme(
    primary = CatFrappePrimary,
    onPrimary = CatFrappeOnPrimary,
    primaryContainer = CatFrappePrimaryContainer,
    onPrimaryContainer = CatFrappeOnPrimaryContainer,
    secondary = CatFrappeSecondary,
    onSecondary = CatFrappeOnSecondary,
    secondaryContainer = CatFrappeSecondaryContainer,
    onSecondaryContainer = CatFrappeOnSecondaryContainer,
    tertiary = CatFrappeTertiary,
    onTertiary = CatFrappeOnTertiary,
    tertiaryContainer = CatFrappeTertiaryContainer,
    onTertiaryContainer = CatFrappeOnTertiaryContainer,
    background = CatFrappeBackground,
    onBackground = CatFrappeOnBackground,
    surface = CatFrappeSurface,
    onSurface = CatFrappeOnSurface,
    surfaceVariant = CatFrappeSurfaceVariant,
    onSurfaceVariant = CatFrappeOnSurfaceVariant,
    outline = CatFrappeOutline,
    outlineVariant = CatFrappeOutlineVariant,
)

private val CatMacchiatoLightColorScheme = lightColorScheme(
    primary = CatMacchiatoPrimaryLight,
    onPrimary = CatMacchiatoOnPrimaryLight,
    primaryContainer = CatMacchiatoPrimaryContainerLight,
    onPrimaryContainer = CatMacchiatoOnPrimaryContainerLight,
    secondary = CatMacchiatoSecondaryLight,
    onSecondary = CatMacchiatoOnSecondaryLight,
    secondaryContainer = CatMacchiatoSecondaryContainerLight,
    onSecondaryContainer = CatMacchiatoOnSecondaryContainerLight,
    tertiary = CatMacchiatoTertiaryLight,
    onTertiary = CatMacchiatoOnTertiaryLight,
    tertiaryContainer = CatMacchiatoTertiaryContainerLight,
    onTertiaryContainer = CatMacchiatoOnTertiaryContainerLight,
    background = CatMacchiatoBackgroundLight,
    onBackground = CatMacchiatoOnBackgroundLight,
    surface = CatMacchiatoSurfaceLight,
    onSurface = CatMacchiatoOnSurfaceLight,
    surfaceVariant = CatMacchiatoSurfaceVariantLight,
    onSurfaceVariant = CatMacchiatoOnSurfaceVariantLight,
    outline = CatMacchiatoOutlineLight,
    outlineVariant = CatMacchiatoOutlineVariantLight,
)

private val CatMacchiatoDarkColorScheme = darkColorScheme(
    primary = CatMacchiatoPrimary,
    onPrimary = CatMacchiatoOnPrimary,
    primaryContainer = CatMacchiatoPrimaryContainer,
    onPrimaryContainer = CatMacchiatoOnPrimaryContainer,
    secondary = CatMacchiatoSecondary,
    onSecondary = CatMacchiatoOnSecondary,
    secondaryContainer = CatMacchiatoSecondaryContainer,
    onSecondaryContainer = CatMacchiatoOnSecondaryContainer,
    tertiary = CatMacchiatoTertiary,
    onTertiary = CatMacchiatoOnTertiary,
    tertiaryContainer = CatMacchiatoTertiaryContainer,
    onTertiaryContainer = CatMacchiatoOnTertiaryContainer,
    background = CatMacchiatoBackground,
    onBackground = CatMacchiatoOnBackground,
    surface = CatMacchiatoSurface,
    onSurface = CatMacchiatoOnSurface,
    surfaceVariant = CatMacchiatoSurfaceVariant,
    onSurfaceVariant = CatMacchiatoOnSurfaceVariant,
    outline = CatMacchiatoOutline,
    outlineVariant = CatMacchiatoOutlineVariant,
)

private val CatMochaLightColorScheme = lightColorScheme(
    primary = CatMochaPrimaryLight,
    onPrimary = CatMochaOnPrimaryLight,
    primaryContainer = CatMochaPrimaryContainerLight,
    onPrimaryContainer = CatMochaOnPrimaryContainerLight,
    secondary = CatMochaSecondaryLight,
    onSecondary = CatMochaOnSecondaryLight,
    secondaryContainer = CatMochaSecondaryContainerLight,
    onSecondaryContainer = CatMochaOnSecondaryContainerLight,
    tertiary = CatMochaTertiaryLight,
    onTertiary = CatMochaOnTertiaryLight,
    tertiaryContainer = CatMochaTertiaryContainerLight,
    onTertiaryContainer = CatMochaOnTertiaryContainerLight,
    background = CatMochaBackgroundLight,
    onBackground = CatMochaOnBackgroundLight,
    surface = CatMochaSurfaceLight,
    onSurface = CatMochaOnSurfaceLight,
    surfaceVariant = CatMochaSurfaceVariantLight,
    onSurfaceVariant = CatMochaOnSurfaceVariantLight,
    outline = CatMochaOutlineLight,
    outlineVariant = CatMochaOutlineVariantLight,
)

private val CatMochaDarkColorScheme = darkColorScheme(
    primary = CatMochaPrimary,
    onPrimary = CatMochaOnPrimary,
    primaryContainer = CatMochaPrimaryContainer,
    onPrimaryContainer = CatMochaOnPrimaryContainer,
    secondary = CatMochaSecondary,
    onSecondary = CatMochaOnSecondary,
    secondaryContainer = CatMochaSecondaryContainer,
    onSecondaryContainer = CatMochaOnSecondaryContainer,
    tertiary = CatMochaTertiary,
    onTertiary = CatMochaOnTertiary,
    tertiaryContainer = CatMochaTertiaryContainer,
    onTertiaryContainer = CatMochaOnTertiaryContainer,
    background = CatMochaBackground,
    onBackground = CatMochaOnBackground,
    surface = CatMochaSurface,
    onSurface = CatMochaOnSurface,
    surfaceVariant = CatMochaSurfaceVariant,
    onSurfaceVariant = CatMochaOnSurfaceVariant,
    outline = CatMochaOutline,
    outlineVariant = CatMochaOutlineVariant,
)

// ============================================
// 🎨 自定义方案
// ============================================
private fun customDarkColorScheme(
    primary: Long,
    secondary: Long,
    tertiary: Long,
    neutral: Long,
    neutralVariant: Long
) =
    generateCustomMaterialColorScheme(
        darkTheme = true,
        primarySeed = primary,
        secondarySeed = secondary,
        tertiarySeed = tertiary,
        neutralSeed = neutral,
        neutralVariantSeed = neutralVariant
    )

private fun customLightColorScheme(
    primary: Long,
    secondary: Long,
    tertiary: Long,
    neutral: Long,
    neutralVariant: Long
) =
    generateCustomMaterialColorScheme(
        darkTheme = false,
        primarySeed = primary,
        secondarySeed = secondary,
        tertiarySeed = tertiary,
        neutralSeed = neutral,
        neutralVariantSeed = neutralVariant
    )

private fun Color.toSeedLong(): Long = toArgb().toLong() and 0xFFFFFFFF

private fun generatedSchemeForCatppuccin(
    darkTheme: Boolean,
    primary: Color,
    secondary: Color,
    tertiary: Color,
    neutral: Color,
    neutralVariant: Color
) = generateCustomMaterialColorScheme(
    darkTheme = darkTheme,
    primarySeed = primary.toSeedLong(),
    secondarySeed = secondary.toSeedLong(),
    tertiarySeed = tertiary.toSeedLong(),
    neutralSeed = neutral.toSeedLong(),
    neutralVariantSeed = neutralVariant.toSeedLong()
)

internal val LocalPureBlackAppearance = compositionLocalOf { false }

@Composable
fun MonicaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    oledPureBlackEnabled: Boolean = false,
    colorScheme: ColorScheme = ColorScheme.DEFAULT,
    customPrimaryColor: Long = 0xFF6650a4,
    customSecondaryColor: Long = 0xFF625b71,
    customTertiaryColor: Long = 0xFF7D5260,
    customNeutralColor: Long = 0xFF605D66,
    customNeutralVariantColor: Long = 0xFF625B71,
    animateThemeChanges: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val entrySettingsManager = remember(context) { takagi.ru.monica.utils.SettingsManager(context) }
    val entrySettings by entrySettingsManager.settingsFlow.collectAsState(initial = null)
    val tuning = entrySettings?.paletteAdjustments?.get(colorScheme) ?: PaletteTuning.Default
    val target = remember(context, configuration, darkTheme, oledPureBlackEnabled, colorScheme, tuning,
        customPrimaryColor, customSecondaryColor, customTertiaryColor, customNeutralColor, customNeutralVariantColor
    ) {
        val base = basePalette(context, darkTheme, oledPureBlackEnabled, colorScheme,
            customPrimaryColor, customSecondaryColor, customTertiaryColor, customNeutralColor, customNeutralVariantColor)
        tunePalette(base, tuning)
    }
    val finalColorScheme = animatedPalette(target, animateThemeChanges)
    val lightBars = finalColorScheme.background.luminance() > 0.179f
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = lightBars
            insetsController.isAppearanceLightNavigationBars = lightBars
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
        }
    }

    CompositionLocalProvider(
        LocalPureBlackAppearance provides (darkTheme && oledPureBlackEnabled),
        takagi.ru.monica.ui.components.LocalEntryContentStyle provides (entrySettings?.passwordContentEditorEnabled == true),
        takagi.ru.monica.ui.components.LocalEntryFieldMotion provides
            (entrySettings?.passwordContentEditorEnabled == true && entrySettings?.reduceAnimations == false),
    ) {
    MaterialTheme(
        colorScheme = finalColorScheme,
        typography = Typography,
        content = content
    )
    }
}

internal fun basePalette(
    context: android.content.Context, dark: Boolean, oled: Boolean, preset: ColorScheme,
    primary: Long, secondary: Long, tertiary: Long, neutral: Long, variant: Long,
): MaterialColorScheme {
    MonetPalette.forPreset(preset)?.let { return it.colors(dark, oled) }
    val base = resolvePalette(context, dark, preset, primary, secondary, tertiary, neutral, variant)
    return if (dark && oled) base.withPureBlackSurfaces() else base
}

private fun resolvePalette(
    context: android.content.Context,
    darkTheme: Boolean,
    colorScheme: ColorScheme,
    customPrimaryColor: Long,
    customSecondaryColor: Long,
    customTertiaryColor: Long,
    customNeutralColor: Long,
    customNeutralVariantColor: Long
): MaterialColorScheme = when {
        colorScheme == ColorScheme.DEFAULT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        
        colorScheme == ColorScheme.OCEAN_BLUE -> {
            if (darkTheme) OceanBlueDarkColorScheme else OceanBlueLightColorScheme
        }
        
        colorScheme == ColorScheme.SUNSET_ORANGE -> {
            if (darkTheme) SunsetOrangeDarkColorScheme else SunsetOrangeLightColorScheme
        }
        
        colorScheme == ColorScheme.FOREST_GREEN -> {
            if (darkTheme) ForestGreenDarkColorScheme else ForestGreenLightColorScheme
        }
        
        colorScheme == ColorScheme.TECH_PURPLE -> {
            if (darkTheme) TechPurpleDarkColorScheme else TechPurpleLightColorScheme
        }
        
        colorScheme == ColorScheme.BLACK_MAMBA -> {
            if (darkTheme) BlackMambaDarkColorScheme else BlackMambaLightColorScheme
        }
        
        colorScheme == ColorScheme.GREY_STYLE -> {
            if (darkTheme) GreyStyleDarkColorScheme else GreyStyleLightColorScheme
        }

        colorScheme == ColorScheme.CATPPUCCIN_LATTE -> {
            if (darkTheme) {
                generatedSchemeForCatppuccin(
                    darkTheme = true,
                    primary = CatLattePrimaryDark,
                    secondary = CatLatteSecondaryDark,
                    tertiary = CatLatteTertiaryDark,
                    neutral = CatLatteBackgroundDark,
                    neutralVariant = CatLatteSurfaceVariantDark
                )
            } else {
                generatedSchemeForCatppuccin(
                    darkTheme = false,
                    primary = CatLattePrimary,
                    secondary = CatLatteSecondary,
                    tertiary = CatLatteTertiary,
                    neutral = CatLatteBackground,
                    neutralVariant = CatLatteSurfaceVariant
                )
            }
        }

        colorScheme == ColorScheme.CATPPUCCIN_FRAPPE -> {
            if (darkTheme) {
                generatedSchemeForCatppuccin(
                    darkTheme = true,
                    primary = CatFrappePrimary,
                    secondary = CatFrappeSecondary,
                    tertiary = CatFrappeTertiary,
                    neutral = CatFrappeBackground,
                    neutralVariant = CatFrappeSurfaceVariant
                )
            } else {
                generatedSchemeForCatppuccin(
                    darkTheme = false,
                    primary = CatFrappePrimaryLight,
                    secondary = CatFrappeSecondaryLight,
                    tertiary = CatFrappeTertiaryLight,
                    neutral = CatFrappeBackgroundLight,
                    neutralVariant = CatFrappeSurfaceVariantLight
                )
            }
        }

        colorScheme == ColorScheme.CATPPUCCIN_MACCHIATO -> {
            if (darkTheme) {
                generatedSchemeForCatppuccin(
                    darkTheme = true,
                    primary = CatMacchiatoPrimary,
                    secondary = CatMacchiatoSecondary,
                    tertiary = CatMacchiatoTertiary,
                    neutral = CatMacchiatoBackground,
                    neutralVariant = CatMacchiatoSurfaceVariant
                )
            } else {
                generatedSchemeForCatppuccin(
                    darkTheme = false,
                    primary = CatMacchiatoPrimaryLight,
                    secondary = CatMacchiatoSecondaryLight,
                    tertiary = CatMacchiatoTertiaryLight,
                    neutral = CatMacchiatoBackgroundLight,
                    neutralVariant = CatMacchiatoSurfaceVariantLight
                )
            }
        }

        colorScheme == ColorScheme.CATPPUCCIN_MOCHA -> {
            if (darkTheme) {
                generatedSchemeForCatppuccin(
                    darkTheme = true,
                    primary = CatMochaPrimary,
                    secondary = CatMochaSecondary,
                    tertiary = CatMochaTertiary,
                    neutral = CatMochaBackground,
                    neutralVariant = CatMochaSurfaceVariant
                )
            } else {
                generatedSchemeForCatppuccin(
                    darkTheme = false,
                    primary = CatMochaPrimaryLight,
                    secondary = CatMochaSecondaryLight,
                    tertiary = CatMochaTertiaryLight,
                    neutral = CatMochaBackgroundLight,
                    neutralVariant = CatMochaSurfaceVariantLight
                )
            }
        }
        
        colorScheme == ColorScheme.CUSTOM -> {
            if (darkTheme) {
                customDarkColorScheme(
                    customPrimaryColor,
                    customSecondaryColor,
                    customTertiaryColor,
                    customNeutralColor,
                    customNeutralVariantColor
                )
            } else {
                customLightColorScheme(
                    customPrimaryColor,
                    customSecondaryColor,
                    customTertiaryColor,
                    customNeutralColor,
                    customNeutralVariantColor
                )
            }
        }
        
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

// OLED uses one near-black tonal ladder. Folder and authenticator fills retain at least
// 1.3:1 against the black canvas; low-emphasis overview rows use its recessed level.
internal fun MaterialColorScheme.withPureBlackSurfaces(
    tone: (Int) -> Color = { Color(androidx.core.graphics.ColorUtils.LABToColor(it.toDouble(), 0.0, 0.0)) },
): MaterialColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = tone(8),
    surfaceContainerLow = tone(13),
    surfaceContainer = tone(14),
    surfaceContainerHigh = tone(15),
    surfaceContainerHighest = tone(16),
    surfaceBright = tone(19),
    surfaceVariant = tone(16),
    inverseSurface = Color(0xFFF2F2F2),
    outlineVariant = tone(29),
    scrim = Color.Black,
)
