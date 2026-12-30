package takagi.ru.monica.util

import kotlin.math.roundToInt

internal enum class CharacterGroup { UPPER, LOWER, DIGIT, SYMBOL }

/** Only the order and typical sizes of character groups survive analysis. */
internal data class PasswordPattern(
    val groups: List<CharacterGroup>,
    val sizes: List<Int>,
) {
    companion object {
        val Empty = PasswordPattern(emptyList(), emptyList())

        fun analyze(passwords: Sequence<String>): PasswordPattern {
            val counts = mutableMapOf<List<CharacterGroup>, GroupCounts>()
            for (password in passwords) {
                if (password.length !in 4..128 || password.isBlank()) continue
                val groups = mutableListOf<CharacterGroup>()
                val sizes = mutableListOf<Int>()
                for (char in password) {
                    val group = when {
                        char.isUpperCase() -> CharacterGroup.UPPER
                        char.isLetter() -> CharacterGroup.LOWER
                        char.isDigit() -> CharacterGroup.DIGIT
                        else -> CharacterGroup.SYMBOL
                    }
                    if (groups.lastOrNull() != group) {
                        groups.add(group)
                        sizes.add(0)
                    }
                    sizes[sizes.lastIndex]++
                }
                // A PIN or a repeated punctuation mark is not a mixed password style.
                if (groups.none { it == CharacterGroup.UPPER || it == CharacterGroup.LOWER }) continue
                val count = counts.getOrPut(groups) { GroupCounts(IntArray(groups.size)) }
                count.samples++
                sizes.forEachIndexed { index, size -> count.totals[index] += size }
            }
            val (groups, count) = counts.maxByOrNull { it.value.samples } ?: return Empty
            if (count.samples == 1 && counts.size > 1) return Empty
            val sizes = count.totals.map { (it.toDouble() / count.samples).roundToInt() }
            return PasswordPattern(groups, sizes)
        }
    }

    private class GroupCounts(val totals: IntArray, var samples: Int = 0)

    /** Repeat whole groups for long requests. Resize longer runs before single initials or separators. */
    fun layout(length: Int, enabled: Set<CharacterGroup>): List<CharacterGroup> {
        val active = groups.indices.filter { groups[it] in enabled }
        if (active.none { groups[it] == CharacterGroup.UPPER || groups[it] == CharacterGroup.LOWER }) return emptyList()
        val typicalLength = active.sumOf { sizes[it] }
        val copies = (length.toDouble() / typicalLength).roundToInt().coerceAtLeast(1)
            .coerceAtMost((length / active.size).coerceAtLeast(1))
        val runs = List(copies * active.size) { active[it % active.size] }
        if (runs.size >= length) return List(length) { groups[runs[it * runs.size / length]] }
        val extra = length - runs.size
        val flexible = runs.sumOf { sizes[it] - 1 }
        val total = if (flexible == 0) runs.size else flexible
        var accumulated = 0
        return buildList(length) {
            for ((position, index) in runs.withIndex()) {
                accumulated += if (flexible == 0) 1 else sizes[index] - 1
                val end = (extra.toDouble() * accumulated / total).roundToInt()
                while (size < end + position + 1) add(groups[index])
            }
        }
    }
}
