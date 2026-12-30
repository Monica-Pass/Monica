package takagi.ru.monica.util

import android.content.Context
import com.nulabinc.zxcvbn.Zxcvbn
import takagi.ru.monica.data.SymbolPasswordGeneratorOptions
import java.io.BufferedReader
import java.io.InputStreamReader
import java.security.SecureRandom
import java.util.Locale
import kotlin.math.log2

/**
 * 🔐 增强的密码生成器工具类 (Keyguard + Monica 融合)
 * 
 * 核心改进：
 * - ✅ 最小字符数要求（Keyguard 特性）
 * - ✅ 密码短语生成（Diceware 风格）
 * - ✅ PIN 码生成
 * - ✅ 高级密码强度分析（熵值、破解时间估算）
 * - ✅ 保持 Monica 的简洁 API 设计
 */
class PasswordGenerator {
    companion object {
        private const val UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        private const val LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
        private const val NUMBERS = "0123456789"
        private const val SYMBOLS = "!@#$%^&*()_+-=[]{}|;:,.<>?"
        // zxcvbn 在长度超过 32 时会显著变慢（其内部匹配器有超线性复杂度），
        // 超过此长度直接走熵估算路径。
        private const val PASSWORD_LENGTH_UPPER_LIMIT = 32
        
        private val random = SecureRandom()
        private val specialCharacterRegex = "[^a-zA-Z0-9]".toRegex()
        private val digitCharacterRegex = "[0-9]".toRegex()
        private val zxcvbn by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            Zxcvbn()
        }

        @Volatile
        private var cachedWordlist: List<String>? = null
        @Volatile
        private var cachedWordlistSet: Set<String>? = null
        private val wordlistLock = Any()
        
        /**
         * 生成密码（保持原有 API，增加 Keyguard 特性）
         */
        fun generatePassword(
            length: Int = 12,
            includeUppercase: Boolean = true,
            includeLowercase: Boolean = true,
            includeNumbers: Boolean = true,
            includeSymbols: Boolean = true,
            allowedSymbols: String? = null,
            excludeSimilar: Boolean = false,
            excludeAmbiguous: Boolean = false,
            // ✨ 新增 Keyguard 特性：最小字符数要求
            uppercaseMin: Int = 0,
            lowercaseMin: Int = 0,
            numbersMin: Int = 0,
            symbolsMin: Int = 0
        ): String = generateSymbolPassword(
            SymbolPasswordGeneratorOptions(
                length, includeUppercase, includeLowercase, includeNumbers, includeSymbols,
                allowedSymbols ?: SYMBOLS, excludeSimilar, excludeAmbiguous,
                uppercaseMin, lowercaseMin, numbersMin, symbolsMin
            )
        )

        internal fun generateSymbolPassword(
            options: SymbolPasswordGeneratorOptions,
            pattern: PasswordPattern? = null,
            weightPercent: Int = 0,
        ): String = with(options) {
            if (length <= 0) return ""
            val pools = buildMap<CharacterGroup, String> {
                fun addPool(group: CharacterGroup, enabled: Boolean, characters: String) {
                    if (!enabled) return
                    val filtered = applyExclusionRules(characters, excludeSimilar, excludeAmbiguous)
                    if (filtered.isNotEmpty()) put(group, filtered)
                }
                addPool(CharacterGroup.UPPER, includeUppercase, UPPERCASE)
                addPool(CharacterGroup.LOWER, includeLowercase, LOWERCASE)
                addPool(CharacterGroup.DIGIT, includeNumbers, NUMBERS)
                addPool(CharacterGroup.SYMBOL, includeSymbols, allowedSymbols)
            }
            if (pools.isEmpty()) return ""
            val minimums = mapOf(
                CharacterGroup.UPPER to uppercaseMin,
                CharacterGroup.LOWER to lowercaseMin,
                CharacterGroup.DIGIT to numbersMin,
                CharacterGroup.SYMBOL to symbolsMin,
            ).filterKeys { it in pools }
            val allChars = pools.values.joinToString("")
            val slots = arrayOfNulls<CharacterGroup>(length)
            if (pattern != null && weightPercent > 0) {
                val layout = pattern.layout(length, pools.keys)
                val positions = layout.indices.shuffled(random)
                val guided = (positions.size * weightPercent.coerceAtMost(100) + 50) / 100
                for (position in positions.take(guided)) slots[position] = layout[position]
            }

            // Fill unrestricted positions first, then replace only surplus groups.
            val remaining = minimums.toMutableMap()
            val free = mutableListOf<Int>()
            val surplus = mutableListOf<Int>()
            for (index in slots.indices.shuffled(random)) {
                val group = slots[index]
                when {
                    group == null -> free.add(index)
                    remaining.getValue(group) > 0 -> remaining[group] = remaining.getValue(group) - 1
                    else -> surplus.add(index)
                }
            }
            val spare = (free + surplus).iterator()
            for ((group, missing) in remaining) {
                repeat(missing.coerceIn(0, length)) {
                    if (spare.hasNext()) slots[spare.next()] = group
                }
            }
            buildString(length) {
                for (group in slots) {
                    val pool = group?.let(pools::getValue) ?: allChars
                    append(pool[random.nextInt(pool.length)])
                }
            }
        }

        /**
         * ✨ 新功能：生成密码短语（Diceware 风格）
         */
        fun generatePassphrase(
            wordCount: Int = 4,
            delimiter: String = "-",
            capitalize: Boolean = false,
            includeNumber: Boolean = false,
            customWord: String? = null,
            customWords: List<String> = emptyList(),
            context: Context? = null
        ): String {
            require(wordCount > 0) { "Word count must be greater than zero" }
            
            val wordlist = loadWordlist(context)
            if (wordlist.isEmpty()) return ""

            val cleanedCustomWords = customWords
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .toMutableList()
            customWord
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { single ->
                    if (single !in cleanedCustomWords) {
                        cleanedCustomWords.add(single)
                    }
                }
            val hasCustomPool = cleanedCustomWords.isNotEmpty()
            val guaranteedCustomIndex = if (hasCustomPool) random.nextInt(wordCount) else -1
            
            val phrases = buildList {
                repeat(wordCount) { index ->
                    val rawWord = when {
                        index == guaranteedCustomIndex && hasCustomPool -> {
                            cleanedCustomWords[random.nextInt(cleanedCustomWords.size)]
                        }
                        hasCustomPool && random.nextFloat() < 0.35f -> {
                            cleanedCustomWords[random.nextInt(cleanedCustomWords.size)]
                        }
                        else -> wordlist[random.nextInt(wordlist.size)]
                    }
                    
                    val processedWord = if (capitalize) {
                        rawWord.replaceFirstChar { char ->
                            if (char.isLowerCase()) char.titlecase(Locale.ROOT) else char.toString()
                        }
                    } else {
                        rawWord
                    }
                    
                    add(processedWord)
                }
            }
            
            // 如果需要，在随机单词后添加数字
            val finalPhrases = if (includeNumber) {
                val targetIndex = random.nextInt(phrases.size)
                val numberRange = when (wordCount) {
                    1 -> 1000..9999
                    2 -> 100..999
                    else -> 10..99
                }
                val number = random.nextInt(numberRange.last - numberRange.first + 1) + numberRange.first
                
                phrases.mapIndexed { index, word ->
                    if (index == targetIndex) "$word$number" else word
                }
            } else {
                phrases
            }
            
            return finalPhrases.joinToString(delimiter)
        }
        
        /**
         * ✨ 新功能：生成 PIN 码
         */
        fun generatePinCode(length: Int = 4): String {
            require(length in 3..9) { "PIN length must be between 3 and 9" }
            
            return (1..length)
                .map { random.nextInt(10) }
                .joinToString("")
        }
        
        // ===== 私有方法 =====
        
        /**
         * 应用排除规则
         */
        private fun applyExclusionRules(
            charset: String, 
            excludeSimilar: Boolean, 
            excludeAmbiguous: Boolean
        ): String {
            var result = charset
            
            if (excludeSimilar) {
                result = result.filter { it !in "0OlI1" }
            }
            
            if (excludeAmbiguous) {
                result = result.filter { it !in "{}[]()/~`'" }
            }
            
            return result
        }
        
        /**
         * 加载词表（优先从资源文件，后备使用内置词表）。结果缓存以避免重复 IO。
         */
        private fun loadWordlist(context: Context?): List<String> {
            cachedWordlist?.let { return it }
            synchronized(wordlistLock) {
                cachedWordlist?.let { return it }
                val list = readWordlist(context)
                cachedWordlist = list
                return list
            }
        }

        private fun readWordlist(context: Context?): List<String> {
            // 尝试从资源加载
            context?.let { ctx ->
                try {
                    val resId = ctx.resources.getIdentifier("eff_short_wordlist", "raw", ctx.packageName)
                    if (resId != 0) {
                        val inputStream = ctx.resources.openRawResource(resId)
                        return BufferedReader(InputStreamReader(inputStream)).useLines { lines ->
                            lines.filter { it.isNotBlank() }
                                .map { line ->
                                    // EFF 词表格式："11111\tword"
                                    val parts = line.split('\t', ' ', limit = 2)
                                    if (parts.size == 2) parts[1].trim() else parts.first().trim()
                                }
                                .toList()
                        }
                    }
                } catch (e: Exception) {
                    // 忽略错误，使用后备词表
                }
            }
            
            // 后备词表
            return listOf(
                "able", "about", "above", "abuse", "actor", "acute", "admit", "adopt", "adult", "after",
                "again", "agent", "agree", "ahead", "alarm", "album", "alert", "alike", "alive", "allow",
                "alone", "along", "alter", "among", "anger", "angle", "angry", "apart", "apple", "apply",
                "arena", "argue", "arise", "array", "aside", "asset", "avoid", "awake", "award", "aware",
                "badly", "baker", "bases", "basic", "beach", "began", "begin", "bench", "billy", "birth",
                "black", "blame", "blind", "block", "blood", "board", "boost", "booth", "bound", "brain",
                "brand", "brass", "brave", "bread", "break", "breed", "brief", "bring", "broad", "broke",
                "brown", "build", "built", "buyer", "cable", "calif", "carry", "catch", "cause", "chain",
                "chair", "chaos", "charm", "chart", "chase", "cheap", "check", "chest", "chief", "child",
                "china", "chose", "civil", "claim", "class", "clean", "clear", "click", "climb", "clock"
            )
        }
        
        /**
         * ✨ 增强的密码强度分析（融合 Keyguard 的高级算法）
         */
        fun analyzePasswordStrength(
            password: String,
            context: Context? = null
        ): PasswordStrengthResult {
            if (password.isEmpty()) {
                return PasswordStrengthResult(
                    score = 0,
                    level = StrengthLevel.VERY_WEAK,
                    entropy = 0.0,
                    crackTime = "瞬间",
                    feedback = listOf("密码不能为空")
                )
            }

            val charset = detectCharset(password)
            val entropy = calculateEntropy(password.length, charset.size)

            val crackTimeSeconds = calculateKeyguardCrackTimeSeconds(password, context)
            val level = keyguardLevel(crackTimeSeconds)
            val finalScore = keyguardScore(level)
            val crackTime = formatCrackTimeSeconds(crackTimeSeconds)
            val feedback = generateFeedback(password, finalScore, entropy)
            
            return PasswordStrengthResult(finalScore, level, entropy, crackTime, feedback)
        }
        
        /**
         * 保持向后兼容的简单强度计算
         */
        fun calculatePasswordStrength(password: String): Int {
            return analyzePasswordStrength(password).score
        }
        
        /**
         * 保持向后兼容的强度描述
         */
        fun getPasswordStrengthDescription(strength: Int): String {
            return when {
                strength < 20 -> "非常弱"
                strength < 40 -> "弱"
                strength < 60 -> "中等"
                strength < 80 -> "强"
                else -> "非常强"
            }
        }

        fun getDefaultSymbols(): String = SYMBOLS
        
        // ===== 高级强度分析算法 =====
        
        /**
         * 检测密码字符集大小
         */
        private fun detectCharset(password: String): CharacterSet {
            val hasLowercase = password.any { it.isLowerCase() }
            val hasUppercase = password.any { it.isUpperCase() }
            val hasDigits = password.any { it.isDigit() }
            val hasSymbols = password.any { it in SYMBOLS }
            val hasOtherSymbols = password.any { !it.isLetterOrDigit() && it !in SYMBOLS }
            
            var size = 0
            if (hasLowercase) size += 26
            if (hasUppercase) size += 26
            if (hasDigits) size += 10
            if (hasSymbols) size += SYMBOLS.length
            if (hasOtherSymbols) size += 10  // 估算其他符号数量
            
            return CharacterSet(size, hasLowercase, hasUppercase, hasDigits, hasSymbols)
        }
        
        /**
         * 计算熵值（信息论）
         */
        private fun calculateEntropy(length: Int, charsetSize: Int): Double {
            return if (charsetSize > 0) {
                length * log2(charsetSize.toDouble())
            } else {
                0.0
            }
        }
        
        private fun calculateKeyguardCrackTimeSeconds(
            password: String,
            context: Context?
        ): Long {
            passphraseCrackTimeSeconds(password, context)?.let { return it }

            // 对于长密码，跳过 zxcvbn（其匹配器在长输入下非常慢，可能阻塞主线程），
            // 直接用熵估算。短密码继续走 zxcvbn 以获得更精确的字典/模式分析。
            if (password.length > PASSWORD_LENGTH_UPPER_LIMIT) {
                return entropyBasedCrackTimeSeconds(password)
            }

            return runCatching {
                zxcvbn.measure(password)
                    .crackTimeSeconds
                    .offlineSlowHashing1e4perSecond
                    .toLong()
                    .coerceAtLeast(0L)
            }.getOrElse {
                entropyBasedCrackTimeSeconds(password)
            }
        }

        /**
         * 基于熵估算破解时间（offline slow hashing @ 1e4 guesses/sec）。
         * 对超长密码直接返回上限值避免 Math.pow 溢出。
         */
        private fun entropyBasedCrackTimeSeconds(password: String): Long {
            val charset = detectCharset(password)
            val entropy = calculateEntropy(password.length, charset.size)
            return when {
                entropy <= 0 -> 0L
                entropy > 60 -> 100_000_000_001L // 视为不可破解
                else -> (Math.pow(2.0, entropy) / 1e4).toLong().coerceAtLeast(1L)
            }
        }

        private fun passphraseCrackTimeSeconds(
            password: String,
            context: Context?
        ): Long? {
            val parts = password
                .splitToSequence(specialCharacterRegex)
                .filter { it.isNotEmpty() }
                .toList()
            if (parts.size < 2) return null
            if (parts.any { it.length < 3 }) return null

            val wordList = cachedWordlistSet ?: synchronized(wordlistLock) {
                cachedWordlistSet ?: loadWordlist(context)
                    .asSequence()
                    .map { it.lowercase(Locale.ROOT) }
                    .toSet()
                    .also { cachedWordlistSet = it }
            }
            if (wordList.isEmpty()) return null

            fun inWordList(word: String) = word
                .replace(digitCharacterRegex, "")
                .lowercase(Locale.ROOT) in wordList

            val hasDigit = password.contains(digitCharacterRegex)
            val isPassphrase = inWordList(parts.first()) && inWordList(parts.last())
            if (!isPassphrase) return null

            return when {
                parts.size <= 3 -> 1_000L
                parts.size <= 4 -> if (hasDigit) 1_000_000L else 100_000L
                parts.size <= 5 -> if (hasDigit) 100_000_000_000L else 1_000_000L
                parts.size <= 6 -> if (hasDigit) 100_000_000_001L else 100_000_000_000L
                else -> 100_000_000_001L
            }
        }

        private fun keyguardLevel(crackTimeSeconds: Long): StrengthLevel = when {
            crackTimeSeconds <= 1_000L -> StrengthLevel.WEAK
            crackTimeSeconds <= 100_000L -> StrengthLevel.FAIR
            crackTimeSeconds <= 100_000_000L -> StrengthLevel.STRONG
            crackTimeSeconds <= 100_000_000_000L -> StrengthLevel.STRONG
            else -> StrengthLevel.VERY_STRONG
        }

        private fun keyguardScore(level: StrengthLevel): Int = when (level) {
            StrengthLevel.VERY_WEAK -> 0
            StrengthLevel.WEAK -> 10
            StrengthLevel.FAIR -> 35
            StrengthLevel.STRONG -> 75
            StrengthLevel.VERY_STRONG -> 100
        }

        private fun formatCrackTimeSeconds(seconds: Long): String {
            return when {
                seconds < 1 -> "瞬间"
                seconds < 60 -> "${seconds}秒"
                seconds < 3600 -> "${seconds / 60}分钟"
                seconds < 86400 -> "${seconds / 3600}小时"
                seconds < 2_592_000 -> "${seconds / 86400}天"
                seconds < 31_536_000 -> "${seconds / 2_592_000}个月"
                seconds < 3_155_760_000L -> "${seconds / 31_536_000}年"
                else -> "数千年"
            }
        }
        
        /**
         * 检测连续字符
         */
        private fun detectSequentialChars(password: String): Int {
            if (password.length < 3) return 0
            
            var count = 0
            for (i in 0..password.length - 3) {
                val char1 = password[i].code
                val char2 = password[i + 1].code
                val char3 = password[i + 2].code
                
                if ((char2 == char1 + 1 && char3 == char2 + 1) ||
                    (char2 == char1 - 1 && char3 == char2 - 1)) {
                    count++
                }
            }
            return count
        }
        
        /**
         * 检测常见模式
         */
        private fun detectCommonPatterns(password: String): Int {
            val commonPatterns = listOf(
                "123", "abc", "qwe", "asd", "zxc", "111", "000",
                "password", "admin", "user", "login", "pass"
            )
            
            val lowerPassword = password.lowercase()
            return commonPatterns.count { lowerPassword.contains(it) }
        }
        
        /**
         * 检测键盘模式
         */
        private fun detectKeyboardPatterns(password: String): Int {
            val keyboardRows = listOf(
                "qwertyuiop",
                "asdfghjkl",
                "zxcvbnm",
                "1234567890"
            )
            
            val lowerPassword = password.lowercase()
            var count = 0
            
            keyboardRows.forEach { row ->
                for (i in 0..row.length - 3) {
                    val pattern = row.substring(i, i + 3)
                    if (lowerPassword.contains(pattern) || lowerPassword.contains(pattern.reversed())) {
                        count++
                    }
                }
            }
            
            return count
        }
        
        /**
         * 生成改进建议
         */
        private fun generateFeedback(password: String, score: Int, entropy: Double): List<String> {
            val feedback = mutableListOf<String>()
            
            if (password.length < 8) {
                feedback.add("建议使用至少 8 位字符")
            }
            
            if (password.length < 12) {
                feedback.add("建议使用 12 位或更长的密码")
            }
            
            val charset = detectCharset(password)
            if (!charset.hasLowercase) feedback.add("添加小写字母")
            if (!charset.hasUppercase) feedback.add("添加大写字母")
            if (!charset.hasDigits) feedback.add("添加数字")
            if (!charset.hasSymbols) feedback.add("添加特殊符号")
            
            if (entropy < 40) {
                feedback.add("增加密码复杂度以提高安全性")
            }
            
            if (detectSequentialChars(password) > 0) {
                feedback.add("避免使用连续字符（如 123、abc）")
            }
            
            if (detectCommonPatterns(password) > 0) {
                feedback.add("避免使用常见单词或模式")
            }
            
            if (detectKeyboardPatterns(password) > 0) {
                feedback.add("避免使用键盘上相邻的字符")
            }
            
            if (feedback.isEmpty() && score >= 80) {
                feedback.add("密码强度很好！")
            }
            
            return feedback
        }
    }
    
    /**
     * 密码选项数据类（保持向后兼容）
     */
    data class PasswordOptions(
        val length: Int = 12,
        val includeUppercase: Boolean = true,
        val includeLowercase: Boolean = true,
        val includeNumbers: Boolean = true,
        val includeSymbols: Boolean = true,
        val excludeSimilar: Boolean = false,
        // ✨ 新增 Keyguard 特性
        val uppercaseMin: Int = 0,
        val lowercaseMin: Int = 0,
        val numbersMin: Int = 0,
        val symbolsMin: Int = 0,
        val excludeAmbiguous: Boolean = false
    )
    
    /**
     * 密码短语选项数据类
     */
    data class PassphraseOptions(
        val wordCount: Int = 4,
        val delimiter: String = "-",
        val capitalize: Boolean = false,
        val includeNumber: Boolean = false,
        val customWord: String? = null
    )
    
    /**
     * PIN 码选项数据类
     */
    data class PinCodeOptions(
        val length: Int = 4
    ) {
        init {
            require(length in 3..9) { "PIN length must be between 3 and 9" }
        }
    }
    
    /**
     * 密码强度分析结果
     */
    data class PasswordStrengthResult(
        val score: Int,              // 0-100 分数
        val level: StrengthLevel,    // 强度等级
        val entropy: Double,         // 熵值（bits）
        val crackTime: String,       // 破解时间估算
        val feedback: List<String>   // 改进建议
    )
    
    /**
     * 密码强度等级
     */
    enum class StrengthLevel(@get:androidx.annotation.StringRes val labelRes: Int, val color: String) {
        VERY_WEAK(takagi.ru.monica.R.string.strength_very_weak, "#F44336"),      // 红色
        WEAK(takagi.ru.monica.R.string.strength_weak, "#FF9800"),              // 橙色
        FAIR(takagi.ru.monica.R.string.strength_fair, "#FFC107"),            // 黄色
        STRONG(takagi.ru.monica.R.string.strength_strong, "#4CAF50"),            // 绿色
        VERY_STRONG(takagi.ru.monica.R.string.strength_very_strong, "#2196F3")    // 蓝色
    }
    
    /**
     * 字符集信息（内部使用）
     */
    private data class CharacterSet(
        val size: Int,
        val hasLowercase: Boolean,
        val hasUppercase: Boolean,
        val hasDigits: Boolean,
        val hasSymbols: Boolean
    )
}
