package takagi.ru.monica.ui.components

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemEditorSaveFabGuardTest {

    @Test
    fun sharedSaveFabGuardsClicksAndExposesDisabledAndAccessibleSemantics() {
        val source = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/components/ItemEditorComponents.kt"
        ).readText()
        val fabSection = source.substringAfter("internal fun ItemEditorSaveFab(")

        assertTrue(fabSection.contains("val enabled = canSave && !isSaving"))
        assertTrue(fabSection.contains("val saveLabel = stringResource(R.string.save)"))
        assertTrue(fabSection.contains("ExtendedFloatingActionButton("))
        assertTrue(fabSection.contains("onClick = { if (enabled) onClick() }"))
        assertTrue(fabSection.contains("contentDescription = saveLabel"))
        assertTrue(fabSection.contains("if (!enabled) disabled()"))
        assertTrue(fabSection.contains("Text(saveLabel, maxLines = 1)"))
        assertTrue(fabSection.contains("Icons.Default.Save"))
        assertTrue(fabSection.contains("androidx.compose.material3.LoadingIndicator("))
        assertTrue(fabSection.contains("Modifier.size(22.dp).clearAndSetSemantics {}"))
        assertTrue(fabSection.contains("MaterialTheme.colorScheme.primaryContainer"))
        assertTrue(fabSection.contains("MaterialTheme.colorScheme.onPrimaryContainer"))
        assertTrue(fabSection.contains("MaterialTheme.colorScheme.surfaceVariant"))
        assertTrue(fabSection.contains("MaterialTheme.colorScheme.onSurfaceVariant"))
        assertTrue(fabSection.contains("defaultElevation = 0.dp"))
    }

    @Test
    fun standardAddEditScreensReuseSharedSaveFabAndPreserveTestTags() {
        val expectations = listOf(
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditPasswordScreen.kt" to "password_editor_save",
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditBankCardScreen.kt" to null,
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditDocumentScreen.kt" to "document_editor_save",
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditTotpScreen.kt" to null,
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditApiTokenScreen.kt" to "api_token_save",
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditBillingAddressScreen.kt" to null,
        )

        expectations.forEach { (relativePath, expectedTag) ->
            val source = projectFile(relativePath).readText()
            assertEquals(
                "Expected exactly one ItemEditorSaveFab call in $relativePath",
                1,
                Regex("""\bItemEditorSaveFab\s*\(""").findAll(source).count()
            )
            assertFalse(
                "Legacy FloatingActionButton save should be removed from $relativePath",
                Regex("""floatingActionButton\s*=\s*\{[\s\S]{0,400}\bFloatingActionButton\s*\(""").containsMatchIn(source)
            )
            if (expectedTag != null) {
                assertTrue(
                    "Expected test tag $expectedTag to remain in $relativePath",
                    source.contains("""Modifier.testTag("$expectedTag")""")
                )
            }
        }
    }

    @Test
    fun outOfScopeEditorsAndPasswordExtraCredentialActionStayUnchanged() {
        val passwordSource = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditPasswordScreen.kt"
        ).readText()
        assertTrue(passwordSource.contains("PasswordCredentialEditorBar("))
        assertTrue(passwordSource.contains("SmallFloatingActionButton("))
        assertTrue(passwordSource.contains("R.string.add_credential"))

        val noteSource = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditNoteScreen.kt"
        ).readText()
        assertTrue(noteSource.contains("floatingActionButton = {}"))
    }

    private fun projectFile(relativePath: String): File {
        var directory = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (
            directory.parentFile != null &&
            !File(directory, "settings.gradle").exists() &&
            !File(directory, "settings.gradle.kts").exists()
        ) {
            directory = directory.parentFile!!.canonicalFile
        }
        return File(directory, relativePath)
    }
}
