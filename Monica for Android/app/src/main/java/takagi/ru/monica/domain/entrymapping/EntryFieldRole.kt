package takagi.ru.monica.domain.entrymapping

/**
 * 条目字段角色词汇表：以公共模型 [takagi.ru.monica.data.PasswordEntry] 为中心定义的
 * 语义级角色，是全部格式写出/读入映射的唯一分类来源（R14：不得并行新增第二套字段分类）。
 *
 * 每个角色携带最小可比性元数据（R3）：可比类型、多重性、是否有序。本主题只钉住元数据，
 * 不实现比较/diff 语义——完整比较契约随绑定主题按真实需求定型。
 */
enum class EntryFieldRole(
    val comparableType: ComparableType,
    val multiplicity: Multiplicity,
    val ordered: Boolean,
) {
    /** 标题。 */
    TITLE(ComparableType.TEXT, Multiplicity.SINGLE, ordered = false),

    /** 用户名 / 账号。 */
    USERNAME(ComparableType.TEXT, Multiplicity.SINGLE, ordered = false),

    /** 主密码（应用层密文形态）。 */
    PASSWORD(ComparableType.SECRET_TEXT, Multiplicity.SINGLE, ordered = false),

    /** 网址 / 应用包名入口（公共模型为单值 website；多 uri 为目标格式投影细节）。 */
    URL(ComparableType.TEXT, Multiplicity.SINGLE, ordered = false),

    /** 备注。 */
    NOTES(ComparableType.TEXT, Multiplicity.SINGLE, ordered = false),

    /** TOTP 验证器密钥（应用层密文形态）。 */
    TOTP(ComparableType.SECRET_TEXT, Multiplicity.SINGLE, ordered = false),

    /** 用户自定义字段（title/value/is_protected/sort_order 语义组）。 */
    CUSTOM_FIELD(ComparableType.TEXT, Multiplicity.LIST, ordered = true),

    /** 公共模型内容扩展组：email/phone/地址组/卡组/app 包名等。 */
    CONTENT_EXTENSIONS(ComparableType.TEXT, Multiplicity.LIST, ordered = true),

    /** 附件（二进制）。 */
    ATTACHMENT(ComparableType.BINARY, Multiplicity.LIST, ordered = true),

    /** 密码历史（按时间序，应用层密文行）。 */
    PASSWORD_HISTORY(ComparableType.SECRET_TEXT, Multiplicity.LIST, ordered = true),

    /** SSH 密钥（含私钥材料）。 */
    SSH_KEY(ComparableType.SECRET_TEXT, Multiplicity.SINGLE, ordered = false),

    /** WIFI 元数据（JSON）。 */
    WIFI_METADATA(ComparableType.JSON, Multiplicity.SINGLE, ordered = false),

    /** SSO 提供方。 */
    SSO_PROVIDER(ComparableType.TEXT, Multiplicity.SINGLE, ordered = false),

    /** 条目上的 Passkey 绑定（JSON 列表）。 */
    PASSKEY_BINDING(ComparableType.JSON, Multiplicity.LIST, ordered = false),

    /** 自定义图标（类型 + 值）。 */
    ICON(ComparableType.TEXT, Multiplicity.SINGLE, ordered = false),

    /** 收藏标记。 */
    FAVORITE(ComparableType.BOOLEAN, Multiplicity.SINGLE, ordered = false),

    /** 排序值。 */
    SORT_ORDER(ComparableType.NUMBER, Multiplicity.SINGLE, ordered = false),

    /** 归档标记。 */
    ARCHIVED(ComparableType.BOOLEAN, Multiplicity.SINGLE, ordered = false),

    /** 分类（目标域语义：写入目标投影，不作为跨格式字段通道）。 */
    CATEGORY(ComparableType.IDENTIFIER, Multiplicity.SINGLE, ordered = false),

    /** 条目原生标识（UUID / entry id）。 */
    ENTRY_UUID(ComparableType.IDENTIFIER, Multiplicity.SINGLE, ordered = false),

    /** 条目链接引用（SSO 引用条目、绑定笔记）。 */
    LINK_REFS(ComparableType.IDENTIFIER, Multiplicity.LIST, ordered = false),

    /** 绑定关系反向引用（SecureItem/Passkey 的 boundPasswordId 语义）。 */
    BOUND_RELATIONS(ComparableType.IDENTIFIER, Multiplicity.LIST, ordered = false),
    ;

    init {
        require(!(multiplicity == Multiplicity.SINGLE && ordered)) {
            "EntryFieldRole.$name: 单值角色不能声明有序（ordered 只对 LIST 有意义）"
        }
    }
}

/** 可比类型：绑定主题的字段级比较将以此为准（本主题只声明、不实现比较）。 */
enum class ComparableType {
    TEXT,
    SECRET_TEXT,
    JSON,
    BINARY,
    BOOLEAN,
    NUMBER,
    DATETIME,
    IDENTIFIER,
}

/** 多重性。 */
enum class Multiplicity {
    SINGLE,
    LIST,
}
