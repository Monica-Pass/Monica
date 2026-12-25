package takagi.ru.monica.ui.password

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import takagi.ru.monica.data.PasswordEntry

private val Context.passwordStackOrderStore by preferencesDataStore(name = "password_stack_order")

/** Presentation order only. Never store the grouping label (which can be a private note)
 * or turn an automatically grouped, possibly filtered stack into a manual one. */
internal class PasswordStackOrder(context: Context, mode: String) {
    private val store = context.applicationContext.passwordStackOrderStore
    private val key = stringPreferencesKey(mode)
    private fun ids(value: String?) = value.orEmpty().split(',').mapNotNull(String::toLongOrNull).distinct()

    val ranks = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { preferences -> ids(preferences[key]).withIndex().associate { it.value to it.index } }
        .distinctUntilChanged()

    suspend fun reorder(order: List<Long>, canInteract: () -> Boolean) {
        val visible = order.toSet()
        if (visible.size < 2 || visible.size != order.size) return
        store.edit { preferences ->
            if (!canInteract()) return@edit
            val saved = ids(preferences[key])
            val slots = saved + (visible - saved.toSet())
            val replacements = order.iterator()
            preferences[key] = slots.joinToString(",") { id ->
                if (id in visible) replacements.next().toString() else id.toString()
            }
        }
    }
}

/** A filtered reorder only permutes the slots that have a saved rank. Unseen members
 * keep their positions, including when the first drag happened under a filter. */
internal fun orderedStackMembers(entries: List<PasswordEntry>, ranks: Map<Long, Int>): List<PasswordEntry> {
    if (entries.size < 2) return entries
    val base = if (entries.any { it.isGroupCover }) entries.sortedByDescending { it.isGroupCover } else entries
    if (ranks.isEmpty()) return base
    val ranked = base.filter { it.id in ranks }.sortedBy { ranks.getValue(it.id) }.iterator()
    return base.map { if (it.id in ranks) ranked.next() else it }
}
