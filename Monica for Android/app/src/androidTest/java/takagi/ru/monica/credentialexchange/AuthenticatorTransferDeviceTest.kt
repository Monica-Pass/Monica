package takagi.ru.monica.credentialexchange

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.ExportDataScreen
import takagi.ru.monica.ui.screens.ImportDataScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.util.AuthenticatorTransfer
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.TotpViewModel

class AuthenticatorTransferDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(res: Int) = context.getString(res)
    private val password = "Synthetic-Transfer-Fixture-212"
    private val security by lazy { SecurityManager(context) }
    private val db by lazy { PasswordDatabase.getDatabase(context) }
    private fun tempFile(suffix: String) =
        File.createTempFile("otp212-", suffix, File(context.cacheDir, "temp_share").apply { mkdirs() })

    private fun picker(file: File) = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>,
                input: I, options: ActivityOptionsCompat?) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(uri))
            }
        }
    }

    @org.junit.Before fun prepareStore() {
        org.junit.Assume.assumeTrue(context.packageName.endsWith(".localedebug"))
        check(runBlocking { takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) }
            is takagi.ru.monica.security.SecureStartupResult.Ready)
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        SessionManager.markUnlocked()
    }
    @org.junit.After fun lock() { SessionManager.markLocked() }
    private fun select(res: Int) = compose.onNodeWithText(text(res)).performScrollTo().performClick()

    @Test fun googleQrFromGalleryIsReviewedBeforeImport() {
        val input = tempFile(".png")
        val owner = picker(input)
        val sample = TotpData(secret = "AEBAGBAFAYDQQCIK", issuer = "Fixture212", accountName = "Gallery")
        val code = QRCodeWriter().encode(AuthenticatorTransfer.googlePages(listOf(sample)).pages.single(),
            BarcodeFormat.QR_CODE, 720, 720)
        val rgb = IntArray(720 * 720) { if (code[it % 720, it / 720]) -16777216 else -1 }
        val dao = db.secureItemDao()
        fun saved() = runBlocking { dao.getAllItemsIncludingArchived().first().filter {
            it.itemType == ItemType.TOTP && TotpDataResolver.parseStoredItemData(it.itemData,
                decryptIfNeeded = security::decryptDataIfMonicaCiphertext)?.issuer == sample.issuer
        } }
        check(saved().isEmpty())
        try {
        input.outputStream().use {
            check(Bitmap.createBitmap(rgb, 720, 720, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        compose.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { MonicaTheme {
            val model = viewModel { TotpViewModel(SecureItemRepository(dao), PasswordRepository(db.passwordEntryDao()),
                context, db.localKeePassDatabaseDao(), security, AppLocaleStringResolver(context)) }
            ImportDataScreen(authenticatorModel = model, onNavigateBack = {}, onImport = { error("file") },
                onImportAegis = { error("file") }, onImportEncryptedAegis = { _, _ -> error("file") },
                onImportSteamMaFile = { error("file") }, onImportZip = { _, _, _ -> error("file") })
        } } }
        if (compose.onAllNodesWithText(text(R.string.exchange_files)).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText(text(R.string.exchange_files)).performClick()
        }
        select(R.string.import_type_monica_backup_title)
        select(R.string.google_otp_qr)
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.import_data_select_file)).assertDoesNotExist()
        compose.onNode(hasText(text(R.string.google_otp_scan)) and hasClickAction() and
            !hasText(text(R.string.google_otp_qr))).assertIsEnabled().performClick()
        compose.onNodeWithText(text(R.string.qr_pick_from_gallery)).performClick()
        val confirm = context.getString(R.string.totp_migration_import_selected, 1)
        compose.waitUntil(15000) { compose.onAllNodesWithText(confirm).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(saved().isEmpty())
        compose.onNodeWithText(confirm).performClick()
        compose.waitUntil(15000) { saved().size == 1 }
        val stored = TotpDataResolver.parseStoredItemData(saved().single().itemData,
            decryptIfNeeded = security::decryptDataIfMonicaCiphertext)
        assertTrue(stored?.secret == sample.secret && stored.accountName == sample.accountName)
        } finally {
            input.delete()
            saved().forEach { runBlocking { dao.deleteItemById(it.id) } }
        }
    }

    @Test fun csvRequiresConfirmationAndCombinesBoundAndStandaloneEntries() {
        val file = tempFile(".csv")
        val owner = picker(file)
        val passwords = db.passwordEntryDao()
        val ids = mutableListOf<Long>()
        val items = db.secureItemDao()
        var linkedId: Long? = null
        try {
            runBlocking {
                listOf("AEBAGBAF", "AEBAGBAFAY").forEachIndexed { index, key ->
                    ids += passwords.insertPasswordEntry(PasswordEntry(title = "Login", username = "User$index",
                        website = "", password = security.encryptData("unused"), authenticatorKey = security.encryptData(key)))
                }
                val linked = TotpData(secret = "AEBAGBAF", issuer = "Linked", accountName = "Account",
                    boundPasswordId = ids.first(), period = 60)
                linkedId = items.insertItem(SecureItem(itemType = ItemType.TOTP, title = "Linked",
                    itemData = security.encryptData(Json.encodeToString(linked))))
            }
            compose.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                MonicaTheme { ExportDataScreen(onNavigateBack = {}, onExportZip = { _, _, _, _, _ -> error("zip") },
                    onExportKdbx = { _, _, _, _ -> error("kdbx") },
                    onLoadSteamMaFileCandidates = { Result.success(emptyList()) },
                    onExportSteamMaFile = { _, _, _, _ -> error("steam") }) }
            } }
            select(R.string.transfer_zip_title)
            select(R.string.totp_csv_title)
            compose.onNodeWithTag("database_export_start").performClick()
            compose.onNodeWithText(text(R.string.otp_export_warning)).assertExists()
            assertEquals(0L, file.length())
            compose.onNode(hasSetTextAction()).performTextInput(password)
            compose.onNode(hasText(text(R.string.start_export)) and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(15000) { file.length() > 0 }
            val lines = file.readLines()
            assertEquals(3, lines.size)
            assertTrue(lines.contains("\"Linked\",\"Account\",AEBAGBAF,SHA1,6,60"))
            assertTrue(lines.contains("\"Login\",\"User1\",AEBAGBAFAY,SHA1,6,30"))
        } finally {
            file.delete()
            runBlocking {
                linkedId?.let { items.deleteItemById(it) }
                ids.forEach { passwords.deletePasswordEntryById(it) }
            }
        }
    }

    @Test fun confirmedExportPaginatesAndLockClearsQr() {
        val dao = db.secureItemDao()
        val ids = mutableListOf<Long>()
        try {
            runBlocking {
                repeat(12) { index ->
                    val key = if (index == 0) "AEBAGBAFAYDQQCIKA" else "AEBAGBAF"
                    val data = TotpData(secret = key, issuer = "Fixture", accountName = "Account $index")
                    ids += dao.insertItem(SecureItem(itemType = ItemType.TOTP, title = data.accountName,
                        itemData = security.encryptData(Json.encodeToString(data)), isDeleted = index == 11))
                }
                for (payload in listOf("{broken", "invalid!")) {
                    ids += dao.insertItem(SecureItem(itemType = ItemType.TOTP, title = "Malformed",
                        itemData = security.encryptData(payload)))
                }
            }
            compose.setContent { MonicaTheme {
                ExportDataScreen(onNavigateBack = {}, onExportZip = { _, _, _, _, _ -> error("zip") },
                    onExportKdbx = { _, _, _, _ -> error("kdbx") },
                    onLoadSteamMaFileCandidates = { Result.success(emptyList()) },
                    onExportSteamMaFile = { _, _, _, _ -> error("steam") })
            } }
            select(R.string.transfer_zip_title)
            compose.onNodeWithText(text(R.string.totp_csv_title)).assertExists()
            select(R.string.google_otp_qr)
            compose.onNodeWithTag("database_export_start").performClick()
            compose.onNodeWithText(text(R.string.cancel)).performClick()
            compose.onNodeWithText("1 / 2").assertDoesNotExist()
            compose.onNodeWithTag("database_export_start").performClick()
            compose.onNode(hasSetTextAction()).performTextInput(password)
            compose.onNode(hasText(text(R.string.start_export)) and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("1 / 2").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(context.getString(R.string.otp_export_count, 11, 2)).assertExists()
            compose.waitUntil(15000) {
                compose.onAllNodesWithContentDescription(text(R.string.google_otp_qr)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription(text(R.string.google_otp_qr)).assertIsDisplayed()
            compose.onNodeWithContentDescription(text(R.string.next)).performScrollTo().assertIsDisplayed().performClick()
            compose.onNodeWithText("2 / 2").assertIsDisplayed()
            compose.onNodeWithContentDescription(text(R.string.previous)).performScrollTo().assertIsDisplayed().performClick()
            compose.onNodeWithText("1 / 2").assertIsDisplayed()
            compose.runOnIdle { SessionManager.markLocked() }
            compose.onNodeWithText("1 / 2").assertDoesNotExist()
            compose.onNodeWithContentDescription(text(R.string.google_otp_qr)).assertDoesNotExist()
        } finally {
            runBlocking { ids.forEach { dao.deleteItemById(it) } }
            SessionManager.markLocked()
        }
    }
}
