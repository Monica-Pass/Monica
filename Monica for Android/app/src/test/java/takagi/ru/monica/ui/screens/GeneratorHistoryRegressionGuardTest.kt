package takagi.ru.monica.ui.screens

import takagi.ru.monica.testing.readSourceText

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratorHistoryRegressionGuardTest {

    @Test
    fun privateKeysStayOutsideOrdinaryGeneratedPasswordHistory() {
        val source = projectFile("app/src/main/java/takagi/ru/monica/ui/screens/SshGeneratedResult.kt").readSourceText()
        assertTrue(source.contains("sensitive = sensitive"))
        assertFalse(source.contains("appendGeneratorHistory("))
        val model = projectFile("app/src/main/java/takagi/ru/monica/viewmodel/GeneratorViewModel.kt").readSourceText()
        assertTrue(model.contains("type !in setOf(\"SYMBOL\", \"PASSWORD\", \"PASSPHRASE\", \"PIN\")"))
    }

    private fun projectFile(path: String): File {
        var dir = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (
            dir.parentFile != null &&
            !File(dir, "settings.gradle").exists() &&
            !File(dir, "settings.gradle.kts").exists()
        ) {
            dir = dir.parentFile!!.canonicalFile
        }
        return File(dir, path)
    }
}
