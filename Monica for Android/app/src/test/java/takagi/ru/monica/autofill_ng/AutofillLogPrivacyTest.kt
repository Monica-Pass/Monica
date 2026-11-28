package takagi.ru.monica.autofill_ng

import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import takagi.ru.monica.autofill_ng.core.AutofillLogger

class AutofillLogPrivacyTest {
    @Before fun setup() { AutofillLogger.clear(); AutofillLogger.setEnabled(true) }
    @After fun cleanup() { AutofillLogger.clear() }

    @Test fun structuredSecretKeysNeverExposeValuesOrFragments() {
        val secret = "Short! with, commas} and\n第二行"
        AutofillLogger.i("Privacy", "Synthetic event", mapOf("password" to secret, "newPassword" to secret,
            "otp" to 123456, "token" to "tok!", "fieldValue" to secret, "passwordLength" to 32, "hasPassword" to true))
        val entry = AutofillLogger.getRecentLogs().single()
        listOf("Short!", "commas", "第二行", "123456", "tok!").forEach { assertFalse(AutofillLogger.exportLogs().contains(it)) }
        assertEquals("32", entry.metadata["passwordLength"])
        assertEquals("true", entry.metadata["hasPassword"])
    }
    @Test fun exceptionMessagesAndCausesAreNotDiagnosticPayloads() {
        AutofillLogger.e("Privacy", "Synthetic failure", IllegalStateException("Unlabelled! arbitrary secret",
            IllegalArgumentException("Nested! credential")))
        val out = AutofillLogger.exportLogs()
        assertFalse(out.contains("Unlabelled!")); assertFalse(out.contains("Nested!"))
        assertTrue(out.contains("IllegalStateException"))
    }
    @Test fun labelledQuotedAndMultilineSecretsAreRemovedEntirely() {
        listOf("password=alpha,tail}", "password=\"alpha beta,tail}\"", "newPassword='alpha\nbeta'", "密码：alpha beta", "otp=123456").forEach {
            AutofillLogger.i("Privacy", it)
        }
        val out = AutofillLogger.exportLogs()
        listOf("alpha", "beta", "tail", "123456").forEach { assertFalse(out.contains(it)) }
    }
}
