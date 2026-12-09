package takagi.ru.monica.ui.screens.support

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

/**
 * Dedicated Material 3 Expressive palette for the Support Author page:
 * "Celadon Vault & Warm Honey" — cool mineral teal structure paired with a
 * restrained warm apricot-amber accent reserved for voluntary gratitude.
 */
private val SupportLightColorScheme = lightColorScheme(
    primary = Color(0xFF0D6660),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFBDECE6),
    onPrimaryContainer = Color(0xFF00201E),
    secondary = Color(0xFF4A6360),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE8E4),
    onSecondaryContainer = Color(0xFF06201D),
    tertiary = Color(0xFF985A14),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDFB8),
    onTertiaryContainer = Color(0xFF311800),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF4F8F7),
    onBackground = Color(0xFF161D1C),
    surface = Color(0xFFF4F8F7),
    onSurface = Color(0xFF161D1C),
    surfaceVariant = Color(0xFFDAE5E2),
    onSurfaceVariant = Color(0xFF3F4947),
    outline = Color(0xFF6F7977),
    outlineVariant = Color(0xFFBEC9C6),
    inverseSurface = Color(0xFF2B3231),
    inverseOnSurface = Color(0xFFECF2F0),
    inversePrimary = Color(0xFF8AD5CD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF3F2),
    surfaceContainer = Color(0xFFE6EEEC),
    surfaceContainerHigh = Color(0xFFDFEAE7),
    surfaceContainerHighest = Color(0xFFD7E4E0),
)

private val SupportDarkColorScheme = darkColorScheme(
    primary = Color(0xFF8AD5CD),
    onPrimary = Color(0xFF003733),
    primaryContainer = Color(0xFF004F4A),
    onPrimaryContainer = Color(0xFFBDECE6),
    secondary = Color(0xFFB1CCC8),
    onSecondary = Color(0xFF1C3532),
    secondaryContainer = Color(0xFF334B48),
    onSecondaryContainer = Color(0xFFCDE8E4),
    tertiary = Color(0xFFF4BC7A),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF693C02),
    onTertiaryContainer = Color(0xFFFFDFB8),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1514),
    onBackground = Color(0xFFDDE4E2),
    surface = Color(0xFF0F1514),
    onSurface = Color(0xFFDDE4E2),
    surfaceVariant = Color(0xFF3F4947),
    onSurfaceVariant = Color(0xFFBEC9C6),
    outline = Color(0xFF889390),
    outlineVariant = Color(0xFF3F4947),
    inverseSurface = Color(0xFFDDE4E2),
    inverseOnSurface = Color(0xFF2B3231),
    inversePrimary = Color(0xFF0D6660),
    surfaceContainerLowest = Color(0xFF0A0F0E),
    surfaceContainerLow = Color(0xFF161D1C),
    surfaceContainer = Color(0xFF1B2322),
    surfaceContainerHigh = Color(0xFF242D2C),
    surfaceContainerHighest = Color(0xFF2E3836),
)

private val SupportTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.05.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.15.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.15.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.35.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.4.sp,
    ),
)

private val SupportShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
internal fun SupportAuthorTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) SupportDarkColorScheme else SupportLightColorScheme,
        typography = SupportTypography,
        shapes = SupportShapes,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class SupportMorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/**
 * Expressive MaterialShapes seal that morphs smoothly between two official polygons
 * in response to a discrete user state change (never looping).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SupportMorphingSeal(
    morphed: Boolean,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
    fromPolygon: RoundedPolygon = MaterialShapes.Cookie7Sided,
    toPolygon: RoundedPolygon = MaterialShapes.Sunny,
    size: Dp = 54.dp,
    iconSize: Dp = 26.dp,
) {
    val motionScheme = remember { MotionScheme.expressive() }
    val progress by animateFloatAsState(
        targetValue = if (morphed) 1f else 0f,
        animationSpec = if (motionEnabled) motionScheme.defaultSpatialSpec<Float>() else snap(),
        label = "supportSealMorph",
    )
    val animatedContainer by animateColorAsState(
        targetValue = containerColor,
        animationSpec = if (motionEnabled) motionScheme.defaultEffectsSpec<Color>() else snap(),
        label = "supportSealBg",
    )
    val animatedContent by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (motionEnabled) motionScheme.defaultEffectsSpec<Color>() else snap(),
        label = "supportSealFg",
    )
    val morph = remember(fromPolygon, toPolygon) { Morph(fromPolygon, toPolygon) }
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val clamped = progress.coerceIn(0f, 1f)
                rotationZ = 18f * clamped * dirSign
                shape = SupportMorphShape(morph, clamped)
                clip = true
            }
            .background(animatedContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = animatedContent,
            modifier = Modifier.size(iconSize),
        )
    }
}
