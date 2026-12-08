package design.monica.details.motion

enum class CreateMotionVariant(
    val index: Int,
    val nameZh: String,
    val nameEn: String,
    val taglineZh: String,
    val summaryZh: String,
) {
    RISING_SHEET(
        index = 0,
        nameZh = "升幕展页",
        nameEn = "Rising Sheet Morph",
        taglineZh = "纵向承接来源面板 · 顶角 28dp 舒展至全屏",
        summaryZh = "顺应底部面板点击“新建”的纵向动势升起并舒展顶角，数据库列表退入景深；返回时即刻卸载表单，空白同色层反向回落、列表迎回。",
    ),
    SHARED_AXIS(
        index = 1,
        nameZh = "横轴深移",
        nameEn = "Directional Shared Axis",
        taglineZh = "横向层级推进 · RTL 自动镜像与前缘圆角",
        summaryZh = "以正向导航层级从尾侧滑入并舒展前缘圆角，旧列表轻度视差退后并清退前景避免叠影；返回时即刻卸载表单，空白同色层向尾侧退场。",
    ),
    ;

    companion object {
        val selected: CreateMotionVariant = RISING_SHEET

        fun fromIndex(index: Int): CreateMotionVariant =
            entries.firstOrNull { it.index == index } ?: selected
    }
}

enum class CreateMotionStart(val key: String) {
    MANAGER("manager"),
    SHEET("sheet"),
    ;

    companion object {
        fun fromKey(key: String?): CreateMotionStart =
            if (key.equals(SHEET.key, ignoreCase = true)) SHEET else MANAGER
    }
}

enum class CreateMotionPage {
    MANAGER,
    CREATE,
}

data class CreateMotionOptions(
    val variant: CreateMotionVariant = CreateMotionVariant.selected,
    val start: CreateMotionStart = CreateMotionStart.MANAGER,
    val reduceMotion: Boolean = false,
)

object CreateMotionTestTags {
    const val MANAGER = "motion_manager"
    const val MANAGER_BACK = "motion_manager_back"
    const val ADD = "motion_add"
    const val SHEET = "motion_sheet"
    const val SHEET_SCRIM = "motion_sheet_scrim"
    const val CREATE_LOCAL = "motion_create_local"
    const val OPEN_LOCAL = "motion_open_local"
    const val CREATE_WEBDAV = "motion_create_webdav"
    const val OPEN_WEBDAV = "motion_open_webdav"
    const val CREATE_ONEDRIVE = "motion_create_onedrive"
    const val OPEN_ONEDRIVE = "motion_open_onedrive"
    const val FORM = "motion_form"
    const val BACK = "motion_back"
    const val NAME = "motion_name"
    const val PASSWORD = "motion_password"
    const val PASSWORD_VISIBILITY = "motion_password_visibility"
    const val CONFIRM = "motion_confirm"
    const val KEYFILE_SWITCH = "motion_keyfile_switch"
    const val CRYPTO_TOGGLE = "motion_crypto_toggle"
    const val STORAGE_INTERNAL = "motion_storage_internal"
    const val STORAGE_EXTERNAL = "motion_storage_external"
    const val SUBMIT = "motion_submit"
    const val VEIL = "motion_veil"
}
