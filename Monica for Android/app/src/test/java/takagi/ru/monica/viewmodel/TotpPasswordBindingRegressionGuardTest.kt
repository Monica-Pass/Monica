package takagi.ru.monica.viewmodel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TotpPasswordBindingRegressionGuardTest {

    @Test
    fun passwordEditorPreservesBindingsAndRoutesVirtualBitwardenItemsToTheirLogin() {
        val addPasswordSource = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/screens/AddEditPasswordScreen.kt"
        ).readText()
        val totpViewModelSource = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/TotpViewModel.kt"
        ).readText()
        val mainActivitySource = projectFile(
            "app/src/main/java/takagi/ru/monica/MainActivity.kt"
        ).readText()
        val screensSource = projectFile(
            "app/src/main/java/takagi/ru/monica/navigation/Screens.kt"
        ).readText()
        val saveTotpSection = addPasswordSource
            .substringAfter("// Save TOTP if authenticatorKey is provided")
            .substringBefore("} else if (currentAuthKey.isEmpty()")
        val savePasswordBoundTotpBody = totpViewModelSource
            .substringAfter("fun savePasswordBoundTotp(")
            .substringBefore("/**\n     * 根据ID获取TOTP项目")
        val addEditTotpRouteBody = mainActivitySource
            .substringAfter("route = Screen.AddEditTotp.route")
            .substringBefore("route = Screen.WalletAdd.route")

        assertTrue(
            "Password editor must save authenticator data through the bound TOTP path.",
            saveTotpSection.contains("totpViewModel.savePasswordBoundTotps(") &&
                saveTotpSection.contains("passwordIds = savedPasswordIds.ifEmpty { listOf(firstPasswordId) }") &&
                saveTotpSection.contains("totpData = totpData")
        )
        assertTrue(
            "The bound TOTP path must update the selected persisted item first, then fall back to an existing binding.",
            savePasswordBoundTotpBody.contains("repository.getItemsByType(ItemType.TOTP).first()") &&
                savePasswordBoundTotpBody.contains("val activeStoredItems = existingStoredTotps.mapNotNull") &&
                savePasswordBoundTotpBody.contains("data.boundPasswordId == passwordId") &&
                savePasswordBoundTotpBody.contains("val preferredItem = selectedSourceItem") &&
                savePasswordBoundTotpBody.contains("preferredTotpId != null && item.id == preferredTotpId") &&
                savePasswordBoundTotpBody.contains("id = preferredItem?.first?.id")
        )
        assertTrue(
            "When no persisted binding exists, saveTotpItemInternal must be allowed to create one so the authenticator page opens a real item instead of an empty virtual entry.",
            savePasswordBoundTotpBody.contains("title = metadataSource?.first?.title ?: title") &&
                savePasswordBoundTotpBody.contains("notes = metadataSource?.first?.notes ?: notes") &&
                savePasswordBoundTotpBody.contains("isFavorite = metadataSource?.first?.isFavorite ?: isFavorite")
        )
        assertTrue(
            "A selected persisted authenticator must keep its storage source while only the binding metadata changes.",
            savePasswordBoundTotpBody.contains("val preserveSelectedSourceStorage") &&
                savePasswordBoundTotpBody.contains("followBoundPasswordStorage = !preserveSelectedSourceStorage")
        )
        assertFalse(
            "Local passwords still need an editable stored authenticator when no binding exists.",
            savePasswordBoundTotpBody.contains("No persisted bound TOTP for passwordId=") ||
                savePasswordBoundTotpBody.contains("return@launch\n                }\n                val boundPassword")
        )
        assertTrue(
            "New authenticator navigation must use a non-negative sentinel so negative virtual ids remain editable.",
            screensSource.contains("\"add_edit_totp/0\"") &&
                !screensSource.contains("\"add_edit_totp/-1\"")
        )
        assertTrue(
            "Virtual IDs must wait for the first database result through the editor loader.",
            totpViewModelSource.contains("if (id < 0) return allTotpItemsSource.first().firstOrNull { it.id == id }") &&
                totpViewModelSource.substringAfter("fun loadTotpForEditor(")
                    .substringBefore("} catch").contains("requireNotNull(getTotpItemById(id))") &&
                addEditTotpRouteBody.contains("if (totpId == 0L) null else totpViewModel.loadTotpForEditor(totpId)")
        )
        val missingItemBranch = addEditTotpRouteBody
            .substringAfter("if (totpId != 0L && item == null) {", "")
            .substringBefore("}")
        assertTrue(
            "A failed lookup for any existing ID must leave the editor without creating a new item.",
            missingItemBranch.contains("navController.popBackStack()") &&
                missingItemBranch.contains("return@LaunchedEffect")
        )
        assertTrue(
            "Virtual Bitwarden edits must open the owning Login.",
            addEditTotpRouteBody.contains("if (totpId < 0 && item?.bitwardenVaultId != null)") &&
                addEditTotpRouteBody.contains("Screen.AddEditPassword.createRoute(-totpId)") &&
                addEditTotpRouteBody.contains("totpId = if (totpId > 0) totpId else null")
        )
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
