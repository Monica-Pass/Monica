package takagi.ru.monica.ui.screens

import android.content.Context
import android.util.AtomicFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.R
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.data.model.SecureCustomFieldType
import takagi.ru.monica.security.LocalCipherEnvelope
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog
import java.io.File
import java.security.MessageDigest

@Serializable
internal class RecoveryField(val id: Long, val title: String, val value: String, val protected: Boolean,
    val preset: Boolean, val required: Boolean, val presetId: String?, val placeholder: String, val type: String?) {
    constructor(f: CustomFieldDraft) : this(f.id, f.title, f.value, f.isProtected, f.isPreset, f.isRequired,
        f.presetId, f.placeholder, f.secureFieldType?.name)
    fun decode() = CustomFieldDraft(id, title, value, protected, preset, required, presetId, placeholder, type?.let(SecureCustomFieldType::valueOf))
}

@Serializable
internal class RecoveryForm(val title: String, val text: String, val favorite: Boolean,
    val fields: List<RecoveryField>, val tags: String = "", val payload: String = "",
    val users: List<String> = emptyList(), val passwords: List<String> = emptyList(),
    val urls: List<String> = emptyList(), val modes: List<String> = emptyList(),
    val sections: List<String> = emptyList(), val accountNotes: List<String> = emptyList(),
    val accountFields: List<List<RecoveryField>> = emptyList(), val primary: String = "",
    val groups: List<RecoveryGroup> = emptyList())

@Serializable
internal class RecoveryGroup(val id: String, val username: String, val label: String, val note: String,
    val passwords: List<String>, val passwordIds: List<String>)

@Serializable
internal class RecoveryEnvelope(val slot: String, val revision: String, val time: Long, val form: RecoveryForm)

internal fun recoveryDigest(value: String): String = java.util.Base64.getUrlEncoder().withoutPadding()
    .encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))

/** A stale editor cannot replace or remove a newer draft. No Android saved state or cloud backup. */
internal class EditorRecoveryStore(context: Context, val slot: String, private val manager: SecurityManager) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "edit-" + recoveryDigest(slot)))
    private var expected: String? = null
    private var closed = false
    private val generation = SessionManager.lockGeneration.value
    private fun current() = !closed && SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation
    private fun raw(): String? = if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists())
        file.readFully().decodeToString() else null
    fun open(): Boolean = synchronized(monitor) {
        check(current())
        expected = raw()
        expected != null
    }
    fun read(): RecoveryEnvelope? = synchronized(monitor) {
        check(current() && raw() == expected)
        val cipher = requireNotNull(expected)
        check(LocalCipherEnvelope.format(cipher) == LocalCipherEnvelope.Format.MDK)
        val envelope = Json.decodeFromString<RecoveryEnvelope>(manager.decryptData(cipher))
        check(envelope.slot == slot && current())
        val now = System.currentTimeMillis()
        check(envelope.time in 1..now)
        if (now - envelope.time >= DAY) { file.delete(); expected = null; null } else envelope
    }
    fun save(revision: String, form: RecoveryForm) = synchronized(monitor) {
        if (!current()) return@synchronized
        check(expected == raw() && manager.isMasterPasswordSet())
        val value = Json.encodeToString(RecoveryEnvelope(slot, revision, System.currentTimeMillis(), form))
        require(value.length <= 1024 * 1024)
        val cipher = manager.encryptData(value)
        check(LocalCipherEnvelope.format(cipher) == LocalCipherEnvelope.Format.MDK)
        if (!current()) return@synchronized
        val out = file.startWrite()
        try {
            out.write(cipher.toByteArray())
            if (!current()) { file.failWrite(out); return@synchronized }
            file.finishWrite(out)
            check(raw() == cipher)
            expected = cipher
        } catch (e: Exception) { file.failWrite(out); throw e }
    }
    fun discard() = synchronized(monitor) {
        check(current() && expected != null && raw() == expected)
        file.delete()
        check(raw() == null)
        expected = null
    }
    fun clear() = synchronized(monitor) {
        closed = true
        if (expected != null && raw() == expected) file.delete()
    }
    companion object {
        private val monitor = Any()
        private const val DAY = 86_400_000L
        private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        fun retire(store: EditorRecoveryStore?) {
            if (store != null) cleanup.launch { runCatching { store.clear() } }
        }
    }
}

@Composable
internal fun EditorRecovery(slot: String, revision: String, enabled: Boolean, manager: SecurityManager,
    unchanged: suspend () -> Boolean, snapshot: () -> RecoveryForm, apply: (RecoveryForm) -> Unit): EditorRecoveryStore? {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateFlow.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    if (!enabled || !unlocked) return null
    val store = remember(slot, generation, revision) { EditorRecoveryStore(context, slot, manager) }
    var mode by remember(store) { mutableStateOf(RecoveryMode.CHECK) }
    val latest by rememberUpdatedState(snapshot)
    val restore by rememberUpdatedState(apply)
    val valid by rememberUpdatedState(unchanged)
    val original = remember(store) { snapshot() }
    var atVerification by remember(store) { mutableStateOf<String?>(null) }
    val resumed = phase == Lifecycle.State.RESUMED
    LaunchedEffect(resumed) {
        if (!resumed && (mode == RecoveryMode.VERIFY || mode == RecoveryMode.READING)) mode = RecoveryMode.IGNORE
    }
    LaunchedEffect(store, mode) {
        try {
            when (mode) {
                RecoveryMode.CHECK -> mode = withContext(Dispatchers.IO) {
                    if (!manager.isMasterPasswordSet()) RecoveryMode.IGNORE
                    else if (store.open()) RecoveryMode.OFFER else RecoveryMode.ACTIVE
                }
                RecoveryMode.ACTIVE -> {
                    val baseline = Json.encodeToString(original)
                    var previous = baseline
                    snapshotFlow { latest() }.collectLatest { next ->
                        delay(650)
                        withContext(Dispatchers.IO) {
                            val json = Json.encodeToString(next)
                            if (json != previous) {
                                store.save(revision, next)
                                previous = json
                            }
                        }
                    }
                }
                else -> Unit
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { mode = RecoveryMode.ERROR }
    }
    val scope = rememberCoroutineScope()
    fun ignore() { mode = RecoveryMode.IGNORE }
    if (mode == RecoveryMode.VERIFY && resumed) {
        SecondaryPasswordVerificationDialog(manager, onDismiss = { ignore() }, onSuccess = { epoch ->
            mode = RecoveryMode.READING
            scope.launch {
                try {
                    val draft = withContext(Dispatchers.IO) { store.read() }
                    val matches = draft == null || (draft.revision == revision && valid())
                    if (mode != RecoveryMode.READING || !manager.isDataReadCurrent(epoch) || !SessionManager.isUnlocked.value ||
                        generation != SessionManager.lockGeneration.value || lifecycle.currentState != Lifecycle.State.RESUMED) ignore()
                    else if (!matches || Json.encodeToString(latest()) != atVerification) mode = RecoveryMode.CONFLICT
                    else {
                        if (draft != null) restore(draft.form)
                        mode = RecoveryMode.ACTIVE
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { mode = RecoveryMode.ERROR }
            }
        }, isRequestCurrent = { mode == RecoveryMode.VERIFY && SessionManager.lockGeneration.value == generation })
    } else if (resumed && mode in listOf(RecoveryMode.OFFER, RecoveryMode.ERROR, RecoveryMode.CONFLICT)) {
        AlertDialog(onDismissRequest = { ignore() }, title = { Text(stringResource(R.string.recovery_title)) },
            text = { Text(stringResource(when (mode) {
                RecoveryMode.ERROR -> R.string.bw_send_draft_failed
                RecoveryMode.CONFLICT -> R.string.recovery_conflict
                else -> R.string.recovery_scope
            })) }, confirmButton = {
                if (mode == RecoveryMode.OFFER) TextButton(onClick = {
                    atVerification = Json.encodeToString(latest())
                    mode = RecoveryMode.VERIFY
                }) {
                    Text(stringResource(R.string.note_draft_restore_action))
                } else TextButton(onClick = { ignore() }) { Text(stringResource(R.string.confirm)) }
            }, dismissButton = {
                if (mode != RecoveryMode.ERROR) TextButton(onClick = {
                    mode = RecoveryMode.READING
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { store.discard() }
                            if (mode == RecoveryMode.READING) mode = RecoveryMode.ACTIVE
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { mode = RecoveryMode.ERROR }
                    }
                }) { Text(stringResource(R.string.note_draft_discard_action)) }
            })
    }
    return store.takeIf { mode == RecoveryMode.ACTIVE }
}

private enum class RecoveryMode { CHECK, OFFER, VERIFY, READING, ACTIVE, IGNORE, CONFLICT, ERROR }
