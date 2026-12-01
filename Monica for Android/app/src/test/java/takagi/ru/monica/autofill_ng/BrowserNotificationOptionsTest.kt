package takagi.ru.monica.autofill_ng

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserNotificationOptionsTest {
    @Test fun notificationFillRequiresAnEnabledSupportedBrowser() {
        val chrome = "com.android.chrome"
        assertFalse(BrowserNotificationOptions().allows(chrome))
        val enabled = BrowserNotificationOptions(enabled = true)
        assertTrue(enabled.allows(chrome))
        assertFalse(enabled.allows("com.android.chrome.example"))
        assertFalse(enabled.copy(excluded = setOf(chrome)).allows(chrome))
    }
}
