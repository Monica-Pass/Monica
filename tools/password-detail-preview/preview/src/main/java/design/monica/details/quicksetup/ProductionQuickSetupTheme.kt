package design.monica.details.quicksetup

import androidx.compose.material3.ColorScheme as MaterialColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.ColorScheme
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.ui.theme.basePalette

private val defaults = AppSettings()

@Composable
internal fun ProductionQuickSetupTheme(
    scheme: ColorScheme,
    dark: Boolean,
    animateSchemeChanges: Boolean = false,
    content: @Composable () -> Unit,
) {
    MonicaTheme(
        darkTheme = dark,
        colorScheme = scheme,
        animateThemeChanges = animateSchemeChanges,
        content = content,
    )
}

@Composable
internal fun productionQuickSetupColors(scheme: ColorScheme, dark: Boolean): MaterialColorScheme {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration, scheme, dark) {
        basePalette(
            context = context,
            dark = dark,
            oled = defaults.oledPureBlackEnabled,
            preset = scheme,
            primary = defaults.customPrimaryColor,
            secondary = defaults.customSecondaryColor,
            tertiary = defaults.customTertiaryColor,
            neutral = defaults.customNeutralColor,
            variant = defaults.customNeutralVariantColor,
        )
    }
}
