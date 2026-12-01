package takagi.ru.monica.ui.screens

import androidx.annotation.StringRes
import takagi.ru.monica.R
import takagi.ru.monica.data.ColorScheme

@get:StringRes
internal val ColorScheme.titleResource: Int
    get() = when (this) {
        ColorScheme.DEFAULT -> R.string.default_color_scheme
        ColorScheme.OCEAN_BLUE -> R.string.ocean_blue_scheme
        ColorScheme.SUNSET_ORANGE -> R.string.sunset_orange_scheme
        ColorScheme.FOREST_GREEN -> R.string.forest_green_scheme
        ColorScheme.TECH_PURPLE -> R.string.tech_purple_scheme
        ColorScheme.BLACK_MAMBA -> R.string.black_mamba_scheme
        ColorScheme.GREY_STYLE -> R.string.grey_style_scheme
        ColorScheme.WATER_LILIES -> R.string.water_lilies_scheme
        ColorScheme.IMPRESSION_SUNRISE -> R.string.impression_sunrise_scheme
        ColorScheme.JAPANESE_BRIDGE -> R.string.japanese_bridge_scheme
        ColorScheme.HAYSTACKS -> R.string.haystacks_scheme
        ColorScheme.ROUEN_CATHEDRAL -> R.string.rouen_cathedral_scheme
        ColorScheme.PARLIAMENT_FOG -> R.string.parliament_fog_scheme
        ColorScheme.CATPPUCCIN_LATTE -> R.string.catppuccin_latte_scheme
        ColorScheme.CATPPUCCIN_FRAPPE -> R.string.catppuccin_frappe_scheme
        ColorScheme.CATPPUCCIN_MACCHIATO -> R.string.catppuccin_macchiato_scheme
        ColorScheme.CATPPUCCIN_MOCHA -> R.string.catppuccin_mocha_scheme
        ColorScheme.CUSTOM -> R.string.custom_color_scheme
    }
