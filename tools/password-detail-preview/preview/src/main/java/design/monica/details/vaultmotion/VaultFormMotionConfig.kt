package design.monica.details.vaultmotion

enum class VaultFormKind(
    val key: String,
    val chooserTitleZh: String,
    val chooserTaglineZh: String,
    val chooserSummaryZh: String,
) {
    KEEPASS(
        key = "keepass",
        chooserTitleZh = "新建 KeePass · 高级加密选项展开",
        chooserTaglineZh = "Bitwarden 空间弹簧 · 运动期高刷 · 保留原表单布局",
        chooserSummaryZh = "独立验证「高级加密选项」的连续展开收起、360° 图标形变与折叠态输入拦截，创建按钮保持禁用。",
    ),
    MDBX(
        key = "mdbx",
        chooserTitleZh = "新建 MDBX · 解锁方式与 Tiga 档位",
        chooserTaglineZh = "连续星光滑块 · 全卡配色重定向 · 跨档触觉 · 精简档位区",
        chooserSummaryZh = "独立验证「解锁方式」平滑展开与无解释句 Tiga 卡片：连续滑块、360ms 整卡配色平滑过渡、闪烁星光与跨档震动。",
    );

    companion object {
        fun fromKey(raw: String?): VaultFormKind {
            val normalized = raw?.trim()?.lowercase()
            return when (normalized) {
                "mdbx", "vault", "mdbx-create", "mdbx_create" -> MDBX
                "keepass", "kdbx", "keepass-create", "keepass_create" -> KEEPASS
                else -> KEEPASS
            }
        }
    }
}

data class VaultFormMotionOptions(
    val formKind: VaultFormKind = VaultFormKind.KEEPASS,
    val reduceMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val initialExpanded: Boolean = false,
    val focusSection: Boolean = false,
    val animationScale: Float = DEFAULT_ANIMATION_SCALE,
) {
    companion object {
        const val DEFAULT_ANIMATION_SCALE: Float = 1.0f
    }
}

object VaultFormTestTags {
    const val FORM_SCROLL = "form_scroll"
    const val ADVANCED_TOGGLE = "form_advanced_toggle"
    const val ADVANCED_BODY = "form_advanced_body"
    const val UNLOCK_TOGGLE = "form_unlock_toggle"
    const val UNLOCK_BODY = "form_unlock_body"
    const val TIGA_CARD = "tiga_card"
    const val TIGA_SLIDER = "tiga_slider"
    const val TIGA_MODE_SKY = "tiga_mode_sky"
    const val TIGA_MODE_MULTI = "tiga_mode_multi"
    const val TIGA_MODE_POWER = "tiga_mode_power"
    const val BACK = "vault_form_back"
    const val SUBMIT = "vault_form_submit"
}
