package takagi.ru.monica.webdav

import org.junit.Assert.assertEquals
import org.junit.Test

class WebDavUrlBuilderTest {

    @Test
    fun collectionItselfHandlesRelativeAbsoluteAndEncodedPathsWithoutHidingRealChildren() {
        val url = "https://example.com/dav/My%20Files"
        for (href in listOf("/dav/My%20Files/", "$url/", "./", "/dav/My%20%46iles/")) {
            assertEquals(href, true, WebDavUrlBuilder.isCollectionItself(url, href))
        }
        for (href in listOf("My%20Files/", "/dav/My%20Files/My%20Files/", "/dav/my%20files/", "https://other.example/dav/My%20Files/")) {
            assertEquals(href, false, WebDavUrlBuilder.isCollectionItself(url, href))
        }
        assertEquals(true, WebDavUrlBuilder.isCollectionItself("https://example.com/", "/"))
    }

    @Test
    fun normalizeServer_defaultsMissingSchemeToHttps() {
        assertEquals(
            "https://example.com",
            WebDavUrlBuilder.normalizeServer("example.com")
        )
    }

    @Test
    fun normalizeServer_keepsExplicitHttpScheme() {
        assertEquals(
            "http://example.com/dav",
            WebDavUrlBuilder.normalizeServer("http://example.com/dav/")
        )
    }
}
