package design.monica.details.quicksetup

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import design.monica.details.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.AuthenticatorCardDisplayField
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.ColorScheme
import takagi.ru.monica.data.Language
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.QuickSetupPreset
import takagi.ru.monica.data.UnifiedProgressBarMode
import takagi.ru.monica.data.VaultV2LayoutMode
import takagi.ru.monica.data.quickSetupNavigationVisibility
import takagi.ru.monica.data.quickSetupTabOrder
import takagi.ru.monica.data.quickSetupVisibleTabs

/** Matches the exact 7 steps in production QuickSetupScreen. */
internal enum class QuickSetupStep(
    @StringRes val chipLabelRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
) {
    WELCOME(
        chipLabelRes = R.string.qs_chip_welcome,
        titleRes = R.string.qs_welcome_heading,
        subtitleRes = R.string.qs_welcome_desc,
    ),
    PRESET(
        chipLabelRes = R.string.qs_chip_preset,
        titleRes = R.string.qs_step_presets_title,
        subtitleRes = R.string.qs_step_presets_subtitle,
    ),
    BOTTOM_NAV(
        chipLabelRes = R.string.qs_chip_dock,
        titleRes = R.string.qs_step_dock_title,
        subtitleRes = R.string.qs_step_dock_subtitle,
    ),
    CUSTOMIZE(
        chipLabelRes = R.string.qs_chip_customize,
        titleRes = R.string.qs_step_customize_title,
        subtitleRes = R.string.qs_step_customize_subtitle,
    ),
    SECURITY(
        chipLabelRes = R.string.qs_chip_security,
        titleRes = R.string.qs_step_security_title,
        subtitleRes = R.string.qs_step_security_subtitle,
    ),
    DATA_IMPORT(
        chipLabelRes = R.string.qs_chip_import,
        titleRes = R.string.qs_step_import_title,
        subtitleRes = R.string.qs_step_import_subtitle,
    ),
    READY(
        chipLabelRes = R.string.qs_chip_ready,
        titleRes = R.string.qs_step_ready_title,
        subtitleRes = R.string.qs_step_ready_subtitle,
    ),
}

/** Real Monica destinations surfaced from Security, Data Import, and Ready steps. */
internal enum class QuickSetupPreviewRoute(
    @StringRes val titleRes: Int,
    @StringRes val destinationRes: Int,
    val icon: ImageVector,
) {
    MASTER_PASSWORD(
        titleRes = R.string.qs_master_password,
        destinationRes = R.string.qs_route_master_password,
        icon = Icons.Rounded.Password,
    ),
    BIOMETRIC(
        titleRes = R.string.qs_biometric,
        destinationRes = R.string.qs_route_biometric,
        icon = Icons.Rounded.Fingerprint,
    ),
    SECURITY_QUESTIONS(
        titleRes = R.string.qs_security_questions,
        destinationRes = R.string.qs_route_security_questions,
        icon = Icons.Rounded.QuestionAnswer,
    ),
    AUTOFILL(
        titleRes = R.string.qs_autofill_enable,
        destinationRes = R.string.qs_route_autofill,
        icon = Icons.Rounded.Security,
    ),
    IMPORT_APPS(
        titleRes = R.string.qs_import_from_apps,
        destinationRes = R.string.qs_route_import_apps,
        icon = Icons.Rounded.SwapHoriz,
    ),
    BITWARDEN(
        titleRes = R.string.qs_link_bitwarden,
        destinationRes = R.string.qs_route_bitwarden,
        icon = Icons.Rounded.CloudSync,
    ),
    KEEPASS(
        titleRes = R.string.qs_link_keepass,
        destinationRes = R.string.qs_route_keepass,
        icon = Icons.Rounded.Key,
    ),
    WEBDAV(
        titleRes = R.string.qs_link_webdav,
        destinationRes = R.string.qs_route_webdav,
        icon = Icons.Rounded.Link,
    ),
    IMPORT_FILES(
        titleRes = R.string.qs_manual_import,
        destinationRes = R.string.qs_route_import_files,
        icon = Icons.Rounded.UploadFile,
    ),
    MONICA_PLUS(
        titleRes = R.string.qs_plus_title,
        destinationRes = R.string.qs_route_monica_plus,
        icon = Icons.Rounded.AutoAwesome,
    ),
}

/** Exact 6 color schemes offered by production QuickSetupScreen. */
internal val WIZARD_COLOR_SCHEMES: List<ColorScheme> = listOf(
    ColorScheme.DEFAULT,
    ColorScheme.OCEAN_BLUE,
    ColorScheme.FOREST_GREEN,
    ColorScheme.SUNSET_ORANGE,
    ColorScheme.GREY_STYLE,
    ColorScheme.BLACK_MAMBA,
)

/** Matches LanguageSelectionDialog.kt Chinese variants grouping. */
internal val quickSetupChineseVariants: List<Language> = listOf(
    Language.CHINESE,
    Language.TRADITIONAL_CHINESE,
    Language.TRADITIONAL_CHINESE_TAIWAN,
    Language.CLASSICAL_CHINESE,
)

/** Matches LanguageSelectionDialog.kt top-level list ordering. */
internal val quickSetupTopLevelLanguages: List<Language> =
    listOf(Language.SYSTEM, Language.CHINESE) +
        Language.entries.filter { it != Language.SYSTEM && it !in quickSetupChineseVariants }

internal fun Language.isSupportedInStandalonePreview(): Boolean =
    this == Language.SYSTEM || this == Language.ENGLISH || this == Language.CHINESE

@Composable
internal fun languageDisplayName(language: Language): String = when (language) {
    Language.SYSTEM -> stringResource(R.string.qs_lang_system)
    Language.ENGLISH -> "English"
    Language.CHINESE -> "简体中文"
    Language.TRADITIONAL_CHINESE -> "繁體中文（香港）"
    Language.TRADITIONAL_CHINESE_TAIWAN -> "繁體中文（台灣）"
    Language.CLASSICAL_CHINESE -> "文言"
    Language.VIETNAMESE -> "Tiếng Việt"
    Language.JAPANESE -> "日本語"
    Language.RUSSIAN -> "Русский"
    Language.KOREAN -> "한국어"
    Language.GERMAN -> "Deutsch"
    Language.SPANISH -> "Español"
    Language.FRENCH -> "Français"
    Language.POLISH -> "Polski"
    Language.ITALIAN -> "Italiano"
    Language.PORTUGUESE_PORTUGAL -> "Português (Portugal)"
    Language.PORTUGUESE_BRAZIL -> "Português (Brasil)"
    Language.INDONESIAN -> "Bahasa Indonesia"
    Language.TURKISH -> "Türkçe"
    Language.ARABIC -> "العربية"
}

@StringRes
internal fun colorSchemeLabelRes(scheme: ColorScheme): Int = when (scheme) {
    ColorScheme.DEFAULT -> R.string.qs_color_scheme_default
    ColorScheme.OCEAN_BLUE -> R.string.qs_color_scheme_ocean_blue
    ColorScheme.FOREST_GREEN -> R.string.qs_color_scheme_forest_green
    ColorScheme.SUNSET_ORANGE -> R.string.qs_color_scheme_sunset_orange
    ColorScheme.GREY_STYLE -> R.string.qs_color_scheme_grey_style
    ColorScheme.BLACK_MAMBA -> R.string.qs_color_scheme_black_mamba
    else -> R.string.qs_color_scheme_default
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
    BottomNavContentTab.VAULT_V2 -> R.string.qs_tab_vault
    BottomNavContentTab.PASSWORDS -> R.string.qs_tab_passwords
    BottomNavContentTab.AUTHENTICATOR -> R.string.qs_tab_authenticator
    BottomNavContentTab.CARD_WALLET -> R.string.qs_tab_card_wallet
    BottomNavContentTab.GENERATOR -> R.string.qs_tab_generator
    BottomNavContentTab.NOTES -> R.string.qs_tab_notes
    BottomNavContentTab.SEND -> R.string.qs_tab_send
    BottomNavContentTab.PASSKEY -> R.string.qs_tab_authenticator
    BottomNavContentTab.STEAM -> R.string.qs_tab_steam
}

@StringRes
internal fun tabShortLabelRes(tab: BottomNavContentTab): Int = when (tab) {
    BottomNavContentTab.VAULT_V2 -> R.string.qs_tab_vault_short
    BottomNavContentTab.PASSWORDS -> R.string.qs_tab_passwords_short
    BottomNavContentTab.AUTHENTICATOR -> R.string.qs_tab_authenticator_short
    BottomNavContentTab.CARD_WALLET -> R.string.qs_tab_card_wallet_short
    BottomNavContentTab.GENERATOR -> R.string.qs_tab_generator_short
    BottomNavContentTab.NOTES -> R.string.qs_tab_notes_short
    BottomNavContentTab.SEND -> R.string.qs_tab_send_short
    BottomNavContentTab.PASSKEY -> R.string.qs_tab_authenticator_short
    BottomNavContentTab.STEAM -> R.string.qs_tab_steam_short
}

internal fun tabIcon(tab: BottomNavContentTab): ImageVector = when (tab) {
    BottomNavContentTab.VAULT_V2 -> Icons.Rounded.Home
    BottomNavContentTab.PASSWORDS -> Icons.Rounded.Lock
    BottomNavContentTab.AUTHENTICATOR -> Icons.Rounded.Security
    BottomNavContentTab.CARD_WALLET -> Icons.Rounded.Wallet
    BottomNavContentTab.GENERATOR -> Icons.Rounded.AutoAwesome
    BottomNavContentTab.NOTES -> Icons.Rounded.Description
    BottomNavContentTab.SEND -> Icons.AutoMirrored.Rounded.Send
    BottomNavContentTab.PASSKEY -> Icons.Rounded.Key
    BottomNavContentTab.STEAM -> QuickSetupSteamIcon
}

/**
 * Toggles USERNAME or WEBSITE while preserving any other existing fields
 * (such as APP_NAME, NOTE_PREVIEW, or UPDATED_AT) already configured in AppSettings.
 */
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

/** Updates Dock order and visibility using Monica's real navigation helpers (Passkey follows Authenticator). */
internal fun AppSettings.withQuickSetupNavigation(
    order: List<BottomNavContentTab>,
    visibleTabs: List<BottomNavContentTab>,
): AppSettings {
    if (visibleTabs.isEmpty()) return this
    return copy(
        bottomNavOrder = BottomNavContentTab.sanitizeOrder(order),
        bottomNavVisibility = quickSetupNavigationVisibility(visibleTabs),
        autoHideBottomNavWhenSingleTab = false,
    )
}

/**
 * Initial AppSettings for preview:
 * - First launch: pure production AppSettings() defaults (runs right after setting master password).
 * - Revisit: existing customized workspace (EVERYDAY layout + pre-existing APP_NAME card field)
 *   so reviewers can test Keep Current Layout and non-destructive field toggles directly.
 */
internal fun initialQuickSetupSettings(revisit: Boolean): AppSettings {
    val base = AppSettings()
    return if (!revisit) {
        base
    } else {
        QuickSetupPreset.EVERYDAY.applyTo(base).copy(
            quickSetupCompleted = true,
            passwordCardDisplayFields = listOf(
                PasswordCardDisplayField.USERNAME,
                PasswordCardDisplayField.APP_NAME,
            ),
            passwordCardHideOtherContentWhenAuthenticator = false,
        )
    }
}

/** Preserves all wizard-editable AppSettings fields across Android configuration changes. */
internal val QuickSetupSettingsSaver = listSaver<AppSettings, Any>(
    save = { s ->
        listOf(
            s.language.name,
            s.colorScheme.name,
            s.quickSetupTabOrder().joinToString(",") { it.name },
            s.quickSetupVisibleTabs().joinToString(",") { it.name },
            s.vaultOverviewEnabled,
            s.vaultV2LayoutMode.name,
            s.passwordListQuickFiltersEnabled,
            s.passwordListCategoryQuickFiltersEnabled,
            s.passwordListQuickAccessEnabled,
            s.passwordCardDisplayFields.joinToString(",") { it.name },
            s.passwordCardShowAuthenticator,
            s.passwordCardHideOtherContentWhenAuthenticator,
            s.authenticatorCardDisplayFields.joinToString(",") { it.name },
            s.validatorUnifiedProgressBar.name,
            s.validatorSmoothProgress,
            s.quickSetupCompleted,
        )
    },
    restore = { raw ->
        fun parseTabs(encoded: String): List<BottomNavContentTab> =
            encoded.split(",").filter { it.isNotBlank() }.mapNotNull { name ->
                BottomNavContentTab.entries.firstOrNull { it.name == name }
            }

        val order = BottomNavContentTab.sanitizeOrder(parseTabs(raw[2] as String))
        val visible = parseTabs(raw[3] as String).ifEmpty { listOf(BottomNavContentTab.PASSWORDS) }
        val pwFields = (raw[9] as String).split(",").filter { it.isNotBlank() }.mapNotNull { name ->
            PasswordCardDisplayField.entries.firstOrNull { it.name == name }
        }
        val authFields = (raw[12] as String).split(",").filter { it.isNotBlank() }.mapNotNull { name ->
            AuthenticatorCardDisplayField.entries.firstOrNull { it.name == name }
        }
        AppSettings(
            language = Language.entries.firstOrNull { it.name == raw[0] } ?: Language.SYSTEM,
            colorScheme = ColorScheme.entries.firstOrNull { it.name == raw[1] } ?: ColorScheme.DEFAULT,
            bottomNavOrder = order,
            bottomNavVisibility = quickSetupNavigationVisibility(visible),
            autoHideBottomNavWhenSingleTab = false,
            vaultOverviewEnabled = raw[4] as Boolean,
            vaultV2LayoutMode = VaultV2LayoutMode.fromStoredValue(raw[5] as String),
            passwordListQuickFiltersEnabled = raw[6] as Boolean,
            passwordListCategoryQuickFiltersEnabled = raw[7] as Boolean,
            passwordListQuickAccessEnabled = raw[8] as Boolean,
            passwordCardDisplayFields = pwFields,
            passwordCardShowAuthenticator = raw[10] as Boolean,
            passwordCardHideOtherContentWhenAuthenticator = raw[11] as Boolean,
            authenticatorCardDisplayFields = authFields,
            validatorUnifiedProgressBar = UnifiedProgressBarMode.entries.firstOrNull { it.name == raw[13] }
                ?: UnifiedProgressBarMode.ENABLED,
            validatorSmoothProgress = raw[14] as Boolean,
            quickSetupCompleted = raw[15] as Boolean,
        )
    },
)
