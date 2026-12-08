package design.monica.details.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Static review palette approximating the supplied original screen, not a production theme change. */
@Composable
fun OriginalDetailPreviewTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val scheme = if (darkTheme) darkColorScheme(
        primary = Color(0xFFBDDCD5), onPrimary = Color(0xFF183830),
        primaryContainer = Color(0xFF354740), onPrimaryContainer = Color(0xFFD6E8E2),
        secondaryContainer = Color(0xFF505B50), onSecondaryContainer = Color(0xFFEAF0E8),
        tertiaryContainer = Color(0xFF6A4F5D), onTertiaryContainer = Color(0xFFF1DBE6),
        background = Color(0xFF101C19), surface = Color(0xFF101C19),
        surfaceContainerLow = Color(0xFF202D2A), surfaceContainer = Color(0xFF263430),
        surfaceContainerHigh = Color(0xFF303E39), surfaceContainerHighest = Color(0xFF3B4943),
        onBackground = Color(0xFFEAF2EE), onSurface = Color(0xFFEAF2EE),
        onSurfaceVariant = Color(0xFFD0DCD5), error = Color(0xFFFFB4AB),
    ) else lightColorScheme(
        primary = Color(0xFF3D675B), onPrimary = Color.White,
        primaryContainer = Color(0xFFC2EBDD), onPrimaryContainer = Color(0xFF1B3A31),
        secondaryContainer = Color(0xFFDCE5D8), onSecondaryContainer = Color(0xFF354333),
        tertiaryContainer = Color(0xFFF1D9E5), onTertiaryContainer = Color(0xFF543B47),
        background = Color(0xFFF5FAF6), surface = Color(0xFFF5FAF6),
        surfaceContainerLow = Color(0xFFEAF1EB), surfaceContainer = Color(0xFFE3ECE5),
        surfaceContainerHigh = Color(0xFFDDE6DE), surfaceContainerHighest = Color(0xFFD3DED5),
        onBackground = Color(0xFF17231D), onSurface = Color(0xFF17231D),
        onSurfaceVariant = Color(0xFF45544A),
    )
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}
