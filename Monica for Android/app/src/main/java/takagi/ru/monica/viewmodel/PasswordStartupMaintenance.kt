package takagi.ru.monica.viewmodel

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformLatest

/** A new unlock or a return to the foreground starts a fresh settling interval. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal suspend fun runPasswordMaintenanceWhenReady(
    ready: Flow<Boolean>,
    foreground: Flow<Boolean>,
    unlocked: StateFlow<Boolean>,
    lockGeneration: StateFlow<Long>,
    maintenance: suspend (Long) -> Unit,
) {
    combine(ready, foreground, unlocked, lockGeneration) { loaded, active, open, generation ->
        generation.takeIf { loaded && active && open }
    }.distinctUntilChanged().transformLatest { generation ->
        if (generation == null) return@transformLatest
        delay(1500)
        if (!unlocked.value || lockGeneration.value != generation) return@transformLatest
        maintenance(generation)
        emit(Unit)
    }.first()
}
