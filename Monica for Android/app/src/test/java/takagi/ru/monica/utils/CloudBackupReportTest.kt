package takagi.ru.monica.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import takagi.ru.monica.data.BackupReport
import takagi.ru.monica.data.FailedItem
import takagi.ru.monica.data.ItemCounts

class CloudBackupReportTest {
    private val failure = FailedItem(3, "Passkey", "fixture", "unavailable", "credential")
    private val complete = BackupReport(true, ItemCounts(), ItemCounts(), emptyList(), listOf("external records excluded"))

    @Test fun onlyExplicitlyApprovedOmissionsCanReachTheCloud() {
        complete.requireCloudUpload(emptyList(), "blocked")
        val partial = complete.copy(skippedItems = listOf(failure))
        partial.requireCloudUpload(listOf(failure), "blocked")
        assertThrows(IncompleteBackupException::class.java) { partial.requireCloudUpload(emptyList(), "blocked") }
        assertThrows(IncompleteBackupException::class.java) {
            partial.requireCloudUpload(listOf(failure.copy(passkeyCredentialId = "replaced")), "blocked")
        }
    }

    @Test fun secondaryLossOrNewFailuresStillBlockAConfirmedRetry() {
        for (report in listOf(complete.copy(dataComplete = false), complete.copy(success = false),
            complete.copy(failedItems = listOf(failure)))) {
            val error = assertThrows(IncompleteBackupException::class.java) {
                report.requireCloudUpload(listOf(failure), "blocked")
            }
            assertSame(report, error.report)
            assertFalse(error.message.orEmpty().contains(failure.title))
        }
    }
}
