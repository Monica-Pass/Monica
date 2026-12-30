package takagi.ru.monica.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.GeneratorPreferences
import takagi.ru.monica.data.toSymbolPasswordGeneratorOptions

class PasswordPatternTest {
    private val options = GeneratorPreferences(
        useSymbolExclusionMode = false, customSymbols = "!{}",
        excludeSimilar = true, excludeAmbiguous = true
    ).toSymbolPasswordGeneratorOptions()
    private val pattern = PasswordPattern.analyze(sequenceOf("Abcdefg1234?", "Qrstuvw5678#", "123abcd"))

    @Test fun mostFrequentGroupOrderWinsAcrossDifferentRunLengths() {
        val varied = PasswordPattern.analyze(sequenceOf("Abcdef1234?", "Qrstuvwx5678#", "abcd234!", "8765"))
        assertEquals(pattern, varied)
        assertEquals(listOf(1, 6, 4, 1), pattern.sizes)
        val outputs = List(32) { PasswordGenerator.generateSymbolPassword(options, varied, 100) }
        assertTrue(outputs.all { Regex("[A-Z][a-z]{6}[0-9]{4}!").matches(it) })
        assertTrue(outputs.toSet().size > 1)
    }

    @Test fun longPasswordsPreserveWholeGroupsAndExactLength() {
        val long = options.copy(length = 58)
        repeat(32) {
            val result = PasswordGenerator.generateSymbolPassword(long, pattern, 100)
            assertEquals(58, result.length)
            assertTrue(Regex("([A-Z][a-z]{5,6}[0-9]{3,4}!){5}").matches(result))
        }
        for (length in 4..128) {
            assertEquals(length, PasswordGenerator.generateSymbolPassword(options.copy(length = length), pattern, 100).length)
        }
    }

    @Test fun exclusionsAndMinimumsTakePriorityAtEveryWeight() {
        val rules = options.copy(uppercaseMin = 3, lowercaseMin = 2, numbersMin = 4, symbolsMin = 3)
        for (weight in listOf(0, 30, 60, 100)) {
            repeat(32) {
                val result = PasswordGenerator.generateSymbolPassword(rules, pattern, weight)
                assertEquals(12, result.length)
                assertEquals(3, result.count(Char::isUpperCase))
                assertEquals(2, result.count(Char::isLowerCase))
                assertEquals(4, result.count(Char::isDigit))
                assertEquals(3, result.count { it == '!' })
                assertTrue(result.none { it in "0OlI1{}" })
            }
        }
        val lower = rules.copy(includeUppercase = false, includeNumbers = false, includeSymbols = false)
        assertTrue(PasswordGenerator.generateSymbolPassword(lower, pattern, 100).all(Char::isLowerCase))
    }

    @Test fun intermediateWeightGuidesOnlyPartOfThePassword() {
        fun matchingPositions(weight: Int): Int = List(100) {
            val result = PasswordGenerator.generateSymbolPassword(options, pattern, weight)
            result.indices.count { index ->
                when (index) {
                    0 -> result[index].isUpperCase()
                    in 1..6 -> result[index].isLowerCase()
                    in 7..10 -> result[index].isDigit()
                    else -> result[index] == '!'
                }
            }
        }.sum()
        val random = matchingPositions(0)
        val partial = matchingPositions(50)
        assertTrue(random < 600)
        assertTrue(partial in 600..1050)
        assertEquals(1200, matchingPositions(100))
    }

    @Test fun noUsablePatternUsesTheOrdinaryRules() {
        val unusable = PasswordPattern.analyze(sequenceOf("", "    ", "123456", "!!!!", "a".repeat(129)))
        assertEquals(PasswordPattern.Empty, unusable)
        assertEquals(PasswordPattern.Empty, PasswordPattern.analyze(sequenceOf("abcd123", "123ABCD")))
        val digits = options.copy(includeUppercase = false, includeLowercase = false, includeSymbols = false)
        val result = PasswordGenerator.generateSymbolPassword(digits, unusable, 100)
        assertEquals(12, result.length)
        assertTrue(result.all { it in '2'..'9' })
        assertEquals("", PasswordGenerator.generateSymbolPassword(digits.copy(includeNumbers = false), pattern, 100))
    }
}
