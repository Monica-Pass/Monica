package takagi.ru.monica.webdav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun backupDirectoryPutsTheDefaultFolderUnderTheAddress() {
        assertEquals(
            "https://example.com/dav/Monica_Backups",
            WebDavUrlBuilder.backupDirectory("https://example.com/dav/", true)
        )
        assertEquals(
            "https://example.com/dav/Monica_Backups",
            WebDavUrlBuilder.backupDirectory("example.com/dav", true, "Monica_Backups")
        )
    }

    @Test
    fun backupDirectoryDoesNotRepeatAFolderTheAddressAlreadyNames() {
        assertEquals(
            "https://example.com/dav/Monica_Backups",
            WebDavUrlBuilder.backupDirectory("https://example.com/dav/Monica_Backups/", true, "Monica_Backups")
        )
        assertEquals(
            "https://example.com/dav/team-backups",
            WebDavUrlBuilder.backupDirectory("https://example.com/dav/team-backups", true, "team-backups")
        )
    }

    @Test
    fun backupDirectoryEncodesACustomNameAndFallsBackForInvalidNames() {
        assertEquals(
            "https://example.com/dav/team%20backups",
            WebDavUrlBuilder.backupDirectory("https://example.com/dav", true, "team backups")
        )
        for (invalid in listOf("", "  ", ".", "..", "a/b", "a\\b", "a\nb")) {
            assertEquals(
                invalid,
                "https://example.com/dav/Monica_Backups",
                WebDavUrlBuilder.backupDirectory("https://example.com/dav", true, invalid)
            )
        }
    }

    @Test
    fun backupDirectoryOffIsTheNormalizedAddress() {
        assertEquals(
            "https://example.com/dav",
            WebDavUrlBuilder.backupDirectory("https://example.com/dav/", false, "team-backups")
        )
        assertEquals(
            "https://example.com/dav/Monica_Backups",
            WebDavUrlBuilder.backupDirectory("https://example.com/dav/Monica_Backups/", false)
        )
    }

    @Test
    fun backupFolderNamesRejectSeparatorsDotSegmentsAndControlCharacters() {
        for (good in listOf("Monica_Backups", "team backups", "备份", "a.b", "a-b")) {
            assertTrue(good, WebDavUrlBuilder.isValidBackupFolderName(good))
        }
        for (bad in listOf("", "  ", ".", "..", "a/b", "a\\b", "a\u0000b", "a\nb")) {
            assertFalse(bad, WebDavUrlBuilder.isValidBackupFolderName(bad))
        }
    }
}
