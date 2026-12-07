package design.monica.details.model

import androidx.compose.runtime.Immutable

enum class ScenarioId(
    val key: String,
    val labelZh: String,
    val shortLabelZh: String,
    val categoryZh: String,
) {
    LOGIN("login", "常规登录凭据", "普通登录", "网站登录"),
    MULTI("multi", "多账号项目", "多账号", "账号组"),
    KEEPASS("keepass", "KeePass 原生条目", "KeePass", "KDBX 原生"),
    BITWARDEN("bitwarden", "Bitwarden 同步条目", "Bitwarden", "云端库"),
    WIFI("wifi", "无线网络配置", "Wi-Fi", "无线网络"),
    API("api", "API 访问令牌", "API 令牌", "开发凭据"),
    SSH("ssh", "SSH 密钥对", "SSH 密钥", "终端密钥"),
    PASSKEY("passkey", "通行密钥", "Passkey", "无密码认证");

    companion object {
        fun fromKey(raw: String?): ScenarioId {
            val normalized = raw?.trim()?.lowercase()
            return entries.firstOrNull { it.key == normalized } ?: LOGIN
        }
    }
}

enum class DesignVariant(
    val index: Int,
    val nameZh: String,
    val nameEn: String,
    val taglineZh: String,
    val summaryZh: String,
) {
    ATELIER_CAPSULE(
        index = 0,
        nameZh = "星匣",
        nameEn = "Atelier Capsule",
        taglineZh = "温润雕塑感 · 双色凭据胶囊 · 悬浮底栏",
        summaryZh = "有机多边形徽章、温润鸢尾色调、双层凭据胶囊与悬浮胶囊操作栏。",
    ),
    PRISM_DECK(
        index = 1,
        nameZh = "棱镜",
        nameEn = "Prism Deck",
        taglineZh = "双列 Bento 仪表 · 分裂操作顶栏 · 高对比线框",
        summaryZh = "青灰矿物色系、沉浸顶栏分裂按钮、双列关键指标模块与可折叠技术面板。",
    ),
    FOLIO_SHEET(
        index = 2,
        nameZh = "折页",
        nameEn = "Folio Sheet",
        taglineZh = "饱和色画布 · 叠层圆角折页 · 编排式清单",
        summaryZh = "深海钴蓝顶幕叠接暖白折页纸面、首屏快捷操作条、通栏键值的轻盈阅读感。",
    ),
    OBSIDIAN_VAULT(
        index = 3,
        nameZh = "密匣",
        nameEn = "Obsidian Vault",
        taglineZh = "森系高反差密文舱 · 模块导航芯片 · 底部命令栏",
        summaryZh = "冷冽森绿质感、独立反色密文视窗、快速分段导航芯片与底部全宽编辑命令栏。",
    );

    companion object {
        fun fromIndex(index: Int): DesignVariant? = entries.firstOrNull { it.index == index }
    }
}

enum class PasswordStrengthLevel(val labelZh: String, val score: Float) {
    STRONG("强", 0.92f),
    GOOD("良好", 0.72f),
    FAIR("一般", 0.48f),
}

@Immutable
data class TotpFixture(
    val codeFormatted: String,
    val remainingSeconds: Int,
    val periodSeconds: Int = 30,
    val issuer: String,
    val accountLabel: String,
    val algorithm: String = "SHA-1 · 6 位",
)

@Immutable
data class AccountCredentialFixture(
    val id: String,
    val label: String,
    val roleTag: String,
    val username: String,
    val emailAlias: String? = null,
    val password: String,
    val strength: PasswordStrengthLevel,
    val entropyBits: Int,
    val passwordAgeLabel: String,
    val totp: TotpFixture? = null,
    val storageLabel: String,
    val lastUsedLabel: String,
)

@Immutable
data class CustomFieldFixture(
    val id: String,
    val label: String,
    val value: String,
    val isProtected: Boolean = false,
    val kindTag: String? = null,
)

@Immutable
data class AttachmentFixture(
    val id: String,
    val fileName: String,
    val sizeLabel: String,
    val mimeLabel: String,
    val shaShort: String,
)

@Immutable
data class HistoryRevisionFixture(
    val versionIndex: Int,
    val timestampLabel: String,
    val summary: String,
    val changedFields: List<String>,
    val previousSecretPreview: String,
)

@Immutable
data class UriMatchFixture(
    val uri: String,
    val matchModeLabel: String,
    val isDefault: Boolean = false,
)

@Immutable
data class WifiDetailFixture(
    val ssid: String,
    val securityProtocol: String,
    val securityLevelTag: String,
    val passphrase: String,
    val isHidden: Boolean,
    val bandAndChannel: String,
    val gatewayIp: String,
    val qrPayload: String,
    val routerAdminNote: String,
)

@Immutable
data class ApiTokenDetailFixture(
    val provider: String,
    val environment: String,
    val apiBaseUrl: String,
    val tokenPrefix: String,
    val tokenSecret: String,
    val scopes: List<String>,
    val expiresLabel: String,
    val rateLimitLabel: String,
    val curlExample: String,
)

@Immutable
data class SshKeyDetailFixture(
    val algorithm: String,
    val keyBits: Int,
    val fingerprintSha256: String,
    val hasPassphrase: Boolean,
    val passphrase: String,
    val publicKeyOpenSsh: String,
    val privateKeyOpenSsh: String,
    val comment: String,
    val hostTargets: List<String>,
    val sshConfigSnippet: String,
)

@Immutable
data class PasskeyDetailFixture(
    val rpName: String,
    val rpId: String,
    val userDisplayName: String,
    val userName: String,
    val boundPasswordTitle: String,
    val boundPasswordSubtitle: String,
    val credentialId: String,
    val aaguid: String,
    val transports: List<String>,
    val portabilityLabel: String,
    val backupStateLabel: String,
    val discoverableLabel: String,
    val userVerificationLabel: String,
    val useCount: Int,
    val lastUsedLabel: String,
    val createdAtLabel: String,
)

@Immutable
data class BitwardenMetaFixture(
    val accountEmail: String,
    val serverLabel: String,
    val folderPath: String,
    val collectionLabel: String,
    val requiresReprompt: Boolean,
    val uris: List<UriMatchFixture>,
    val cipherId: String,
    val revisionDate: String,
    val syncStatusLabel: String,
)

@Immutable
data class KeePassMetaFixture(
    val databaseFile: String,
    val groupPath: String,
    val entryUuid: String,
    val kdfLabel: String,
    val autoTypeSequence: String,
    val referenceLink: String,
    val expiresLabel: String,
)

@Immutable
data class StorageMetaFixture(
    val sourceKind: String,
    val vaultName: String,
    val folderOrPath: String,
    val syncState: String,
)

@Immutable
data class DetailFixture(
    val scenario: ScenarioId,
    val title: String,
    val subtitle: String,
    val brandMonogram: String,
    val initialFavorite: Boolean,
    val categoryBadges: List<String>,
    val accounts: List<AccountCredentialFixture>,
    val websites: List<String> = emptyList(),
    val linkedApps: List<String> = emptyList(),
    val customFields: List<CustomFieldFixture> = emptyList(),
    val attachments: List<AttachmentFixture> = emptyList(),
    val history: List<HistoryRevisionFixture> = emptyList(),
    val notes: String = "",
    val storage: StorageMetaFixture,
    val createdAt: String,
    val updatedAt: String,
    val bitwardenMeta: BitwardenMetaFixture? = null,
    val keepassMeta: KeePassMetaFixture? = null,
    val wifiDetail: WifiDetailFixture? = null,
    val apiTokenDetail: ApiTokenDetailFixture? = null,
    val sshKeyDetail: SshKeyDetailFixture? = null,
    val passkeyDetail: PasskeyDetailFixture? = null,
)

object DetailFixtures {
    fun forScenario(scenario: ScenarioId): DetailFixture = when (scenario) {
        ScenarioId.LOGIN -> ordinaryLogin
        ScenarioId.MULTI -> multiAccountLogin
        ScenarioId.KEEPASS -> keepassNative
        ScenarioId.BITWARDEN -> bitwardenLogin
        ScenarioId.WIFI -> wifiNetwork
        ScenarioId.API -> apiToken
        ScenarioId.SSH -> sshKey
        ScenarioId.PASSKEY -> passkeyEntry
    }

    val all: List<DetailFixture> = ScenarioId.entries.map(::forScenario)

    private val ordinaryLogin = DetailFixture(
        scenario = ScenarioId.LOGIN,
        title = "GitForge 代码托管",
        subtitle = "code.example.com",
        brandMonogram = "GF",
        initialFavorite = true,
        categoryBadges = listOf("开发工具", "已启用 2FA", "自动填充"),
        accounts = listOf(
            AccountCredentialFixture(
                id = "gf-main",
                label = "主账号",
                roleTag = "维护者",
                username = "lin.chen@example.com",
                emailAlias = "linchen-dev",
                password = "K9#mV2!qL8x@Rp4\$Tn7w",
                strength = PasswordStrengthLevel.STRONG,
                entropyBits = 114,
                passwordAgeLabel = "42 天前更新",
                totp = TotpFixture(
                    codeFormatted = "482 917",
                    remainingSeconds = 19,
                    periodSeconds = 30,
                    issuer = "GitForge",
                    accountLabel = "lin.chen@example.com",
                ),
                storageLabel = "Monica 本地加密库",
                lastUsedLabel = "今天 09:42",
            ),
        ),
        websites = listOf(
            "https://code.example.com/login",
            "https://sso.code.example.com",
        ),
        linkedApps = listOf(
            "GitForge 移动端 · com.example.gitforge",
        ),
        customFields = listOf(
            CustomFieldFixture("cf1", "应急恢复码 #1", "GF-8821-XK94-M20P", isProtected = true, kindTag = "隐藏"),
            CustomFieldFixture("cf2", "GPG 签名指纹", "4E9A 77C1 B024 881D 9F30", isProtected = false, kindTag = "文本"),
            CustomFieldFixture("cf3", "SSH 端口转发", "ssh.code.example.com:443", isProtected = false, kindTag = "文本"),
        ),
        history = listOf(
            HistoryRevisionFixture(
                versionIndex = 2,
                timestampLabel = "2026-10-27 21:14",
                summary = "例行轮换主密码并绑定新 2FA 密钥",
                changedFields = listOf("密码", "两步验证"),
                previousSecretPreview = "rT4@pN8#vK2!mQ9x",
            ),
            HistoryRevisionFixture(
                versionIndex = 1,
                timestampLabel = "2026-06-12 10:05",
                summary = "初始导入自本地备份",
                changedFields = listOf("账号", "密码", "网址"),
                previousSecretPreview = "mX7!cL2#wP5@zN8v",
            ),
        ),
        notes = "用于日常仓库推送与发版审批。\n已绑定硬件密钥作为备用二次验证，切勿在公用终端勾选保持登录。\n每月 1 日自动核对部署令牌有效期。",
        storage = StorageMetaFixture(
            sourceKind = "Monica 本地库",
            vaultName = "个人主力库",
            folderOrPath = "开发与运维 / 代码托管",
            syncState = "本地加密 · WebDAV 已备份",
        ),
        createdAt = "2025-04-18 14:22",
        updatedAt = "2026-10-27 21:14",
    )

    private val multiAccountLogin = DetailFixture(
        scenario = ScenarioId.MULTI,
        title = "云帆协作空间",
        subtitle = "workspace.example.com",
        brandMonogram = "YF",
        initialFavorite = true,
        categoryBadges = listOf("3 个账号", "企业协作", "多库合并"),
        accounts = listOf(
            AccountCredentialFixture(
                id = "yf-dev",
                label = "个人研发",
                roleTag = "主力账号",
                username = "chen.lin@example.com",
                emailAlias = "工号 E-2048",
                password = "W7\$pK9!nM3@xR5#vQ2dL",
                strength = PasswordStrengthLevel.STRONG,
                entropyBits = 118,
                passwordAgeLabel = "18 天前更新",
                totp = TotpFixture(
                    codeFormatted = "619 043",
                    remainingSeconds = 23,
                    periodSeconds = 30,
                    issuer = "YunFan SSO",
                    accountLabel = "chen.lin@example.com",
                ),
                storageLabel = "Monica 本地库",
                lastUsedLabel = "刚刚使用",
            ),
            AccountCredentialFixture(
                id = "yf-admin",
                label = "租户管理",
                roleTag = "管理员",
                username = "ops-admin@corp.example.com",
                emailAlias = "特权审计组",
                password = "H4%zT8&cB2*fN6!wP9#mJ3q",
                strength = PasswordStrengthLevel.STRONG,
                entropyBits = 132,
                passwordAgeLabel = "9 天前更新",
                totp = TotpFixture(
                    codeFormatted = "905 728",
                    remainingSeconds = 11,
                    periodSeconds = 30,
                    issuer = "YunFan Admin",
                    accountLabel = "ops-admin@corp.example.com",
                ),
                storageLabel = "WorkOps.kdbx",
                lastUsedLabel = "昨天 17:30",
            ),
            AccountCredentialFixture(
                id = "yf-qa",
                label = "测试只读",
                roleTag = "沙箱",
                username = "qa-bot-03@staging.example.com",
                emailAlias = "CI 预览环境",
                password = "Staging#2026!ReadOnly9",
                strength = PasswordStrengthLevel.GOOD,
                entropyBits = 84,
                passwordAgeLabel = "75 天前更新",
                totp = null,
                storageLabel = "Monica 本地库",
                lastUsedLabel = "3 天前",
            ),
        ),
        websites = listOf(
            "https://workspace.example.com",
            "https://admin.workspace.example.com",
            "https://staging.workspace.example.com",
        ),
        linkedApps = listOf(
            "云帆客户端 · com.example.yunfan",
            "云帆审批 · com.example.yunfan.approve",
        ),
        customFields = listOf(
            CustomFieldFixture("m1", "企业租户代码", "YF-CN-SH-0192", isProtected = false, kindTag = "共享"),
            CustomFieldFixture("m2", "SSO 回调域", "auth.corp.example.com", isProtected = false, kindTag = "共享"),
            CustomFieldFixture("m3", "审批安全口令", "8492-3107", isProtected = true, kindTag = "隐藏"),
        ),
        notes = "同一项目下按身份区分三个独立凭据：\n1. 个人研发用于日常文档与任务看板；\n2. 租户管理仅用于权限变更与账单导出，存放于独立 KDBX 库；\n3. 测试只读用于回归验证，不含敏感数据权限。",
        storage = StorageMetaFixture(
            sourceKind = "多库关联项目",
            vaultName = "个人主力库 + WorkOps.kdbx",
            folderOrPath = "办公协作 / 云帆",
            syncState = "3 条凭据均已校验",
        ),
        createdAt = "2024-11-03 09:15",
        updatedAt = "2026-11-29 18:40",
    )

    private val keepassNative = DetailFixture(
        scenario = ScenarioId.KEEPASS,
        title = "生产堡垒机总控",
        subtitle = "bastion-eu.example.net",
        brandMonogram = "KP",
        initialFavorite = false,
        categoryBadges = listOf("KDBX 4.1", "3 个附件", "4 条历史"),
        accounts = listOf(
            AccountCredentialFixture(
                id = "kp-bastion",
                label = "原生条目",
                roleTag = "Argon2id",
                username = "sre-lead",
                emailAlias = "UID 1042 · wheel",
                password = "P8!vX4#mK9@nL2\$cR7^bW5q",
                strength = PasswordStrengthLevel.STRONG,
                entropyBits = 136,
                passwordAgeLabel = "14 天前轮换",
                totp = TotpFixture(
                    codeFormatted = "731 504",
                    remainingSeconds = 26,
                    periodSeconds = 30,
                    issuer = "Bastion-EU",
                    accountLabel = "sre-lead@ops",
                    algorithm = "SHA-256 · 6 位",
                ),
                storageLabel = "WorkOps.kdbx",
                lastUsedLabel = "今天 08:15",
            ),
        ),
        websites = listOf(
            "https://bastion-eu.example.net:8443",
            "https://status.example.net/eu-central",
        ),
        customFields = listOf(
            CustomFieldFixture("k1", "紧急解锁口令", "EMG-7741-ALPHA-902", isProtected = true, kindTag = "受保护"),
            CustomFieldFixture("k2", "硬件卡槽 PIN", "694208", isProtected = true, kindTag = "受保护"),
            CustomFieldFixture("k3", "机房可用区", "eu-central-1b · 机柜 R14", isProtected = false, kindTag = "原生字段"),
            CustomFieldFixture("k4", "自动输入模板", "{USERNAME}{TAB}{PASSWORD}{ENTER}{DELAY 800}{TOTP}{ENTER}", isProtected = false, kindTag = "Auto-Type"),
            CustomFieldFixture("k5", "关联密码引用", "{REF:P@I:9F3A4C108E2B4D71A602119C4B5E8D01}", isProtected = false, kindTag = "REF 引用"),
        ),
        attachments = listOf(
            AttachmentFixture("a1", "eu-bastion-root-ca.pem", "4.2 KB", "PEM 证书", "sha256:9f2a…71c0"),
            AttachmentFixture("a2", "emergency-recovery-codes.txt", "1.1 KB", "纯文本", "sha256:4b8e…09d4"),
            AttachmentFixture("a3", "network-runbook-2026.pdf", "318 KB", "PDF 文档", "sha256:c17d…a35f"),
        ),
        history = listOf(
            HistoryRevisionFixture(
                versionIndex = 4,
                timestampLabel = "2026-11-24 22:32",
                summary = "轮换季度堡垒机主密码并更新根证书附件",
                changedFields = listOf("密码", "附件 eu-bastion-root-ca.pem"),
                previousSecretPreview = "N3@kR7!pV5#tM2\$wL8x",
            ),
            HistoryRevisionFixture(
                versionIndex = 3,
                timestampLabel = "2026-08-30 19:08",
                summary = "升级 TOTP 算法至 SHA-256 并补充自动输入延迟",
                changedFields = listOf("TOTP 密钥", "自动输入模板"),
                previousSecretPreview = "B9#fH2!qX6@zP4\$jK1v",
            ),
            HistoryRevisionFixture(
                versionIndex = 2,
                timestampLabel = "2026-05-11 11:45",
                summary = "新增机柜可用区字段与故障手册",
                changedFields = listOf("自定义字段", "附件 network-runbook-2026.pdf"),
                previousSecretPreview = "B9#fH2!qX6@zP4\$jK1v",
            ),
            HistoryRevisionFixture(
                versionIndex = 1,
                timestampLabel = "2025-12-04 16:20",
                summary = "在 KeePassXC 创建初始条目",
                changedFields = listOf("全部基础字段"),
                previousSecretPreview = "V2\$cD8#mW4!rN9@pT6y",
            ),
        ),
        notes = "所有修改直接写回原 KDBX 文件，完整保留未知自定义属性、字段保护位、二进制附件与原生修订历史。\n维护窗口为每周三 02:00–04:00 UTC，登录前需先确认跳板机指纹一致。",
        storage = StorageMetaFixture(
            sourceKind = "KeePass 原生库",
            vaultName = "WorkOps.kdbx",
            folderOrPath = "/基础设施/生产网关",
            syncState = "本地直写 · 版本修订 #148",
        ),
        keepassMeta = KeePassMetaFixture(
            databaseFile = "WorkOps.kdbx (KDBX 4.1)",
            groupPath = "/基础设施/生产网关",
            entryUuid = "6B29FC40-CA47-1067-B31D-00DD010662DA",
            kdfLabel = "Argon2id · 64 MiB · 6 轮 · 2 线程",
            autoTypeSequence = "{USERNAME}{TAB}{PASSWORD}{ENTER}",
            referenceLink = "{REF:P@I:9F3A4C108E2B4D71A602119C4B5E8D01}",
            expiresLabel = "2027-03-01 00:00 到期提醒",
        ),
        createdAt = "2025-12-04 16:20",
        updatedAt = "2026-11-24 22:32",
    )

    private val bitwardenLogin = DetailFixture(
        scenario = ScenarioId.BITWARDEN,
        title = "星云财务结算门户",
        subtitle = "billing.acme.example",
        brandMonogram = "BW",
        initialFavorite = true,
        categoryBadges = listOf("Bitwarden", "需二次验证", "4 条 URI"),
        accounts = listOf(
            AccountCredentialFixture(
                id = "bw-finance",
                label = "财务主账号",
                roleTag = "Reprompt 保护",
                username = "finance.ops@acme.example",
                emailAlias = "部门代码 FIN-08",
                password = "Q5@mN8#vT2!kP9\$xR4wL",
                strength = PasswordStrengthLevel.STRONG,
                entropyBits = 112,
                passwordAgeLabel = "27 天前同步",
                totp = TotpFixture(
                    codeFormatted = "204 861",
                    remainingSeconds = 14,
                    periodSeconds = 30,
                    issuer = "Acme Billing",
                    accountLabel = "finance.ops@acme.example",
                ),
                storageLabel = "Bitwarden · 欧洲节点",
                lastUsedLabel = "昨天 15:10",
            ),
        ),
        websites = listOf(
            "https://billing.acme.example/portal/signin",
            "https://invoice.acme.example",
            "^https://[a-z0-9-]+\\.pay\\.acme\\.example/auth$",
            "https://sandbox.acme.example/demo",
        ),
        customFields = listOf(
            CustomFieldFixture("bw1", "企业税号校验码", "ACME-9131-0048-772X", isProtected = true, kindTag = "隐藏字段"),
            CustomFieldFixture("bw2", "成本中心编号", "CC-4020-APAC", isProtected = false, kindTag = "文本字段"),
            CustomFieldFixture("bw3", "启用审批邮件通知", "已开启 (true)", isProtected = false, kindTag = "布尔值"),
            CustomFieldFixture("bw4", "联动用户名字段", "已绑定 → 用户名", isProtected = false, kindTag = "Linked"),
        ),
        history = listOf(
            HistoryRevisionFixture(
                versionIndex = 3,
                timestampLabel = "2026-11-11 10:28",
                summary = "远端密码历史记录（Bitwarden 同步）",
                changedFields = listOf("密码"),
                previousSecretPreview = "F2!pK7@xL9#mN4\$cV8t",
            ),
            HistoryRevisionFixture(
                versionIndex = 2,
                timestampLabel = "2026-07-02 16:50",
                summary = "远端密码历史记录（Bitwarden 同步）",
                changedFields = listOf("密码", "URI 匹配规则"),
                previousSecretPreview = "T8#wR3!bN6@qM2\$yK5v",
            ),
        ),
        notes = "本条目已开启「主密码二次确认 (Master Password Reprompt)」，查看密文或自动填充前须重新核验身份。\n对公打款审批单请同步归档至季度财务文件夹。",
        storage = StorageMetaFixture(
            sourceKind = "Bitwarden 云端库",
            vaultName = "finance@example.com (EU)",
            folderOrPath = "企业财务 / 对公结算",
            syncState = "已同步 · 5 分钟前",
        ),
        bitwardenMeta = BitwardenMetaFixture(
            accountEmail = "finance@example.com",
            serverLabel = "vault.eu.example.org (自托管)",
            folderPath = "企业财务 / 对公结算",
            collectionLabel = "财务合规组 · 只写审计",
            requiresReprompt = true,
            uris = listOf(
                UriMatchFixture("https://billing.acme.example/portal/signin", "主机匹配", isDefault = false),
                UriMatchFixture("https://invoice.acme.example", "基础域名", isDefault = true),
                UriMatchFixture("^https://[a-z0-9-]+\\.pay\\.acme\\.example/auth$", "正则表达式"),
                UriMatchFixture("https://sandbox.acme.example/demo", "从不匹配"),
            ),
            cipherId = "c841f92e-7b1a-49d0-912c-51a0f8b23d74",
            revisionDate = "2026-11-11 10:28:41 UTC",
            syncStatusLabel = "已同步 · 无冲突待上传项",
        ),
        createdAt = "2025-01-15 11:04",
        updatedAt = "2026-11-11 10:28",
    )

    private val wifiNetwork = DetailFixture(
        scenario = ScenarioId.WIFI,
        title = "Studio-5G-Office",
        subtitle = "WPA3-Personal · 5 GHz / 6 GHz",
        brandMonogram = "WF",
        initialFavorite = true,
        categoryBadges = listOf("WPA3", "隐藏网络", "支持扫码连接"),
        accounts = listOf(
            AccountCredentialFixture(
                id = "wifi-main",
                label = "网络密钥",
                roleTag = "WPA3-SAE",
                username = "Studio-5G-Office",
                password = "Maple-Breeze-7492-North!",
                strength = PasswordStrengthLevel.STRONG,
                entropyBits = 96,
                passwordAgeLabel = "60 天前更新",
                storageLabel = "Monica 本地库",
                lastUsedLabel = "今天 09:00",
            ),
        ),
        wifiDetail = WifiDetailFixture(
            ssid = "Studio-5G-Office",
            securityProtocol = "WPA3-Personal (SAE)",
            securityLevelTag = "现代高强度加密",
            passphrase = "Maple-Breeze-7492-North!",
            isHidden = true,
            bandAndChannel = "5 GHz (Ch 149) · Wi-Fi 6E",
            gatewayIp = "192.168.50.1",
            qrPayload = "WIFI:T:SAE;S:Studio-5G-Office;P:Maple-Breeze-7492-North!;H:true;;",
            routerAdminNote = "路由后台地址 https://192.168.50.1，访客请改连 Studio-Guest 隔离网段。",
        ),
        customFields = listOf(
            CustomFieldFixture("w1", "VLAN 隔离段", "VLAN 20 · 研发办公", isProtected = false, kindTag = "网络"),
            CustomFieldFixture("w2", "DNS 上游", "192.168.50.2 (内部 DoH)", isProtected = false, kindTag = "网络"),
            CustomFieldFixture("w3", "访客隔离码", "GUEST-2026-Q4", isProtected = true, kindTag = "隐藏"),
        ),
        notes = "工作室主干千兆无线网，已关闭 SSID 广播以减少无关设备扫描。\n访客手机可直接出示本页二维码扫码接入，无需口头告知密码。",
        storage = StorageMetaFixture(
            sourceKind = "Monica 本地库",
            vaultName = "个人主力库",
            folderOrPath = "网络与设备 / 办公网络",
            syncState = "本地加密 · 已同步",
        ),
        createdAt = "2025-09-01 10:00",
        updatedAt = "2026-10-08 13:20",
    )

    private val apiToken = DetailFixture(
        scenario = ScenarioId.API,
        title = "OpenForge CI 发布令牌",
        subtitle = "api.code.example.com/v2",
        brandMonogram = "AK",
        initialFavorite = false,
        categoryBadges = listOf("Production", "Bearer Token", "4 项权限"),
        accounts = listOf(
            AccountCredentialFixture(
                id = "api-ci",
                label = "访问令牌",
                roleTag = "生产发布",
                username = "ci-release-bot",
                password = "gf_live_9xK4mP7qR2vT8wN3cL6bH1zJ5dF0sY8uE4aW",
                strength = PasswordStrengthLevel.STRONG,
                entropyBits = 160,
                passwordAgeLabel = "21 天前签发",
                storageLabel = "DevVault.mdbx",
                lastUsedLabel = "2 小时前",
            ),
        ),
        websites = listOf(
            "https://api.code.example.com/v2",
            "https://code.example.com/settings/tokens",
        ),
        apiTokenDetail = ApiTokenDetailFixture(
            provider = "GitForge Cloud",
            environment = "Production · 生产环境",
            apiBaseUrl = "https://api.code.example.com/v2",
            tokenPrefix = "gf_live_9xK4…E4aW",
            tokenSecret = "gf_live_9xK4mP7qR2vT8wN3cL6bH1zJ5dF0sY8uE4aW",
            scopes = listOf("repo:write", "packages:publish", "releases:create", "webhooks:read"),
            expiresLabel = "2027-02-15 到期（剩余 69 天）",
            rateLimitLabel = "5,000 req / 小时 · IP 白名单已启用",
            curlExample = "curl -H \"Authorization: Bearer \$OPENFORGE_TOKEN\" \\\n  https://api.code.example.com/v2/releases/latest",
        ),
        customFields = listOf(
            CustomFieldFixture("ap1", "Webhook 签名密钥", "whsec_4f91a8c2e07b3d651209fe44ab", isProtected = true, kindTag = "密钥"),
            CustomFieldFixture("ap2", "允许出口 CIDR", "203.0.113.0/24", isProtected = false, kindTag = "策略"),
            CustomFieldFixture("ap3", "责任团队", "Release Engineering", isProtected = false, kindTag = "元数据"),
        ),
        notes = "仅供自动化构建流水线发布签名产物使用，禁止写入本地环境变量文件或提交到任何版本库。\n到期前 14 天在 GitForge 控制台签发重叠令牌完成无缝轮换。",
        storage = StorageMetaFixture(
            sourceKind = "MDBX 原生库",
            vaultName = "DevVault.mdbx",
            folderOrPath = "CI/CD / 发布密钥",
            syncState = "原生 MDBX2 · 校验通过",
        ),
        createdAt = "2026-11-17 09:30",
        updatedAt = "2026-11-28 16:05",
    )

    private val sshKey = DetailFixture(
        scenario = ScenarioId.SSH,
        title = "生产集群部署密钥",
        subtitle = "Ed25519 · 256 bit",
        brandMonogram = "SH",
        initialFavorite = true,
        categoryBadges = listOf("Ed25519", "256-bit", "口令保护"),
        accounts = listOf(
            AccountCredentialFixture(
                id = "ssh-deploy",
                label = "私钥口令",
                roleTag = "Ed25519",
                username = "deploy@prod.example.net",
                password = "SshPass#94!Cedar-Vault-26",
                strength = PasswordStrengthLevel.STRONG,
                entropyBits = 108,
                passwordAgeLabel = "88 天前生成",
                storageLabel = "Monica 本地库",
                lastUsedLabel = "今天 11:08",
            ),
        ),
        sshKeyDetail = SshKeyDetailFixture(
            algorithm = "Ed25519",
            keyBits = 256,
            fingerprintSha256 = "SHA256:7xK9mV2pL4qR8nT1cW6bH3zJ5dF0sY8uE4aW9xK4mP7",
            hasPassphrase = true,
            passphrase = "SshPass#94!Cedar-Vault-26",
            publicKeyOpenSsh = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIFictionalExamplePublicKeyMaterialForPreviewOnly2026 deploy@prod.example.net",
            privateKeyOpenSsh = "-----BEGIN OPENSSH PRIVATE KEY-----\nb3BlbnNzaC1rZXktdjEAAAAACmFlczI1Ni1jdHIAAAAGYmNyeXB0AAAAGAAAABBF\nQ0hPLU1PQ0stU0FMVC0yMDI2AAAAGAAAAAEAAAAzAAAAC3NzaC1lZDI1NTE5AAAA\nIFictionalExamplePrivateKeyPreviewPayloadDoNotUseInProduction000\n9xK4mP7qR2vT8wN3cL6bH1zJ5dF0sY8uE4aW9xK4mP7qR2vT8wN3cL6bH1zJ5dF0\n-----END OPENSSH PRIVATE KEY-----",
            comment = "deploy@prod.example.net",
            hostTargets = listOf(
                "prod-app-01.example.net (2222)",
                "prod-app-02.example.net (2222)",
                "jump.eu.example.net (22)",
            ),
            sshConfigSnippet = "Host prod-cluster\n  HostName jump.eu.example.net\n  User deploy\n  Port 2222\n  IdentityFile ~/.ssh/id_ed25519_prod\n  IdentitiesOnly yes",
        ),
        customFields = listOf(
            CustomFieldFixture("s1", "证书有效期策略", "短期证书签发 · 12 小时", isProtected = false, kindTag = "策略"),
            CustomFieldFixture("s2", "硬件备用公钥", "sk-ssh-ed25519@openssh.com …", isProtected = false, kindTag = "FIDO2"),
        ),
        notes = "本密钥仅授权访问生产集群跳板机与应用节点。\n私钥已使用高强度口令加密，严禁在未加密云盘中明文留存。",
        storage = StorageMetaFixture(
            sourceKind = "Monica 本地库",
            vaultName = "个人主力库",
            folderOrPath = "开发与运维 / 服务器密钥",
            syncState = "本地加密 · WebDAV 已备份",
        ),
        createdAt = "2026-09-10 20:15",
        updatedAt = "2026-11-02 14:48",
    )

    private val passkeyEntry = DetailFixture(
        scenario = ScenarioId.PASSKEY,
        title = "Example Cloud 通行密钥",
        subtitle = "id.example.org",
        brandMonogram = "PK",
        initialFavorite = true,
        categoryBadges = listOf("FIDO2 / WebAuthn", "已同步", "已绑定密码"),
        accounts = listOf(
            AccountCredentialFixture(
                id = "pk-main",
                label = "通行密钥",
                roleTag = "发现式凭据",
                username = "lin.chen@example.org",
                emailAlias = "Lin Chen",
                password = "pk_cred_9f3a4c108e2b4d71a602119c4b5e8d01",
                strength = PasswordStrengthLevel.STRONG,
                entropyBits = 256,
                passwordAgeLabel = "使用 38 次",
                storageLabel = "Monica 本地库",
                lastUsedLabel = "今天 10:16",
            ),
        ),
        websites = listOf("https://id.example.org"),
        passkeyDetail = PasskeyDetailFixture(
            rpName = "Example Cloud",
            rpId = "id.example.org",
            userDisplayName = "Lin Chen",
            userName = "lin.chen@example.org",
            boundPasswordTitle = "Example Cloud 统一账号",
            boundPasswordSubtitle = "lin.chen@example.org · 本地主力库",
            credentialId = "AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA",
            aaguid = "a4b82e10-9c31-4f82-8d5e-1102a74c90b1",
            transports = listOf("internal", "hybrid"),
            portabilityLabel = "可同步 · 端到端加密备份",
            backupStateLabel = "已备份 (BE=1 · BS=1)",
            discoverableLabel = "常驻发现式凭据 (Resident Key)",
            userVerificationLabel = "必须生物识别 / 主密码验证",
            useCount = 38,
            lastUsedLabel = "今天 10:16 · Android 系统自动填充",
            createdAtLabel = "2026-03-22 19:40",
        ),
        customFields = listOf(
            CustomFieldFixture("p1", "公钥算法", "ES256 (ECDSA w/ SHA-256 · P-256)", isProtected = false, kindTag = "密码学"),
            CustomFieldFixture("p2", "注册终端", "Pixel 9 · Android Credential Manager", isProtected = false, kindTag = "来源"),
        ),
        notes = "用于 Example Cloud 全站无密码一键登录，支持跨设备扫码混合认证（Hybrid）。\n若更换主设备，可通过 Monica 加密备份恢复该通行密钥。",
        storage = StorageMetaFixture(
            sourceKind = "Monica 本地库",
            vaultName = "个人主力库",
            folderOrPath = "通行密钥 / 云服务",
            syncState = "本地加密 · 已纳入备份",
        ),
        createdAt = "2026-03-22 19:40",
        updatedAt = "2026-12-08 10:16",
    )
}
