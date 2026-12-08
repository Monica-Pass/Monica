package takagi.ru.monica.credentialexchange

import android.os.Process
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.data.model.*
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.util.TotpGenerator
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.TotpViewModel

/** Run create then verify as separate instrumentation processes in the isolated test package. */
class OtpTypeColdProcessTest {
    private lateinit var f: TransferFixture
    private lateinit var model: TotpViewModel
    private val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
    @Before fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking { assertTrue(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready) }
        f = TransferFixture()
        model = TotpViewModel(f.secureItems, f.passwords, f.context, f.db.localKeePassDatabaseDao(),
            f.security, AppLocaleStringResolver(f.context))
    }
    @After fun cleanup() = runBlocking {
        if (::model.isInitialized) model.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        if (::f.isInitialized) f.close()
    }
    @Test fun create() = runBlocking {
        val prefs = f.context.getSharedPreferences("issue199-cold-fixture", 0)
        assertFalse("Do not overwrite an unverified fixture", prefs.contains("id"))
        val done = CompletableDeferred<Boolean>()
        val data = TotpData(secret = secret, issuer = "Steam", accountName = "steam@example.invalid")
        withContext(Dispatchers.Main) {
            model.saveTotpAcrossTargets(null, f.prefix, "", data, targets = listOf(StorageTarget.MonicaLocal(null)),
                onComplete = { done.complete(it) })
        }
        assertTrue(withTimeout(30000) { done.await() })
        val row = f.db.secureItemDao().getAllItems().first().single { it.title == f.prefix }
        assertEquals(data, model.parseTotpDataForDisplay(row))
        // Explicitly retain only this synthetic record between the two processes.
        val retained = row.copy(title = "issue199-cold-${row.id}")
        f.db.secureItemDao().updateItem(retained)
        assertTrue(prefs.edit().putLong("id", row.id).putString("title", retained.title)
            .putInt("pid", Process.myPid()).commit())
    }
    @Test fun verify() = runBlocking {
        val prefs = f.context.getSharedPreferences("issue199-cold-fixture", 0)
        assertTrue(prefs.contains("id"))
        assertNotEquals(prefs.getInt("pid", -1), Process.myPid())
        val id = prefs.getLong("id", -1)
        val row = requireNotNull(f.secureItems.getItemById(id))
        assertEquals(prefs.getString("title", null), row.title)
        val data = requireNotNull(model.parseTotpDataForDisplay(row))
        assertEquals(OtpType.TOTP, data.otpType)
        assertEquals(6, data.digits)
        assertEquals(secret, data.secret)
        assertEquals("287082", TotpGenerator.generateOtp(data, currentSeconds = 59))
        f.db.secureItemDao().deleteItemById(id)
        assertTrue(prefs.edit().clear().commit())
    }
}
