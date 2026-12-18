package takagi.ru.monica.ui.screens

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.ProjectCredentialGroup
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.domain.provider.PasswordSource
import takagi.ru.monica.repository.PasswordDetailSnapshot
import takagi.ru.monica.ui.model.PasswordReadFailure
import takagi.ru.monica.ui.model.SecretValueState
import takagi.ru.monica.viewmodel.PasswordViewModel

/** All account cards in a displayed detail come from the same publication. */
internal data class PasswordDetailFrame(
    val selected: PasswordDetailSnapshot,
    val snapshots: Map<Long, PasswordDetailSnapshot>,
    val metadata: Map<Long, ProjectCredentialGroup.Metadata>,
    val states: Map<Long, SecretValueState>,
    val authenticators: Map<Long, TotpData>,
    val openings: Map<Long, PasswordEditorOpening>,
    val settings: AppSettings?,
    val placementKnown: Boolean,
    val complete: Boolean,
) {
    val rows = snapshots.values.map { it.entry }
    val fields: List<CustomField> = metadata.entries.filter { it.value.primary }.minByOrNull { it.value.passwordOrder }
        ?.let { snapshots[it.key]?.fields } ?: selected.fields
    val passwords = states.mapNotNull { (id, state) -> when (state) {
        is SecretValueState.Available -> id to state.value
        SecretValueState.Empty, SecretValueState.Hidden -> id to ""
        is SecretValueState.Unreadable -> null
    } }.toMap()
    val unavailable: Map<Long, PasswordSource> = states.mapNotNull { (id, s) ->
        (s as? SecretValueState.Unreadable)?.let { id to it.source }
    }.toMap()
    val failures: Map<Long, PasswordReadFailure> = states.mapNotNull { (id, s) ->
        (s as? SecretValueState.Unreadable)?.let { id to it.reason }
    }.toMap()
}

internal data class ReturnedPasswordDetail(val frame: PasswordDetailFrame, val linked: TotpData?)
internal val LocalReturnedPasswordDetail = staticCompositionLocalOf<ReturnedPasswordDetail?> { null }
internal val LocalPasswordDetailEntry = staticCompositionLocalOf<PasswordDetailEntryState?> { null }

internal fun androidx.navigation.NavController.passwordDetailWasSaved() {
    previousBackStackEntry?.takeIf { it.destination.route == takagi.ru.monica.navigation.Screen.PasswordDetail.route }?.let {
        androidx.lifecycle.ViewModelProvider(it)[PasswordDetailEntryState::class.java].clear()
    }
}

/** Owned by the detail NavBackStackEntry. Only a complete foreground detail can survive its own Edit trip. */
internal class PasswordDetailEntryState : ViewModel() {
    private var returning: ReturnedPasswordDetail? = null
    private var watch: Job? = null
    private var accessOnEdit: PasswordEditorAccess? = null

    fun editing(frame: PasswordDetailFrame?, linked: TotpData?, model: PasswordViewModel, lifecycle: Lifecycle?) {
        clear()
        if (frame == null || !frame.complete || frame.selected.entry.isArchived ||
            lifecycle == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val access = frame.openings[frame.selected.entry.id]?.access ?: return
        if (!access.current()) return
        accessOnEdit = access
        returning = ReturnedPasswordDetail(frame, linked)
        watch = viewModelScope.launch(start = CoroutineStart.LAZY) {
            suspend fun discardOnChange(check: suspend () -> Unit) {
                try { check() } catch (e: CancellationException) { throw e } catch (_: Exception) { /* unavailable */ }
                dropFrame()
            }
            launch { discardOnChange { access.awaitRevocation() } }
            launch { discardOnChange { lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.STARTED) } } }
            launch { discardOnChange { model.awaitDetailRowsChange(frame.selected.entry, frame.rows) } }
            for ((id, snap) in frame.snapshots) launch {
                discardOnChange { model.getCustomFieldsByEntryId(id).first { it != snap.fields } }
            }
            model.getLinkedTotpFlow(frame.selected.entry.id).onEach { if (it != linked) dropFrame() }
                .catch { dropFrame() }.launchIn(this)
        }
        watch?.start()
    }

    fun resume(id: Long): Result<ReturnedPasswordDetail?> = runCatching {
        check(accessOnEdit?.current() != false)
        returning?.takeIf { it.frame.selected.entry.id == id }
    }

    private fun dropFrame() { returning = null; watch?.cancel(); watch = null }
    fun clear() { dropFrame(); accessOnEdit = null }
    override fun onCleared() = clear()
}

internal fun passwordDetailErrorMessage(error: Throwable?): Int =
    if (error is takagi.ru.monica.repository.MdbxDisclosureDeniedException)
        takagi.ru.monica.R.string.mdbx_password_disclosure_denied
    else takagi.ru.monica.R.string.legacy_ui_view_load_failed

/** Routing and display share the selected read. On Back the same entry already knows its type and content. */
@Composable
internal fun PasswordDetailDestination(
    model: PasswordViewModel, id: Long, onUnavailable: (Int) -> Unit,
    redirect: (PasswordEntry) -> Boolean, content: @Composable (PasswordDetailSnapshot) -> Unit,
) {
    val entry: PasswordDetailEntryState = viewModel()
    val resume = remember(entry, model, id) { entry.resume(id) }
    val returned = resume.getOrNull()
    var selected by remember(entry, id) { mutableStateOf(returned?.frame?.selected) }
    val destinationLife = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // The system may compose a Back preview and then cancel it. Release the covered entry only
    // when this destination really resumes, not on the preview's first composition.
    LaunchedEffect(entry, destinationLife) {
        destinationLife.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        entry.clear()
    }
    // A preview is not a navigation commit. An unavailable detail must stay hidden, but it
    // cannot redirect or pop the editor that is still on top during a cancelled gesture.
    val allowed = resume.isSuccess && returned?.frame?.openings?.get(id)?.access?.currentInEditor() != false
    if (!allowed) {
        LaunchedEffect(entry, id) {
            destinationLife.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            onUnavailable(passwordDetailErrorMessage(resume.exceptionOrNull()))
        }
        return
    }
    LaunchedEffect(entry, model, id) {
        if (selected != null) return@LaunchedEffect
        val read = try {
            withContext(Dispatchers.IO) { requireNotNull(model.readPasswordDetail(id)).also { it.requireCurrent() } }
                .also { it.requireCurrent(); check(!it.entry.isDeleted) }
        } catch (e: CancellationException) { throw e }
          catch (error: Exception) {
            destinationLife.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            onUnavailable(passwordDetailErrorMessage(error))
            return@LaunchedEffect
        }
        if (!redirect(read.entry)) selected = read
    }
    selected?.let { snap -> CompositionLocalProvider(LocalPasswordDetailEntry provides entry,
        LocalReturnedPasswordDetail provides returned) { content(snap) } }
}
