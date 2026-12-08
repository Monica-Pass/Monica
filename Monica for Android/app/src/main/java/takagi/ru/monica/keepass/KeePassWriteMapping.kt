package takagi.ru.monica.keepass

import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.FieldOutcome
import takagi.ru.monica.domain.entrymapping.KeePassTarget
import takagi.ru.monica.domain.entrymapping.Protection
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget
import takagi.ru.monica.domain.entrymapping.VaultWriteMapping
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_ADDRESS_LINE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_APP_NAME
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_APP_PACKAGE_NAME
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CARD_CVV
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CARD_EXPIRY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CARD_HOLDER
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CARD_NUMBER
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CITY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_COUNTRY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_EMAIL
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_BOUND_NOTE_ID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_BOUND_NOTE_UUID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_CUSTOM_ICON_TYPE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_CUSTOM_ICON_VALUE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_IS_ARCHIVED
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_IS_FAVORITE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_LOGIN_TYPE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_PASSKEY_BINDINGS
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_ALGORITHM
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_COMMENT
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_FINGERPRINT
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_FORMAT
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_KEY_SIZE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_PRIVATE_KEY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_PUBLIC_KEY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSO_REF_ENTRY_ID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSO_REF_ENTRY_UUID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SORT_ORDER
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_WIFI_DATA
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_PHONE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_POSTAL_CODE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_SSO_PROVIDER
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_STATE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_WIFI_SSID

/**
 * KeePass（KDBX）写出映射声明（U3）：逐角色登记写侧结局，口径与
 * `KeePassPasswordEntryWriter`（create/update 双路径）、`KeePassMonicaPasswordStore`
 * 及 `KeePassCrossDatabaseTransfer` 的既有行为一致（语义归位表 KeePass 列）。
 *
 * - 拼写权威（R14/KTD-2）：通道键只引用 [KeePassCompatibilityFieldNames] 常量、
 *   [KeePassFieldRegistry] 暴露的权威拼写，或以描述性键声明；不手写第二份
 *   KDBX 字段拼写清单（由拼写守护测试钉住）。
 * - 保护位口径：`Password` 通道与 SSH 私钥材料出口即加密形态（ENCRYPTED）；
 *   自定义字段按 `is_protected` 显示位随行、卡号/CVV 以保护位写入（PROTECTED）；
 *   其余文本通道原样承载（PLAINTEXT）。
 * - 密码历史本轮不写 KDBX history（声明提示，进降级报告）；跨库复制的确定性 UUID
 *   策略见 ENTRY_UUID 通道键所指的 `stablePasswordMoveUuid`。
 */
object KeePassWriteMapping : VaultWriteMapping {

    /** 标准 KDBX 字段拼写，权威来源：[KeePassFieldRegistry] 的标准/overlay 权威集合。 */
    private const val TITLE_FIELD = "Title"
    private const val USERNAME_FIELD = "UserName"
    private const val PASSWORD_FIELD = "Password"
    private const val URL_FIELD = "URL"
    private const val NOTES_FIELD = "Notes"

    private const val FIELD_KEY_SEPARATOR = " + "

    private val contentExtensionFieldKeys = listOf(
        FIELD_APP_PACKAGE_NAME, FIELD_APP_NAME, FIELD_EMAIL, FIELD_PHONE,
        FIELD_ADDRESS_LINE, FIELD_CITY, FIELD_STATE, FIELD_POSTAL_CODE, FIELD_COUNTRY,
        FIELD_CARD_NUMBER, FIELD_CARD_HOLDER, FIELD_CARD_EXPIRY, FIELD_CARD_CVV,
    ).joinToString(FIELD_KEY_SEPARATOR)

    private val sshKeyFieldKeys = listOf(
        FIELD_MONICA_SSH_ALGORITHM, FIELD_MONICA_SSH_KEY_SIZE, FIELD_MONICA_SSH_PUBLIC_KEY,
        FIELD_MONICA_SSH_PRIVATE_KEY, FIELD_MONICA_SSH_FINGERPRINT, FIELD_MONICA_SSH_COMMENT,
        FIELD_MONICA_SSH_FORMAT,
    ).joinToString(FIELD_KEY_SEPARATOR)

    private val wifiFieldKeys = listOf(FIELD_WIFI_SSID, FIELD_MONICA_WIFI_DATA)
        .joinToString(FIELD_KEY_SEPARATOR)

    private val ssoFieldKeys = listOf(FIELD_MONICA_LOGIN_TYPE, FIELD_SSO_PROVIDER)
        .joinToString(FIELD_KEY_SEPARATOR)

    private val iconFieldKeys = listOf(FIELD_MONICA_CUSTOM_ICON_TYPE, FIELD_MONICA_CUSTOM_ICON_VALUE)
        .joinToString(FIELD_KEY_SEPARATOR)

    private val linkRefFieldKeys = listOf(
        FIELD_MONICA_SSO_REF_ENTRY_ID, FIELD_MONICA_SSO_REF_ENTRY_UUID,
        FIELD_MONICA_BOUND_NOTE_ID, FIELD_MONICA_BOUND_NOTE_UUID,
    ).joinToString(FIELD_KEY_SEPARATOR)

    override val target: VaultWriteTarget = KeePassTarget

    override val declarations: Map<EntryFieldRole, FieldOutcome> = mapOf(
        EntryFieldRole.TITLE to Channel(TITLE_FIELD, Protection.PLAINTEXT),
        EntryFieldRole.USERNAME to Channel(USERNAME_FIELD, Protection.PLAINTEXT),
        EntryFieldRole.PASSWORD to Channel(PASSWORD_FIELD, Protection.ENCRYPTED),
        EntryFieldRole.URL to Channel(URL_FIELD, Protection.PLAINTEXT),
        EntryFieldRole.NOTES to Channel(NOTES_FIELD, Protection.PLAINTEXT),
        EntryFieldRole.TOTP to Channel("KeePassTotpCodec otp fields", Protection.ENCRYPTED),
        EntryFieldRole.CUSTOM_FIELD to Channel("user custom fields", Protection.PROTECTED),
        EntryFieldRole.CONTENT_EXTENSIONS to Channel(contentExtensionFieldKeys, Protection.PROTECTED),
        EntryFieldRole.ATTACHMENT to Channel("KDBX binaries", Protection.PLAINTEXT),
        EntryFieldRole.PASSWORD_HISTORY to FieldOutcome.Notice,
        EntryFieldRole.SSH_KEY to Channel(sshKeyFieldKeys, Protection.ENCRYPTED),
        EntryFieldRole.WIFI_METADATA to Channel(wifiFieldKeys, Protection.PLAINTEXT),
        EntryFieldRole.SSO_PROVIDER to Channel(ssoFieldKeys, Protection.PLAINTEXT),
        EntryFieldRole.PASSKEY_BINDING to Channel(FIELD_MONICA_PASSKEY_BINDINGS, Protection.PLAINTEXT),
        EntryFieldRole.ICON to Channel(iconFieldKeys, Protection.PLAINTEXT),
        EntryFieldRole.FAVORITE to Channel(FIELD_MONICA_IS_FAVORITE, Protection.PLAINTEXT),
        EntryFieldRole.SORT_ORDER to Channel(FIELD_MONICA_SORT_ORDER, Protection.PLAINTEXT),
        EntryFieldRole.ARCHIVED to Channel(FIELD_MONICA_IS_ARCHIVED, Protection.PLAINTEXT),
        EntryFieldRole.CATEGORY to Channel("target-scoped category", Protection.PLAINTEXT),
        EntryFieldRole.ENTRY_UUID to Channel(
            "KeePassCrossDatabaseTransfer.stablePasswordMoveUuid", Protection.PLAINTEXT
        ),
        EntryFieldRole.LINK_REFS to Channel(linkRefFieldKeys, Protection.PLAINTEXT),
        EntryFieldRole.BOUND_RELATIONS to Channel("source-bound declaration", Protection.PLAINTEXT),
    )

    private fun Channel(fieldKey: String, protection: Protection) =
        FieldOutcome.Channel(fieldKey, protection)
}
