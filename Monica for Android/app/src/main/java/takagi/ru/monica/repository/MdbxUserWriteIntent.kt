package takagi.ru.monica.repository

import kotlinx.coroutines.asContextElement

/** Installed only around a new user mutation, never around transport recovery/finalization. */
internal object MdbxUserWriteIntent {
    private val current = ThreadLocal<(() -> Unit)?>()
    fun context(authorize: () -> Unit) = current.asContextElement(authorize)
    fun beforeWrite() { current.get()?.invoke() }
}
