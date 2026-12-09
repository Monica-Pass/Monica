package takagi.ru.monica.domain.entrymapping

/**
 * 降级记录与报告（R5）：每条记录只含条目标识、角色与目标——结构上不携带
 * 字段值、密文或密钥材料；呈现层（U7）仅引用语义名称/字段名/条目标识。
 *
 * 收录准则（KTD-1）：报告只收录 [FieldOutcome.Notice] 结局；
 * [FieldOutcome.DeclaredDrop] 仅作注册声明，不进报告、不触发删源前确认门。
 */
data class MappingDegradation(
    val entryId: Long,
    val entryTitle: String,
    val role: EntryFieldRole,
    val target: VaultWriteTarget,
)

data class MappingDegradationReport(val degradations: List<MappingDegradation>, val reviewingBoundNotes: Boolean = false) {

    val isEmpty: Boolean get() = degradations.isEmpty()

    /** 报告涉及的去重条目数（呈现层计数口径：条目标识去重）。 */
    val distinctEntryCount: Int get() = degradations.map(MappingDegradation::entryId).distinct().size

    operator fun plus(other: MappingDegradationReport): MappingDegradationReport =
        MappingDegradationReport(degradations + other.degradations)

    companion object {
        val EMPTY = MappingDegradationReport(emptyList())

        /**
         * 按映射声明收集降级记录：仅 [FieldOutcome.Notice] 结局且语义在条目上实际出现时收录。
         *
         * @param presentRoles 条目上实际出现的角色集合（模型列角色经
         * [EntryFieldPresence.modelRoles] 推导，侧表角色由调用方并入）。
         */
        fun collect(
            mapping: VaultWriteMapping,
            target: VaultWriteTarget,
            entries: List<takagi.ru.monica.data.PasswordEntry>,
            presentRolesByEntry: Map<Long, Set<EntryFieldRole>>,
        ): MappingDegradationReport {
            val records = entries.flatMap { entry ->
                val present = presentRolesByEntry[entry.id].orEmpty()
                present.mapNotNull { role ->
                    when (mapping.outcome(role, entry)) {
                        is FieldOutcome.Channel, FieldOutcome.DeclaredDrop -> null
                        FieldOutcome.Notice -> MappingDegradation(entry.id, entry.title, role, target)
                    }
                }
            }
            return MappingDegradationReport(records)
        }
    }
}

/**
 * 公共模型列 → 角色出现集合的纯函数推导；侧表语义（自定义字段、历史、附件）
 * 不在模型上，由调用方按实际存在并入。
 */
object EntryFieldPresence {

    /** 从 [entry] 的模型列推导出现的角色集合。 */
    fun modelRoles(entry: takagi.ru.monica.data.PasswordEntry): Set<EntryFieldRole> {
        val roles = mutableSetOf<EntryFieldRole>()
        if (entry.title.isNotBlank()) roles += EntryFieldRole.TITLE
        if (entry.username.isNotBlank()) roles += EntryFieldRole.USERNAME
        if (entry.password.isNotBlank()) roles += EntryFieldRole.PASSWORD
        if (entry.website.isNotBlank()) roles += EntryFieldRole.URL
        if (entry.notes.isNotBlank()) roles += EntryFieldRole.NOTES
        if (entry.authenticatorKey.isNotBlank()) roles += EntryFieldRole.TOTP
        if (entry.sshKeyData.isNotBlank()) roles += EntryFieldRole.SSH_KEY
        if (entry.wifiMetadata.isNotBlank()) roles += EntryFieldRole.WIFI_METADATA
        if (entry.passkeyBindings.isNotBlank()) roles += EntryFieldRole.PASSKEY_BINDING
        if (entry.ssoProvider.isNotBlank()) roles += EntryFieldRole.SSO_PROVIDER
        if (entry.customIconType != "NONE") roles += EntryFieldRole.ICON
        if (entry.isFavorite) roles += EntryFieldRole.FAVORITE
        roles += EntryFieldRole.SORT_ORDER
        if (entry.isArchived) roles += EntryFieldRole.ARCHIVED
        roles += EntryFieldRole.CATEGORY
        roles += EntryFieldRole.ENTRY_UUID
        if (entry.ssoRefEntryId != null || entry.boundNoteId != null) {
            roles += EntryFieldRole.LINK_REFS
        }
        return roles
    }
}
