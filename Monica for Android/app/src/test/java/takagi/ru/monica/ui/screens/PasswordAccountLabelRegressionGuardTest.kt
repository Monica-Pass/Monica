package takagi.ru.monica.ui.screens

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordAccountLabelRegressionGuardTest {

    @Test
    fun accountLabelStaysConsistentWhenUsernameSeparationIsDisabled() {
        val addEditSource = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditPasswordScreen.kt"
        ).readText()
        val detailSource = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/screens/PasswordDetailScreen.kt"
        ).readText()
        val basicInfo = detailSource.substringAfter("fun BasicInfoCard(")
            .substringBefore("fields.forEachIndexed")
        val account = "add(stringResource(R.string.field_account) to entry.username)"
        val separation = "if (separateUsernameAccountEnabled && separatedUsername.isNotEmpty())"
        val username = "add(stringResource(R.string.autofill_username) to separatedUsername)"
        assertTrue(addEditSource.contains("val fieldAccountLabel = stringResource(R.string.field_account)") &&
            addEditSource.contains("label = { Text(fieldAccountLabel) }"))
        val order = listOf(account, separation, username).map(basicInfo::indexOf)
        assertTrue("The account label is unconditional and distinct from the optional username",
            order.all { it >= 0 } && order.zipWithNext().all { (a, b) -> a < b })
        assertFalse(basicInfo.contains("R.string.autofill_username) to entry.username"))
    }

    private fun projectFile(relativePath: String): File {
        var directory = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (
            directory.parentFile != null &&
            !File(directory, "settings.gradle").exists() &&
            !File(directory, "settings.gradle.kts").exists()
        ) {
            directory = directory.parentFile!!
        }
        return File(directory, relativePath)
    }
}
