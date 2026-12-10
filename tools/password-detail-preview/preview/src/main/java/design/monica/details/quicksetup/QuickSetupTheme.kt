package design.monica.details.quicksetup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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

@Immutable
internal data class PaletteSwatchColors(
    val primary: Color,
    val container: Color,
    val tertiary: Color,
)

internal fun paletteSwatch(palette: QuickSetupPalette, darkTheme: Boolean): PaletteSwatchColors {
    val scheme = quickSetupColorScheme(palette, darkTheme)
    return PaletteSwatchColors(
        primary = scheme.primary,
        container = scheme.primaryContainer,
        tertiary = scheme.tertiary,
    )
}

internal fun quickSetupColorScheme(
    palette: QuickSetupPalette,
    darkTheme: Boolean,
): ColorScheme = when (palette) {
    QuickSetupPalette.MONICA_INDIGO -> if (darkTheme) IndigoDark else IndigoLight
    QuickSetupPalette.CELADON_SAGE -> if (darkTheme) SageDark else SageLight
    QuickSetupPalette.WARM_TERRACOTTA -> if (darkTheme) TerracottaDark else TerracottaLight
    QuickSetupPalette.COBALT_SLATE -> if (darkTheme) CobaltDark else CobaltLight
    QuickSetupPalette.PLUM_DUSK -> if (darkTheme) PlumDark else PlumLight
}

// 1. Botanical Indigo & Warm Parchment (signature Quick Setup default)
private val IndigoLight = lightColorScheme(
    primary = Color(0xFF3E4A9D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E4FF),
    onPrimaryContainer = Color(0xFF101958),
    secondary = Color(0xFF565E7B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE2FA),
    onSecondaryContainer = Color(0xFF161D35),
    tertiary = Color(0xFF1C7A6E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC2F1E7),
    onTertiaryContainer = Color(0xFF002620),
    error = Color(0xFFBA2B2B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF8F7F4),
    onBackground = Color(0xFF191B24),
    surface = Color(0xFFF8F7F4),
    onSurface = Color(0xFF191B24),
    surfaceVariant = Color(0xFFE3E4ED),
    onSurfaceVariant = Color(0xFF474B5E),
    outline = Color(0xFF75798E),
    outlineVariant = Color(0xFFC7CAD8),
    inverseSurface = Color(0xFF2D303D),
    inverseOnSurface = Color(0xFFF1F1F7),
    inversePrimary = Color(0xFFB7C2FF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F1EE),
    surfaceContainer = Color(0xFFECEBF0),
    surfaceContainerHigh = Color(0xFFE5E5EC),
    surfaceContainerHighest = Color(0xFFDDDDE7),
)

private val IndigoDark = darkColorScheme(
    primary = Color(0xFFB8C3FF),
    onPrimary = Color(0xFF14216B),
    primaryContainer = Color(0xFF2B3680),
    onPrimaryContainer = Color(0xFFE0E4FF),
    secondary = Color(0xFFC0C6E3),
    onSecondary = Color(0xFF29304B),
    secondaryContainer = Color(0xFF3F4663),
    onSecondaryContainer = Color(0xFFDDE2FA),
    tertiary = Color(0xFF7CD9CA),
    onTertiary = Color(0xFF003730),
    tertiaryContainer = Color(0xFF065047),
    onTertiaryContainer = Color(0xFFC2F1E7),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF11131B),
    onBackground = Color(0xFFE4E5F0),
    surface = Color(0xFF11131B),
    onSurface = Color(0xFFE4E5F0),
    surfaceVariant = Color(0xFF3B3F52),
    onSurfaceVariant = Color(0xFFB5BACF),
    outline = Color(0xFF84899E),
    outlineVariant = Color(0xFF35394B),
    inverseSurface = Color(0xFFE4E5F0),
    inverseOnSurface = Color(0xFF232633),
    inversePrimary = Color(0xFF3E4A9D),
    surfaceContainerLowest = Color(0xFF0B0D14),
    surfaceContainerLow = Color(0xFF171A24),
    surfaceContainer = Color(0xFF1D202C),
    surfaceContainerHigh = Color(0xFF252938),
    surfaceContainerHighest = Color(0xFF2F3446),
)

// 2. Celadon Sage
private val SageLight = lightColorScheme(
    primary = Color(0xFF196B5E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC0EFE4),
    onPrimaryContainer = Color(0xFF00211C),
    secondary = Color(0xFF4B635E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFE8E2),
    onSecondaryContainer = Color(0xFF09201C),
    tertiary = Color(0xFF8C5B19),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDFBA),
    onTertiaryContainer = Color(0xFF2D1700),
    background = Color(0xFFF5F8F6),
    onBackground = Color(0xFF161D1B),
    surface = Color(0xFFF5F8F6),
    onSurface = Color(0xFF161D1B),
    surfaceVariant = Color(0xFFDBE5E1),
    onSurfaceVariant = Color(0xFF404A47),
    outline = Color(0xFF707B77),
    outlineVariant = Color(0xFFBFCCC7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF4F1),
    surfaceContainer = Color(0xFFE7EFEA),
    surfaceContainerHigh = Color(0xFFE0EAE5),
    surfaceContainerHighest = Color(0xFFD7E3DD),
)

private val SageDark = darkColorScheme(
    primary = Color(0xFF8BD6C7),
    onPrimary = Color(0xFF00372F),
    primaryContainer = Color(0xFF025045),
    onPrimaryContainer = Color(0xFFC0EFE4),
    secondary = Color(0xFFB3CCC6),
    onSecondary = Color(0xFF1E3530),
    secondaryContainer = Color(0xFF354B46),
    onSecondaryContainer = Color(0xFFCFE8E2),
    tertiary = Color(0xFFF3BF80),
    onTertiary = Color(0xFF472900),
    tertiaryContainer = Color(0xFF663F05),
    onTertiaryContainer = Color(0xFFFFDFBA),
    background = Color(0xFF0E1513),
    onBackground = Color(0xFFDEE6E3),
    surface = Color(0xFF0E1513),
    onSurface = Color(0xFFDEE6E3),
    surfaceVariant = Color(0xFF3A4643),
    onSurfaceVariant = Color(0xFFB5C4BF),
    outline = Color(0xFF808F8A),
    outlineVariant = Color(0xFF323E3B),
    surfaceContainerLowest = Color(0xFF090F0D),
    surfaceContainerLow = Color(0xFF151D1B),
    surfaceContainer = Color(0xFF1B2421),
    surfaceContainerHigh = Color(0xFF232D2A),
    surfaceContainerHighest = Color(0xFF2C3834),
)

// 3. Warm Terracotta
private val TerracottaLight = lightColorScheme(
    primary = Color(0xFF9C4228),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF3A0D02),
    secondary = Color(0xFF76574E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBD0),
    onSecondaryContainer = Color(0xFF2C160F),
    tertiary = Color(0xFF376953),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBCEFD5),
    onTertiaryContainer = Color(0xFF052116),
    background = Color(0xFFFAF6F3),
    onBackground = Color(0xFF221A17),
    surface = Color(0xFFFAF6F3),
    onSurface = Color(0xFF221A17),
    surfaceVariant = Color(0xFFEDE0DB),
    onSurfaceVariant = Color(0xFF53443F),
    outline = Color(0xFF85736E),
    outlineVariant = Color(0xFFD6C3BC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5EFEA),
    surfaceContainer = Color(0xFFEFE7E2),
    surfaceContainerHigh = Color(0xFFE9E0DA),
    surfaceContainerHighest = Color(0xFFE2D7D0),
)

private val TerracottaDark = darkColorScheme(
    primary = Color(0xFFFFB59D),
    onPrimary = Color(0xFF5D1805),
    primaryContainer = Color(0xFF7E2B15),
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = Color(0xFFE6BEB2),
    onSecondary = Color(0xFF432A22),
    secondaryContainer = Color(0xFF5C4037),
    onSecondaryContainer = Color(0xFFFFDBD0),
    tertiary = Color(0xFF9DD3B9),
    onTertiary = Color(0xFF0B3827),
    tertiaryContainer = Color(0xFF20503D),
    onTertiaryContainer = Color(0xFFBCEFD5),
    background = Color(0xFF181210),
    onBackground = Color(0xFFEEE0DB),
    surface = Color(0xFF181210),
    onSurface = Color(0xFFEEE0DB),
    surfaceVariant = Color(0xFF4C3E39),
    onSurfaceVariant = Color(0xFFD1BEB8),
    outline = Color(0xFF9A8882),
    outlineVariant = Color(0xFF423530),
    surfaceContainerLowest = Color(0xFF120D0B),
    surfaceContainerLow = Color(0xFF211A17),
    surfaceContainer = Color(0xFF271F1C),
    surfaceContainerHigh = Color(0xFF322926),
    surfaceContainerHighest = Color(0xFF3D332F),
)

// 4. Mineral Cobalt
private val CobaltLight = lightColorScheme(
    primary = Color(0xFF1F589F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF031C42),
    secondary = Color(0xFF505F78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5E3FA),
    onSecondaryContainer = Color(0xFF101D33),
    tertiary = Color(0xFF197882),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC3F0F5),
    onTertiaryContainer = Color(0xFF002428),
    background = Color(0xFFF4F7FB),
    onBackground = Color(0xFF141923),
    surface = Color(0xFFF4F7FB),
    onSurface = Color(0xFF141923),
    surfaceVariant = Color(0xFFDCE3EE),
    onSurfaceVariant = Color(0xFF454E5E),
    outline = Color(0xFF737D8F),
    outlineVariant = Color(0xFFC4CDDC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF1F7),
    surfaceContainer = Color(0xFFE6ECF4),
    surfaceContainerHigh = Color(0xFFDFE6F0),
    surfaceContainerHighest = Color(0xFFD7E0EC),
)

private val CobaltDark = darkColorScheme(
    primary = Color(0xFFA7C8FF),
    onPrimary = Color(0xFF003065),
    primaryContainer = Color(0xFF0A4383),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFFB7C7E2),
    onSecondary = Color(0xFF223148),
    secondaryContainer = Color(0xFF384760),
    onSecondaryContainer = Color(0xFFD5E3FA),
    tertiary = Color(0xFF76D6E0),
    onTertiary = Color(0xFF00363C),
    tertiaryContainer = Color(0xFF064F57),
    onTertiaryContainer = Color(0xFFC3F0F5),
    background = Color(0xFF0E131B),
    onBackground = Color(0xFFE0E6F2),
    surface = Color(0xFF0E131B),
    onSurface = Color(0xFFE0E6F2),
    surfaceVariant = Color(0xFF3A4352),
    onSurfaceVariant = Color(0xFFB2BCCF),
    outline = Color(0xFF7F8A9E),
    outlineVariant = Color(0xFF313A4A),
    surfaceContainerLowest = Color(0xFF090D14),
    surfaceContainerLow = Color(0xFF141A24),
    surfaceContainer = Color(0xFF1A212E),
    surfaceContainerHigh = Color(0xFF222A3A),
    surfaceContainerHighest = Color(0xFF2B3548),
)

// 5. Amethyst Dusk
private val PlumLight = lightColorScheme(
    primary = Color(0xFF6E4396),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEFDBFF),
    onPrimaryContainer = Color(0xFF27034A),
    secondary = Color(0xFF655972),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEBDDF8),
    onSecondaryContainer = Color(0xFF20162B),
    tertiary = Color(0xFF8B4A62),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8E5),
    onTertiaryContainer = Color(0xFF39081E),
    background = Color(0xFFF9F6FA),
    onBackground = Color(0xFF1D1A21),
    surface = Color(0xFFF9F6FA),
    onSurface = Color(0xFF1D1A21),
    surfaceVariant = Color(0xFFE7E0EC),
    onSurfaceVariant = Color(0xFF4B4454),
    outline = Color(0xFF7C7485),
    outlineVariant = Color(0xFFCCC3D5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3EEF6),
    surfaceContainer = Color(0xFFEDE7F1),
    surfaceContainerHigh = Color(0xFFE7E0EC),
    surfaceContainerHighest = Color(0xFFE0D7E7),
)

private val PlumDark = darkColorScheme(
    primary = Color(0xFFD8B8FF),
    onPrimary = Color(0xFF3D1365),
    primaryContainer = Color(0xFF562C7D),
    onPrimaryContainer = Color(0xFFEFDBFF),
    secondary = Color(0xFFCFC1DC),
    onSecondary = Color(0xFF362C42),
    secondaryContainer = Color(0xFF4D4259),
    onSecondaryContainer = Color(0xFFEBDDF8),
    tertiary = Color(0xFFFFB0C9),
    onTertiary = Color(0xFF541C34),
    tertiaryContainer = Color(0xFF70334B),
    onTertiaryContainer = Color(0xFFFFD8E5),
    background = Color(0xFF141118),
    onBackground = Color(0xFFE8E1EE),
    surface = Color(0xFF141118),
    onSurface = Color(0xFFE8E1EE),
    surfaceVariant = Color(0xFF443D4D),
    onSurfaceVariant = Color(0xFFC4BACF),
    outline = Color(0xFF8E8599),
    outlineVariant = Color(0xFF3B3544),
    surfaceContainerLowest = Color(0xFF0E0C12),
    surfaceContainerLow = Color(0xFF1B1721),
    surfaceContainer = Color(0xFF211C28),
    surfaceContainerHigh = Color(0xFF2B2533),
    surfaceContainerHighest = Color(0xFF352F3E),
)

internal val LocalQuickSetupScale = staticCompositionLocalOf { QuickSetupScale.STANDARD }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val LocalQuickSetupMotion = staticCompositionLocalOf { MotionScheme.expressive() }

private fun quickSetupTypography(scale: Float): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = (32f * scale).sp,
        lineHeight = (38f * scale).sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = (28f * scale).sp,
        lineHeight = (34f * scale).sp,
        letterSpacing = (-0.35).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = (21f * scale).sp,
        lineHeight = (27f * scale).sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = (19f * scale).sp,
        lineHeight = (25f * scale).sp,
        letterSpacing = (-0.1).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = (15.5f * scale).sp,
        lineHeight = (21.5f * scale).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = (13.5f * scale).sp,
        lineHeight = (19f * scale).sp,
        letterSpacing = 0.05.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = (15f * scale).sp,
        lineHeight = (22f * scale).sp,
        letterSpacing = 0.1.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = (13.5f * scale).sp,
        lineHeight = (19.5f * scale).sp,
        letterSpacing = 0.15.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = (12f * scale).sp,
        lineHeight = (17f * scale).sp,
        letterSpacing = 0.2.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = (13.5f * scale).sp,
        lineHeight = (18f * scale).sp,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = (12f * scale).sp,
        lineHeight = (16f * scale).sp,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = (11f * scale).sp,
        lineHeight = (15f * scale).sp,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum",
    ),
)

private val QuickSetupShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickSetupTheme(
    darkTheme: Boolean,
    palette: QuickSetupPalette,
    scale: QuickSetupScale,
    content: @Composable () -> Unit,
) {
    val scheme = quickSetupColorScheme(palette, darkTheme)
    val typography = remember(scale) { quickSetupTypography(scale.typeScale) }
    val motion = remember { MotionScheme.expressive() }
    CompositionLocalProvider(
        LocalQuickSetupScale provides scale,
        LocalQuickSetupMotion provides motion,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = QuickSetupShapes,
            content = content,
        )
    }
}

internal fun groupedItemShape(index: Int, count: Int): Shape {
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun stepPolygon(step: QuickSetupStep): RoundedPolygon = when (step) {
    QuickSetupStep.WELCOME -> MaterialShapes.Clover4Leaf
    QuickSetupStep.PRESETS -> MaterialShapes.Cookie7Sided
    QuickSetupStep.BOTTOM_NAV -> MaterialShapes.Cookie9Sided
    QuickSetupStep.INTERFACE -> MaterialShapes.SoftBurst
    QuickSetupStep.PROTECTION -> MaterialShapes.Gem
    QuickSetupStep.MIGRATION -> MaterialShapes.Cookie6Sided
    QuickSetupStep.REVIEW -> MaterialShapes.Sunny
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class StepMorphShape(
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
 * Expressive MaterialShapes polygon emblem that morphs smoothly between step silhouettes
 * when [motionEnabled] is true, and snaps directly when reduced motion is requested.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MorphingStepEmblem(
    step: QuickSetupStep,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val targetPolygon = remember(step) { stepPolygon(step) }
    var previousPolygon by remember { mutableStateOf(targetPolygon) }
    var activePolygon by remember { mutableStateOf(targetPolygon) }
    val morphProgress = remember { Animatable(1f) }
    val motion = LocalQuickSetupMotion.current
    val spatialSpec = motion.defaultSpatialSpec<Float>()

    LaunchedEffect(targetPolygon, motionEnabled) {
        if (targetPolygon != activePolygon) {
            previousPolygon = activePolygon
            activePolygon = targetPolygon
            if (motionEnabled) {
                morphProgress.snapTo(0f)
                morphProgress.animateTo(1f, animationSpec = spatialSpec)
            } else {
                morphProgress.snapTo(1f)
            }
        }
    }

    val morph = remember(previousPolygon, activePolygon) { Morph(previousPolygon, activePolygon) }
    val bg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "stepEmblemBg",
    )
    val fg by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "stepEmblemFg",
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                shape = StepMorphShape(morph, morphProgress.value)
                clip = true
            }
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = step.icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(iconSize),
        )
    }
}
