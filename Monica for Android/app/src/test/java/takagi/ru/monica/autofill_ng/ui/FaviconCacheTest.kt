package takagi.ru.monica.autofill_ng.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.ui.screens.primaryIconWebsite
import takagi.ru.monica.utils.PasswordWebsiteCodec

class FaviconCacheTest {

    @Test
    fun addingASecondWebsiteKeepsTheSameFaviconAddress() {
        val first = "https://www.baidu.com/"
        val saved = PasswordWebsiteCodec.encode(listOf(first, "https://pan.baidu.com/"))
        assertEquals(first, primaryIconWebsite(saved))
        assertEquals("https://example.org/a,b?q=x,y", primaryIconWebsite("https://example.org/a,b?q=x,y, $first"))
    }

    @Test
    fun multipleWebsitesStillTakePrecedenceOverAnAssociatedApp() {
        assertTrue(isWebAddress("https://www.baidu.com/, https://pan.baidu.com/"))
        assertTrue(isWebAddress("android://com.example.app\r\nexample.org"))
        assertFalse(isWebAddress("android://com.example.app, android://com.example.other"))
    }

    @Test
    fun distinguishesWebAddressesFromAppUris() {
        assertTrue(isWebAddress("linux.do"))
        assertTrue(isWebAddress("https://linux.do/login"))
        assertFalse(isWebAddress("android://com.github.android"))
        assertFalse(isWebAddress("mailto:admin@example.com"))
        assertFalse(isWebAddress(""))
    }
}
