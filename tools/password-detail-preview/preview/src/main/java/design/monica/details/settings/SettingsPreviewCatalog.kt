package design.monica.details.settings

import design.monica.details.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPasteOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import java.text.Normalizer
import java.util.Locale

/**
 * Mirrors Monica's real settings group ordering (`SettingsScreen.kt`).
 * Both the Settings home sections and grouped search results share this single ordering.
 */
enum class PreviewSettingCategory(
    val key: String,
    val titleId: Int,
) {
    SECURITY("security", R.string.preview_security),
    DATA_MANAGEMENT("data_management", R.string.preview_data),
    APPEARANCE("appearance", R.string.preview_appearance),
    ABOUT("about", R.string.preview_about),
    DEVELOPER("developer", R.string.preview_developer),
    TOP_ENTRY("top", R.string.preview_settings),
}

enum class PreviewSettingControl {
    NAVIGATION,
    SCREENSHOT_PROTECTION,
    AUTO_UPDATE_SWITCH,
}

/**
 * Single shared static fixture driving both the Settings Home list and Settings Search.
 *
 * Modeled directly after `takagi.ru.monica.ui.screens.Setting` + `SettingsSearchCatalog.kt`.
 * This preview fixture contains all current top-level home rows plus representative deep
 * subpage entries and Plus-gated items; it does NOT claim to mirror every entry in production
 * `Setting.entries`. Production integration must continue enumerating `Setting.entries` directly
 * without introducing a parallel search whitelist.
 */
@Immutable
data class PreviewSettingDefinition(
    val id: String,
    val category: PreviewSettingCategory,
    val homeSection: PreviewSettingCategory? = null,
    val title: String,
    val summary: String,
    val homeSubtitle: String = summary,
    val path: List<String>,
    val route: String,
    val icon: ImageVector,
    val keywords: String = "",
    val plusOnly: Boolean = false,
    val isDestructive: Boolean = false,
    val control: PreviewSettingControl = PreviewSettingControl.NAVIGATION,
) {
    val breadcrumbPath: String
        get() = path.distinct().joinToString(" › ")
}

@Immutable
data class SettingsSearchMatch(
    val definition: PreviewSettingDefinition,
    val rank: Int,
)

@Immutable
data class GroupedSettingsSearchSection(
    val category: PreviewSettingCategory,
    val items: List<PreviewSettingDefinition>,
)

class SettingsPreviewCatalog(private val resources: android.content.res.Resources) {

    val homeSections: List<PreviewSettingCategory> = listOf(
        PreviewSettingCategory.SECURITY,
        PreviewSettingCategory.DATA_MANAGEMENT,
        PreviewSettingCategory.APPEARANCE,
        PreviewSettingCategory.ABOUT,
        PreviewSettingCategory.DEVELOPER,
    )

    val allDefinitions: List<PreviewSettingDefinition> = listOf(
        // Top Hero entries (rendered as hero card on Home, never duplicated as ordinary section row)
        PreviewSettingDefinition(
            id = "security_analysis",
            category = PreviewSettingCategory.SECURITY,
            homeSection = null,
            title = resources.getString(R.string.preview_analysis),
            summary = resources.getString(R.string.preview_analysis_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_security)),
            route = "security_analysis",
            icon = Icons.Rounded.Shield,
            keywords = "安全分析 密码强度 重复密码 弱密码 泄露 2FA security analysis audit breach",
            plusOnly = true,
        ),
        PreviewSettingDefinition(
            id = "monica_plus_title",
            category = PreviewSettingCategory.TOP_ENTRY,
            homeSection = null,
            title = "Monica Plus",
            summary = resources.getString(R.string.preview_plus_summary),
            path = listOf(resources.getString(R.string.preview_settings)),
            route = "monica_plus",
            icon = Icons.Rounded.AutoAwesome,
            keywords = "Monica Plus 赞助 支持 激活 会员 plus sponsor",
        ),

        // Section 1: 安全 (always visible & searchable regardless of Plus status)
        PreviewSettingDefinition(
            id = "master_password_and_locking",
            category = PreviewSettingCategory.SECURITY,
            homeSection = PreviewSettingCategory.SECURITY,
            title = resources.getString(R.string.preview_lock),
            summary = resources.getString(R.string.preview_lock_summary),
            homeSubtitle = resources.getString(R.string.preview_lock_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_security)),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.Lock,
            keywords = "主密码 指纹 生物识别 自动锁定 密保 重设 master password lock biometric",
        ),
        PreviewSettingDefinition(
            id = "screenshot_protection",
            category = PreviewSettingCategory.SECURITY,
            homeSection = PreviewSettingCategory.SECURITY,
            title = resources.getString(R.string.preview_screenshot),
            summary = resources.getString(R.string.preview_screenshot_summary),
            homeSubtitle = resources.getString(R.string.preview_protected),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_security)),
            route = "settings",
            icon = Icons.Rounded.Security,
            keywords = "防截屏 截图 录屏 screenshot screen capture",
            control = PreviewSettingControl.SCREENSHOT_PROTECTION,
        ),
        PreviewSettingDefinition(
            id = "permission_management_title",
            category = PreviewSettingCategory.SECURITY,
            homeSection = PreviewSettingCategory.SECURITY,
            title = resources.getString(R.string.preview_permissions),
            summary = resources.getString(R.string.preview_permissions_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_security)),
            route = "permission_management",
            icon = Icons.Rounded.AdminPanelSettings,
            keywords = "权限 通知 生物识别 悬浮窗 定位 permission",
        ),

        PreviewSettingDefinition(
            id = "password_detail_security_analysis_title",
            category = PreviewSettingCategory.APPEARANCE,
            title = resources.getString(R.string.preview_detail_analysis),
            summary = resources.getString(R.string.preview_detail_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_extensions)),
            route = "extensions",
            icon = Icons.Rounded.Shield,
            keywords = "密码详情 密码强度 2FA passkey security analysis",
        ),

        // Deep subpage examples under 安全
        PreviewSettingDefinition(
            id = "biometric_unlock",
            category = PreviewSettingCategory.SECURITY,
            homeSection = null,
            title = resources.getString(R.string.preview_fingerprint),
            summary = resources.getString(R.string.preview_fingerprint_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_security), resources.getString(R.string.preview_lock)),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.Fingerprint,
            keywords = "指纹 生物识别 解锁 fingerprint biometric unlock",
        ),
        PreviewSettingDefinition(
            id = "biometric_repair_title",
            category = PreviewSettingCategory.SECURITY,
            homeSection = null,
            title = resources.getString(R.string.preview_repair),
            summary = resources.getString(R.string.preview_repair_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_security), resources.getString(R.string.preview_lock)),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.Build,
            keywords = "指纹 生物识别 修复 重新绑定 fingerprint biometric repair rebind",
        ),
        PreviewSettingDefinition(
            id = "recovery_protection_title",
            category = PreviewSettingCategory.SECURITY,
            homeSection = null,
            title = resources.getString(R.string.preview_recovery),
            summary = resources.getString(R.string.preview_recovery_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_security), resources.getString(R.string.preview_lock)),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.HealthAndSafety,
            keywords = "恢复 主密码 安全存储 recovery protection keystore OMK",
        ),
        PreviewSettingDefinition(
            id = "auto_lock",
            category = PreviewSettingCategory.SECURITY,
            homeSection = null,
            title = resources.getString(R.string.preview_autolock),
            summary = resources.getString(R.string.preview_autolock_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_security), resources.getString(R.string.preview_lock)),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.LockClock,
            keywords = "自动锁定 超时 后台 锁屏 auto lock timeout",
        ),

        // Section 2: 数据管理
        PreviewSettingDefinition(
            id = "sync_backup_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = PreviewSettingCategory.DATA_MANAGEMENT,
            title = resources.getString(R.string.preview_databases),
            summary = resources.getString(R.string.preview_databases_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_data)),
            route = "sync_backup",
            icon = Icons.Rounded.Sync,
            keywords = "数据库 备份 同步 WebDAV KeePass Bitwarden MDBX 导出 导入 sync backup",
        ),
        PreviewSettingDefinition(
            id = "autofill_passkey_settings_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = PreviewSettingCategory.DATA_MANAGEMENT,
            title = resources.getString(R.string.preview_autofill),
            summary = resources.getString(R.string.preview_autofill_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_data)),
            route = "autofill_settings",
            icon = Icons.Rounded.VpnKey,
            keywords = "自动填充 通行密钥 物理密钥 键盘 autofill passkey ime",
        ),
        PreviewSettingDefinition(
            id = "trash_bin",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = PreviewSettingCategory.DATA_MANAGEMENT,
            title = resources.getString(R.string.preview_trash),
            summary = resources.getString(R.string.preview_trash_summary),
            homeSubtitle = resources.getString(R.string.preview_trash_on),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_data)),
            route = "settings",
            icon = Icons.Rounded.DeleteOutline,
            keywords = "回收站 自动删除 垃圾箱 trash auto delete",
        ),
        PreviewSettingDefinition(
            id = "clear_all_data",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = PreviewSettingCategory.DATA_MANAGEMENT,
            title = resources.getString(R.string.preview_erase),
            summary = resources.getString(R.string.preview_erase_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_data)),
            route = "settings",
            icon = Icons.Rounded.DeleteForever,
            keywords = "清空数据 清空 删除 重置 erase reset",
            isDestructive = true,
        ),

        // Deep subpage examples under 数据管理
        PreviewSettingDefinition(
            id = "local_keepass_database",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = resources.getString(R.string.preview_keepass),
            summary = resources.getString(R.string.preview_keepass_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_databases)),
            route = "sync_backup",
            icon = Icons.Rounded.Storage,
            keywords = "KeePass KDBX 本地数据库 密钥文件 keepass database",
        ),
        PreviewSettingDefinition(
            id = "sync_backup_bitwarden_sync_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = resources.getString(R.string.preview_bw),
            summary = resources.getString(R.string.preview_bw_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_databases)),
            route = "sync_backup",
            icon = Icons.Rounded.CloudSync,
            keywords = "Bitwarden Vaultwarden 服务器 同步 云同步 bitwarden sync",
        ),
        PreviewSettingDefinition(
            id = "webdav_backup",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = resources.getString(R.string.preview_dav),
            summary = resources.getString(R.string.preview_dav_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_databases)),
            route = "sync_backup",
            icon = Icons.Rounded.CloudSync,
            keywords = "WebDAV 云备份 网盘 同步 webdav backup",
        ),
        PreviewSettingDefinition(
            id = "lan_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = resources.getString(R.string.preview_nearby),
            summary = resources.getString(R.string.preview_nearby_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_databases)),
            route = "sync_backup",
            icon = Icons.Rounded.Devices,
            keywords = "局域网 附近设备 热点 二维码 同步 lan nearby hotspot",
        ),
        PreviewSettingDefinition(
            id = "hardware_key_enable",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = resources.getString(R.string.preview_hardware),
            summary = resources.getString(R.string.preview_hardware_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_autofill)),
            route = "autofill_settings",
            icon = Icons.Rounded.Key,
            keywords = "物理密钥 安全密钥 USB NFC FIDO passkey hardware security key",
        ),
        PreviewSettingDefinition(
            id = "ime_key_vibration_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = resources.getString(R.string.preview_vibrate),
            summary = resources.getString(R.string.preview_vibrate_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_autofill)),
            route = "autofill_settings",
            icon = Icons.Rounded.Keyboard,
            keywords = "键盘 按键 震动 振动 触感 keyboard vibration haptic",
        ),

        // Section 3: 外观
        PreviewSettingDefinition(
            id = "theme",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = resources.getString(R.string.preview_appearance),
            summary = resources.getString(R.string.preview_theme_summary),
            homeSubtitle = resources.getString(R.string.preview_system),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_appearance)),
            route = "settings",
            icon = Icons.Rounded.Palette,
            keywords = "深色 浅色 纯黑 OLED 主题 dark light system theme",
        ),
        PreviewSettingDefinition(
            id = "color_scheme",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = resources.getString(R.string.preview_palette),
            summary = resources.getString(R.string.preview_palette_summary),
            homeSubtitle = resources.getString(R.string.preview_purple),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_appearance)),
            route = "color_scheme",
            icon = Icons.Rounded.Colorize,
            keywords = "配色 颜色 动态取色 color palette",
        ),
        PreviewSettingDefinition(
            id = "interface_scale_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = resources.getString(R.string.preview_scale),
            summary = resources.getString(R.string.preview_scale_summary),
            homeSubtitle = "100% · 480 DPI",
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_appearance)),
            route = "settings",
            icon = Icons.Rounded.FormatSize,
            keywords = "缩放 大小 字体 DPI scale",
        ),
        PreviewSettingDefinition(
            id = "language",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = resources.getString(R.string.preview_language),
            summary = resources.getString(R.string.preview_language_summary),
            homeSubtitle = resources.getString(R.string.preview_language_name),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_appearance)),
            route = "settings",
            icon = Icons.Rounded.Language,
            keywords = "中文 简体 繁体 English 日本語 italiano português language",
        ),
        PreviewSettingDefinition(
            id = "bottom_nav_settings",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = resources.getString(R.string.preview_navigation),
            summary = resources.getString(R.string.preview_navigation_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_appearance)),
            route = "bottom_nav_settings",
            icon = Icons.Rounded.ViewWeek,
            keywords = "底部导航 页签 排序 隐藏 bottom nav tab",
        ),
        PreviewSettingDefinition(
            id = "extensions_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = resources.getString(R.string.preview_extensions),
            summary = resources.getString(R.string.preview_extensions_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_appearance)),
            route = "extensions",
            icon = Icons.Rounded.Extension,
            keywords = "拓展 扩展 智能去重 剪贴板 震动 extensions",
        ),
        PreviewSettingDefinition(
            id = "page_adjust_custom_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = resources.getString(R.string.preview_pages),
            summary = resources.getString(R.string.preview_pages_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_appearance)),
            route = "page_adjustment_customization",
            icon = Icons.Rounded.Tune,
            keywords = "页面 布局 图标 启动搜索 卡片 custom layout",
        ),

        // Deep subpage examples under 外观 / 功能拓展 / 页面调整自定义
        PreviewSettingDefinition(
            id = "smart_deduplication",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = resources.getString(R.string.preview_merge),
            summary = resources.getString(R.string.preview_merge_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_extensions)),
            route = "extensions",
            icon = Icons.Rounded.MergeType,
            keywords = "去重 合并 重复 清理 dedup duplicate",
        ),
        PreviewSettingDefinition(
            id = "clipboard_auto_clear_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = resources.getString(R.string.preview_clipboard),
            summary = resources.getString(R.string.preview_clipboard_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_extensions)),
            route = "extensions",
            icon = Icons.Rounded.ContentPasteOff,
            keywords = "剪贴板 自动清理 自动清除 clipboard clear",
        ),
        PreviewSettingDefinition(
            id = "validator_vibration",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = resources.getString(R.string.preview_otp_vibrate),
            summary = resources.getString(R.string.preview_otp_vibrate_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_extensions)),
            route = "extensions",
            icon = Icons.Rounded.Vibration,
            keywords = "验证器 震动 倒计时 TOTP vibration plus",
            plusOnly = true,
        ),
        PreviewSettingDefinition(
            id = "copy_next_code_when_expiring",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = resources.getString(R.string.preview_next_code),
            summary = resources.getString(R.string.preview_next_code_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_extensions)),
            route = "extensions",
            icon = Icons.Rounded.ContentCopy,
            keywords = "验证码 复制 下一个 过期 TOTP copy next code plus",
            plusOnly = true,
        ),
        PreviewSettingDefinition(
            id = "icon_settings_app_icon_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = resources.getString(R.string.preview_app_icon),
            summary = resources.getString(R.string.preview_app_icon_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_pages), resources.getString(R.string.preview_icons)),
            route = "icon_settings",
            icon = Icons.Rounded.Apps,
            keywords = "桌面 图标 主应用 app launcher icon",
        ),
        PreviewSettingDefinition(
            id = "auto_focus_search_on_startup_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = resources.getString(R.string.preview_focus),
            summary = resources.getString(R.string.preview_focus_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_pages)),
            route = "page_adjustment_customization",
            icon = Icons.Rounded.Search,
            keywords = "启动 打开 自动 聚焦 搜索 键盘 startup autofocus search",
        ),

        // Section 4: 关于
        PreviewSettingDefinition(
            id = "version",
            category = PreviewSettingCategory.ABOUT,
            homeSection = PreviewSettingCategory.ABOUT,
            title = resources.getString(R.string.preview_version),
            summary = resources.getString(R.string.preview_version_summary),
            homeSubtitle = "1.0.325",
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_about)),
            route = "settings",
            icon = Icons.Rounded.Info,
            keywords = "版本 关于 开源 许可 version about license",
        ),
        PreviewSettingDefinition(
            id = "update_check_title",
            category = PreviewSettingCategory.ABOUT,
            homeSection = PreviewSettingCategory.ABOUT,
            title = resources.getString(R.string.preview_updates),
            summary = resources.getString(R.string.preview_updates_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_about)),
            route = "settings",
            icon = Icons.Rounded.Update,
            keywords = "更新 升级 新版本 update upgrade release",
        ),
        PreviewSettingDefinition(
            id = "update_auto_check",
            category = PreviewSettingCategory.ABOUT,
            homeSection = PreviewSettingCategory.ABOUT,
            title = resources.getString(R.string.preview_auto_updates),
            summary = resources.getString(R.string.preview_auto_updates_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_about)),
            route = "settings",
            icon = Icons.Rounded.Autorenew,
            keywords = "自动更新 检查更新 auto update",
            control = PreviewSettingControl.AUTO_UPDATE_SWITCH,
        ),

        // Section 5: 开发者设置
        PreviewSettingDefinition(
            id = "preview_features_title",
            category = PreviewSettingCategory.DEVELOPER,
            homeSection = PreviewSettingCategory.DEVELOPER,
            title = resources.getString(R.string.preview_features),
            summary = resources.getString(R.string.preview_features_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_developer)),
            route = "settings",
            icon = Icons.Rounded.Science,
            keywords = "预览 实验 preview experimental",
        ),
        PreviewSettingDefinition(
            id = "developer_settings",
            category = PreviewSettingCategory.DEVELOPER,
            homeSection = PreviewSettingCategory.DEVELOPER,
            title = resources.getString(R.string.preview_developer),
            summary = resources.getString(R.string.preview_developer_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_developer)),
            route = "settings",
            icon = Icons.Rounded.Code,
            keywords = "开发者 日志 调试 developer logs debug",
        ),

        // Deep subpage examples under 开发者设置
        PreviewSettingDefinition(
            id = "hyperos_compatibility_title",
            category = PreviewSettingCategory.DEVELOPER,
            homeSection = null,
            title = resources.getString(R.string.preview_hyper),
            summary = resources.getString(R.string.preview_hyper_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_developer)),
            route = "settings",
            icon = Icons.Rounded.PhoneAndroid,
            keywords = "HyperOS Hyper OS 澎湃 澎湃OS 小米 红米 Xiaomi Redmi MIUI compatibility",
        ),
        PreviewSettingDefinition(
            id = "reduce_animations",
            category = PreviewSettingCategory.DEVELOPER,
            homeSection = null,
            title = resources.getString(R.string.preview_motion),
            summary = resources.getString(R.string.preview_motion_summary),
            path = listOf(resources.getString(R.string.preview_settings), resources.getString(R.string.preview_developer), resources.getString(R.string.preview_hyper)),
            route = "settings",
            icon = Icons.Rounded.Animation,
            keywords = "减少动画 动画 卡顿 HyperOS reduce animations motion",
        ),
    )

    fun homeItemsFor(section: PreviewSettingCategory): List<PreviewSettingDefinition> =
        allDefinitions.filter { it.homeSection == section }

    fun searchableDefinitions(plusActivated: Boolean): List<PreviewSettingDefinition> =
        allDefinitions.filter { !it.plusOnly || plusActivated }

    /**
     * Exact parity with `SettingsSearchIndex.kt` NFKC normalization, multi-word matching,
     * and relevance ranking, then grouped cleanly in original Monica category order.
     */
    fun searchGrouped(
        plusActivated: Boolean,
        query: String,
        extraEntry: PreviewSettingDefinition? = null,
    ): List<GroupedSettingsSearchSection> {
        val normalized = normalizeQuery(query)
        if (normalized.isEmpty()) return emptyList()
        val words = normalized.split(Regex("\\s+")).filter(String::isNotBlank)
        if (words.isEmpty()) return emptyList()

        val rankedMatches = (searchableDefinitions(plusActivated) + listOfNotNull(extraEntry)).mapNotNull { entry ->
            val title = normalizeQuery(entry.title)
            val aliases = normalizeQuery(entry.keywords)
            val summary = normalizeQuery(entry.summary)
            val path = normalizeQuery(entry.breadcrumbPath)
            val fields = listOf(title, aliases, summary, path)
            if (!words.all { word -> fields.any { word in it } }) return@mapNotNull null

            val rank = when {
                title == normalized -> 0
                title.startsWith(normalized) -> 1
                normalized in title -> 2
                words.all { it in title } -> 3
                words.all { it in title || it in aliases } -> 4
                words.all { it in title || it in summary || it in aliases } -> 5
                else -> 6
            }
            SettingsSearchMatch(definition = entry, rank = rank)
        }
            .sortedBy { it.rank }
            .distinctBy { it.definition.id }

        if (rankedMatches.isEmpty()) return emptyList()

        val categoryOrder = listOf(
            PreviewSettingCategory.SECURITY,
            PreviewSettingCategory.DATA_MANAGEMENT,
            PreviewSettingCategory.APPEARANCE,
            PreviewSettingCategory.ABOUT,
            PreviewSettingCategory.DEVELOPER,
            PreviewSettingCategory.TOP_ENTRY,
        )
        val byCategory = rankedMatches.groupBy { it.definition.category }
        return categoryOrder.mapNotNull { category ->
            val items = byCategory[category]?.map { it.definition } ?: return@mapNotNull null
            GroupedSettingsSearchSection(category = category, items = items)
        }
    }

    companion object {
        internal fun normalizeQuery(value: String): String =
            Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT).trim()
    }
}

/**
 * Highlights matched query terms inside a title or summary with clean accent color emphasis.
 */
fun highlightQueryMatches(
    text: String,
    query: String,
    highlightColor: Color,
    highlightWeight: FontWeight = FontWeight.SemiBold,
): AnnotatedString {
    if (text.isEmpty() || query.isBlank()) return AnnotatedString(text)
    val terms = SettingsPreviewCatalog.normalizeQuery(query)
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .distinct()
    if (terms.isEmpty()) return AnnotatedString(text)

    val lowerText = text.lowercase(Locale.ROOT)
    val ranges = mutableListOf<IntRange>()
    terms.forEach { term ->
        var startIndex = 0
        while (startIndex < lowerText.length) {
            val found = lowerText.indexOf(term, startIndex = startIndex)
            if (found < 0) break
            ranges.add(found until (found + term.length).coerceAtMost(text.length))
            startIndex = found + term.length
        }
    }
    if (ranges.isEmpty()) return AnnotatedString(text)

    // Merge overlapping highlight spans
    val sorted = ranges.sortedBy { it.first }
    val merged = mutableListOf<IntRange>()
    for (range in sorted) {
        val last = merged.lastOrNull()
        if (last == null || range.first > last.last + 1) {
            merged.add(range)
        } else {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        }
    }

    return buildAnnotatedString {
        append(text)
        merged.forEach { span ->
            addStyle(
                style = SpanStyle(
                    color = highlightColor,
                    fontWeight = highlightWeight,
                ),
                start = span.first,
                end = span.last + 1,
            )
        }
    }
}
