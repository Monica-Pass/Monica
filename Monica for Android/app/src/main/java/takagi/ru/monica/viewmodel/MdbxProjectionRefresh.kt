package takagi.ru.monica.viewmodel

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Projection rebuilds are post-commit maintenance; they never undo or fail the native move. */
internal suspend fun refreshMdbxProjectionAfterCommit(refresh: suspend () -> Unit): Boolean =
    try {
        withContext(NonCancellable) { refresh() }
        true
    } catch (_: Exception) {
        false
    }
