package takagi.ru.monica.ui.password

import takagi.ru.monica.R
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.MappingDegradation
import takagi.ru.monica.domain.entrymapping.MappingDegradationReport

/**
 * 降级摘要构建（U7/R5，纯 JVM）：把 [MappingDegradationReport] 呈现为
 * "降级类型计数优先 + 可展开封顶条目标识列表" 的本地化摘要——只产出资源 ID、
 * 计数与条目标识（标题），结构上不携带任何字段值、密文或密钥材料（KTD-6）。
 */
/** 可展开条目明细的封顶行数（门形态钉死：无逐条目串行对话框）。 */
const val MAPPING_DEGRADATION_ENTRY_LINE_CAP: Int = 8

/** 角色 → 语义名称资源（R5：呈现只引用语义名称，不引用字段值）。 */
internal fun entryFieldRoleTitleRes(role: EntryFieldRole): Int = when (role) {
    EntryFieldRole.TITLE -> R.string.entry_mapping_role_title
    EntryFieldRole.USERNAME -> R.string.entry_mapping_role_username
    EntryFieldRole.PASSWORD -> R.string.entry_mapping_role_password
    EntryFieldRole.URL -> R.string.entry_mapping_role_url
    EntryFieldRole.NOTES -> R.string.entry_mapping_role_notes
    EntryFieldRole.TOTP -> R.string.entry_mapping_role_totp
    EntryFieldRole.CUSTOM_FIELD -> R.string.entry_mapping_role_custom_field
    EntryFieldRole.CONTENT_EXTENSIONS -> R.string.entry_mapping_role_content_extensions
    EntryFieldRole.ATTACHMENT -> R.string.entry_mapping_role_attachment
    EntryFieldRole.PASSWORD_HISTORY -> R.string.entry_mapping_role_password_history
    EntryFieldRole.SSH_KEY -> R.string.entry_mapping_role_ssh_key
    EntryFieldRole.WIFI_METADATA -> R.string.entry_mapping_role_wifi
    EntryFieldRole.SSO_PROVIDER -> R.string.entry_mapping_role_sso
    EntryFieldRole.PASSKEY_BINDING -> R.string.entry_mapping_role_passkey
    EntryFieldRole.ICON -> R.string.entry_mapping_role_icon
    EntryFieldRole.FAVORITE -> R.string.entry_mapping_role_favorite
    EntryFieldRole.SORT_ORDER -> R.string.entry_mapping_role_sort_order
    EntryFieldRole.ARCHIVED -> R.string.entry_mapping_role_archived
    EntryFieldRole.CATEGORY -> R.string.entry_mapping_role_category
    EntryFieldRole.ENTRY_UUID -> R.string.entry_mapping_role_entry_uuid
    EntryFieldRole.LINK_REFS -> R.string.entry_mapping_role_link_refs
    EntryFieldRole.BOUND_RELATIONS -> R.string.entry_mapping_role_bound_relations
}

/** 降级类型计数行：语义名称资源 + 出现次数（门形态第一优先级）。 */
data class MappingDegradationRoleCount(
    val roleTitleRes: Int,
    val count: Int,
)

/** 明细行：条目标识 + 该条目上降级语义的名称资源（无值）。 */
data class MappingDegradationEntryLine(
    val entryTitle: String,
    val roleTitleRes: Int,
)

data class MappingDegradationSummary(
    val titleRes: Int,
    /** 门正文为复数资源：按 [degradedEntryCount] 取各语言的对应复数类别。 */
    val messagePluralsRes: Int,
    val degradedEntryCount: Int,
    val roleCounts: List<MappingDegradationRoleCount>,
    val entryLines: List<MappingDegradationEntryLine>,
    val overflowCount: Int,
) {
    /** 摘要承载的全部自由文本（R5 断言通道：只允许条目标识类文本，无字段值）。 */
    val freeTextContent: List<String>
        get() = entryLines.map(MappingDegradationEntryLine::entryTitle)
}

/**
 * 从降级报告构建摘要：按降级类型计数降序排列，明细封顶 [entryLineCap] 行，
 * 溢出数量单列。报告顺序保持稳定（同 (条目, 语义) 一行）。
 */
fun buildMappingDegradationSummary(
    report: MappingDegradationReport,
    entryLineCap: Int = MAPPING_DEGRADATION_ENTRY_LINE_CAP,
): MappingDegradationSummary {
    val degradations = report.degradations
    val roleCounts = degradations
        .groupBy(MappingDegradation::role)
        .map { (role, records) ->
            MappingDegradationRoleCount(
                roleTitleRes = entryFieldRoleTitleRes(role),
                count = records.size,
            )
        }
        .sortedWith(
            compareByDescending<MappingDegradationRoleCount> { it.count }
                .thenBy { it.roleTitleRes },
        )
    val entryLines = degradations.map { degradation ->
        MappingDegradationEntryLine(
            entryTitle = degradation.entryTitle,
            roleTitleRes = entryFieldRoleTitleRes(degradation.role),
        )
    }
    val cap = entryLineCap.coerceAtLeast(0)
    return MappingDegradationSummary(
        titleRes = R.string.entry_mapping_degradation_dialog_title,
        messagePluralsRes = R.plurals.entry_mapping_degradation_dialog_message,
        degradedEntryCount = degradations.map(MappingDegradation::entryId).distinct().size,
        roleCounts = roleCounts,
        entryLines = entryLines.take(cap),
        overflowCount = (entryLines.size - cap).coerceAtLeast(0),
    )
}
