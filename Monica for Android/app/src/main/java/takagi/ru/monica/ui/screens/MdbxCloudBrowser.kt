package takagi.ru.monica.ui.screens

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.utils.*

internal data class CloudLocationAccount(val accountId: String, val username: String, val displayName: String)
internal fun OneDriveAccountSession.locationAccount() = CloudLocationAccount(accountId, username, displayName)

@Composable
internal fun PrefetchDriveSelection(
    download: DriveSelectionDownload, account: String, entry: FileSourceEntry, syncFolderHint: String? = null,
) {
    val foreground by takagi.ru.monica.repository.Mdbx2NativeReadSessions.foregroundSession.collectAsState()
    val unlocked by takagi.ru.monica.security.SessionManager.isUnlocked.collectAsState()
    val generation by takagi.ru.monica.security.SessionManager.lockGeneration.collectAsState()
    if (foreground != null && unlocked) {
        DisposableEffect(download, account, entry, foreground, generation, syncFolderHint) {
            val selection = download.start(account, entry, syncFolderHint)
            onDispose { selection.close() }
        }
    }
}

internal class MdbxCloudBrowser {
    var account by mutableStateOf<CloudLocationAccount?>(null)
    var connecting by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var entries by mutableStateOf(emptyList<FileSourceEntry>())
    var selected by mutableStateOf<FileSourceEntry?>(null)
    var current by mutableStateOf(emptyList<FileSourceEntry>())
    val path get() = current.lastOrNull()?.path.orEmpty()
    val parentId get() = current.lastOrNull()?.id ?: "root"
    lateinit var connect: () -> Unit
    lateinit var navigate: (List<FileSourceEntry>) -> Unit
}

@Composable
internal fun rememberMdbxCloudBrowser(google: Boolean): MdbxCloudBrowser {
    val ctx = LocalContext.current
    val strings = rememberScreenStrings()
    val state = remember(google) { MdbxCloudBrowser() }
    val scope = rememberCoroutineScope()
    val oneDrive = remember(ctx) { lazy { OneDriveAuthManager(ctx) } }
    var sequence by remember(google) { mutableLongStateOf(0L) }
    fun load(breadcrumb: List<FileSourceEntry>) {
        val account = state.account ?: return
        val seq = ++sequence
        state.loading = true; state.selected = null; state.error = null; state.entries = emptyList()
        scope.launch {
            try {
                val path = breadcrumb.lastOrNull()?.path.orEmpty()
                val rows = if (google) GoogleDriveFiles(ctx, account.accountId).list(breadcrumb.lastOrNull()?.id ?: "root")
                    .filter { (it.folder || it.name.endsWith(".mdbx", true)) && it.name.isNotBlank() && it.name.none { c -> c == '/' || c == '\\' || c == '\u0000' } }
                    .map { FileSourceEntry(id = it.id, name = it.name, path = if (path.isEmpty()) it.name else "$path/${it.name}",
                        isDirectory = it.folder, sizeBytes = it.size, versionToken = it.version) }
                    .sortedWith(compareBy<FileSourceEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
                else OneDriveMdbxFileSource(ctx, account.accountId).listDirectory(path)
                if (sequence == seq) { state.entries = rows; state.current = breadcrumb }
            } catch (c: CancellationException) { throw c }
            catch (e: Exception) { if (sequence == seq) state.error = e.message ?: strings.get(if (google) R.string.keepass_gdrive_load_files_failed else R.string.mdbx_ui_onedrive_folder_error) }
            finally { if (sequence == seq) state.loading = false }
        }
    }
    fun use(account: CloudLocationAccount) {
        state.account = account; state.current = emptyList(); state.connecting = false; load(emptyList())
    }
    val googleConnect = if (google) rememberGoogleDriveSignIn(
        onAccount = { use(CloudLocationAccount(it.accountId, it.username, it.displayName)) },
        onError = { state.connecting = false; if (it !is CancellationException) state.error = it.message ?: strings.get(R.string.keepass_gdrive_sign_in_failed) }
    ) else null
    state.navigate = ::load
    state.connect = {
        state.error = null
        state.connecting = true
        if (googleConnect != null) googleConnect() else scope.launch {
            try {
                val activity = generateSequence(ctx) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().first()
                use(oneDrive.value.signIn(activity).locationAccount())
            } catch (c: CancellationException) { throw c }
            catch (e: Exception) { state.error = e.toOneDriveUserMessage(AppLocaleStringResolver(ctx), strings.get(R.string.keepass_onedrive_sign_in_failed)) }
            finally { state.connecting = false }
        }
    }
    LaunchedEffect(google) {
        if (!google) {
            val before = sequence
            val cached = runCatching { oneDrive.value.getCachedSession() }.getOrNull()
            if (cached != null && sequence == before && !state.connecting) use(cached.locationAccount())
        }
    }
    return state
}
