package takagi.ru.monica.ui.password

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.EnterExitState
import androidx.lifecycle.LifecycleOwner
import takagi.ru.monica.ui.LocalAnimatedVisibilityScope
import takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.data.KeePassDatabaseSourceType
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.keepass.KeePassMonicaPasswordStore
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.viewmodel.LocalKeePassViewModel
import takagi.ru.monica.viewmodel.MdbxViewModel
import takagi.ru.monica.viewmodel.PasswordViewModel

internal data class KeePassListRead(
    val databaseId: Long?,
    val snapshot: KeePassMonicaPasswordStore.Snapshot?,
    val versions: Map<Long, Long>,
    val generation: Long,
    val visible: Boolean,
    val locked: Boolean,
    val failed: Boolean,
    val retry: () -> Unit,
    val unlock: () -> Unit,
    val readGeneration: Long = SecurityManager.dataReadGeneration.value,
    val foreground: Long? = Mdbx2NativeReadSessions.foregroundSession.value,
)

/** The selected vault can stay composed during a round trip to another Drive client. */
@Composable
internal fun DriveForegroundRefresh(
    read: KeePassListRead,
    keepass: LocalKeePassDatabase?,
    mdbx: LocalMdbxDatabase?,
    libraries: LocalKeePassViewModel,
    vaults: MdbxViewModel?,
) {
    if (!read.visible || read.foreground == null) return
    val file = keepass?.takeIf { !read.locked && it.sourceType == KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE }
    val vault = mdbx?.takeIf { it.sourceTypeEnum == MdbxSourceType.REMOTE_GOOGLE_DRIVE }
    LaunchedEffect(read.foreground, read.generation, file?.id, vault?.id, libraries, vaults) {
        file?.let { libraries.autoSyncVisibleRemoteDatabase(it.id) }
        vault?.let { vaults?.autoSyncVisibleVault(it.id) }
    }
}

/** A selection owns its read. A previous selection can never satisfy this one's readiness. */
@Composable
internal fun rememberKeePassListRead(
    databaseId: Long?, viewModel: PasswordViewModel, localViewModel: LocalKeePassViewModel,
): KeePassListRead {
    val store = viewModel.monicaKeePassStore
    val versions by KeePassKdbxService.nativeLockVersions.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val visible = unlocked && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    var retry by remember { mutableIntStateOf(0) }
    val readGeneration by SecurityManager.dataReadGeneration.collectAsState()
    val foreground by Mdbx2NativeReadSessions.foregroundSession.collectAsState()
    val request = remember(store, databaseId, versions[databaseId], generation, readGeneration, foreground, visible, retry) { Any() }
    var completed by remember(request) { mutableStateOf<KeePassMonicaPasswordStore.ListSelection?>(null) }
    var failed by remember(request) { mutableStateOf(false) }
    var showUnlock by remember(request) { mutableStateOf(false) }
    val snapshots = store?.presentationSnapshots?.collectAsState()?.value.orEmpty()
    val locked = databaseId != null && store?.isListAuthenticationRequired(databaseId) == true
    val currentRequest by rememberUpdatedState(request)
    LaunchedEffect(request, locked) {
        if (store == null || !visible) return@LaunchedEffect
        val selection = store.selectList(databaseId) ?: return@LaunchedEffect
        if (databaseId == null || locked) return@LaunchedEffect
        try {
            // Returning to an already verified selection can consume the committed revision.
            // Explicit retries, evictions and session changes still go through the reader.
            val resumed = if (retry == 0) store.resumeList(databaseId) else null
            if (resumed == null || resumed.needsPhotoHydration) {
                withContext(Dispatchers.IO) { store.refresh(databaseId) }
            }
            ensureActive()
            if (currentRequest !== request || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
            if (store.finishListRead(selection, success = true)) completed = selection
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            ensureActive()
            store.finishListRead(selection, success = false)
            failed = true
        }
    }
    if (showUnlock && visible && databaseId != null && store != null) {
        SecondaryPasswordVerificationDialog(
            manager = takagi.ru.monica.ui.rememberUiSecurityManager(),
            title = stringResource(R.string.kp_list_unlock),
            message = stringResource(R.string.kp_list_unlock_help),
            onDismiss = { showUnlock = false; retry++ },
            isRequestCurrent = {
                currentRequest === request && showUnlock &&
                    SecurityManager.dataReadGeneration.value == readGeneration &&
                    Mdbx2NativeReadSessions.foregroundSession.value == foreground &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
                    KeePassKdbxService.nativeLockVersions.value[databaseId] == versions[databaseId]
            },
            onSuccess = {
                runCatching { store.authorizeListRead(databaseId, versions[databaseId] ?: 0L, generation) }
                    .onSuccess { showUnlock = false; retry++ }
                    .onFailure { showUnlock = false; failed = true }
            },
            confirmText = stringResource(R.string.kp_list_unlock),
            icon = Icons.Default.Lock,
        )
    }
    // Prepare the returning list during its entrance, using only the same verified
    // foreground selection. New reads, unlocks and file actions still require RESUMED.
    val navigation = LocalAnimatedVisibilityScope.current?.transition
    val host = (LocalActivity.current as? LifecycleOwner)?.lifecycle
    val entering = databaseId != null && unlocked && foreground != null &&
        lifecycleState == Lifecycle.State.STARTED && navigation?.targetState == EnterExitState.Visible &&
        host?.currentStateAsState()?.value == Lifecycle.State.RESUMED
    val verified = snapshots[databaseId]?.takeIf {
        (visible || entering) && !locked && !failed && store?.resumeList(databaseId, completed) === it &&
            readGeneration == SecurityManager.dataReadGeneration.value && foreground == Mdbx2NativeReadSessions.foregroundSession.value &&
            it.appGeneration == generation && it.lockVersion == (versions[databaseId] ?: 0L)
    }
    LaunchedEffect(verified?.presentationId, localViewModel, visible) {
        if (verified != null && store?.resumeList(databaseId, completed) === verified &&
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            localViewModel.publishListGroups(verified.browser.databaseId, verified.groups)
        }
    }
    return KeePassListRead(databaseId, verified,
        versions, generation, visible, locked, failed,
        retry = { retry++ }, unlock = { showUnlock = true }, readGeneration = readGeneration, foreground = foreground)
}

internal data class KeePassListTransition(
    val target: String,
    val previousSource: KeePassListSource?,
    val locked: Boolean,
    val failed: Boolean,
    val visible: Boolean,
    val retry: () -> Unit,
    val unlock: () -> Unit,

)

@Composable
internal fun rememberKeePassListTransition(
    read: KeePassListRead, name: String, ready: Boolean,
): KeePassListTransition? {
    val cache = remember(read.generation, read.readGeneration, read.foreground) { KeePassListRetention<KeePassListSource>() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(cache, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) cache.clear() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); cache.clear() }
    }
    if (!read.visible || read.locked || read.databaseId == null) cache.clear()
    val previous = cache.previous(read.versions)
    val id = read.databaseId
    val usable = read.visible && !read.locked && read.snapshot != null && ready
    SideEffect {
        if (id != null && usable) {
            val source = KeePassListSource(id, name, read.versions[id] ?: 0L)
            cache.update(source, source)
        }
    }
    if (id == null || usable) return null
    return KeePassListTransition(name, previous, read.locked, read.failed, read.visible, read.retry, read.unlock)
}
