package takagi.ru.monica.utils

import takagi.ru.monica.testing.readSourceText

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.ui.cardwallet.mergeVisibleWalletOrder
import takagi.ru.monica.data.PasswordListQuickFilterItem
import takagi.ru.monica.ui.mergeVisibleQuickFilterOrder

class OrderingPersistenceGuardTest {

    @Test
    fun cardWalletUsesManualOrderBeforeUpdateTimeAndPersistsOneBatch() {
        val source = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/screens/CardWalletScreen.kt"
        ).readSourceText()
        val preparation = projectFile("app/src/main/java/takagi/ru/monica/ui/cardwallet/WalletListPreparation.kt").readSourceText()
        val orderingBlock = projectFile("app/src/main/java/takagi/ru/monica/rustcore/RustListSortCore.kt").readSourceText()
        val dragBlock = source
            .substringAfter("LaunchedEffect(reorderableLazyListState.isAnyItemDragging)")
            .substringBefore("LazyColumn(")

        assertTrue(source.contains("val allWalletItems = preparedWalletState.items"))
        assertTrue(preparation.contains("RustListSortCore.sort(items, tieById = true) { it.item }"))
        assertTrue(orderingBlock.indexOf("thenBy { itemOf(it).sortOrder }") >= 0)
        assertTrue(
            "Manual order must win over update time or a dragged card immediately jumps back.",
            orderingBlock.indexOf("thenBy { itemOf(it).sortOrder }") <
                orderingBlock.indexOf("thenByDescending { itemOf(it).updatedAt.time }")
        )
        assertTrue(dragBlock.contains("mergeVisibleWalletOrder("))
        assertTrue(dragBlock.contains("bankCardViewModel.updateSortOrders(newOrders)"))
        assertFalse(
            "ALL view must not split one drag into competing per-type Room emissions.",
            dragBlock.contains("docOrders") || dragBlock.contains("addressOrders")
        )
    }

    @Test
    fun filteredWalletReorderKeepsHiddenItemsInTheirSlots() {
        assertEquals(
            listOf(1L, 4L, 3L, 2L, 5L),
            mergeVisibleWalletOrder(
                allItemIds = listOf(1L, 2L, 3L, 4L, 5L),
                reorderedVisibleItemIds = listOf(4L, 2L)
            )
        )
    }

    @Test
    fun mdbxPersistsAndRestoresManualOrder() {
        val mdbx2 = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/Mdbx2Repository.kt"
        ).readSourceText()
        val legacyMdbx = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/MdbxVaultStore.kt"
        ).readSourceText()
        val importSource = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/MdbxViewModel.kt"
        ).readSourceText()
        val secureRepository = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/SecureItemRepository.kt"
        ).readSourceText()
        // U4: the password payload sort_order lives in the shared builder both engines delegate to.
        val passwordPayloadBuilder = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/MdbxPasswordPayloadBuilder.kt"
        ).readSourceText()

        assertTrue(mdbx2.countOccurrences(".put(\"sort_order\",") >= 1)
        assertTrue(legacyMdbx.countOccurrences(".put(\"sort_order\",") >= 1)
        assertTrue(passwordPayloadBuilder.countOccurrences(".put(\"sort_order\",") >= 1)
        assertTrue(importSource.countOccurrences("payload.has(\"sort_order\")") >= 2)
        assertTrue(secureRepository.contains("mirrorSortOrderItems(reorderedItems)"))
        assertTrue(secureRepository.contains("catch (error: MdbxVaultNotFoundException)"))
        assertFalse(secureRepository.contains("runCatching { repository.upsertSecureItems(group) }"))
    }

    @Test
    fun quickFilterGridReordersOnlyVisibleItemsWithoutLosingHiddenSettings() {
        val favorite = PasswordListQuickFilterItem.FAVORITE
        val twoFa = PasswordListQuickFilterItem.TWO_FA
        val hiddenCardWallet = PasswordListQuickFilterItem.CARD_WALLET
        val notes = PasswordListQuickFilterItem.NOTES

        assertEquals(
            listOf(notes, twoFa, hiddenCardWallet, favorite),
            mergeVisibleQuickFilterOrder(
                fullOrder = listOf(favorite, twoFa, hiddenCardWallet, notes),
                reorderedVisibleItems = listOf(notes, twoFa, favorite)
            )
        )

        val source = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordQuickFilterEditGrid.kt"
        ).readSourceText()
        // Column count is responsive; device tests verify stable geometry in both modes.
        assertTrue(source.contains("shouldShowQuickFilterItem("))
        assertFalse(source.contains("GridCells.Adaptive"))

        val chipsSource = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordQuickFilterChips.kt"
        ).readSourceText()
        assertTrue(
            chipsSource.contains(
                "if (item == PasswordListQuickFilterItem.AUTHENTICATOR) return false"
            )
        )
    }

    @Test
    fun staleMdbxSortReferencesAreNarrowlyHandledForPasswordsAndSecureItems() {
        val router = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/MdbxRepositoryRouter.kt"
        ).readSourceText()
        val passwordRepository = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/PasswordRepository.kt"
        ).readSourceText()
        val secureRepository = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/SecureItemRepository.kt"
        ).readSourceText()

        assertTrue(router.contains("throw MdbxVaultNotFoundException(databaseId)"))
        assertTrue(passwordRepository.contains("catch (error: MdbxVaultNotFoundException)"))
        assertTrue(secureRepository.contains("catch (error: MdbxVaultNotFoundException)"))
        assertFalse(passwordRepository.contains("runCatching { repository.upsertPasswords(group) }"))
        assertFalse(secureRepository.contains("runCatching { repository.upsertSecureItems(group) }"))
    }

    @Test
    fun keepassCredentialFieldsUseTheSharedMultilingualKeyboardPolicy() {
        val policy = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/screens/KeePassCredentialKeyboardOptions.kt"
        ).readSourceText()
        val entryPoints = listOf(
            "LocalKeePassScreen.kt",
            "KeePassNativeDatabaseSettingsScreen.kt",
            "LocalKeePassGoogleDriveBrowser.kt",
            "LocalKeePassOneDriveBrowser.kt",
            "LocalKeePassWebDavBrowser.kt"
        ).map { name ->
            projectFile("app/src/main/java/takagi/ru/monica/ui/screens/$name").readSourceText()
        }

        assertTrue(policy.contains("keyboardType = KeyboardType.Text"))
        assertTrue(policy.contains("autoCorrectEnabled = false"))
        assertTrue(policy.contains("capitalization = KeyboardCapitalization.None"))
        assertTrue(entryPoints.all { it.contains("keepassCredentialKeyboardOptions()") })
    }

    @Test
    fun fullBackupRoundTripsManualOrderWithLegacyDefault() {
        val webDav = projectFile(
            "app/src/main/java/takagi/ru/monica/utils/WebDavHelper.kt"
        ).readSourceText()
        val exportModel = projectFile(
            "app/src/main/java/takagi/ru/monica/util/DataExportImportManager.kt"
        ).readSourceText()
        val restoreApplier = projectFile(
            "app/src/main/java/takagi/ru/monica/utils/BackupRestoreApplier.kt"
        ).readSourceText()

        assertTrue(webDav.countOccurrences("val sortOrder: Int = 0") >= 4)
        assertTrue(webDav.contains("sortOrder = password.sortOrder"))
        assertTrue(webDav.countOccurrences("sortOrder = item.sortOrder") >= 3)
        assertTrue(webDav.countOccurrences("sortOrder = longField(\"sortOrder\").toInt()") >= 3)
        assertTrue(exportModel.contains("val sortOrder: Int = 0"))
        assertTrue(restoreApplier.contains("sortOrder = exportItem.sortOrder"))
    }

    private fun String.countOccurrences(needle: String): Int =
        windowed(needle.length, step = 1).count { it == needle }

    private fun projectFile(relativePath: String): File {
        val candidates = mutableListOf<File>()
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null) {
            candidates += File(dir, relativePath)
            dir = dir.parentFile
        }
        return candidates.firstOrNull(File::isFile)
            ?: error("Unable to find project file: $relativePath")
    }
}
