package takagi.ru.monica.credentialexchange

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.*
import takagi.ru.monica.repository.MdbxNativeSecureEditor
import takagi.ru.monica.repository.WalletExpirySource
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.LocalUiSecurityManager
import takagi.ru.monica.ui.cardwallet.*
import takagi.ru.monica.ui.components.LocalEntryContentStyle
import takagi.ru.monica.ui.screens.*
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.BankCardViewModel
import takagi.ru.monica.viewmodel.DocumentViewModel
import java.io.File
import java.time.LocalDate
import java.util.Locale

class WalletExpiryDeviceTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var f: TransferFixture
    private lateinit var bank: BankCardViewModel
    private lateinit var docs: DocumentViewModel
    private val owned = mutableListOf<Long>()
    private val mdk = SecurityManager::class.java.getDeclaredField("processCachedMdk").apply { isAccessible = true }
    private var temporaryMdk: ByteArray? = null
    private val today get() = LocalDate.now()
    @Before fun setup() {
        f = TransferFixture()
        // Standalone detail tests bypass the application's secure-storage entry gate.
        assertTrue(runBlocking { SecureStorageStartup.prepareForEntry(f.context) } is SecureStartupResult.Ready)
        val strings = AppLocaleStringResolver(f.context)
        bank = BankCardViewModel(f.secureItems, f.context, f.db.localKeePassDatabaseDao(), f.security, strings)
        docs = DocumentViewModel(f.secureItems, f.context, f.db.localKeePassDatabaseDao(), f.security, strings)
    }
    @After fun cleanup() {
        bank.viewModelScope.cancel(); docs.viewModelScope.cancel()
        try { runBlocking { owned.forEach { f.db.secureItemDao().deleteItemById(it) }; f.close() } }
        finally { temporaryMdk?.let { if (mdk.get(null) === it) mdk.set(null, null); it.fill(0) } }
    }
    private fun card(expiryYear: String = "2020") = SecureItem(itemType = ItemType.BANK_CARD, title = "示例银行卡",
        itemData = CardWalletDataCodec.encodeBankCardData(BankCardData("4242424242424242","MONICA TEST","02",expiryYear,
            cvv = "753", bankName = "示例银行")))
    private fun document(date: LocalDate) = SecureItem(itemType = ItemType.DOCUMENT, title = "示例护照",
        itemData = CardWalletDataCodec.encodeDocumentData(DocumentData(DocumentType.PASSPORT,"TEST-0001","MONICA TEST",
            expiryDate = date.toString().replace('-', '/'))))
    private fun insert(row: SecureItem) = runBlocking { f.db.secureItemDao().insertItem(row).also(owned::add) }
    private fun show(dark: Boolean, scale: Float = 1f, onDemand: Boolean = false, content: @Composable () -> Unit) {
        val config = Configuration(f.context.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
        val ctx = f.context.createConfigurationContext(config)
        compose.setContent {
            val pickerOwner = checkNotNull(LocalActivityResultRegistryOwner.current)
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides pickerOwner, LocalResources provides ctx.resources, LocalConfiguration provides config,
                LocalContext provides ctx, LocalDensity provides Density(LocalDensity.current.density, scale),
                LocalUiSecurityManager provides f.security, LocalEntryContentStyle provides onDemand) {
                MonicaTheme(darkTheme = dark, content = content)
            }
        }
    }
    private fun revealText(text: String) {
        compose.waitUntil(15000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
    }
    private fun capture(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(f.context.filesDir, "wallet-expiry-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun captureInitialView(name: String, title: String) {
        compose.waitUntil(15000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        capture(name)
    }
    private fun assertFieldPopupDoesNotMovePage(label: String, title: String) {
        revealText(label)
        val marker = compose.onNodeWithText(label, useUnmergedTree = true)
        fun pagePositions() = listOf(marker.fetchSemanticsNode().boundsInWindow) +
            compose.onAllNodesWithText(title, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInWindow }
        val more = compose.onAllNodesWithContentDescription("更多字段操作").onFirst()
        more.performScrollTo().assertIsDisplayed()
        // Scrolling to the trigger is allowed; opening the menu itself must not scroll or reflow.
        val atTrigger = pagePositions()
        assertTrue("The page title and card-face title must both remain present", atTrigger.size >= 3)
        more.performClick()
        compose.onNodeWithTag("password_field_action_popup").assertIsDisplayed()
        compose.waitForIdle()
        assertEquals(atTrigger, pagePositions())
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithTag("password_field_action_popup").assertDoesNotExist()
        assertEquals(atTrigger, pagePositions())
    }
    @Test fun actualBankCardMenuKeepsThePageStationary() {
        val id = insert(card())
        show(dark = true) { BankCardDetailScreen(bank, id, {}, {}) }
        assertFieldPopupDoesNotMovePage("已到期", "示例银行卡")
    }
    @Test fun actualDocumentMenuKeepsThePageStationary() {
        val id = insert(document(today.minusDays(1)))
        show(dark = false) { DocumentDetailScreen(docs, id, {}, {}) }
        assertFieldPopupDoesNotMovePage("证件号码", "示例护照")
    }
    @Test fun bankShowsBadgeWithoutRevealingCvv() {
        val id = insert(card())
        show(dark = true) { BankCardDetailScreen(bank, id, {}, {}) }
        captureInitialView("card-top", "示例银行卡")
        revealText("已到期"); compose.onNodeWithText("753").assertDoesNotExist()
        capture("card")
        compose.onNodeWithContentDescription("显示").performScrollTo().performClick()
        revealText("753")
        compose.onNodeWithContentDescription("隐藏").performScrollTo().performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("753").fetchSemanticsNodes().isEmpty() }
    }
    @Test fun documentTodayUsesTheSameDateInLargeType() {
        val id = insert(document(today))
        show(dark = false, scale = 1.5f, onDemand = true) { DocumentDetailScreen(docs, id, {}, {}) }
        captureInitialView("document-top", "示例护照")
        revealText("今天到期")
        capture("document")
    }
    @Test fun categoryOpensBothKindsAndKeepsPasswordsScoreIndependent() {
        val c = insert(card()); val d = insert(document(today.plusDays(30)))
        val later = insert(document(today.plusDays(31)).copy(title = "不应列出"))
        val source = WalletExpirySource(f.secureItems, { it }) { _, _ -> error("unexpected native vault") }
        val inventory = runBlocking { source.observe(emptySet(), emptySet()) { true }.first() }
        assertEquals(setOf(c,d), inventory.report("local", today).let { (it.expired + it.upcoming).map { r -> r.id }.toSet() })
        assertTrue(later in inventory.records.map { it.id })
        var selected by mutableStateOf<WalletExpiryRecord?>(null)
        show(dark = false) {
            // The report stays on the back stack just as it does in the navigation host.
            val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            val record = selected
            if (record == null) holder.SaveableStateProvider("analysis") {
                SecurityAnalysisScreen(SecurityAnalysisData(securityScore = 89), true, {}, {}, {}, {}, {},
                    WalletExpiryScan(WalletScanState.READY, inventory), {}, { selected = it })
            } else if (record.type == ItemType.BANK_CARD) BankCardDetailScreen(bank, record.id, { selected = null }, {})
            else DocumentDetailScreen(docs, record.id, { selected = null }, {})
        }
        compose.onNodeWithTag("security-score-indicator").assertTextEquals("89")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("银行卡与证件有效期"))
        compose.onNodeWithText("银行卡与证件有效期").performClick()
        compose.onNodeWithText("示例银行卡").assertIsDisplayed()
        compose.onNodeWithText("不应列出").assertDoesNotExist()
        capture("analysis")
        compose.onNodeWithText("示例银行卡").performClick(); revealText("已到期")
        compose.runOnIdle { assertEquals(c, selected!!.id); selected = null }
        compose.onNodeWithText("示例护照").performClick(); revealText("即将到期")
        assertEquals(d, selected!!.id)
    }
    @Test fun manualRefreshLiveEditsAndAppLockUpdateTheActualScan() {
        val id = insert(document(today))
        val bw = takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel(f.context.applicationContext as android.app.Application)
        var refresh by mutableIntStateOf(0)
        var automatic by mutableStateOf(false)
        var shown: WalletExpiryScan? = null
        try {
            show(dark = false) {
                val scan = rememberWalletExpiryScan(f.secureItems, f.db, f.security, bw, automatic, refresh)
                SideEffect { shown = scan }
            }
            compose.runOnIdle { assertEquals(WalletScanState.IDLE, shown?.state); refresh++ }
            fun waitDate(date: LocalDate) = compose.waitUntil(15000) {
                shown?.inventory?.records?.firstOrNull { it.id == id }?.date == date
            }
            waitDate(today)
            val dao = f.db.secureItemDao()
            runBlocking { dao.updateItem(document(today.plusDays(31)).copy(id = id)) }
            compose.runOnIdle { assertEquals(today, shown!!.inventory.records.single { it.id == id }.date); refresh++ }
            waitDate(today.plusDays(31))
            compose.runOnIdle { automatic = true }
            runBlocking { dao.updateItem(document(today.minusDays(1)).copy(id = id)) }
            waitDate(today.minusDays(1))
            val result = compose.runOnIdle { shown!! }
            compose.runOnIdle { SessionManager.markLocked(); assertFalse(result.canOpen()) }
            compose.waitUntil(10000) { shown?.state == WalletScanState.IDLE && shown!!.inventory.records.isEmpty() }
        } finally { bw.viewModelScope.cancel(); SessionManager.markUnlocked() }
    }
    @Test fun nativeMdbxUsesVaultExpiryAndDoesNotRepairOrWriteTheRoomMirror() = runBlocking {
        if (mdk.get(null) == null) {
            temporaryMdk = ByteArray(32).also { java.security.SecureRandom().nextBytes(it); mdk.set(null, it) }
        }
        val mx = f.mdbx().databaseId
        val id = f.secureItems.insertItem(card("2020").copy(mdbxDatabaseId = mx))
        val dao = f.db.secureItemDao()
        val original = requireNotNull(dao.getItemById(id))
        val stale = original.copy(itemData = f.security.encryptData(card("2099").itemData))
        dao.updateItem(stale)
        val native = MdbxNativeSecureEditor(f.context, f.db, f.security)
        val report = WalletExpirySource(f.secureItems, f.security::decryptDataIfMonicaCiphertext, native::readWalletExpiries)
            .observe(emptySet(), emptySet()) { true }.first()
        assertFalse(report.report("all", today).incomplete)
        assertEquals(LocalDate.of(2020,2,29), report.records.single { it.id == id }.date)
        assertTrue(report.report("local", today).expired.none { it.id == id })
        assertEquals(stale, dao.getItemById(id))
    }
    @Test fun lockedSourcesAndArchiveAreExcludedFromTheReport() = runBlocking {
        val local = insert(document(today))
        insert(document(today).copy(keepassDatabaseId = 97))
        insert(document(today).copy(bitwardenVaultId = 98, bitwardenCipherId = "synthetic"))
        insert(document(today).copy(isArchived = true))
        insert(document(today).copy(isDeleted = true))
        val source = WalletExpirySource(f.secureItems, { it }) { _, _ -> error("unexpected MDBX") }
        assertEquals(listOf(local), source.observe(emptySet(),emptySet()) { true }.first().records.map { it.id })
        assertTrue(source.observe(setOf(97),setOf(98)) { false }.first().records.isEmpty())
    }

    @Test fun unreadableLocalItemMarksOnlyItsOwnScopeIncompleteAndKeepsUsableResults() = runBlocking {
        val id = insert(document(today))
        insert(document(today).copy(itemData = "synthetic-unreadable", title = "private title"))
        val source = WalletExpirySource(f.secureItems, { it }) { _, _ -> error("unexpected MDBX") }
        val snapshot = source.observe(emptySet(), emptySet()) { true }.first()
        assertEquals(setOf("local"), snapshot.incompleteScopes)
        assertTrue(snapshot.report("all", today).incomplete)
        assertFalse(snapshot.report("keepass_97", today).incomplete)
        assertEquals(listOf(id), snapshot.report("local", today).upcoming.map { it.id })
        assertTrue(snapshot.records.none { it.title == "private title" })
    }
}
