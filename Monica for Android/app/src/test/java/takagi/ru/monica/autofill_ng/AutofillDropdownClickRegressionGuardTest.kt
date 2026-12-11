package takagi.ru.monica.autofill_ng

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillDropdownClickRegressionGuardTest {

    @Test
    fun dropdownCipherSuggestionsUseDirectValuesAndKeepManualFallback() {
        val source = projectFile(
            "app/src/main/java/takagi/ru/monica/autofill_ng/builder/FillResponseBuilderNg.kt"
        ).readText()
        val buildBody = source.substringAfter("fun build(")
            .substringBefore("private fun buildCipherDataset(")
        val cipherDatasetBody = source.substringAfter("private fun buildCipherDataset(")
            .substringBefore("private fun buildStrongPasswordSuggestionDataset(")
        val authIntentBody = source.substringAfter("private fun createCipherAuthPendingIntent(")
            .substringBefore("private fun buildVaultItemDataset(")

        assertTrue(
            "Concrete dropdown suggestions should keep the 1.0.281 direct-fill behavior instead of requiring a callback before values can be applied.",
            cipherDatasetBody.contains("partition.filledItems.forEach { filledItem ->") &&
                cipherDatasetBody.contains("value = filledItem.value")
        )
        assertTrue(
            "Only verification, a code computed at selection, or an opted-in post-fill action should wrap a dropdown dataset.",
            cipherDatasetBody.contains("if ((partition.requiresAuthentication || partition.codeOnSelection || needsOtpCallback) && authPendingIntent != null)") &&
                cipherDatasetBody.contains("datasetBuilder.setAuthentication(authPendingIntent.intentSender)")
        )
        assertTrue(
            "Manual picker fallback should remain available even when direct autofill has a single match.",
            buildBody.contains("responseBuilder.addDataset(\r\n            buildVaultItemDataset") ||
                buildBody.contains("responseBuilder.addDataset(\n            buildVaultItemDataset")
        )
        assertFalse(
            "Manual picker fallback must not be hidden behind preferDirectAutoFill; it is the safety path when device-specific direct suggestions misbehave.",
            buildBody.contains("!request.preferDirectAutoFill || filledData.filledPartitions.size != 1")
        )
        assertTrue(
            "Callback autofill IDs and hints must be produced from the same ordered target list.",
            authIntentBody.contains("autofillIds = ArrayList(targets.map { it.autofillId })") &&
                authIntentBody.contains("autofillHints = ArrayList(targets.map { it.hintName })")
        )
        assertFalse(
            "Callback IDs must not come only from filledItems while hints come from all views; that mismatch makes dropdown clicks flash without filling.",
            authIntentBody.contains("partition.filledItems.map { it.autofillId }.distinct()")
        )
    }

    @Test
    fun filledCipherValuesNeverUsePlaceholderSentinel() {
        val source = projectFile(
            "app/src/main/java/takagi/ru/monica/autofill_ng/builder/FilledDataBuilderNg.kt"
        ).readText()
        val cipherBody = source.substringAfter("private fun buildCipherForResponse(")
            .substringBefore("private fun decryptForAutofill(")

        assertFalse(
            "Concrete cipher suggestions must never put the PLACEHOLDER sentinel into AutofillValue fields.",
            cipherBody.contains("MANUAL_PLACEHOLDER_VALUE") ||
                cipherBody.contains("\"PLACEHOLDER\"")
        )
        assertTrue(
            "Concrete cipher suggestions should resolve real fill values through the autofill secret resolver.",
            cipherBody.contains("val usernameValue = decryptForAutofill(entry.username)") &&
                cipherBody.contains("val passwordValue = if (needsPassword) decryptForAutofill(entry.password)")
        )
        assertTrue(
            "Locked authenticated suggestions should remain visible without carrying real values or placeholders.",
            source.contains("requiresAuthentication = requireAuthentication") &&
                source.contains("value = null") &&
                source.contains("username = \"\"") &&
                source.contains("password = \"\"")
        )
    }

    private fun projectFile(relativePath: String): File {
        val candidates = mutableListOf<File>()
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null) {
            candidates += File(dir, relativePath)
            dir = dir.parentFile
        }

        return candidates.firstOrNull { it.isFile }
            ?: error("Unable to find project file: $relativePath from ${System.getProperty("user.dir")}")
    }
}
