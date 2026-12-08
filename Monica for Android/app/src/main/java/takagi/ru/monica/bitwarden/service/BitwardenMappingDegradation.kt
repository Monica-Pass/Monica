package takagi.ru.monica.bitwarden.service

import takagi.ru.monica.domain.entrymapping.MappingDegradation

/**
 * Bitwarden 写出映射的降级记录汇出接口（U5）：在服务层跳过/降级点被咨询，
 * 汇出 [MappingDegradation] 记录——记录结构上只含条目标识、标题、角色与目标
 * （[MappingDegradation]），不含任何附件文件名、字段值、密文或密钥材料。
 * vaultId 与 phase 仅用于路由到当前同步尝试，不属于记录内容。
 *
 * 收录准则见 domain `MappingDegradationReport`（仅 Notice 结局进报告）。
 * 当前服务侧挂点：附件门禁跳过（CipherUploadProcessor，行为保留、只补记录）；
 * BitwardenRepository 默认将其汇入现有 BitwardenSyncIssues 内存问题报告。
 * 密码条目复制漏斗（ui/password 的 premium 门禁）属 U6/U7 范围，接线见挂点注释。
 */
fun interface BitwardenMappingDegradationSink {
    fun onDegradation(vaultId: Long, phase: SyncIssuePhase, record: MappingDegradation)
}
