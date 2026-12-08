package takagi.ru.monica.domain.entrymapping

/**
 * 条目字段映射注册中心（R1 唯一注册点）。构造注入注册列表，风格沿
 * `domain/provider/PasswordProviderRegistry`（本仓手工 DI，无独立单例）。
 *
 * 注册时强制两项完备性（R12）：
 * 1. 每个映射的声明覆盖全部 [EntryFieldRole]；
 * 2. 同一目标与写通道不重复注册。
 */
class EntryFieldMappingRegistry(mappings: List<VaultWriteMapping>) {

    private val byTargetAndRoute: Map<Pair<VaultWriteTarget, VaultWriteRoute>, VaultWriteMapping>

    init {
        val duplicated = mappings.groupBy { it.target to it.route }.filterValues { it.size > 1 }.keys
        require(duplicated.isEmpty()) { "目标格式与写通道重复注册: $duplicated" }
        mappings.forEach { mapping ->
            val missing = EntryFieldRole.entries.filterNot { mapping.declarations.containsKey(it) }
            require(missing.isEmpty()) {
                "映射 ${mapping.target}/${mapping.route} 未声明角色: $missing"
            }
            val unknown = mapping.declarations.keys - EntryFieldRole.entries.toSet()
            require(unknown.isEmpty()) { "映射 ${mapping.target}/${mapping.route} 声明了未知角色: $unknown" }
        }
        byTargetAndRoute = mappings.associateBy { it.target to it.route }
    }

    /** 查询目标与写通道映射；未注册返回 null（调用方按目标接线语义处理）。 */
    fun mappingFor(target: VaultWriteTarget, route: VaultWriteRoute = DefaultWriteRoute): VaultWriteMapping? =
        byTargetAndRoute[target to route]

    /** 查询目标与写通道映射；未注册视为注册缺陷，抛出异常。 */
    fun requireMappingFor(target: VaultWriteTarget, route: VaultWriteRoute = DefaultWriteRoute): VaultWriteMapping =
        requireNotNull(byTargetAndRoute[target to route]) { "目标格式与写通道未注册: $target/$route" }

    /** 目标已注册的写通道；未注册目标返回空集合。 */
    fun routesFor(target: VaultWriteTarget): Set<VaultWriteRoute> =
        byTargetAndRoute.keys.filter { it.first == target }.map { it.second }.toSet()

    /** 已注册目标按格式去重，不因同一目标存在多个写通道而扩张。 */
    val registeredTargets: Set<VaultWriteTarget> get() = byTargetAndRoute.keys.map { it.first }.toSet()
}
