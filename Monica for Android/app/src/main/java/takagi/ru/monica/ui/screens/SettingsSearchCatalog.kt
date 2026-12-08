package takagi.ru.monica.ui.screens

import android.content.Context
import takagi.ru.monica.R
import takagi.ru.monica.navigation.Screen

internal fun Setting.toSearchCategory(): SettingsSearchCategory = when {
    R.string.security in path ||
        R.string.master_password_and_locking in path ||
        route == Screen.SecurityAnalysis.route ||
        route == Screen.MasterPasswordLockingSettings.route ||
        route == Screen.PermissionManagement.route -> SettingsSearchCategory.SECURITY

    R.string.data_management in path ||
        R.string.trash_bin in path ||
        R.string.sync_backup_title in path ||
        R.string.autofill_passkey_settings_title in path ||
        route == Screen.SyncBackup.route ||
        route == Screen.FolderBackup.route ||
        route == Screen.AutofillSettings.route -> SettingsSearchCategory.DATA_MANAGEMENT

    R.string.theme in path ||
        R.string.bottom_nav_settings in path ||
        R.string.extensions_title in path ||
        R.string.page_adjust_custom_title in path ||
        route == Screen.BottomNavSettings.route ||
        route == Screen.Extensions.route ||
        route == Screen.PageAdjustmentCustomization.route ||
        route == Screen.IconSettings.route ||
        route == Screen.PasswordListCustomization.route ||
        route == Screen.PasswordCardAdjustment.route ||
        route == Screen.AuthenticatorCardAdjustment.route ||
        route == Screen.PasswordFieldCustomization.route ||
        route == Screen.AddButtonCustomization.route -> SettingsSearchCategory.APPEARANCE

    R.string.about in path ||
        route == Screen.OpenSourceLicenses.route -> SettingsSearchCategory.ABOUT

    R.string.developer_settings in path ||
        R.string.preview_features_title in path -> SettingsSearchCategory.DEVELOPER

    else -> SettingsSearchCategory.TOP_ENTRY
}

/** Automatically indexes every UI setting definition, with no page rendering or preference reads. */
internal fun settingsSearchEntries(context: Context, isPlusActivated: Boolean = false): List<SettingsSearchEntry> =
    Setting.entries.filter { !it.legacyOnly && (!it.plusOnly || isPlusActivated) }.map { setting ->
        val distinctPath = setting.path.distinct()
        val shortLocationParts = distinctPath
            .dropWhile { it == R.string.settings_title }
            .ifEmpty { listOf(R.string.settings_title) }
        SettingsSearchEntry(
            id = context.resources.getResourceEntryName(setting.titleRes),
            title = context.getString(setting.titleRes),
            summary = if (setting.summaryRes == 0) "" else context.getString(setting.summaryRes),
            path = distinctPath.joinToString(" › ") { context.getString(it) },
            route = setting.route,
            focusTitleRes = setting.focusTitleRes,
            keywords = (listOf(setting.keywords) + setting.relatedText.map { context.getString(it) } +
                Setting.entries.filter { child -> child != setting && !child.legacyOnly && setting.titleRes in child.path &&
                    (!child.plusOnly || isPlusActivated) }.flatMap { child ->
                    listOf(context.getString(child.titleRes),
                        if (child.summaryRes == 0) "" else context.getString(child.summaryRes))
                }).joinToString(" "),
            setting = setting,
            category = setting.toSearchCategory(),
            shortLocation = shortLocationParts.joinToString(" › ") { context.getString(it) },
        )
    }
