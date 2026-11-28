package takagi.ru.monica.domain.entrymapping

/**
 * 字段结局：某角色在某目标格式映射上的声明结局（R12 的三分口径）。
 *
 * - [Channel]：进入目标格式的明确通道。
 * - [Notice]：目标格式无通道或本次不写，运行时以降级记录提示用户
 *   （仅语义名称/字段名/条目标识，无值；见 [MappingDegradationReport]）。
 * - [DeclaredDrop]：注册级显式声明的提示性丢弃/固有语义，不进降级报告、
 *   不触发删源前确认门（收录准则见 KTD-1）——保留给零用户可见损失或复制固有语义。
 */
sealed interface FieldOutcome {
    /**
     * @param fieldKey 目标格式侧的通道键（格式拼写由各格式映射声明文件承载，
     * domain 包不出现任何格式拼写）。
     * @param protection 通道对值的保护语义。
     */
    data class Channel(
        val fieldKey: String,
        val protection: Protection,
    ) : FieldOutcome

    /** 提示性降级：运行时进入 [MappingDegradationReport]。 */
    data object Notice : FieldOutcome

    /** 显式声明的丢弃/固有语义：仅注册声明，不产生用户提示。 */
    data object DeclaredDrop : FieldOutcome
}

/** 通道对值的保护语义。 */
enum class Protection {
    /** 原样承载，通道自身不加保护。 */
    PLAINTEXT,

    /** 携带显示级保护位（如 is_protected / 隐藏字段标志），加密责任在存储层。 */
    PROTECTED,

    /** 通道出口即为加密/受保护形态。 */
    ENCRYPTED,
}
