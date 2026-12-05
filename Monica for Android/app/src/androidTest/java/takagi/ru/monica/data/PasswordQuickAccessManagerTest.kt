package takagi.ru.monica.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class PasswordQuickAccessManagerTest {
    private val key = stringPreferencesKey("password_quick_access_records")
    private fun file() = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
        "quick-${System.nanoTime()}.preferences_pb")

    @Test fun legacyCountsAndNativeIdsSurviveConcurrentOpensAndReopen() = runBlocking {
        val file = file()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        val nativeId = 0x4000000000000001L
        try {
            store.edit { it[key] = """[{"passwordId":17,"openCount":12,"lastOpenedAt":100,"futureField":true},{"passwordId":$nativeId,"openCount":4,"lastOpenedAt":200}]""" }
            val manager = PasswordQuickAccessManager(store)
            assertEquals(12, manager.statsFlow.first().getValue(17).openCount)
            coroutineScope { repeat(24) { launch(Dispatchers.Default) { manager.recordOpen(17) } } }
            manager.recordOpen(nativeId)
            assertEquals(36, manager.statsFlow.first().getValue(17).openCount)
            assertEquals(5, manager.statsFlow.first().getValue(nativeId).openCount)
            assertTrue(manager.statsFlow.first().getValue(17).lastOpenedAt > 100)
        } finally { scope.cancel(); scope.coroutineContext.job.join() }
        val reopenedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val reopened = PasswordQuickAccessManager(PreferenceDataStoreFactory.create(scope = reopenedScope, produceFile = { file }))
            assertEquals(36, reopened.statsFlow.first().getValue(17).openCount)
            assertEquals(5, reopened.statsFlow.first().getValue(nativeId).openCount)
        } finally { reopenedScope.cancel(); reopenedScope.coroutineContext.job.join() }
    }

    @Test fun maximumCountSaturatesAndInvalidIdsDoNotChangeHistory() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val file = file()
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            store.edit { it[key] = """[{"passwordId":1,"openCount":2147483647,"lastOpenedAt":100}]""" }
            val manager = PasswordQuickAccessManager(store)
            manager.recordOpen(1)
            val saved = manager.statsFlow.first()
            assertEquals(Int.MAX_VALUE, saved.getValue(1).openCount)
            assertTrue(saved.getValue(1).lastOpenedAt > 100)
            manager.recordOpen(0); manager.recordOpen(-1)
            assertEquals(saved, manager.statsFlow.first())
        } finally { scope.cancel(); scope.coroutineContext.job.join() }
    }

    @Test fun retentionEvictsLeastRecentWithoutResettingSurvivors() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val file = file()
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            store.edit { preferences ->
                preferences[key] = (1..400).joinToString(",", "[", "]") {
                    """{"passwordId":$it,"openCount":7,"lastOpenedAt":$it}"""
                }
            }
            val manager = PasswordQuickAccessManager(store)
            manager.recordOpen(401)
            val saved = manager.statsFlow.first()
            assertEquals(400, saved.size)
            assertFalse(saved.containsKey(1))
            assertEquals(7, saved.getValue(400).openCount)
            assertEquals(1, saved.getValue(401).openCount)
        } finally { scope.cancel(); scope.coroutineContext.job.join() }
    }
}
