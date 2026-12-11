package design.monica.details.autofilldesign

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AutofillStudioLightScheme = lightColorScheme(
    primary = Color(0xFF3E4A9D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2E6FF),
    onPrimaryContainer = Color(0xFF121B5E),
    secondary = Color(0xFF565E7B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE2FA),
    onSecondaryContainer = Color(0xFF161D35),
    tertiary = Color(0xFF126A5E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC6F0E6),
    onTertiaryContainer = Color(0xFF00241F),
    background = Color(0xFFF6F6F9),
    onBackground = Color(0xFF181A24),
    surface = Color(0xFFF6F6F9),
    onSurface = Color(0xFF181A24),
    surfaceVariant = Color(0xFFE3E4ED),
    onSurfaceVariant = Color(0xFF4B5066),
    outline = Color(0xFF777C91),
    outlineVariant = Color(0xFFCBCEDB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F1F6),
    surfaceContainer = Color(0xFFE9EBF3),
    surfaceContainerHigh = Color(0xFFE2E4EE),
    surfaceContainerHighest = Color(0xFFDADCE8),
)

private val AutofillStudioDarkScheme = darkColorScheme(
    primary = Color(0xFFB8C3FF),
    onPrimary = Color(0xFF131E63),
    primaryContainer = Color(0xFF283375),
    onPrimaryContainer = Color(0xFFECEFFF),
    secondary = Color(0xFFC0C6E3),
    onSecondary = Color(0xFF29304B),
    secondaryContainer = Color(0xFF3E4562),
    onSecondaryContainer = Color(0xFFDDE2FA),
    tertiary = Color(0xFF7CD9CA),
    onTertiary = Color(0xFF003730),
    tertiaryContainer = Color(0xFF0F4F47),
    onTertiaryContainer = Color(0xFFB9F2E8),
    background = Color(0xFF0E1017),
    onBackground = Color(0xFFE8EAF4),
    surface = Color(0xFF0E1017),
    onSurface = Color(0xFFE8EAF4),
    surfaceVariant = Color(0xFF363A4D),
    onSurfaceVariant = Color(0xFFB2B8D0),
    outline = Color(0xFF8389A0),
    outlineVariant = Color(0xFF2E3244),
    surfaceContainerLowest = Color(0xFF090B10),
    surfaceContainerLow = Color(0xFF151722),
    surfaceContainer = Color(0xFF1B1E2B),
    surfaceContainerHigh = Color(0xFF232737),
    surfaceContainerHighest = Color(0xFF2D3245),
)

private val AutofillStudioTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.5.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    ),
)

private val AutofillStudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val LocalAutofillStudioMotion = staticCompositionLocalOf { MotionScheme.expressive() }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AutofillDropdownStudioTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val motion = remember { MotionScheme.expressive() }
    CompositionLocalProvider(LocalAutofillStudioMotion provides motion) {
        MaterialTheme(
            colorScheme = if (darkTheme) AutofillStudioDarkScheme else AutofillStudioLightScheme,
            typography = AutofillStudioTypography,
            shapes = AutofillStudioShapes,
            content = content,
        )
    }
}
