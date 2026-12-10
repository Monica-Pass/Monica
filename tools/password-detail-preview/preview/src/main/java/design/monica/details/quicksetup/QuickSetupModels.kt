package design.monica.details.quicksetup

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.graphics.vector.ImageVector
import design.monica.details.R

internal enum class QuickSetupStep(
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val icon: ImageVector,
) {
    WELCOME(
        titleRes = R.string.qs_design_step_welcome_title,
        subtitleRes = R.string.qs_design_step_welcome_subtitle,
        icon = Icons.Rounded.VpnKey,
    ),
    PRESETS(
        titleRes = R.string.qs_design_step_presets_title,
        subtitleRes = R.string.qs_design_step_presets_subtitle,
        icon = Icons.Rounded.Dashboard,
    ),
    BOTTOM_NAV(
        titleRes = R.string.qs_design_step_dock_title,
        subtitleRes = R.string.qs_design_step_dock_subtitle,
        icon = Icons.Rounded.Widgets,
    ),
    INTERFACE(
        titleRes = R.string.qs_design_step_interface_title,
        subtitleRes = R.string.qs_design_step_interface_subtitle,
        icon = Icons.Rounded.Palette,
    ),
    PROTECTION(
        titleRes = R.string.qs_design_step_protection_title,
        subtitleRes = R.string.qs_design_step_protection_subtitle,
        icon = Icons.Rounded.Shield,
    ),
    MIGRATION(
        titleRes = R.string.qs_design_step_migration_title,
        subtitleRes = R.string.qs_design_step_migration_subtitle,
        icon = Icons.Rounded.CloudSync,
    ),
    REVIEW(
        titleRes = R.string.qs_design_step_review_title,
        subtitleRes = R.string.qs_design_step_review_subtitle,
        icon = Icons.Rounded.VerifiedUser,
    ),
}

internal enum class QuickSetupLanguage(
    val nativeLabel: String,
    val isLivePreviewSupported: Boolean,
) {
    SYSTEM(nativeLabel = "", isLivePreviewSupported = true),
    ENGLISH(nativeLabel = "English", isLivePreviewSupported = true),
    CHINESE_SIMPLIFIED(nativeLabel = "简体中文", isLivePreviewSupported = true),
    JAPANESE(nativeLabel = "日本語", isLivePreviewSupported = false),
    GERMAN(nativeLabel = "Deutsch", isLivePreviewSupported = false),
    FRENCH(nativeLabel = "Français", isLivePreviewSupported = false),
    SPANISH(nativeLabel = "Español", isLivePreviewSupported = false),
    PORTUGUESE_BR(nativeLabel = "Português (Brasil)", isLivePreviewSupported = false),
}

internal enum class QuickSetupTab(
    @StringRes val labelRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val descRes: Int,
    val icon: ImageVector,
) {
    VAULT(
        labelRes = R.string.qs_design_tab_vault,
        shortLabelRes = R.string.qs_design_tab_vault_short,
        descRes = R.string.qs_design_tab_vault_desc,
        icon = Icons.Rounded.Home,
    ),
    PASSWORDS(
        labelRes = R.string.qs_design_tab_passwords,
        shortLabelRes = R.string.qs_design_tab_passwords_short,
        descRes = R.string.qs_design_tab_passwords_desc,
        icon = Icons.Rounded.Password,
    ),
    AUTHENTICATOR(
        labelRes = R.string.qs_design_tab_authenticator,
        shortLabelRes = R.string.qs_design_tab_authenticator_short,
        descRes = R.string.qs_design_tab_authenticator_desc,
        icon = Icons.Rounded.Security,
    ),
    CARD_WALLET(
        labelRes = R.string.qs_design_tab_cards,
        shortLabelRes = R.string.qs_design_tab_cards_short,
        descRes = R.string.qs_design_tab_cards_desc,
        icon = Icons.Rounded.CreditCard,
    ),
    NOTES(
        labelRes = R.string.qs_design_tab_notes,
        shortLabelRes = R.string.qs_design_tab_notes_short,
        descRes = R.string.qs_design_tab_notes_desc,
        icon = Icons.Rounded.Description,
    ),
    STEAM(
        labelRes = R.string.qs_design_tab_steam,
        shortLabelRes = R.string.qs_design_tab_steam_short,
        descRes = R.string.qs_design_tab_steam_desc,
        icon = Icons.Rounded.SportsEsports,
    ),
    GENERATOR(
        labelRes = R.string.qs_design_tab_generator,
        shortLabelRes = R.string.qs_design_tab_generator_short,
        descRes = R.string.qs_design_tab_generator_desc,
        icon = Icons.Rounded.Key,
    ),
    SEND(
        labelRes = R.string.qs_design_tab_send,
        shortLabelRes = R.string.qs_design_tab_send_short,
        descRes = R.string.qs_design_tab_send_desc,
        icon = Icons.AutoMirrored.Rounded.Send,
    ),
}

internal enum class QuickSetupPreset(
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    @StringRes val tagRes: Int,
    val visibleTabs: List<QuickSetupTab>,
    val vaultOverviewEnabled: Boolean? = null,
) {
    BITWARDEN_OVERVIEW(
        titleRes = R.string.qs_design_preset_bw_overview_title,
        descRes = R.string.qs_design_preset_bw_overview_desc,
        tagRes = R.string.qs_design_preset_bw_overview_tag,
        visibleTabs = listOf(QuickSetupTab.VAULT, QuickSetupTab.SEND, QuickSetupTab.GENERATOR),
        vaultOverviewEnabled = true,
    ),
    BITWARDEN_LIST(
        titleRes = R.string.qs_design_preset_bw_list_title,
        descRes = R.string.qs_design_preset_bw_list_desc,
        tagRes = R.string.qs_design_preset_bw_list_tag,
        visibleTabs = listOf(QuickSetupTab.VAULT, QuickSetupTab.SEND, QuickSetupTab.GENERATOR),
        vaultOverviewEnabled = false,
    ),
    AUTHENTICATOR_FIRST(
        titleRes = R.string.qs_design_preset_auth_title,
        descRes = R.string.qs_design_preset_auth_desc,
        tagRes = R.string.qs_design_preset_auth_tag,
        visibleTabs = listOf(QuickSetupTab.AUTHENTICATOR, QuickSetupTab.STEAM),
    ),
    PAGED_WORKSPACE(
        titleRes = R.string.qs_design_preset_paged_title,
        descRes = R.string.qs_design_preset_paged_desc,
        tagRes = R.string.qs_design_preset_paged_tag,
        visibleTabs = listOf(
            QuickSetupTab.PASSWORDS,
            QuickSetupTab.AUTHENTICATOR,
            QuickSetupTab.CARD_WALLET,
            QuickSetupTab.NOTES,
        ),
    ),
    EVERYDAY_BALANCE(
        titleRes = R.string.qs_design_preset_everyday_title,
        descRes = R.string.qs_design_preset_everyday_desc,
        tagRes = R.string.qs_design_preset_everyday_tag,
        visibleTabs = listOf(QuickSetupTab.PASSWORDS, QuickSetupTab.AUTHENTICATOR, QuickSetupTab.GENERATOR),
    ),
    MINIMAL_FOCUS(
        titleRes = R.string.qs_design_preset_minimal_title,
        descRes = R.string.qs_design_preset_minimal_desc,
        tagRes = R.string.qs_design_preset_minimal_tag,
        visibleTabs = listOf(QuickSetupTab.PASSWORDS, QuickSetupTab.GENERATOR),
    );

    fun matches(state: QuickSetupPreviewState): Boolean =
        state.visibleTabsInOrder == visibleTabs &&
            (vaultOverviewEnabled == null || state.vaultOverviewEnabled == vaultOverviewEnabled)
}

internal enum class QuickSetupThemeMode(@StringRes val labelRes: Int) {
    SYSTEM(R.string.qs_design_ui_mode_system),
    LIGHT(R.string.qs_design_ui_mode_light),
    DARK(R.string.qs_design_ui_mode_dark),
}

internal enum class QuickSetupPalette(@StringRes val labelRes: Int) {
    MONICA_INDIGO(R.string.qs_design_palette_indigo),
    CELADON_SAGE(R.string.qs_design_palette_sage),
    WARM_TERRACOTTA(R.string.qs_design_palette_terracotta),
    COBALT_SLATE(R.string.qs_design_palette_cobalt),
    PLUM_DUSK(R.string.qs_design_palette_plum),
}

internal enum class QuickSetupScale(
    @StringRes val labelRes: Int,
    val typeScale: Float,
    val paddingScale: Float,
) {
    COMPACT(R.string.qs_design_scale_compact, typeScale = 0.94f, paddingScale = 0.88f),
    STANDARD(R.string.qs_design_scale_standard, typeScale = 1.0f, paddingScale = 1.0f),
    COMFORTABLE(R.string.qs_design_scale_comfortable, typeScale = 1.07f, paddingScale = 1.12f),
}

internal enum class PasswordCardField(@StringRes val labelRes: Int) {
    USERNAME(R.string.qs_design_field_username),
    WEBSITE(R.string.qs_design_field_website),
    NOTES(R.string.qs_design_field_notes),
    CATEGORY(R.string.qs_design_field_category),
}

internal enum class AuthenticatorCardField(@StringRes val labelRes: Int) {
    ISSUER(R.string.qs_design_auth_field_issuer),
    ACCOUNT(R.string.qs_design_auth_field_account),
    NEXT_CODE(R.string.qs_design_auth_field_next),
}

internal enum class QuickSetupRouteKind {
    PROTECTION,
    MIGRATION,
    INFO,
}

internal enum class QuickSetupRouteId(
    @StringRes val titleRes: Int,
    @StringRes val destinationRes: Int,
    val icon: ImageVector,
    val kind: QuickSetupRouteKind,
) {
    MASTER_PASSWORD(
        titleRes = R.string.qs_design_protect_master_title,
        destinationRes = R.string.qs_design_sheet_dest_master,
        icon = Icons.Rounded.Lock,
        kind = QuickSetupRouteKind.PROTECTION,
    ),
    SECURITY_QUESTIONS(
        titleRes = R.string.qs_design_protect_questions_title,
        destinationRes = R.string.qs_design_sheet_dest_questions,
        icon = Icons.Rounded.QuestionAnswer,
        kind = QuickSetupRouteKind.PROTECTION,
    ),
    ANDROID_AUTOFILL(
        titleRes = R.string.qs_design_protect_autofill_title,
        destinationRes = R.string.qs_design_sheet_dest_autofill,
        icon = Icons.Rounded.AutoFixHigh,
        kind = QuickSetupRouteKind.PROTECTION,
    ),
    BITWARDEN(
        titleRes = R.string.qs_design_migrate_bitwarden_title,
        destinationRes = R.string.qs_design_sheet_dest_bitwarden,
        icon = Icons.Rounded.Shield,
        kind = QuickSetupRouteKind.MIGRATION,
    ),
    KEEPASS(
        titleRes = R.string.qs_design_migrate_keepass_title,
        destinationRes = R.string.qs_design_sheet_dest_keepass,
        icon = Icons.Rounded.Key,
        kind = QuickSetupRouteKind.MIGRATION,
    ),
    WEBDAV(
        titleRes = R.string.qs_design_migrate_webdav_title,
        destinationRes = R.string.qs_design_sheet_dest_webdav,
        icon = Icons.Rounded.Link,
        kind = QuickSetupRouteKind.MIGRATION,
    ),
    IMPORT_APPS(
        titleRes = R.string.qs_design_migrate_apps_title,
        destinationRes = R.string.qs_design_sheet_dest_import_apps,
        icon = Icons.Rounded.SwapHoriz,
        kind = QuickSetupRouteKind.MIGRATION,
    ),
    IMPORT_FILES(
        titleRes = R.string.qs_design_migrate_files_title,
        destinationRes = R.string.qs_design_sheet_dest_import_files,
        icon = Icons.Rounded.UploadFile,
        kind = QuickSetupRouteKind.MIGRATION,
    ),
    MONICA_PLUS(
        titleRes = R.string.qs_design_review_plus_title,
        destinationRes = R.string.qs_design_sheet_dest_plus,
        icon = Icons.Rounded.AutoAwesome,
        kind = QuickSetupRouteKind.INFO,
    ),
}

@Immutable
internal data class QuickSetupPreviewState(
    val language: QuickSetupLanguage = QuickSetupLanguage.SYSTEM,
    val tabOrder: List<QuickSetupTab> = QuickSetupTab.entries,
    val visibleTabs: Set<QuickSetupTab> = setOf(
        QuickSetupTab.PASSWORDS,
        QuickSetupTab.AUTHENTICATOR,
        QuickSetupTab.CARD_WALLET,
        QuickSetupTab.NOTES,
    ),
    val themeMode: QuickSetupThemeMode = QuickSetupThemeMode.SYSTEM,
    val palette: QuickSetupPalette = QuickSetupPalette.MONICA_INDIGO,
    val scale: QuickSetupScale = QuickSetupScale.STANDARD,
    val vaultOverviewEnabled: Boolean = true,
    val vaultHierarchical: Boolean = true,
    val passwordQuickFilters: Boolean = true,
    val passwordCategoryFilters: Boolean = true,
    val passwordQuickAccess: Boolean = false,
    val passwordCardFields: Set<PasswordCardField> = setOf(
        PasswordCardField.USERNAME,
        PasswordCardField.WEBSITE,
        PasswordCardField.CATEGORY,
    ),
    val passwordCardShowTotp: Boolean = true,
    val passwordCardHideOthersWhenTotp: Boolean = false,
    val authenticatorCardFields: Set<AuthenticatorCardField> = setOf(
        AuthenticatorCardField.ISSUER,
        AuthenticatorCardField.ACCOUNT,
    ),
    val authenticatorUnifiedBar: Boolean = true,
    val authenticatorSmoothProgress: Boolean = true,
    val biometricEnabled: Boolean = false,
    val simulatedProtectionRoutes: Set<QuickSetupRouteId> = emptySet(),
    val plannedMigrationRoutes: Set<QuickSetupRouteId> = emptySet(),
) {
    val visibleTabsInOrder: List<QuickSetupTab>
        get() = tabOrder.filter { it in visibleTabs }

    val matchedPreset: QuickSetupPreset?
        get() = QuickSetupPreset.entries.firstOrNull { it.matches(this) }

    val protectionReadyCount: Int
        get() = simulatedProtectionRoutes.size + if (biometricEnabled) 1 else 0

    fun applyPreset(preset: QuickSetupPreset): QuickSetupPreviewState {
        val remaining = QuickSetupTab.entries.filterNot { it in preset.visibleTabs }
        return copy(
            tabOrder = preset.visibleTabs + remaining,
            visibleTabs = preset.visibleTabs.toSet(),
            vaultOverviewEnabled = preset.vaultOverviewEnabled ?: vaultOverviewEnabled,
        )
    }

    fun toggleTab(tab: QuickSetupTab): QuickSetupPreviewState {
        val currentlyVisible = tab in visibleTabs
        if (currentlyVisible && visibleTabs.size <= 1) return this
        val next = if (currentlyVisible) visibleTabs - tab else visibleTabs + tab
        return copy(visibleTabs = next)
    }

    fun moveTab(tab: QuickSetupTab, delta: Int): QuickSetupPreviewState {
        val index = tabOrder.indexOf(tab)
        if (index < 0) return this
        val target = (index + delta).coerceIn(0, tabOrder.lastIndex)
        if (target == index) return this
        val updated = tabOrder.toMutableList().apply {
            add(target, removeAt(index))
        }
        return copy(tabOrder = updated)
    }

    fun togglePasswordField(field: PasswordCardField): QuickSetupPreviewState {
        val next = if (field in passwordCardFields) {
            passwordCardFields - field
        } else {
            passwordCardFields + field
        }
        return copy(passwordCardFields = next)
    }

    fun toggleAuthField(field: AuthenticatorCardField): QuickSetupPreviewState {
        val next = if (field in authenticatorCardFields) {
            authenticatorCardFields - field
        } else {
            authenticatorCardFields + field
        }
        return copy(authenticatorCardFields = next)
    }

    fun toggleSimulatedProtection(route: QuickSetupRouteId): QuickSetupPreviewState {
        val next = if (route in simulatedProtectionRoutes) {
            simulatedProtectionRoutes - route
        } else {
            simulatedProtectionRoutes + route
        }
        return copy(simulatedProtectionRoutes = next)
    }

    fun togglePlannedMigration(route: QuickSetupRouteId): QuickSetupPreviewState {
        val next = if (route in plannedMigrationRoutes) {
            plannedMigrationRoutes - route
        } else {
            plannedMigrationRoutes + route
        }
        return copy(plannedMigrationRoutes = next)
    }

    companion object {
        fun initial(revisit: Boolean): QuickSetupPreviewState {
            return if (revisit) {
                QuickSetupPreviewState(
                    simulatedProtectionRoutes = setOf(QuickSetupRouteId.MASTER_PASSWORD),
                )
            } else {
                QuickSetupPreviewState()
            }
        }
    }
}

internal val QuickSetupStateSaver = listSaver<QuickSetupPreviewState, Any>(
    save = { s ->
        listOf(
            s.language.name,
            s.tabOrder.joinToString(",") { it.name },
            s.visibleTabs.joinToString(",") { it.name },
            s.themeMode.name,
            s.palette.name,
            s.scale.name,
            s.vaultOverviewEnabled,
            s.vaultHierarchical,
            s.passwordQuickFilters,
            s.passwordCategoryFilters,
            s.passwordQuickAccess,
            s.passwordCardFields.joinToString(",") { it.name },
            s.passwordCardShowTotp,
            s.passwordCardHideOthersWhenTotp,
            s.authenticatorCardFields.joinToString(",") { it.name },
            s.authenticatorUnifiedBar,
            s.authenticatorSmoothProgress,
            s.biometricEnabled,
            s.simulatedProtectionRoutes.joinToString(",") { it.name },
            s.plannedMigrationRoutes.joinToString(",") { it.name },
        )
    },
    restore = { raw ->
        fun parseTabs(encoded: String): List<QuickSetupTab> =
            encoded.split(",").filter { it.isNotBlank() }.mapNotNull { name ->
                QuickSetupTab.entries.firstOrNull { it.name == name }
            }

        val parsedOrder = parseTabs(raw[1] as String).let { order ->
            val missing = QuickSetupTab.entries.filterNot { it in order }
            (order + missing).distinct()
        }
        val parsedVisible = parseTabs(raw[2] as String).toSet().ifEmpty { setOf(QuickSetupTab.PASSWORDS) }
        val pwFields = (raw[11] as String).split(",").filter { it.isNotBlank() }.mapNotNull { name ->
            PasswordCardField.entries.firstOrNull { it.name == name }
        }.toSet()
        val authFields = (raw[14] as String).split(",").filter { it.isNotBlank() }.mapNotNull { name ->
            AuthenticatorCardField.entries.firstOrNull { it.name == name }
        }.toSet()
        val simProtect = (raw[18] as String).split(",").filter { it.isNotBlank() }.mapNotNull { name ->
            QuickSetupRouteId.entries.firstOrNull { it.name == name }
        }.toSet()
        val planMigrate = (raw[19] as String).split(",").filter { it.isNotBlank() }.mapNotNull { name ->
            QuickSetupRouteId.entries.firstOrNull { it.name == name }
        }.toSet()

        QuickSetupPreviewState(
            language = QuickSetupLanguage.entries.firstOrNull { it.name == raw[0] } ?: QuickSetupLanguage.SYSTEM,
            tabOrder = parsedOrder,
            visibleTabs = parsedVisible,
            themeMode = QuickSetupThemeMode.entries.firstOrNull { it.name == raw[3] } ?: QuickSetupThemeMode.SYSTEM,
            palette = QuickSetupPalette.entries.firstOrNull { it.name == raw[4] } ?: QuickSetupPalette.MONICA_INDIGO,
            scale = QuickSetupScale.entries.firstOrNull { it.name == raw[5] } ?: QuickSetupScale.STANDARD,
            vaultOverviewEnabled = raw[6] as Boolean,
            vaultHierarchical = raw[7] as Boolean,
            passwordQuickFilters = raw[8] as Boolean,
            passwordCategoryFilters = raw[9] as Boolean,
            passwordQuickAccess = raw[10] as Boolean,
            passwordCardFields = pwFields,
            passwordCardShowTotp = raw[12] as Boolean,
            passwordCardHideOthersWhenTotp = raw[13] as Boolean,
            authenticatorCardFields = authFields,
            authenticatorUnifiedBar = raw[15] as Boolean,
            authenticatorSmoothProgress = raw[16] as Boolean,
            biometricEnabled = raw[17] as Boolean,
            simulatedProtectionRoutes = simProtect,
            plannedMigrationRoutes = planMigrate,
        )
    },
)
