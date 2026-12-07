package takagi.ru.monica.credentialexchange

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.*
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.ui.LocalUiSecurityManager
import takagi.ru.monica.ui.screens.AddEditTotpScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.util.*
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.viewmodel.TotpViewModel

/** Synthetic fixtures for #199; no external accounts or existing vaults. */
class OtpTypeAuthorityDeviceTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var f: TransferFixture
    private lateinit var model: TotpViewModel
    private val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

    @Before fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking { assertTrue(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready) }
        f = TransferFixture()
        model = newModel()
    }
    private fun newModel() = TotpViewModel(f.secureItems, f.passwords, f.context,
        f.db.localKeePassDatabaseDao(), f.security, AppLocaleStringResolver(f.context))
    @After fun cleanup() = runBlocking {
        if (::model.isInitialized) model.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        if (::f.isInitialized) f.close()
    }

    @Test fun androidUriParserUsesExplicitTypeInsteadOfIssuer() {
        for (issuer in listOf("Steam", "Steampunk", "Yandex", "MyYandexAccount")) {
            val uri = "otpauth://totp/$issuer:account?secret=$secret&issuer=$issuer&digits=8&period=60&algorithm=SHA256"
            val data = requireNotNull(TotpUriParser.parseUri(uri)).totpData
            assertEquals(OtpType.TOTP, data.otpType)
            assertEquals(8, data.digits)
            assertEquals(60, data.period)
            assertEquals("SHA256", data.algorithm)
            assertEquals(OtpType.STEAM, TotpUriParser.parseUri("$uri&encoder=steam")!!.totpData.otpType)
        }
        assertEquals(OtpType.YANDEX, TotpUriParser.parseUri(
            "otpauth://yaotp/Example:account?secret=$secret&issuer=Example")!!.totpData.otpType)
        assertEquals(OtpType.HOTP, TotpUriParser.parseUri(
            "otpauth://hotp/Steam:account?secret=$secret&issuer=Steam&counter=7")!!.totpData.otpType)
    }

    @Test fun nonDefaultTotpRoundTripsThroughBitwardenAndQrPayloads() {
        val data = TotpData(secret = secret, issuer = "Steam", accountName = "steam@example.invalid",
            period = 60, digits = 8, algorithm = "SHA256")
        for (payload in listOf(TotpDataResolver.toBitwardenPayload("Steam", data),
            TotpUriParser.generateUri("Steam:steam@example.invalid", data))) {
            val reopened = requireNotNull(TotpDataResolver.fromAuthenticatorKey(payload))
            assertEquals(data, reopened)
            assertEquals(TotpGenerator.generateOtp(data, currentSeconds = 1234567890),
                TotpGenerator.generateOtp(reopened, currentSeconds = 1234567890))
        }
    }

    @Test fun localDisplayDoesNotRewriteAnOrdinarySteamNamedRecord() = runBlocking {
        val data = TotpData(secret = secret, issuer = "Steam", accountName = "steam@example.invalid")
        val id = f.db.secureItemDao().insertItem(SecureItem(itemType = ItemType.TOTP, title = f.prefix,
            itemData = Json.encodeToString(data)))
        val before = f.secureItems.getItemById(id)!!
        assertEquals(data, model.parseTotpDataForDisplay(before))
        assertEquals("287082", TotpGenerator.generateOtp(model.parseTotpDataForDisplay(before)!!, currentSeconds = 59))
        assertEquals(before.itemData, f.secureItems.getItemById(id)!!.itemData)
    }

    @Test fun realEditorCorrectionSavesAndReopensAsNumericTotp() {
        val original = TotpData(secret = secret, issuer = "Steam", accountName = "steam@example.invalid",
            associatedApp = "com.example.steam", link = "https://steamcommunity.com",
            otpType = OtpType.STEAM, digits = 5, steamSharedSecretBase64 = "MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=")
        val id = runBlocking { f.db.secureItemDao().insertItem(SecureItem(itemType = ItemType.TOTP,
            title = f.prefix, itemData = Json.encodeToString(original))) }
        var initial by mutableStateOf(original)
        var generation by mutableIntStateOf(0)
        var completion by mutableStateOf<Boolean?>(null)
        compose.setContent {
            CompositionLocalProvider(LocalUiSecurityManager provides f.security) { MonicaTheme {
                key(generation) {
                    AddEditTotpScreen(totpId = id, initialData = initial, initialTitle = f.prefix,
                        initialNotes = "fixture notes", initialStorageExplicit = true,
                        onSave = { title, notes, data, favorite, targets, done ->
                            model.saveTotpAcrossTargets(id, title, notes, data, isFavorite = favorite,
                                targets = targets, onComplete = { success -> completion = success; done(success) })
                        }, onBatchImport = { _, _, _ -> }, onScanQrCode = {}, onNavigateBack = {})
                }
            } }
        }
        compose.onNodeWithTag("totp_item_editor").performScrollToNode(hasTestTag("otp_type_selector"))
        compose.onNodeWithTag("otp_type_selector").performClick()
        compose.onNodeWithTag("otp_type_TOTP").performClick()
        compose.onNodeWithContentDescription(f.context.getString(R.string.save)).performClick()
        compose.waitUntil(20000) { completion != null }
        assertEquals(true, completion)
        val row = runBlocking { f.secureItems.getItemById(id)!! }
        val reopened = requireNotNull(model.parseTotpDataForDisplay(row))
        assertEquals(OtpType.TOTP, reopened.otpType)
        assertEquals(6, reopened.digits)
        assertEquals(original.secret, reopened.secret)
        assertEquals(original.steamSharedSecretBase64, reopened.steamSharedSecretBase64)
        assertEquals("287082", TotpGenerator.generateOtp(reopened, currentSeconds = 59))
        assertEquals(secret, TotpDataResolver.toBitwardenPayload(f.prefix, reopened))
        // Recreate the editor and its view model from the stored row, discarding UI/parse caches.
        runBlocking { model.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
        model = newModel()
        assertEquals(reopened, model.parseTotpDataForDisplay(row))
        compose.runOnIdle { initial = reopened; generation++ }
        compose.onNodeWithTag("totp_item_editor").performScrollToNode(hasTestTag("item_editor_title"))
        compose.onNodeWithTag("item_editor_title").assertTextContains(f.prefix)
        // A second actual save without touching the type must not restore Steam.
        compose.runOnIdle { completion = null }
        compose.onNodeWithContentDescription(f.context.getString(R.string.save)).performClick()
        compose.waitUntil(20000) { completion != null }
        assertEquals(true, completion)
        assertEquals(reopened, model.parseTotpDataForDisplay(runBlocking { f.secureItems.getItemById(id)!! }))
    }

    @Test fun keepassSaveAndNativeReloadPreserveOrdinaryTotpWithSteamIssuer() = runBlocking {
        val databaseId = f.keepass().databaseId!!
        val data = TotpData(secret = secret, issuer = "Steam", accountName = "steam@example.invalid",
            period = 60, digits = 8, algorithm = "SHA256")
        val done = CompletableDeferred<Boolean>()
        withContext(Dispatchers.Main) {
            model.saveTotpAcrossTargets(null, f.prefix, "", data,
                targets = listOf(StorageTarget.KeePass(databaseId, null)), onComplete = { done.complete(it) })
        }
        assertTrue(withTimeout(30000) { done.await() })
        KeePassKdbxService.invalidateProcessCache(databaseId)
        val service = KeePassKdbxService(f.context, f.db.localKeePassDatabaseDao(), f.security)
        val row = service.readSecureItems(databaseId, setOf(ItemType.TOTP)).getOrThrow().single().item
        val read = requireNotNull(model.parseTotpDataForDisplay(row))
        assertEquals(OtpType.TOTP, read.otpType)
        assertEquals(data.secret, read.secret)
        assertEquals(60, read.period)
        assertEquals(8, read.digits)
        assertEquals("SHA256", read.algorithm)
    }
}
