package takagi.ru.monica.ui.quicksetup

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.ui.graphics.vector.ImageVector
import takagi.ru.monica.R
import takagi.ru.monica.data.AuthenticatorCardDisplayField
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.ColorScheme
import takagi.ru.monica.data.Language
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.QuickSetupPreset

internal enum class QuickSetupStep(
    @StringRes val chipLabelRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
) {
    WELCOME(
        chipLabelRes = R.string.qs_step_welcome_title,
        titleRes = R.string.qs_welcome_heading,
        subtitleRes = R.string.qs_welcome_description,
    ),
    PRESET(
        chipLabelRes = R.string.qs_chip_preset,
        titleRes = R.string.qs_step_presets_title,
        subtitleRes = R.string.qs_step_presets_subtitle,
    ),
    BOTTOM_NAV(
        chipLabelRes = R.string.bottom_nav_settings,
        titleRes = R.string.qs_step_bottom_nav_title,
        subtitleRes = R.string.qs_dock_subtitle,
    ),
    CUSTOMIZE(
        chipLabelRes = R.string.qs_chip_customize,
        titleRes = R.string.qs_step_customize_title,
        subtitleRes = R.string.qs_step_customize_subtitle,
    ),
    SECURITY(
        chipLabelRes = R.string.qs_step_security_title,
        titleRes = R.string.qs_step_security_title,
        subtitleRes = R.string.qs_step_security_subtitle,
    ),
    DATA_IMPORT(
        chipLabelRes = R.string.import_button,
        titleRes = R.string.qs_step_data_import_title,
        subtitleRes = R.string.qs_step_data_import_subtitle,
    ),
    DEFAULT_DATABASE(
        chipLabelRes = R.string.all_create_default_database_fixed_section,
        titleRes = R.string.all_create_default_database_title,
        subtitleRes = R.string.all_create_default_database_summary,
    ),
    READY(
        chipLabelRes = R.string.qs_chip_ready,
        titleRes = R.string.qs_ready_title,
        subtitleRes = R.string.qs_ready_subtitle,
    ),
}

internal val WIZARD_COLOR_SCHEMES: List<ColorScheme> = listOf(
    ColorScheme.DEFAULT,
    ColorScheme.OCEAN_BLUE,
    ColorScheme.FOREST_GREEN,
    ColorScheme.SUNSET_ORANGE,
    ColorScheme.GREY_STYLE,
    ColorScheme.BLACK_MAMBA,
)

@StringRes
internal fun languageLabelRes(language: Language): Int = when (language) {
    Language.SYSTEM -> R.string.qs_lang_system
    Language.ENGLISH -> R.string.qs_lang_english
    Language.CHINESE -> R.string.qs_lang_chinese
    Language.TRADITIONAL_CHINESE -> R.string.language_chinese_traditional
    Language.TRADITIONAL_CHINESE_TAIWAN -> R.string.language_chinese_traditional_taiwan
    Language.CLASSICAL_CHINESE -> R.string.language_classical_chinese
    Language.VIETNAMESE -> R.string.qs_lang_vietnamese
    Language.JAPANESE -> R.string.qs_lang_japanese
    Language.RUSSIAN -> R.string.qs_lang_russian
    Language.KOREAN -> R.string.qs_lang_korean
    Language.GERMAN -> R.string.qs_lang_german
    Language.SPANISH -> R.string.qs_lang_spanish
    Language.FRENCH -> R.string.qs_lang_french
    Language.POLISH -> R.string.language_polish
    Language.ITALIAN -> R.string.language_italian
    Language.PORTUGUESE_PORTUGAL -> R.string.language_portuguese_portugal
    Language.PORTUGUESE_BRAZIL -> R.string.language_portuguese_brazil
    Language.INDONESIAN -> R.string.language_indonesian
    Language.TURKISH -> R.string.language_turkish
    Language.ARABIC -> R.string.language_arabic
}

@StringRes
internal fun colorSchemeLabelRes(scheme: ColorScheme): Int = when (scheme) {
    ColorScheme.DEFAULT -> R.string.color_scheme_default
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
    ColorScheme.CUSTOM -> R.string.color_scheme_custom
}

@StringRes
internal fun QuickSetupPreset.titleRes(): Int = when (this) {
    QuickSetupPreset.BITWARDEN_PREVIEW -> R.string.qs_preset_bitwarden_preview
    QuickSetupPreset.BITWARDEN_LIST -> R.string.qs_preset_bitwarden_list
    QuickSetupPreset.AUTHENTICATOR -> R.string.qs_preset_authenticator
    QuickSetupPreset.PAGED -> R.string.qs_preset_paged
    QuickSetupPreset.EVERYDAY -> R.string.qs_preset_everyday
    QuickSetupPreset.MINIMAL -> R.string.qs_preset_minimal
}

@StringRes
internal fun QuickSetupPreset.descriptionRes(): Int = when (this) {
    QuickSetupPreset.BITWARDEN_PREVIEW -> R.string.qs_preset_bitwarden_preview_desc
    QuickSetupPreset.BITWARDEN_LIST -> R.string.qs_preset_bitwarden_list_desc
    QuickSetupPreset.AUTHENTICATOR -> R.string.qs_preset_authenticator_desc
    QuickSetupPreset.PAGED -> R.string.qs_preset_paged_desc
    QuickSetupPreset.EVERYDAY -> R.string.qs_preset_everyday_desc
    QuickSetupPreset.MINIMAL -> R.string.qs_preset_minimal_desc
}

internal fun QuickSetupPreset.icon(): ImageVector = when (this) {
    QuickSetupPreset.BITWARDEN_PREVIEW -> Icons.Rounded.Home
    QuickSetupPreset.BITWARDEN_LIST -> Icons.Rounded.ViewList
    QuickSetupPreset.AUTHENTICATOR -> Icons.Rounded.Security
    QuickSetupPreset.PAGED -> Icons.Rounded.DashboardCustomize
    QuickSetupPreset.EVERYDAY -> Icons.Rounded.AutoAwesome
    QuickSetupPreset.MINIMAL -> Icons.Rounded.Lock
}

@StringRes
internal fun tabLabelRes(tab: BottomNavContentTab): Int = when (tab) {
    BottomNavContentTab.VAULT_V2 -> R.string.nav_v2_vault
    BottomNavContentTab.PASSWORDS -> R.string.nav_passwords
    BottomNavContentTab.AUTHENTICATOR -> R.string.nav_authenticator
    BottomNavContentTab.CARD_WALLET -> R.string.nav_card_wallet
    BottomNavContentTab.GENERATOR -> R.string.nav_generator
    BottomNavContentTab.NOTES -> R.string.nav_notes
    BottomNavContentTab.SEND -> R.string.nav_v2_send
    BottomNavContentTab.PASSKEY -> R.string.nav_passkey
    BottomNavContentTab.STEAM -> R.string.nav_steam
}

@StringRes
internal fun tabShortLabelRes(tab: BottomNavContentTab): Int = when (tab) {
    BottomNavContentTab.VAULT_V2 -> R.string.nav_v2_vault_short
    BottomNavContentTab.PASSWORDS -> R.string.nav_passwords_short
    BottomNavContentTab.AUTHENTICATOR -> R.string.nav_authenticator_short
    BottomNavContentTab.CARD_WALLET -> R.string.nav_card_wallet_short
    BottomNavContentTab.GENERATOR -> R.string.nav_generator_short
    BottomNavContentTab.NOTES -> R.string.nav_notes_short
    BottomNavContentTab.SEND -> R.string.nav_v2_send_short
    BottomNavContentTab.PASSKEY -> R.string.nav_passkey_short
    BottomNavContentTab.STEAM -> R.string.nav_steam_short
}

internal fun togglePasswordCardFieldPreservingOthers(
    fields: List<PasswordCardDisplayField>,
    field: PasswordCardDisplayField,
    enabled: Boolean,
): List<PasswordCardDisplayField> {
    if (!enabled) return fields.filterNot { it == field }
    if (field in fields) return fields
    val insertIndex = when (field) {
        PasswordCardDisplayField.USERNAME -> 0
        PasswordCardDisplayField.WEBSITE -> {
            val usernameIdx = fields.indexOf(PasswordCardDisplayField.USERNAME)
            if (usernameIdx >= 0) usernameIdx + 1 else 0
        }
        else -> fields.size
    }
    return fields.toMutableList().apply {
        add(insertIndex.coerceIn(0, size), field)
    }
}

/** Toggles ISSUER or ACCOUNT_NAME while preserving field ordering and any existing choices. */
internal fun toggleAuthenticatorFieldPreservingOthers(
    fields: List<AuthenticatorCardDisplayField>,
    field: AuthenticatorCardDisplayField,
    enabled: Boolean,
): List<AuthenticatorCardDisplayField> {
    if (!enabled) return fields.filterNot { it == field }
    if (field in fields) return fields
    val insertIndex = when (field) {
        AuthenticatorCardDisplayField.ISSUER -> 0
        AuthenticatorCardDisplayField.ACCOUNT_NAME -> {
            val issuerIdx = fields.indexOf(AuthenticatorCardDisplayField.ISSUER)
            if (issuerIdx >= 0) issuerIdx + 1 else 0
        }
    }
    return fields.toMutableList().apply {
        add(insertIndex.coerceIn(0, size), field)
    }
}
