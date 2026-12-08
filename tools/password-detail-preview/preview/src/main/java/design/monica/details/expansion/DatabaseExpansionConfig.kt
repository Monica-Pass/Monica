package design.monica.details.expansion

import android.animation.ValueAnimator

enum class DatabaseExpansionKind(
    val key: String,
    val titleZh: String,
    val chooserNameZh: String,
    val chooserTaglineZh: String,
    val chooserSummaryZh: String,
) {
    MDBX(
        key = "mdbx",
        titleZh = "MDBX 数据库",
        chooserNameZh = "MDBX 数据库卡片展开",
        chooserTaglineZh = "默认代表 · 移植 Bitwarden 统一弹簧时钟",
        chooserSummaryZh = "4 张虚构 MDBX 数据库卡片纵向排列，复现同步/文件夹/默认星/删除操作栏与信息/快照/历史分组行，连续撑高并推动下方卡片平滑位移。",
    ),
    KEEPASS(
        key = "keepass",
        titleZh = "KeePass 数据库",
        chooserNameZh = "KeePass 数据库卡片展开",
        chooserTaglineZh = "共享动效语言 · KDBX 卡片复现",
        chooserSummaryZh = "4 张虚构 KeePass 数据库卡片共用同一套 Bitwarden 展开时钟、图形 Morph、旋转箭头与错峰入场，便于检查跨库一致性。",
    ),
    ;

    companion object {
        fun fromKey(raw: String?): DatabaseExpansionKind =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: MDBX
    }
}

data class DatabaseExpansionOptions(
    val kind: DatabaseExpansionKind = DatabaseExpansionKind.MDBX,
    val reduceMotion: Boolean = false,
    val animationScale: Float = DEFAULT_ANIMATION_SCALE,
    val slowMotion: Boolean = false,
    val hasExplicitAnimationScale: Boolean = false,
) {
    val effectiveTimeScale: Float
        get() = when {
            reduceMotion -> 0f
            hasExplicitAnimationScale -> if (animationScale <= 0f) 0f else animationScale.coerceIn(MIN_ANIMATION_SCALE, MAX_ANIMATION_SCALE)
            slowMotion -> DEFAULT_SLOW_MOTION_SCALE
            else -> DEFAULT_ANIMATION_SCALE
        }

    fun isMotionEnabled(): Boolean =
        !reduceMotion && effectiveTimeScale > 0f && ValueAnimator.areAnimatorsEnabled()

    companion object {
        const val DEFAULT_ANIMATION_SCALE = 1f
        const val DEFAULT_SLOW_MOTION_SCALE = 4f
        const val MIN_ANIMATION_SCALE = 0.25f
        const val MAX_ANIMATION_SCALE = 10f
    }
}

object DatabaseExpansionTestTags {
    const val ROOT = "db_expansion_root"
    const val BACK = "db_expansion_back"
    const val LIST = "db_expansion_list"
    const val ADD_FAB = "db_expansion_add"
    const val TOP_SYNC = "db_expansion_top_sync"

    fun filter(key: String) = "db_filter_$key"
    fun card(index: Int) = "db_card_$index"
    fun header(index: Int) = "db_header_$index"
    fun medallion(index: Int) = "db_medallion_$index"
    fun title(index: Int) = "db_title_$index"
    fun toggle(index: Int) = "db_toggle_$index"
    fun body(index: Int) = "db_body_$index"
    fun actionPrimary(index: Int) = "db_action_primary_$index"
    fun actionSync(index: Int) = "db_action_sync_$index"
    fun actionNative(index: Int) = "db_action_native_$index"
    fun actionDefault(index: Int) = "db_action_default_$index"
    fun actionDelete(index: Int) = "db_action_delete_$index"
    fun info(index: Int) = "db_info_$index"
    fun snapshots(index: Int) = "db_snapshots_$index"
    fun history(index: Int) = "db_history_$index"
    fun remoteSyncRow(index: Int) = "db_remote_sync_$index"
}
