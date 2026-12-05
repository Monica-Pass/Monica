package takagi.ru.monica.data

import kotlinx.serialization.Serializable

/**
 * 密码生成类型
 */
enum class GeneratorHistoryType {
    SYMBOL,      // 符号密码
    PASSWORD,    // 单词密码
    PASSPHRASE,  // 密码短语
    PIN,         // PIN码
    AUTOFILL     // 自动填充生成的密码
}

/**
 * 密码生成历史记录
 * 记录用户在自动填充时生成并使用的强密码
 */
@Serializable
data class PasswordGenerationHistory(
    val password: String,
    val timestamp: Long,
    val packageName: String = "",
    val domain: String = "",
    val username: String = "",  // 用户名/邮箱
    val type: String = "AUTOFILL",  // 密码类型，默认为自动填充
    // Optional JSON fields keep older encrypted DataStore histories and backups readable.
    val id: String = "",
    val usage: String = "LEGACY"
)

internal object GeneratorHistoryRecords {
    const val LIMIT_PER_GROUP = 50

    fun retain(records: List<PasswordGenerationHistory>): List<PasswordGenerationHistory> {
        var generated = 0
        var retained = 0
        return records.filter {
            if (it.usage == "GENERATED") ++generated <= LIMIT_PER_GROUP
            else ++retained <= LIMIT_PER_GROUP
        }
    }

    fun promotedUsage(current: String, next: String): String {
        require(next in setOf("GENERATED", "COPIED", "USED"))
        return when {
            current == "USED" || next == "USED" -> "USED"
            current == "COPIED" || next == "COPIED" -> "COPIED"
            else -> next
        }
    }

    fun sameRecord(left: PasswordGenerationHistory, right: PasswordGenerationHistory): Boolean =
        if (left.id.isNotEmpty() && right.id.isNotEmpty()) left.id == right.id
        else left.copy(usage = "LEGACY") == right.copy(usage = "LEGACY")
}
