package design.monica.details.moveconfirm

import android.animation.ValueAnimator
import androidx.compose.runtime.Immutable

/**
 * Maximum number of (entryTitle, role) detail rows displayed in the dialog summary,
 * matching production `MAPPING_DEGRADATION_ENTRY_LINE_CAP`.
 */
const val MOVE_CONFIRM_DETAIL_LINE_CAP: Int = 8

/**
 * Semantic content categories that a destination vault may not natively support.
 * Standalone mirror of production field roles so the dialog composable stays decoupled
 * from `takagi.ru.monica` domain classes while remaining 1-to-1 adaptable later.
 */
enum class MoveConfirmRole(val key: String) {
    PASSWORD_HISTORY("password_history"),
    CUSTOM_ICON("custom_icon"),
    ATTACHMENT("attachment"),
    CUSTOM_FIELD("custom_field"),
    CONTENT_EXTENSIONS("content_extensions"),
    SSH_KEY("ssh_key"),
    WIFI_METADATA("wifi_metadata"),
    SSO_PROVIDER("sso_provider"),
    PASSKEY_BINDING("passkey_binding"),
    FAVORITE("favorite"),
    SORT_ORDER("sort_order"),
    ARCHIVED("archived"),
    CATEGORY("category"),
    ENTRY_UUID("entry_uuid"),
    LINK_REFS("link_refs"),
    BOUND_RELATIONS("bound_relations"),
    OTHER("other"),
}

/**
 * Aggregated count for one unsupported content type.
 * [count] represents the number of affected records/items for [role] in the report
 * (not individual historical password versions).
 */
@Immutable
data class MoveConfirmRoleCount(
    val role: MoveConfirmRole,
    val count: Int,
)

/**
 * One affected detail item: entry title + unsupported content type.
 * Intentionally carries no `entryId` and no field values, matching production
 * `MappingDegradationEntryLine`. UI must never deduplicate or merge rows by [entryTitle].
 */
@Immutable
data class MoveConfirmDetailLine(
    val entryTitle: String,
    val role: MoveConfirmRole,
)

/**
 * Presentation-only summary consumed by [MoveDegradationConfirmDialog].
 * Contains only counts, entry titles, and semantic content roles — never secret values.
 */
@Immutable
data class MoveConfirmSummary(
    val degradedEntryCount: Int,
    val roleCounts: List<MoveConfirmRoleCount>,
    val detailLines: List<MoveConfirmDetailLine>,
    val overflowCount: Int = 0,
) {
    val totalDetailCount: Int
        get() = detailLines.size + overflowCount.coerceAtLeast(0)

    val isSingleEntry: Boolean
        get() = degradedEntryCount == 1

    val singleEntryTitleRaw: String?
        get() = if (isSingleEntry) detailLines.firstOrNull()?.entryTitle else null

    /**
     * True when all detail lines belong to a single entry with no hidden overflow,
     * allowing the dialog to present title + content types directly without repeating
     * the title in a separate expandable section.
     */
    val canRenderCompactSingleEntry: Boolean
        get() = isSingleEntry &&
            overflowCount <= 0 &&
            detailLines.isNotEmpty() &&
            detailLines.all { it.entryTitle == singleEntryTitleRaw }
}

enum class MoveConfirmOperation(
    val key: String,
    val labelZh: String,
    val labelEn: String,
) {
    MOVE(
        key = "move",
        labelZh = "移动",
        labelEn = "Move",
    ),
    COPY(
        key = "copy",
        labelZh = "复制",
        labelEn = "Copy",
    ),
    ;

    companion object {
        fun fromKey(raw: String?): MoveConfirmOperation = when (raw?.trim()?.lowercase()) {
            "copy", "copy-confirm", "copy_confirm" -> COPY
            else -> MOVE
        }
    }
}

enum class MoveConfirmDismissReason {
    CANCEL_BUTTON,
    DISMISS_REQUEST,
    HOST_DISPOSED,
}

enum class MoveConfirmLanguage(val key: String, val label: String) {
    ZH("zh", "中文"),
    EN("en", "English"),
    ;

    companion object {
        fun fromKey(raw: String?): MoveConfirmLanguage = when (raw?.trim()?.lowercase()) {
            "en", "en-us", "en_us", "english" -> EN
            else -> ZH
        }
    }
}

enum class MoveConfirmScenario(
    val key: String,
    val labelZh: String,
    val labelEn: String,
    val captionZh: String,
    val captionEn: String,
) {
    SINGLE(
        key = "single",
        labelZh = "单条",
        labelEn = "Single",
        captionZh = "1 个条目 · 2 项内容（直显标题与类型）",
        captionEn = "1 entry · 2 items (direct title & types)",
    ),
    MULTI(
        key = "multi",
        labelZh = "多条",
        labelEn = "Multi",
        captionZh = "3 个条目 · 5 项内容（默认收起明细）",
        captionEn = "3 entries · 5 items (collapsed by default)",
    ),
    OVERFLOW(
        key = "overflow",
        labelZh = "溢出",
        labelEn = "Overflow",
        captionZh = "14 个条目 · 19 项（显示 8 项 + 同名不合并 + 空标题）",
        captionEn = "14 entries · 19 items (8 shown + duplicate & untitled)",
    ),
    LONG(
        key = "long",
        labelZh = "长标题",
        labelEn = "Long titles",
        captionZh = "4 个不同条目 · 无空格长串与长中文完整折行",
        captionEn = "4 distinct entries · unbroken long tokens wrap cleanly",
    ),
    MANY(
        key = "many",
        labelZh = "多类型",
        labelEn = "Many types",
        captionZh = "9 类不原生支持内容 · 单滚动区与按钮可达性",
        captionEn = "9 content types · single scroll & button reachability",
    ),
    ;

    companion object {
        fun fromKey(raw: String?): MoveConfirmScenario = when (raw?.trim()?.lowercase()) {
            "single" -> SINGLE
            "multi" -> MULTI
            "overflow" -> OVERFLOW
            "long" -> LONG
            "many" -> MANY
            else -> MULTI
        }
    }
}

@Immutable
data class MoveConfirmPreviewOptions(
    val scenario: MoveConfirmScenario = MoveConfirmScenario.MULTI,
    val initialExpanded: Boolean? = null,
    val initialPreserveCompatible: Boolean = true,
    val autoOpen: Boolean = true,
    val language: MoveConfirmLanguage = MoveConfirmLanguage.ZH,
    val reduceMotion: Boolean = false,
    val operation: MoveConfirmOperation = MoveConfirmOperation.MOVE,
) {
    fun isMotionEnabled(): Boolean = !reduceMotion && ValueAnimator.areAnimatorsEnabled()
}

object MoveConfirmTestTags {
    const val DIALOG = "move_confirm_dialog"
    const val SCROLL = "move_confirm_scroll"
    const val EXPAND = "move_confirm_expand"
    const val PRESERVE = "move_confirm_preserve"
    const val CANCEL = "move_confirm_cancel"
    const val PROCEED = "move_confirm_proceed"
    const val REOPEN = "move_confirm_reopen"
    const val RESULT = "move_confirm_result"

    const val TITLE = "move_confirm_title"
    const val MESSAGE = "move_confirm_message"
    const val SINGLE_TITLE = "move_confirm_single_title"
    const val DETAILS = "move_confirm_details"
    const val OVERFLOW = "move_confirm_overflow"
    const val CONSEQUENCE = "move_confirm_consequence"
    const val HOST = "move_confirm_host"
    const val SIMULATE_LOCK = "move_confirm_simulate_lock"

    fun roleRow(roleKey: String): String = "move_confirm_role_$roleKey"
    fun roleCount(roleKey: String): String = "move_confirm_role_count_$roleKey"
    fun detailLine(index: Int): String = "move_confirm_detail_$index"
    fun scenarioChip(key: String): String = "move_confirm_scenario_$key"
    fun langChip(key: String): String = "move_confirm_lang_$key"
    fun operationChip(key: String): String = "move_confirm_op_$key"
}

@Immutable
data class MoveConfirmStrings(
    val title: String,
    val singleLeadMessage: String,
    val multiLeadMessage: (entryCount: Int) -> String,
    val roleItemCount: (count: Int) -> String,
    val showDetails: (totalCount: Int) -> String,
    val hideDetails: (totalCount: Int) -> String,
    val expandedStateDescription: String,
    val collapsedStateDescription: String,
    val overflowNotice: (shownCount: Int, remainingCount: Int) -> String,
    val untitledEntry: String,
    val preserveTitle: String,
    val preserveSubtitle: String,
    val preserveConsequence: String,
    val discardConsequence: String,
    val cancel: String,
    val cancelContentDescription: String,
    val confirmPreserve: String,
    val confirmDiscard: String,
    val roleLabel: (MoveConfirmRole) -> String,
) {
    companion object {
        fun forLanguage(
            language: MoveConfirmLanguage,
            operation: MoveConfirmOperation = MoveConfirmOperation.MOVE,
        ): MoveConfirmStrings = when (language) {
            MoveConfirmLanguage.ZH -> zh(operation)
            MoveConfirmLanguage.EN -> en(operation)
        }

        fun zh(operation: MoveConfirmOperation = MoveConfirmOperation.MOVE): MoveConfirmStrings {
            val isCopy = operation == MoveConfirmOperation.COPY
            return MoveConfirmStrings(
                title = if (isCopy) "复制前确认" else "选择保留方式",
                singleLeadMessage = if (isCopy) {
                    "复制到目标库时，以下内容需要兼容保存。"
                } else {
                    "以下内容需要兼容保存。"
                },
                multiLeadMessage = { count ->
                    if (isCopy) {
                        "$count 个条目复制到目标库时需要兼容保存。"
                    } else {
                        "$count 个条目需要兼容保存。"
                    }
                },
                roleItemCount = { count -> "$count 项" },
                showDetails = { total -> "查看受影响明细 · $total 项" },
                hideDetails = { total -> "收起明细 · $total 项" },
                expandedStateDescription = "已展开",
                collapsedStateDescription = "已收起",
                overflowNotice = { shown, remaining ->
                    "已显示 $shown 项，另有 $remaining 项明细未显示"
                },
                untitledEntry = "未命名条目",
                preserveTitle = "保留为兼容数据",
                preserveSubtitle = "供 Monica 还原，其他客户端可能无法识别",
                preserveConsequence = if (isCopy) {
                    "无论哪种选择，来源中的原条目均会保留。"
                } else {
                    "移动后将删除来源中的原条目。"
                },
                discardConsequence = if (isCopy) {
                    "以上受影响内容不会写入目标副本；来源中的原条目仍会保留。"
                } else {
                    "以上内容不会进入目标库，且会删除来源中的原条目。"
                },
                cancel = "取消",
                cancelContentDescription = if (isCopy) "取消复制" else "取消并保留原条目",
                confirmPreserve = if (isCopy) "保留并复制" else "保留并移动",
                confirmDiscard = if (isCopy) "仍要复制" else "仍要移动",
                roleLabel = { role ->
                    when (role) {
                        MoveConfirmRole.PASSWORD_HISTORY -> "密码历史"
                        MoveConfirmRole.CUSTOM_ICON -> "自定义图标"
                        MoveConfirmRole.ATTACHMENT -> "附件"
                        MoveConfirmRole.CUSTOM_FIELD -> "自定义字段"
                        MoveConfirmRole.CONTENT_EXTENSIONS -> "扩展内容"
                        MoveConfirmRole.SSH_KEY -> "SSH 密钥"
                        MoveConfirmRole.WIFI_METADATA -> "Wi-Fi 设置"
                        MoveConfirmRole.SSO_PROVIDER -> "单点登录服务"
                        MoveConfirmRole.PASSKEY_BINDING -> "Passkey 绑定"
                        MoveConfirmRole.FAVORITE -> "收藏标记"
                        MoveConfirmRole.SORT_ORDER -> "排列顺序"
                        MoveConfirmRole.ARCHIVED -> "归档状态"
                        MoveConfirmRole.CATEGORY -> "分类"
                        MoveConfirmRole.ENTRY_UUID -> "条目唯一标识"
                        MoveConfirmRole.LINK_REFS -> "条目链接"
                        MoveConfirmRole.BOUND_RELATIONS -> "关联条目"
                        MoveConfirmRole.OTHER -> "其他附加内容"
                    }
                },
            )
        }

        fun en(operation: MoveConfirmOperation = MoveConfirmOperation.MOVE): MoveConfirmStrings {
            val isCopy = operation == MoveConfirmOperation.COPY
            return MoveConfirmStrings(
                title = if (isCopy) "Confirm copy" else "Choose what to keep",
                singleLeadMessage = if (isCopy) {
                    "These details need conversion to copy."
                } else {
                    "These details need conversion to move."
                },
                multiLeadMessage = { count ->
                    if (isCopy) {
                        if (count == 1) {
                            "1 entry has details that need conversion to copy."
                        } else {
                            "$count entries have details that need conversion to copy."
                        }
                    } else {
                        if (count == 1) {
                            "1 entry has details that need conversion."
                        } else {
                            "$count entries have details that need conversion."
                        }
                    }
                },
                roleItemCount = { count -> if (count == 1) "1 item" else "$count items" },
                showDetails = { total -> "View details ($total)" },
                hideDetails = { total -> "Hide details ($total)" },
                expandedStateDescription = "Expanded",
                collapsedStateDescription = "Collapsed",
                overflowNotice = { shown, remaining ->
                    val suffix = if (remaining == 1) {
                        "1 more item not shown"
                    } else {
                        "$remaining more items not shown"
                    }
                    "Showing $shown · $suffix"
                },
                untitledEntry = "Untitled entry",
                preserveTitle = "Keep as compatible data",
                preserveSubtitle = "Monica can restore it; other clients may not recognize it.",
                preserveConsequence = if (isCopy) {
                    "Originals in the source vault are kept either way."
                } else {
                    "Originals in the source vault will be deleted after moving."
                },
                discardConsequence = if (isCopy) {
                    "The affected content above won’t be written to the target copy; originals in the source vault are kept."
                } else {
                    "This content won’t be saved, and originals in the source vault will be deleted."
                },
                cancel = "Cancel",
                cancelContentDescription = if (isCopy) "Cancel copy" else "Cancel and keep originals",
                confirmPreserve = if (isCopy) "Keep & copy" else "Keep & move",
                confirmDiscard = if (isCopy) "Copy anyway" else "Move anyway",
                roleLabel = { role ->
                    when (role) {
                        MoveConfirmRole.PASSWORD_HISTORY -> "Password history"
                        MoveConfirmRole.CUSTOM_ICON -> "Custom icon"
                        MoveConfirmRole.ATTACHMENT -> "Attachments"
                        MoveConfirmRole.CUSTOM_FIELD -> "Custom fields"
                        MoveConfirmRole.CONTENT_EXTENSIONS -> "Extended content"
                        MoveConfirmRole.SSH_KEY -> "SSH key"
                        MoveConfirmRole.WIFI_METADATA -> "Wi-Fi settings"
                        MoveConfirmRole.SSO_PROVIDER -> "SSO provider"
                        MoveConfirmRole.PASSKEY_BINDING -> "Passkey bindings"
                        MoveConfirmRole.FAVORITE -> "Favorite"
                        MoveConfirmRole.SORT_ORDER -> "Sort order"
                        MoveConfirmRole.ARCHIVED -> "Archived state"
                        MoveConfirmRole.CATEGORY -> "Category"
                        MoveConfirmRole.ENTRY_UUID -> "Entry identifier"
                        MoveConfirmRole.LINK_REFS -> "Entry links"
                        MoveConfirmRole.BOUND_RELATIONS -> "Linked items"
                        MoveConfirmRole.OTHER -> "Additional content"
                    }
                },
            )
        }
    }
}

/**
 * Static, secret-free preview fixtures covering all five verification scenarios.
 * All counts are mathematically consistent:
 * `roleCounts.sumOf { it.count } == detailLines.size + overflowCount`,
 * while `degradedEntryCount` tracks distinct affected entries separately.
 */
object MoveConfirmFixtures {

    fun forScenario(
        scenario: MoveConfirmScenario,
        language: MoveConfirmLanguage,
    ): MoveConfirmSummary {
        val zh = language == MoveConfirmLanguage.ZH
        return when (scenario) {
            MoveConfirmScenario.SINGLE -> MoveConfirmSummary(
                degradedEntryCount = 1,
                roleCounts = listOf(
                    MoveConfirmRoleCount(MoveConfirmRole.PASSWORD_HISTORY, 1),
                    MoveConfirmRoleCount(MoveConfirmRole.CUSTOM_ICON, 1),
                ),
                detailLines = listOf(
                    MoveConfirmDetailLine("GitHub", MoveConfirmRole.PASSWORD_HISTORY),
                    MoveConfirmDetailLine("GitHub", MoveConfirmRole.CUSTOM_ICON),
                ),
                overflowCount = 0,
            )

            MoveConfirmScenario.MULTI -> {
                val workEmail = if (zh) "工作邮箱" else "Work Email"
                val homeNas = if (zh) "家庭 NAS" else "Home NAS"
                MoveConfirmSummary(
                    degradedEntryCount = 3,
                    roleCounts = listOf(
                        MoveConfirmRoleCount(MoveConfirmRole.PASSWORD_HISTORY, 3),
                        MoveConfirmRoleCount(MoveConfirmRole.CUSTOM_ICON, 2),
                    ),
                    detailLines = listOf(
                        MoveConfirmDetailLine("GitHub", MoveConfirmRole.PASSWORD_HISTORY),
                        MoveConfirmDetailLine("GitHub", MoveConfirmRole.CUSTOM_ICON),
                        MoveConfirmDetailLine(workEmail, MoveConfirmRole.PASSWORD_HISTORY),
                        MoveConfirmDetailLine(homeNas, MoveConfirmRole.PASSWORD_HISTORY),
                        MoveConfirmDetailLine(homeNas, MoveConfirmRole.CUSTOM_ICON),
                    ),
                    overflowCount = 0,
                )
            }

            MoveConfirmScenario.OVERFLOW -> {
                val workEmail = if (zh) "工作邮箱" else "Work Email"
                val corpVpn = if (zh) "公司 VPN" else "Corp VPN"
                val finance = if (zh) "财务系统" else "Finance Portal"
                val homeNas = if (zh) "家庭 NAS" else "Home NAS"
                MoveConfirmSummary(
                    degradedEntryCount = 14,
                    roleCounts = listOf(
                        MoveConfirmRoleCount(MoveConfirmRole.PASSWORD_HISTORY, 8),
                        MoveConfirmRoleCount(MoveConfirmRole.CUSTOM_ICON, 5),
                        MoveConfirmRoleCount(MoveConfirmRole.ATTACHMENT, 4),
                        MoveConfirmRoleCount(MoveConfirmRole.CUSTOM_FIELD, 2),
                    ),
                    // 8 capped detail lines: intentionally includes two separate entries sharing
                    // the exact same title ("工作邮箱"/"Work Email") to verify no title merging,
                    // plus one blank title to verify untitled fallback.
                    detailLines = listOf(
                        MoveConfirmDetailLine("GitHub", MoveConfirmRole.PASSWORD_HISTORY),
                        MoveConfirmDetailLine("GitHub", MoveConfirmRole.CUSTOM_ICON),
                        MoveConfirmDetailLine(workEmail, MoveConfirmRole.PASSWORD_HISTORY),
                        MoveConfirmDetailLine(workEmail, MoveConfirmRole.PASSWORD_HISTORY),
                        MoveConfirmDetailLine(corpVpn, MoveConfirmRole.ATTACHMENT),
                        MoveConfirmDetailLine("", MoveConfirmRole.CUSTOM_ICON),
                        MoveConfirmDetailLine(finance, MoveConfirmRole.CUSTOM_FIELD),
                        MoveConfirmDetailLine(homeNas, MoveConfirmRole.PASSWORD_HISTORY),
                    ),
                    overflowCount = 11,
                )
            }

            MoveConfirmScenario.LONG -> {
                val longCjkOrEn = if (zh) {
                    "研发部跨区域测试环境备用账号与多因素配置归档条目主入口名称较长测试完整换行"
                } else {
                    "EnterpriseCrossRegionStagingEnvironmentFallbackAccountConfigurationArchiveEntryPrimaryTitle"
                }
                MoveConfirmSummary(
                    degradedEntryCount = 4,
                    roleCounts = listOf(
                        MoveConfirmRoleCount(MoveConfirmRole.CONTENT_EXTENSIONS, 2),
                        MoveConfirmRoleCount(MoveConfirmRole.PASSWORD_HISTORY, 1),
                        MoveConfirmRoleCount(MoveConfirmRole.SSH_KEY, 1),
                        MoveConfirmRoleCount(MoveConfirmRole.WIFI_METADATA, 1),
                    ),
                    detailLines = listOf(
                        MoveConfirmDetailLine(
                            "https://sso-internal-production-eu-west-01.corp.example.internal/auth/v2/tenant/monica-vault-federation",
                            MoveConfirmRole.CONTENT_EXTENSIONS,
                        ),
                        MoveConfirmDetailLine(
                            "prod_k8s_bastion_eu_central_1_cluster_admin_superlongidentifierwithoutanyspaces20261208",
                            MoveConfirmRole.SSH_KEY,
                        ),
                        MoveConfirmDetailLine(
                            longCjkOrEn,
                            MoveConfirmRole.PASSWORD_HISTORY,
                        ),
                        MoveConfirmDetailLine(
                            "OfficeGuest5GHz_BuildingB_Floor12_EastWing_ConferenceNetwork_WPA3Enterprise",
                            MoveConfirmRole.WIFI_METADATA,
                        ),
                        MoveConfirmDetailLine(
                            "https://sso-internal-production-eu-west-01.corp.example.internal/auth/v2/tenant/monica-vault-federation",
                            MoveConfirmRole.CONTENT_EXTENSIONS,
                        ),
                    ),
                    overflowCount = 0,
                )
            }

            MoveConfirmScenario.MANY -> {
                val portal = if (zh) "公司门户" else "Company Portal"
                val expense = if (zh) "财务报销" else "Expense System"
                val router = if (zh) "家庭路由器" else "Home Router"
                val cloud = if (zh) "云服务器" else "Cloud Server"
                val studioNas = if (zh) "工作室 NAS" else "Studio NAS"
                MoveConfirmSummary(
                    degradedEntryCount = 9,
                    roleCounts = listOf(
                        MoveConfirmRoleCount(MoveConfirmRole.PASSWORD_HISTORY, 4),
                        MoveConfirmRoleCount(MoveConfirmRole.CUSTOM_ICON, 3),
                        MoveConfirmRoleCount(MoveConfirmRole.ATTACHMENT, 3),
                        MoveConfirmRoleCount(MoveConfirmRole.CUSTOM_FIELD, 2),
                        MoveConfirmRoleCount(MoveConfirmRole.CONTENT_EXTENSIONS, 2),
                        MoveConfirmRoleCount(MoveConfirmRole.WIFI_METADATA, 2),
                        MoveConfirmRoleCount(MoveConfirmRole.SSH_KEY, 1),
                        MoveConfirmRoleCount(MoveConfirmRole.SSO_PROVIDER, 1),
                        MoveConfirmRoleCount(MoveConfirmRole.OTHER, 1),
                    ),
                    detailLines = listOf(
                        MoveConfirmDetailLine("GitHub", MoveConfirmRole.PASSWORD_HISTORY),
                        MoveConfirmDetailLine("GitHub", MoveConfirmRole.SSH_KEY),
                        MoveConfirmDetailLine(portal, MoveConfirmRole.SSO_PROVIDER),
                        MoveConfirmDetailLine(portal, MoveConfirmRole.CUSTOM_ICON),
                        MoveConfirmDetailLine(expense, MoveConfirmRole.ATTACHMENT),
                        MoveConfirmDetailLine(router, MoveConfirmRole.WIFI_METADATA),
                        MoveConfirmDetailLine(cloud, MoveConfirmRole.CUSTOM_FIELD),
                        MoveConfirmDetailLine(studioNas, MoveConfirmRole.CONTENT_EXTENSIONS),
                    ),
                    overflowCount = 11,
                )
            }
        }
    }
}
