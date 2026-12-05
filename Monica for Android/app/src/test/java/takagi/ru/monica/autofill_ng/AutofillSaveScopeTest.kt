package takagi.ru.monica.autofill_ng

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.repository.mdbxAutofillDigest
import java.security.MessageDigest

class AutofillSaveScopeTest {
    @Test fun followsCurrentDefaultWithoutCopyingIt() {
        val scope = AutofillSaveScope()
        assertEquals(setOf(AutofillScope.Bitwarden(2)), scope.resolve(AutofillScope.Bitwarden(2)))
        assertEquals(setOf(AutofillScope.Mdbx(9)), scope.resolve(AutofillScope.Mdbx(9)))
    }

    @Test fun customTypesDoNotCollideOrBroadenOnUnknownKeys() {
        val scope = AutofillSaveScope(false, setOf("local", "bitwarden:2", "mdbx:2", "keepass:5", "future:8", "mdbx:bad", "bitwarden:-1"))
        assertEquals(setOf(AutofillScope.Local, AutofillScope.Bitwarden(2), AutofillScope.Mdbx(2), AutofillScope.KeePass(5)),
            scope.resolve(AutofillScope.All))
        assertTrue(AutofillSaveScope(false, setOf("future:1")).resolve(AutofillScope.All).isEmpty())
        assertFalse(scope.resolve(AutofillScope.All).includesMdbx(8))
        assertTrue(setOf<AutofillScope>(AutofillScope.Mdbx()).includesMdbx(8))
    }

    @Test fun digestEncodingPreservesExistingRevisionBytes() {
        listOf(emptyList(), listOf(null, "", "中文", "é", "a:b"), listOf("namespace", "vault", "uuid", "collection", "login", "1", "head", "title")).forEach { parts ->
            val digest = MessageDigest.getInstance("SHA-256")
            parts.forEach { part ->
                val bytes = part?.toByteArray(Charsets.UTF_8)
                digest.update((bytes?.size ?: -1).toString().toByteArray(Charsets.US_ASCII))
                digest.update(0.toByte())
                bytes?.let(digest::update)
            }
            assertEquals(digest.digest().joinToString("") { "%02x".format(it) }, mdbxAutofillDigest(parts))
        }
        assertNotEquals(mdbxAutofillDigest(listOf(null)), mdbxAutofillDigest(listOf("")))
        assertNotEquals(mdbxAutofillDigest(listOf("ab", "c")), mdbxAutofillDigest(listOf("a", "bc")))
    }
}
