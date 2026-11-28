package takagi.ru.monica.domain.entrymapping

/**
 * 条目字段映射注册中心（R1 唯一注册点）。构造注入注册列表，风格沿
 * `domain/provider/PasswordProviderRegistry`（本仓手工 DI，无独立单例）。
 *
 * 注册时强制两项完备性（R12）：
 * 1. 每个映射的声明覆盖全部 [EntryFieldRole]；
 * 2. 同一目标不重复注册。
 */
class EntryFieldMappingRegistry(mappings: List<VaultWriteMapping>) {

    private val byTarget: Map<VaultWriteTarget, VaultWriteMapping>

    init {
        val duplicated = mappings.groupBy { it.target }.filterValues { it.size > 1 }.keys
        require(duplicated.isEmpty()) { "目标格式重复注册: $duplicated" }
        mappings.forEach { mapping ->
            val missing = EntryFieldRole.entries.filterNot { mapping.declarations.containsKey(it) }
            require(missing.isEmpty()) {
                "映射 ${mapping.target} 未声明角色: $missing"
            }
            val unknown = mapping.declarations.keys - EntryFieldRole.entries.toSet()
            require(unknown.isEmpty()) { "映射 ${mapping.target} 声明了未知角色: $unknown" }
        }
        byTarget = mappings.associateBy { it.target }
    }

    /** 查询目标映射；未注册返回 null（调用方按目标接线语义处理）。 */
    fun mappingFor(target: VaultWriteTarget): VaultWriteMapping? = byTarget[target]

    /** 查询目标映射；未注册视为注册缺陷，抛出异常。 */
    fun requireMappingFor(target: VaultWriteTarget): VaultWriteMapping =
        requireNotNull(byTarget[target]) { "目标格式未注册: $target" }

    val registeredTargets: Set<VaultWriteTarget> get() = byTarget.keys
}
