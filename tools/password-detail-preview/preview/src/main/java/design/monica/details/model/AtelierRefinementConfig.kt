package design.monica.details.model

import androidx.compose.runtime.Immutable

enum class AtelierRefinement(
    val index: Int,
    val nameZh: String,
    val nameEn: String,
    val taglineZh: String,
    val summaryZh: String,
) {
    DOCK(
        index = 0,
        nameZh = "星匣 · 左侧形变",
        nameEn = "Atelier Left Morph",
        taglineZh = "TOTP 左侧纯色多态形变 · 柔和卡片层级",
        summaryZh = "TOTP 纯色 M3E 连续变形图形居左（Sunny→SoftBurst），右侧大号当前码与 Next 预览；沿用原版右下悬浮 ActionStrip。",
    ),
    INLINE(
        index = 1,
        nameZh = "星匣 · 右侧形变",
        nameEn = "Atelier Right Morph",
        taglineZh = "TOTP 右侧纯色多态形变 · 浅色纯白抬升卡片",
        summaryZh = "TOTP 纯色 M3E 连续变形图形居右（Cookie9→Gem），浅色模式下卡片以纯白表面抬升层次；沿用原版右下悬浮 ActionStrip。",
    ),
    COMPANION(
        index = 2,
        nameZh = "星匣 · 轻盈缩聚",
        nameEn = "Atelier Compact Morph",
        taglineZh = "TOTP 右侧缩聚形变 · 简洁强度色块",
        summaryZh = "TOTP 纯色 M3E 连续变形图形居右并随余量轻度缩聚、重置回弹，密码强度仅显示简洁色块；沿用原版右下悬浮 ActionStrip。",
    );

    companion object {
        fun fromIndex(index: Int): AtelierRefinement? = entries.firstOrNull { it.index == index }
    }
}

@Immutable
data class AtelierPreviewOptions(
    val refinement: AtelierRefinement? = null,
    val secretLength: Int = 0,
    val countdownStart: Int = DEFAULT_COUNTDOWN_START,
    val reduceMotion: Boolean = false,
    val revealSecret: Boolean = false,
) {
    companion object {
        const val DEFAULT_COUNTDOWN_START = 19
    }
}

object AtelierTestTags {
    const val SECRET_CONTAINER = "atelier_secret_container"
    const val SECRET_TEXT = "atelier_secret_text"
    const val SECRET_TOGGLE = "atelier_secret_toggle"
    const val SECRET_COPY = "atelier_secret_copy"
    const val TOTP_CARD = "atelier_totp_card"
    const val TOTP_COUNTDOWN = "atelier_totp_countdown"
    const val TOTP_MORPH = "atelier_totp_morph"
    const val TOTP_CODE = "atelier_totp_code"
    const val TOTP_NEXT = "atelier_totp_next"
    const val ACTION_BAR = "atelier_action_bar"
    const val ACTION_FAVORITE = "atelier_action_favorite"
    const val ACTION_EDIT = "atelier_action_edit"
    const val ACTION_ARCHIVE = "atelier_action_archive"
    const val ACTION_DELETE = "atelier_action_delete"

    fun forAccount(base: String, accountIndex: Int, accountId: String): String =
        if (accountIndex == 0) base else "${base}_$accountId"

    fun customFieldText(id: String): String = "atelier_cf_text_$id"
    fun customFieldToggle(id: String): String = "atelier_cf_toggle_$id"
}

/**
 * Generates a deterministic fictional readable secret of exact [length] containing
 * uppercase letters, lowercase letters, digits, and symbols (suitable for 8/32/128 verification).
 */
fun generateFictionalSecret(length: Int, salt: Int = 0): String {
    if (length <= 0) return ""
    val seedStream = listOf(
        "K9#mV2!q",
        "L8x@Rp4\$",
        "Tn7wB3%c",
        "H6^fJ5&d",
        "Z0*eW1+g",
        "Y4~uM9?s",
        "Q2=nC7-v",
        "A5!kD8#p",
        "E3@rF6\$h",
        "G9%tN2^j",
        "U7&bX4*w",
        "P1+yS5~z",
        "M8?cV3=k",
        "R6-qL9!n",
        "W2#fT4@m",
        "D5\$hK7%r",
    )
    val shiftedStart = ((salt % seedStream.size) + seedStream.size) % seedStream.size
    return buildString(length) {
        var blockIdx = 0
        while (this.length < length) {
            val block = seedStream[(shiftedStart + blockIdx) % seedStream.size]
            val remain = length - this.length
            if (remain >= block.length) {
                append(block)
            } else {
                append(block, 0, remain)
            }
            blockIdx++
        }
    }
}

fun DetailFixture.withSecretLengthOverride(secretLength: Int): DetailFixture {
    if (secretLength <= 0) return this
    val clampedLength = secretLength.coerceIn(1, 512)
    val estimatedBits = (clampedLength * 5.95f).toInt().coerceAtMost(512)
    val strength = when {
        clampedLength >= 16 -> PasswordStrengthLevel.STRONG
        clampedLength >= 10 -> PasswordStrengthLevel.GOOD
        else -> PasswordStrengthLevel.FAIR
    }
    val updatedAccounts = accounts.mapIndexed { idx, acc ->
        acc.copy(
            password = generateFictionalSecret(clampedLength, salt = idx * 3),
            entropyBits = estimatedBits,
            strength = strength,
        )
    }
    val primarySecret = updatedAccounts.firstOrNull()?.password ?: generateFictionalSecret(clampedLength)
    return copy(
        accounts = updatedAccounts,
        wifiDetail = wifiDetail?.copy(passphrase = primarySecret),
        apiTokenDetail = apiTokenDetail?.copy(tokenSecret = primarySecret),
        sshKeyDetail = sshKeyDetail?.copy(passphrase = primarySecret),
    )
}
