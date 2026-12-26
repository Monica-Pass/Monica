package takagi.ru.monica.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry

class SecurityAccountCopiesTest {
    @Test fun duplicateKeysMatchExistingIndexForUtf8AndLeadingZeros() {
        for (text in listOf("", "abc", "synthetic-中文", " 🔑\u0000\n ", "fixture".repeat(100))) {
            val bytes = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            assertEquals(bytes.joinToString("") { "%02x".format(it) }, analysisPasswordHash(text))
        }
    }

    private val local = PasswordEntry(id = 1, title = "Personal", username = "alice",
        website = "https://example.test/", password = "synthetic-local-envelope")
    private val remote = local.copy(id = 2, title = "Imported", bitwardenVaultId = 7, bitwardenCipherId = "remote",
        website = "EXAMPLE.test", password = "synthetic-remote-envelope")

    @Test fun matchingCrossVaultAccountsCountOnceRegardlessOfOrderOrTitle() {
        val third = local.copy(id = 3, keepassDatabaseId = 7)
        assertEquals(setOf(2L, 3L), crossVaultPasswordCopyIds(listOf(remote, third, local)))
        assertEquals(setOf(2L), crossVaultPasswordCopyIds(listOf(local, remote)))
    }

    @Test fun sharedProjectDoesNotHideDifferentLoginsOrSites() {
        val first = local.copy(replicaGroupId = "shared")
        for (other in listOf(remote.copy(username = "bob"), remote.copy(username = "Alice"),
            remote.copy(website = "other.example.test"), remote.copy(website = "example.test:8443"),
            remote.copy(website = "example.test/tenant"), remote.copy(loginType = "API_KEY"))) {
            assertTrue(crossVaultPasswordCopyIds(listOf(first, other.copy(replicaGroupId = "shared"))).isEmpty())
        }
    }

    @Test fun sameVaultRowsAndFoldersAreIndependent() {
        val sibling = remote.copy(id = 3, bitwardenCipherId = "sibling", bitwardenFolderId = "folder")
        assertTrue(crossVaultPasswordCopyIds(listOf(remote, sibling)).isEmpty())
        assertEquals(setOf(1L), crossVaultPasswordCopyIds(listOf(local, remote, sibling)))
        assertTrue(crossVaultPasswordCopyIds(listOf(local, local.copy(id = 4, categoryId = 5))).isEmpty())
    }

    @Test fun aLegacyVaultIdAloneDoesNotMoveAnEntryOutOfLocalScope() {
        val legacyLocal = remote.copy(bitwardenCipherId = null)
        assertTrue(crossVaultPasswordCopyIds(listOf(local, legacyLocal)).isEmpty())
    }

    @Test fun ambiguousLoginsNeedExplicitReplicaEvidence() {
        val first = local.copy(website = "")
        val second = remote.copy(website = "")
        assertTrue(crossVaultPasswordCopyIds(listOf(first, second)).isEmpty())
        assertTrue(crossVaultPasswordCopyIds(listOf(local.copy(username = ""), remote.copy(username = ""))).isEmpty())
        assertEquals(setOf(2L), crossVaultPasswordCopyIds(listOf(
            first.copy(replicaGroupId = "same"), second.copy(replicaGroupId = "same"))))
        assertTrue(crossVaultPasswordCopyIds(listOf(first.copy(replicaGroupId = "a"),
            second.copy(replicaGroupId = "b"))).isEmpty())
    }

    @Test fun tenantPathsAndAmbiguousOwnershipRemainDistinct() {
        val first = local.copy(website = "example.test/Team")
        val second = remote.copy(website = "example.test/team")
        assertTrue(crossVaultPasswordCopyIds(listOf(first, second)).isEmpty())
        val conflict = remote.copy(keepassDatabaseId = 9, keepassEntryUuid = "other")
        assertTrue(crossVaultPasswordCopyIds(listOf(local, conflict)).isEmpty())
    }

    @Test fun appOnlyLoginsRequireTheSamePackage() {
        val first = local.copy(website = "", appPackageName = "test.alpha")
        val second = remote.copy(website = "", appPackageName = "test.alpha")
        assertEquals(setOf(2L), crossVaultPasswordCopyIds(listOf(first, second)))
        assertTrue(crossVaultPasswordCopyIds(listOf(first, second.copy(appPackageName = "test.beta"))).isEmpty())
    }
}
