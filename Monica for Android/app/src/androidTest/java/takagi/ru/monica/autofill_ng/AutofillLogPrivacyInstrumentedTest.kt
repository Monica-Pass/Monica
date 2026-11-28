package takagi.ru.monica.autofill_ng

import android.os.Process
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.core.AutofillDiagnostics
import takagi.ru.monica.autofill_ng.core.AutofillLogger
import java.util.UUID

class AutofillLogPrivacyInstrumentedTest {
    @Test fun generatedSecretsStayOutOfMemoryDiskDiagnosticsAndLogcat() {
        check(Process.myUid() / 100000 > 0) { "Use an isolated synthetic user" }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val marker = "privacy-check-${SystemClock.uptimeMillis()}"
        val fragment = UUID.randomUUID().toString().take(8)
        val secret = "$fragment! short, quoted}\n第二行"
        val legacy = context.filesDir.resolve("autofill_logs/autofill_structured_v3.log")
        val before = legacy.takeIf { it.exists() }?.readBytes()
        legacy.parentFile!!.mkdirs()
        legacy.writeText("legacy unlabelled $secret")
        try {
            AutofillLogger.initialize(context)
            AutofillLogger.i("SAVE", marker, mapOf("password" to secret, "newPassword" to secret,
                "fieldValue" to secret, "otp" to 654321, "passwordLength" to 32, "hasPassword" to true))
            AutofillLogger.e("SAVE", "$marker failure", IllegalStateException(secret, IllegalArgumentException(secret)))
            AutofillLogger.i("SAVE", "$marker password=\"$secret\"")
            AutofillLogger.w("SAVE", "$marker warning", IllegalArgumentException(secret))
            val diagnostics = AutofillDiagnostics(context)
            diagnostics.logError("SAVE", "$marker diagnostic", IllegalArgumentException(secret))
            val deadline = SystemClock.elapsedRealtime() + 5000
            while (!AutofillLogger.exportPersistedLogs().contains("$marker diagnostic") && SystemClock.elapsedRealtime() < deadline) {
                SystemClock.sleep(25)
            }
            val memory = AutofillLogger.exportLogs()
            val disk = AutofillLogger.exportPersistedLogs()
            val logcat = android.os.ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.uiAutomation.executeShellCommand("logcat -d --pid=${Process.myPid()} -t 200 MonicaAutofill:I '*:S'")
            ).bufferedReader().use { it.readText() }
            listOf(memory, disk, diagnostics.exportLogs(), logcat).forEach { output ->
                assertTrue("Missing synthetic marker", output.contains(marker))
                assertFalse("Secret fragment in diagnostic output", output.contains(fragment))
                assertFalse("Secret suffix in diagnostic output", output.contains("第二行"))
                assertFalse("OTP in diagnostic output", output.contains("654321"))
            }
            assertTrue(disk.contains("IllegalStateException"))
            assertTrue(memory.contains("passwordLength=32"))
            assertTrue(legacy.readText().contains(fragment)) // preserved, never re-exported
        } finally {
            if (before != null) legacy.writeBytes(before) else legacy.delete()
        }
    }
}
