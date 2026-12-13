package design.monica.details.settings

import androidx.compose.ui.res.stringResource
import design.monica.details.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

// Mirrors SettingsScreen.kt SettingsSection/SettingsItem and ui/theme/Type.kt.
// This isolated fixture keeps the original home list independent of the search design.
private val OriginalSettingsTypography = Typography()

@Composable
fun OriginalSettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = OriginalSettingsTypography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp),
    )
}

@Composable
fun SettingsHomeRow(
    definition: PreviewSettingDefinition,
    index: Int,
    totalItems: Int,
    screenshotProtectionEnabled: Boolean,
    autoUpdateCheckEnabled: Boolean,
    motionEnabled: Boolean,
    onToggleScreenshotProtection: (Boolean) -> Unit,
    onToggleAutoUpdateCheck: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val warning = lerp(colors.onSurfaceVariant, colors.error, 0.8f)
    val screenshotDisabled = definition.control == PreviewSettingControl.SCREENSHOT_PROTECTION &&
        !screenshotProtectionEnabled
    val motion = if (motionEnabled) tween<Color>(320) else snap()
    val iconTint by animateColorAsState(
        if (definition.isDestructive) colors.error else if (screenshotDisabled) warning else colors.primary,
        motion, label = "originalSettingIcon",
    )
    val subtitleColor by animateColorAsState(
        if (screenshotDisabled) warning else colors.onSurfaceVariant,
        motion, label = "originalSettingSubtitle",
    )
    val icon = when (definition.id) {
        "master_password_and_locking" -> Icons.Default.Lock
        "screenshot_protection" -> Icons.Default.Security
        "permission_management_title" -> Icons.Default.AdminPanelSettings
        "sync_backup_title" -> Icons.Default.Sync
        "autofill_passkey_settings_title" -> Icons.Default.VpnKey
        "trash_bin" -> Icons.Default.Delete
        "clear_all_data" -> Icons.Default.DeleteForever
        "theme" -> Icons.Default.Palette
        "color_scheme" -> Icons.Default.Colorize
        "interface_scale_title", "page_adjust_custom_title" -> Icons.Default.Tune
        "language" -> Icons.Default.Language
        "bottom_nav_settings" -> Icons.Default.ViewWeek
        "extensions_title" -> Icons.Default.Extension
        "version" -> Icons.Default.Info
        "update_check_title", "update_auto_check" -> Icons.Default.Update
        "preview_features_title" -> Icons.Default.Science
        "developer_settings" -> Icons.Default.Code
        else -> definition.icon
    }
    val subtitle = if (definition.control == PreviewSettingControl.SCREENSHOT_PROTECTION) {
        if (screenshotProtectionEnabled) stringResource(R.string.preview_protected) else stringResource(R.string.preview_unprotected)
    } else definition.homeSubtitle

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(definition.title, style = OriginalSettingsTypography.bodyLarge)
                Text(subtitle, style = OriginalSettingsTypography.bodyMedium, color = subtitleColor)
            }
            if (definition.control == PreviewSettingControl.AUTO_UPDATE_SWITCH) {
                Switch(checked = autoUpdateCheckEnabled, onCheckedChange = onToggleAutoUpdateCheck)
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
    val rowModifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)
        .testTag(SettingsPreviewTestTags.homeItem(definition.id))
    val shape = settingsGroupItemShape(index, totalItems)
    val cardColors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)
    if (definition.control == PreviewSettingControl.AUTO_UPDATE_SWITCH) {
        Card(modifier = rowModifier, shape = shape, colors = cardColors) { rowContent() }
    } else {
        Card(
            onClick = {
                if (definition.control == PreviewSettingControl.SCREENSHOT_PROTECTION) {
                    onToggleScreenshotProtection(!screenshotProtectionEnabled)
                } else onClick()
            },
            modifier = rowModifier, shape = shape, colors = cardColors,
        ) { rowContent() }
    }
}
