package takagi.ru.monica.ui.passkey

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.passkey.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.CredentialKind
import takagi.ru.monica.viewmodel.TrashItem

@Composable
internal fun PasskeyDeletionReview(rows: List<PasskeyEntry>, onDismiss: () -> Unit,
    content: @Composable (String) -> Unit) {
    val original = remember { rows }
    if (rows != original) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    if (rows.isEmpty()) content("") else PasskeyDeletionReview(rows, onDismiss,
        { ctx, generation -> passkeyImpact(ctx, rows, generation) }, content)
}

@Composable
internal fun TrashDeletionReview(items: List<TrashItem>, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val selection = items.map { it.selectionKey }
    val original = remember { selection }
    if (selection != original) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val keys = items.filter { it.originalData == CredentialKind.PASSKEY }
    if (keys.isEmpty()) content() else PasskeyDeletionReview(selection, onDismiss, { ctx, generation ->
        val dao = PasswordDatabase.getDatabase(ctx).passkeyDao()
        val rows = keys.map { item ->
            checkNotNull(dao.trashedById(item.id)).also {
                check(it.trashedAt == item.deletedAt.time && it.mdbxDatabaseId == item.nativeDatabaseId)
            }
        }
        passkeyImpact(ctx, rows, generation, permanent = true)
    }) { content() }
}

/** The warning is an extra step. It never replaces the original confirmation or authorization. */
@Composable
internal fun PasskeyDeletionReview(request: Any, onDismiss: () -> Unit,
    inspect: suspend (Context, Long) -> PasskeyImpact, content: @Composable (String) -> Unit) {
    val app = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    val started = remember { generation }
    val initial = remember { request }
    if (!unlocked || started != generation || initial != request || !state.isAtLeast(Lifecycle.State.STARTED)) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    var report by remember { mutableStateOf<PasskeyImpact?>(null) }
    var acknowledged by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        report = try {
            withContext(Dispatchers.IO) { inspect(app, started) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A stale selection or unavailable vault is not authorization for an unchecked delete.
            android.widget.Toast.makeText(app, R.string.legacy_ui_operation_failed, android.widget.Toast.LENGTH_SHORT).show()
            onDismiss()
            null
        }
    }
    val impact = report
    if (impact == null) {
        AlertDialog(onDismissRequest = onDismiss, text = { LinearProgressIndicator() }, confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        })
        return
    }
    val summary = buildList {
        for (action in impact.actions) add(stringResource(when (action) {
            PasskeyRemoval.DETACH -> R.string.key_remove_reference
            PasskeyRemoval.TRASH -> R.string.key_remove_trash
            PasskeyRemoval.REMOTE -> R.string.key_remove_remote
            PasskeyRemoval.PERMANENT -> R.string.key_remove_permanent
        }))
    }.joinToString("\n")
    if (!impact.needsReview || acknowledged) {
        content(summary)
        return
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.passkey_delete_title)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            if (summary.isNotEmpty()) Text(summary)
            if (impact.prf + impact.unknown > 0) Text(stringResource(R.string.key_remove_counts, impact.prf, impact.unknown))
            if (impact.incomplete) Text(stringResource(R.string.key_remove_incomplete))
            Text(stringResource(R.string.key_remove_warning), color = MaterialTheme.colorScheme.error)
        } }, confirmButton = {
            TextButton(onClick = {
                if (started == SessionManager.lockGeneration.value && SessionManager.isUnlocked.value &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) acknowledged = true else onDismiss()
            }) { Text(stringResource(R.string.next)) }
        }, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
