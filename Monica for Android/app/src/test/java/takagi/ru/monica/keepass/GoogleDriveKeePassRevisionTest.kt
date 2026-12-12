package takagi.ru.monica.keepass

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.KeePassRemoteProviderType
import takagi.ru.monica.data.KeepassRemoteSource
import takagi.ru.monica.localization.xmlTestStrings
import takagi.ru.monica.utils.FileSourceStat

class GoogleDriveKeePassRevisionTest {
    @Test fun sameNameInOneFolderAndTwoAccountsRemainDistinct() {
        val binding = KeepassRemoteSource(providerType = KeePassRemoteProviderType.GOOGLE_DRIVE,
            displayName = "Vault", remotePath = "work/vault.kdbx", itemId = "alpha", tokenRef = "one@example.invalid")
        assertTrue(GoogleDriveKeePassRevision.isBoundFile(binding, "ONE@example.invalid", "alpha"))
        assertFalse(GoogleDriveKeePassRevision.isBoundFile(binding, "one@example.invalid", "beta"))
        assertFalse(GoogleDriveKeePassRevision.isBoundFile(binding, "two@example.invalid", "alpha"))
    }

    @Test fun bindOnlyACompleteReadOfTheSelectedRevision() {
        val original = FileSourceStat(versionToken = "17", remoteId = "alpha", sizeBytes = 12)
        val strings = xmlTestStrings("en")
        GoogleDriveKeePassRevision.requireStable(original, original, "alpha", 12, strings)
        listOf(original.copy(versionToken = "18"), original.copy(remoteId = "beta"),
            original.copy(sizeBytes = 13), original.copy(isDirectory = true)).forEach { latest ->
            assertTrue(runCatching {
                GoogleDriveKeePassRevision.requireStable(original, latest, "alpha", 12, strings)
            }.exceptionOrNull() is KeePassSourceChangedException)
        }
        assertTrue(runCatching { GoogleDriveKeePassRevision.requireStable(original, original, "beta", 12, strings) }
            .exceptionOrNull() is KeePassSourceChangedException)
        assertTrue(runCatching { GoogleDriveKeePassRevision.requireStable(original, original, "alpha", 11, strings) }
            .exceptionOrNull() is KeePassSourceChangedException)
    }
}
