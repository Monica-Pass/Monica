package takagi.ru.monica.domain.entrymapping

/**
 * 单个目标格式与写通道的写出映射声明：逐角色 [FieldOutcome]（R1 写出组 + 降级规则声明）。
 *
 * 声明必须覆盖全部 [EntryFieldRole]——注册中心在注册时强制（R12）。
 * 各格式映射声明文件驻各自格式包（keepass/、repository/、bitwarden/service/）；
 * Monica 本地映射因无格式依赖驻本包。实现只做声明，不承载转换执行。
 */
interface VaultWriteMapping {
    val target: VaultWriteTarget

    /** 写通道；未显式声明时沿用既有 [DefaultWriteRoute]。 */
    val route: VaultWriteRoute get() = DefaultWriteRoute

    /** 逐角色结局声明，键必须为 [EntryFieldRole].entries 全集。 */
    val declarations: Map<EntryFieldRole, FieldOutcome>

    /** Some channels depend on the concrete representation, e.g. a Unicode icon vs a local file. */
    fun outcome(role: EntryFieldRole, entry: takagi.ru.monica.data.PasswordEntry): FieldOutcome = outcome(role)

    /** 查询角色结局；未声明即注册缺陷，直接失败而非静默兜底。 */
    fun outcome(role: EntryFieldRole): FieldOutcome = declarations.getValue(role)
}

/**
 * 暂定的读向映射扩展位（R2）：本主题零实现、不注册；签名不冻结，
 * 绑定主题启动时按真实读需求校验或重塑，写出方向不因读向重塑而返工。
 */
interface VaultReadMapping {
    val target: VaultWriteTarget

    /** 暂定签名：读向结局声明。绑定主题启动前不产生任何实现。 */
    val readDeclarations: Map<EntryFieldRole, FieldOutcome>
}
