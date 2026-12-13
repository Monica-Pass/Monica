package design.monica.details.settings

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
    val title: String,
) {
    SECURITY("security", "安全"),
    DATA_MANAGEMENT("data_management", "数据管理"),
    APPEARANCE("appearance", "外观"),
    ABOUT("about", "关于"),
    DEVELOPER("developer", "开发者设置"),
    TOP_ENTRY("top", "设置"),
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

object SettingsPreviewCatalog {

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
            title = "安全分析",
            summary = "检查密码安全性、泄露情况和 2FA 状态",
            path = listOf("设置", "安全"),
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
            summary = "支持开发与解锁扩展功能",
            path = listOf("设置"),
            route = "monica_plus",
            icon = Icons.Rounded.AutoAwesome,
            keywords = "Monica Plus 赞助 支持 激活 会员 plus sponsor",
        ),

        // Section 1: 安全 (always visible & searchable regardless of Plus status)
        PreviewSettingDefinition(
            id = "master_password_and_locking",
            category = PreviewSettingCategory.SECURITY,
            homeSection = PreviewSettingCategory.SECURITY,
            title = "主密码与锁定",
            summary = "管理指纹解锁、自动锁定、密保问题与主密码重设",
            homeSubtitle = "管理指纹解锁、自动锁定、密保问题与主密码重设。",
            path = listOf("设置", "安全"),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.Lock,
            keywords = "主密码 指纹 生物识别 自动锁定 密保 重设 master password lock biometric",
        ),
        PreviewSettingDefinition(
            id = "screenshot_protection",
            category = PreviewSettingCategory.SECURITY,
            homeSection = PreviewSettingCategory.SECURITY,
            title = "防截屏保护",
            summary = "阻止截屏与录屏以保护敏感信息",
            homeSubtitle = "已启用 · 保护敏感信息",
            path = listOf("设置", "安全"),
            route = "settings",
            icon = Icons.Rounded.Security,
            keywords = "防截屏 截图 录屏 screenshot screen capture",
            control = PreviewSettingControl.SCREENSHOT_PROTECTION,
        ),
        PreviewSettingDefinition(
            id = "permission_management_title",
            category = PreviewSettingCategory.SECURITY,
            homeSection = PreviewSettingCategory.SECURITY,
            title = "权限管理",
            summary = "管理应用权限",
            path = listOf("设置", "安全"),
            route = "permission_management",
            icon = Icons.Rounded.AdminPanelSettings,
            keywords = "权限 通知 生物识别 悬浮窗 定位 permission",
        ),

        PreviewSettingDefinition(
            id = "password_detail_security_analysis_title",
            category = PreviewSettingCategory.APPEARANCE,
            title = "密码详情安全分析",
            summary = "在密码详情页显示密码强度、通行密钥可用性和 2FA 状态",
            path = listOf("设置", "功能拓展"),
            route = "extensions",
            icon = Icons.Rounded.Shield,
            keywords = "密码详情 密码强度 2FA passkey security analysis",
        ),

        // Deep subpage examples under 安全
        PreviewSettingDefinition(
            id = "biometric_unlock",
            category = PreviewSettingCategory.SECURITY,
            homeSection = null,
            title = "指纹解锁",
            summary = "使用设备生物识别快速解锁密码库",
            path = listOf("设置", "安全", "主密码与锁定"),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.Fingerprint,
            keywords = "指纹 生物识别 解锁 fingerprint biometric unlock",
        ),
        PreviewSettingDefinition(
            id = "biometric_repair_title",
            category = PreviewSettingCategory.SECURITY,
            homeSection = null,
            title = "修复生物识别解锁",
            summary = "密码解锁后仍无法使用时，重新绑定当前设备",
            path = listOf("设置", "安全", "主密码与锁定"),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.Build,
            keywords = "指纹 生物识别 修复 重新绑定 fingerprint biometric repair rebind",
        ),
        PreviewSettingDefinition(
            id = "recovery_protection_title",
            category = PreviewSettingCategory.SECURITY,
            homeSection = null,
            title = "恢复保护",
            summary = "使用原主密码验证恢复能力",
            path = listOf("设置", "安全", "主密码与锁定"),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.HealthAndSafety,
            keywords = "恢复 主密码 安全存储 recovery protection keystore OMK",
        ),
        PreviewSettingDefinition(
            id = "auto_lock",
            category = PreviewSettingCategory.SECURITY,
            homeSection = null,
            title = "自动锁定",
            summary = "切到后台或超时后自动锁定应用",
            path = listOf("设置", "安全", "主密码与锁定"),
            route = "master_password_locking_settings",
            icon = Icons.Rounded.LockClock,
            keywords = "自动锁定 超时 后台 锁屏 auto lock timeout",
        ),

        // Section 2: 数据管理
        PreviewSettingDefinition(
            id = "sync_backup_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = PreviewSettingCategory.DATA_MANAGEMENT,
            title = "数据库与备份",
            summary = "管理数据库、文件夹与备份",
            path = listOf("设置", "数据管理"),
            route = "sync_backup",
            icon = Icons.Rounded.Sync,
            keywords = "数据库 备份 同步 WebDAV KeePass Bitwarden MDBX 导出 导入 sync backup",
        ),
        PreviewSettingDefinition(
            id = "autofill_passkey_settings_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = PreviewSettingCategory.DATA_MANAGEMENT,
            title = "自动填充与通行密钥",
            summary = "为应用和网站自动填充密码",
            path = listOf("设置", "数据管理"),
            route = "autofill_settings",
            icon = Icons.Rounded.VpnKey,
            keywords = "自动填充 通行密钥 物理密钥 键盘 autofill passkey ime",
        ),
        PreviewSettingDefinition(
            id = "trash_bin",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = PreviewSettingCategory.DATA_MANAGEMENT,
            title = "回收站",
            summary = "删除项目先移入回收站并按周期自动清理",
            homeSubtitle = "已启用 · 30天后自动清空",
            path = listOf("设置", "数据管理"),
            route = "settings",
            icon = Icons.Rounded.DeleteOutline,
            keywords = "回收站 自动删除 垃圾箱 trash auto delete",
        ),
        PreviewSettingDefinition(
            id = "clear_all_data",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = PreviewSettingCategory.DATA_MANAGEMENT,
            title = "清空所有数据",
            summary = "删除所有密码、验证器、银行卡和证件数据",
            path = listOf("设置", "数据管理"),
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
            title = "本地 KeePass 数据库",
            summary = "管理本地 .kdbx KeePass 数据库文件",
            path = listOf("设置", "数据库与备份"),
            route = "sync_backup",
            icon = Icons.Rounded.Storage,
            keywords = "KeePass KDBX 本地数据库 密钥文件 keepass database",
        ),
        PreviewSettingDefinition(
            id = "sync_backup_bitwarden_sync_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = "Bitwarden 同步",
            summary = "连接 Bitwarden 服务器，同步您的密码与卡片等数据",
            path = listOf("设置", "数据库与备份"),
            route = "sync_backup",
            icon = Icons.Rounded.CloudSync,
            keywords = "Bitwarden Vaultwarden 服务器 同步 云同步 bitwarden sync",
        ),
        PreviewSettingDefinition(
            id = "webdav_backup",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = "WebDAV 备份",
            summary = "备份到 WebDAV 服务器",
            path = listOf("设置", "数据库与备份"),
            route = "sync_backup",
            icon = Icons.Rounded.CloudSync,
            keywords = "WebDAV 云备份 网盘 同步 webdav backup",
        ),
        PreviewSettingDefinition(
            id = "lan_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = "附近设备同步",
            summary = "设备配对一次，同一局域网内的保险库修改便会自动同步",
            path = listOf("设置", "数据库与备份"),
            route = "sync_backup",
            icon = Icons.Rounded.Devices,
            keywords = "局域网 附近设备 热点 二维码 同步 lan nearby hotspot",
        ),
        PreviewSettingDefinition(
            id = "hardware_key_enable",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = "启用物理密钥",
            summary = "使用 USB 或 NFC 安全密钥，不影响已保存的软件通行密钥",
            path = listOf("设置", "自动填充与通行密钥"),
            route = "autofill_settings",
            icon = Icons.Rounded.Key,
            keywords = "物理密钥 安全密钥 USB NFC FIDO passkey hardware security key",
        ),
        PreviewSettingDefinition(
            id = "ime_key_vibration_title",
            category = PreviewSettingCategory.DATA_MANAGEMENT,
            homeSection = null,
            title = "按键震动",
            summary = "使用 Monica 内置键盘时，每按一次按键震动一下",
            path = listOf("设置", "自动填充与通行密钥"),
            route = "autofill_settings",
            icon = Icons.Rounded.Keyboard,
            keywords = "键盘 按键 震动 振动 触感 keyboard vibration haptic",
        ),

        // Section 3: 外观
        PreviewSettingDefinition(
            id = "theme",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = "外观",
            summary = "切换浅色、深色或纯黑模式",
            homeSubtitle = "跟随系统",
            path = listOf("设置", "外观"),
            route = "settings",
            icon = Icons.Rounded.Palette,
            keywords = "深色 浅色 纯黑 OLED 主题 dark light system theme",
        ),
        PreviewSettingDefinition(
            id = "color_scheme",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = "配色方案",
            summary = "自定义应用主题色调",
            homeSubtitle = "星匣紫",
            path = listOf("设置", "外观"),
            route = "color_scheme",
            icon = Icons.Rounded.Colorize,
            keywords = "配色 颜色 动态取色 color palette",
        ),
        PreviewSettingDefinition(
            id = "interface_scale_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = "界面缩放",
            summary = "调整界面缩放比例与等效显示密度",
            homeSubtitle = "100% · 480 DPI",
            path = listOf("设置", "外观"),
            route = "settings",
            icon = Icons.Rounded.FormatSize,
            keywords = "缩放 大小 字体 DPI scale",
        ),
        PreviewSettingDefinition(
            id = "language",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = "语言",
            summary = "切换应用显示语言",
            homeSubtitle = "简体中文",
            path = listOf("设置", "外观"),
            route = "settings",
            icon = Icons.Rounded.Language,
            keywords = "中文 简体 繁体 English 日本語 italiano português language",
        ),
        PreviewSettingDefinition(
            id = "bottom_nav_settings",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = "底部导航栏",
            summary = "选择要显示的页签并调整顺序",
            path = listOf("设置", "外观"),
            route = "bottom_nav_settings",
            icon = Icons.Rounded.ViewWeek,
            keywords = "底部导航 页签 排序 隐藏 bottom nav tab",
        ),
        PreviewSettingDefinition(
            id = "extensions_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = "功能拓展",
            summary = "管理各类扩展功能与系统集成",
            path = listOf("设置", "外观"),
            route = "extensions",
            icon = Icons.Rounded.Extension,
            keywords = "拓展 扩展 智能去重 剪贴板 震动 extensions",
        ),
        PreviewSettingDefinition(
            id = "page_adjust_custom_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = PreviewSettingCategory.APPEARANCE,
            title = "页面调整自定义",
            summary = "自定义页面布局与显示行为",
            path = listOf("设置", "外观"),
            route = "page_adjustment_customization",
            icon = Icons.Rounded.Tune,
            keywords = "页面 布局 图标 启动搜索 卡片 custom layout",
        ),

        // Deep subpage examples under 外观 / 功能拓展 / 页面调整自定义
        PreviewSettingDefinition(
            id = "smart_deduplication",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = "智能去重",
            summary = "在“全部”视图中分析并整理重复条目",
            path = listOf("设置", "功能拓展"),
            route = "extensions",
            icon = Icons.Rounded.MergeType,
            keywords = "去重 合并 重复 清理 dedup duplicate",
        ),
        PreviewSettingDefinition(
            id = "clipboard_auto_clear_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = "清除剪贴板",
            summary = "复制账号和密码后，自动从剪贴板清除",
            path = listOf("设置", "功能拓展"),
            route = "extensions",
            icon = Icons.Rounded.ContentPasteOff,
            keywords = "剪贴板 自动清理 自动清除 clipboard clear",
        ),
        PreviewSettingDefinition(
            id = "validator_vibration",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = "验证器震动",
            summary = "倒计时快结束时震动提醒",
            path = listOf("设置", "功能拓展"),
            route = "extensions",
            icon = Icons.Rounded.Vibration,
            keywords = "验证器 震动 倒计时 TOTP vibration plus",
            plusOnly = true,
        ),
        PreviewSettingDefinition(
            id = "copy_next_code_when_expiring",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = "即将过期时复制新验证码",
            summary = "倒计时剩余 5 秒内点击复制时，自动复制下一个验证码",
            path = listOf("设置", "功能拓展"),
            route = "extensions",
            icon = Icons.Rounded.ContentCopy,
            keywords = "验证码 复制 下一个 过期 TOTP copy next code plus",
            plusOnly = true,
        ),
        PreviewSettingDefinition(
            id = "icon_settings_app_icon_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = "主应用图标",
            summary = "选择桌面图标，随时可以切回",
            path = listOf("设置", "页面调整自定义", "图标设置"),
            route = "icon_settings",
            icon = Icons.Rounded.Apps,
            keywords = "桌面 图标 主应用 app launcher icon",
        ),
        PreviewSettingDefinition(
            id = "auto_focus_search_on_startup_title",
            category = PreviewSettingCategory.APPEARANCE,
            homeSection = null,
            title = "打开软件自动聚焦搜索框",
            summary = "解锁后进入主页面时展开搜索并显示键盘",
            path = listOf("设置", "页面调整自定义"),
            route = "page_adjustment_customization",
            icon = Icons.Rounded.Search,
            keywords = "启动 打开 自动 聚焦 搜索 键盘 startup autofocus search",
        ),

        // Section 4: 关于
        PreviewSettingDefinition(
            id = "version",
            category = PreviewSettingCategory.ABOUT,
            homeSection = PreviewSettingCategory.ABOUT,
            title = "版本",
            summary = "查看当前构建版本与开源许可信息",
            homeSubtitle = "1.0.325",
            path = listOf("设置", "关于"),
            route = "settings",
            icon = Icons.Rounded.Info,
            keywords = "版本 关于 开源 许可 version about license",
        ),
        PreviewSettingDefinition(
            id = "update_check_title",
            category = PreviewSettingCategory.ABOUT,
            homeSection = PreviewSettingCategory.ABOUT,
            title = "检查更新",
            summary = "对比当前版本与 GitHub 最新 Release",
            path = listOf("设置", "关于"),
            route = "settings",
            icon = Icons.Rounded.Update,
            keywords = "更新 升级 新版本 update upgrade release",
        ),
        PreviewSettingDefinition(
            id = "update_auto_check",
            category = PreviewSettingCategory.ABOUT,
            homeSection = PreviewSettingCategory.ABOUT,
            title = "自动检查更新",
            summary = "解锁后每天最多检查一次，可随时关闭",
            path = listOf("设置", "关于"),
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
            title = "预览功能",
            summary = "体验实验性功能",
            path = listOf("设置", "开发者设置"),
            route = "settings",
            icon = Icons.Rounded.Science,
            keywords = "预览 实验 preview experimental",
        ),
        PreviewSettingDefinition(
            id = "developer_settings",
            category = PreviewSettingCategory.DEVELOPER,
            homeSection = PreviewSettingCategory.DEVELOPER,
            title = "开发者设置",
            summary = "日志查看、开发者调试工具",
            path = listOf("设置", "开发者设置"),
            route = "settings",
            icon = Icons.Rounded.Code,
            keywords = "开发者 日志 调试 developer logs debug",
        ),

        // Deep subpage examples under 开发者设置
        PreviewSettingDefinition(
            id = "hyperos_compatibility_title",
            category = PreviewSettingCategory.DEVELOPER,
            homeSection = null,
            title = "HyperOS 兼容设置",
            summary = "通行密钥、保存提示与应用内动画",
            path = listOf("设置", "开发者设置"),
            route = "settings",
            icon = Icons.Rounded.PhoneAndroid,
            keywords = "HyperOS Hyper OS 澎湃 澎湃OS 小米 红米 Xiaomi Redmi MIUI compatibility",
        ),
        PreviewSettingDefinition(
            id = "reduce_animations",
            category = PreviewSettingCategory.DEVELOPER,
            homeSection = null,
            title = "减少动画",
            summary = "降低过渡与共享元素动效以提升部分设备流畅度",
            path = listOf("设置", "开发者设置", "HyperOS 兼容设置"),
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

    internal fun normalizeQuery(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT).trim()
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
