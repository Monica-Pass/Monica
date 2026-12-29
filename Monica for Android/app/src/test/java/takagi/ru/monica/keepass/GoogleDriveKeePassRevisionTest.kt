package takagi.ru.monica.keepass

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import takagi.ru.monica.data.KeePassSyncPhase
import takagi.ru.monica.data.KeepassRemoteSyncState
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

    @Test fun onlyAnUnchangedBoundWorkingFileCanSkipTheDriveDownload() {
        val working = File.createTempFile("drive-working", ".kdbx")
        try {
            working.writeText("data")
            val hash = KeePassSourceSafety.revisionOf(working).sha256
            val remote = FileSourceStat(versionToken = "17", remoteId = "alpha", sizeBytes = 4, sha256Checksum = hash)
            val state = KeepassRemoteSyncState(1, baseHash = hash, workingHash = hash, syncPhase = KeePassSyncPhase.COMPARING)
            fun matches(stat: FileSourceStat = remote, current: KeepassRemoteSyncState = state) =
                GoogleDriveKeePassRevision.matchesSyncedCopy(stat, "alpha", current, working)
            assertTrue(matches())
            assertFalse(matches(remote.copy(remoteId = "beta")))
            assertFalse(matches(remote.copy(sizeBytes = 5)))
            assertFalse(matches(remote.copy(versionToken = null)))
            assertFalse(matches(remote.copy(sha256Checksum = null)))
            assertFalse(matches(remote.copy(sha256Checksum = "changed")))
            assertFalse(matches(remote.copy(isDirectory = true)))
            assertFalse(matches(current = state.copy(hasLocalChanges = true)))
            assertFalse(matches(current = state.copy(hasRemoteChanges = true)))
            assertFalse(matches(current = state.copy(syncPhase = KeePassSyncPhase.CONFLICT)))
            assertFalse(matches(current = state.copy(baseHash = null)))
            assertFalse(matches(current = state.copy(workingHash = "another")))
            working.writeText("peer")
            assertFalse(matches())
        } finally {
            working.delete()
        }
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
