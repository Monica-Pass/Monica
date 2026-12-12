package takagi.ru.monica.bitwarden.sync

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Only a wake-up hint. Never accept a public key, approval or device identity from the socket. */
internal object LoginRequestEvents {
    data class Hint(val vaultId: Long, val generation: Long, val appGeneration: Long, val pending: Boolean)
    private val events = MutableSharedFlow<Hint>(extraBufferCapacity = 4)
    val hints = events.asSharedFlow()
    fun offer(vaultId: Long, generation: Long, appGeneration: Long, pending: Boolean) {
        events.tryEmit(Hint(vaultId, generation, appGeneration, pending))
    }
}
