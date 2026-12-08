package takagi.ru.monica.ui

import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.domain.entrymapping.BitwardenTarget
import takagi.ru.monica.domain.entrymapping.EntryFieldMappingRegistry
import takagi.ru.monica.domain.entrymapping.EntryFieldPresence
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.KeePassTarget
import takagi.ru.monica.domain.entrymapping.MappingDegradation
import takagi.ru.monica.domain.entrymapping.MappingDegradationReport
import takagi.ru.monica.domain.entrymapping.MdbxTarget
import takagi.ru.monica.domain.entrymapping.MonicaLocalTarget
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget

/**
 * 统一移动/复制目标 → 写目标库格式（U6）。目标路由的既有 `when` 分发（KTD-8 证据边界）
 * 保持原位，此处只做目标到注册中心 [VaultWriteTarget] 的映射，供降级报告按注册声明派生，
 * 不含任何按格式的转换分支。
 */
internal fun vaultWriteTargetFor(target: UnifiedMoveCategoryTarget): VaultWriteTarget = when (target) {
    UnifiedMoveCategoryTarget.Uncategorized,
    is UnifiedMoveCategoryTarget.MonicaCategory -> MonicaLocalTarget

    is UnifiedMoveCategoryTarget.KeePassDatabaseTarget,
    is UnifiedMoveCategoryTarget.KeePassGroupTarget -> KeePassTarget

    is UnifiedMoveCategoryTarget.MdbxDatabaseTarget,
    is UnifiedMoveCategoryTarget.MdbxFolderTarget -> MdbxTarget

    is UnifiedMoveCategoryTarget.BitwardenVaultTarget,
    is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> BitwardenTarget
}

/**
 * 复制漏斗降级报告收集（U6/R5，纯函数）：按注册中心对目标映射的声明，为已复制源条目
 * 派生 [MappingDegradationReport]。只收录 Notice 结局且语义在条目上实际出现（DeclaredDrop
 * 与 Channel 不进报告，见 KTD-1 收录准则）；记录只含条目 id/标题、角色与目标——结构上
 * 不携带任何字段值或密文（R5）。
 *
 * 侧表角色出现集合由调用方加载并入：
 * - CUSTOM_FIELD：源条目自定义字段行非空；
 * - PASSWORD_HISTORY：源条目历史行非空（KDBX 原库历史经 store 投影同样计入——复制不
 *   物化该历史，各目标按归位表维持 Notice；加载经
 *   `PasswordViewModel.getPasswordHistoryRowsForMappingReport`，本函数不触 DAO）。
 * 其余角色由 [EntryFieldPresence.modelRoles] 从公共模型列推导。
 *
 * [additionalNoticeRolesByEntry] 用于源侧专有、无法物化到目标的历史等语义：即使目标
 * 映射把该角色声明为通道，也只为实际受影响的源条目补 Notice，已存在的记录去重。
 *
 * 绑定关系边界（U6 首项核实结论）：BOUND_RELATIONS 的反向引用由移动前的只读预检
 * 统一阻断——上游跨库传输取全新 Room id，无法证明随迁关系完整时拒绝移动并保留源；
 * 复制路径不删源，仍按注册声明呈现提示。预检位于确认门之前，避免确认后才失败。
 *
 * 可见性 public：纯函数无 Android 依赖，domain 测试源集（独立编译模块）直接调用
 * （internal 对 test 模块不可见）；调用面仍限复制漏斗接线与测试。
 */
fun collectEntryMappingDegradationReport(
    registry: EntryFieldMappingRegistry,
    writeTarget: VaultWriteTarget,
    sources: List<PasswordEntry>,
    customFieldsBySource: Map<Long, List<CustomField>>,
    historyBySource: Map<Long, List<PasswordHistoryEntry>>,
    additionalNoticeRolesByEntry: Map<Long, Set<EntryFieldRole>> = emptyMap(),
): MappingDegradationReport {
    val mapping = registry.requireMappingFor(writeTarget)
    val presentRolesByEntry = sources.associate { entry ->
        val roles = EntryFieldPresence.modelRoles(entry).toMutableSet()
        if (!customFieldsBySource[entry.id].isNullOrEmpty()) {
            roles += EntryFieldRole.CUSTOM_FIELD
        }
        if (!historyBySource[entry.id].isNullOrEmpty()) {
            roles += EntryFieldRole.PASSWORD_HISTORY
        }
        entry.id to roles.toSet()
    }
    val declared = MappingDegradationReport.collect(
        mapping = mapping,
        target = writeTarget,
        entries = sources.map { it.id to it.title },
        presentRolesByEntry = presentRolesByEntry,
    )
    val additional = sources.flatMap { entry ->
        additionalNoticeRolesByEntry[entry.id].orEmpty().map { role ->
            MappingDegradation(entry.id, entry.title, role, writeTarget)
        }
    }
    val existing = declared.degradations.map { it.entryId to it.role }.toSet()
    return declared + MappingDegradationReport(additional.filter { (it.entryId to it.role) !in existing })
}
