@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.timeline

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.LoginTimeline
import takagi.ru.monica.data.NoteRevision
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.TimelineAccess
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.TrashScreen
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.viewmodel.LocalKeePassViewModel
import takagi.ru.monica.viewmodel.MdbxViewModel
import takagi.ru.monica.viewmodel.PasswordViewModel

private enum class Panel { FILTERS, EVENT, HISTORY, CONFIRM }

@Composable
internal fun TimelineRoute(
    database: PasswordDatabase,
    passwords: PasswordViewModel,
    bitwarden: BitwardenViewModel,
    keepass: LocalKeePassViewModel,
    mdbx: MdbxViewModel,
    onMdbxHistory: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    val keys by SecurityManager.dataReadGeneration.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsState()
    if (!unlocked || !state.isAtLeast(Lifecycle.State.STARTED)) return
    var trashTarget by remember(generation, keys) { mutableStateOf<String?>(null) }
    var trash by remember(generation, keys) { mutableStateOf<String?>(null) }
    if (trash != null) {
        BackHandler { trash = null }
        TrashScreen(initialTrashScopeKey = trash, initialTimelineItem = trashTarget, showBackButton = true, onNavigateBack = { trash = null })
        return
    }
    key(generation, keys) {
        val access = remember { TimelineAccess() }
        val vaults by bitwarden.vaults.collectAsState()
        val auth by bitwarden.unlockStateByVault.collectAsState()
        val openVaults = remember(vaults, auth) { vaults.filter { !it.isLocked && bitwarden.isVaultUnlocked(it.id) } }
        val store = passwords.monicaKeePassStore
        val files by keepass.allDatabases.collectAsState()
        val versions by KeePassKdbxService.nativeLockVersions.collectAsState()
        val counts by KeePassKdbxService.nativeRecordCounts.collectAsState()
        val snapshots = store?.presentationSnapshots?.collectAsState()?.value.orEmpty()
        val openFiles = remember(snapshots, versions, counts, files) {
            snapshots.filter { (id, snapshot) ->
                store != null && snapshot.lockVersion == (versions[id] ?: 0L) &&
                    KeePassKdbxService.nativeRecordCountCache.current(id) != null &&
                    !store.isListAuthenticationRequired(id) && store.isDatabaseAvailable(id)
            }
        }
        val databases by mdbx.availableDatabases.collectAsState()
        val vaultRemarks = rememberBitwardenVaultRemarks()
        val openKeePassFiles = remember(files, openFiles.keys) { files.filter { it.id in openFiles } }
        val resources = LocalResources.current
        val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
        val sources = remember(openVaults, vaultRemarks, openKeePassFiles, databases, resources) {
            buildTimelineSources(
                resources = resources,
                bitwardenVaults = openVaults,
                bitwardenRemarks = vaultRemarks,
                keepassDatabases = openKeePassFiles,
                mdbxDatabases = databases,
            )
        }
        key(sources.keys, versions) {
            val stream = remember(sources, openFiles) {
                val logs = database.operationLogDao()
                combine(logs.timelineLogins(openVaults.map { it.id }), logs.timelineChanges(),
                    passwords.allPasswordsForUi, timelineItems(context, database, resources, sources)) { rows, changes, entries, items ->
                    val visible = entries.filter { it.isMdbxEntry() }
                    (timelineEvents(resources, sources, rows, changes, openFiles, visible) + items)
                        .sortedByDescending { it.timestamp }
                }.flowOn(Dispatchers.Default)
            }
            val records by stream.collectAsState(initial = emptyList())
            TimelineContent(records, sources, checkNotNull(database.loginTimeline), access,
                onTrash = { trash = it }, onTrashTarget = { trashTarget = it }, onMdbxHistory = onMdbxHistory, onBack = onBack)
        }
    }
}

@Composable
internal fun TimelineContent(
    records: List<TimelineEvent>,
    sources: Map<String, TimelineSource>,
    journal: LoginTimeline,
    access: TimelineAccess,
    onTrash: (String) -> Unit,
    onMdbxHistory: (Long) -> Unit,
    onBack: () -> Unit,
    onTrashTarget: (String) -> Unit = {},
) {
    val motion = LocalApprovalMotionEnabled.current
    val res = LocalResources.current
    val today = LocalDate.now()
    val locale = res.configuration.locales[0]
    val dates = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    var selected by rememberSaveable { mutableStateOf(today) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var filters by remember { mutableStateOf(TimelineFilters()) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var eventId by remember { mutableStateOf<String?>(null) }
    val matches = remember(records, filters) { records.filter(filters::matches) }
    TimelineScreen(
        today, selected, calendar,
        rangeLabel = filters.period?.label(),
        events = matches, motion = motion, onBack = onBack,
        onCalendar = { calendar = it }, onDay = { selected = it },
        onClearDate = { filters = filters.copy(period = null) },
        onFilters = { eventId = null; panel = Panel.FILTERS },
        filtersActive = filters.hasContentFilters,
        onEvent = { eventId = it.id; panel = Panel.EVENT },
    )
    val currentPanel = panel ?: return
    val event = records.firstOrNull { it.id == eventId }
    if (currentPanel != Panel.FILTERS && event == null) {
        LaunchedEffect(Unit) { panel = null }
        return
    }
    val sheet = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    fun dismiss(action: () -> Unit = {}) {
        scope.launch {
            sheet.hide()
            if (!sheet.isVisible && panel != null) {
                panel = null
                action()
            }
        }
    }
    var revision by remember(eventId) { mutableStateOf<NoteRevision?>(null) }
    var failed by remember(eventId) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(eventId) {
        if (event?.noteId != null) {
            try {
                val result = journal.read(event.noteId, event.itemId.toLong(), access)
                access.verify()
                revision = result
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed = true
            }
        }
    }
    val density = LocalDensity.current
    val vaultByKey = remember(sources) { resolveTimelineVaultOptions(sources).associateBy { it.key } }
    val eventVault = event?.let {
        vaultByKey[it.vault] ?: TimelineVaultOption(
            key = it.vault,
            label = it.source,
            kind = timelineSourceKindForVaultKey(it.vault),
        )
    }
    ModalBottomSheet(onDismissRequest = { panel = null }, sheetState = sheet,
        containerColor = approvalSheetContainerColor()) {
        BackHandler(currentPanel == Panel.HISTORY || currentPanel == Panel.CONFIRM) { panel = Panel.EVENT }
        TimelinePanel(currentPanel, motion, density) { page ->
            val close = { dismiss() }
            if (page == Panel.HISTORY && event != null) {
                val history = remember(records, event) { records.filter { it.itemId == event.itemId && it.vault == event.vault } }
                LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    item {
                        TimelineSheetHeader(stringResource(R.string.tl_history), Icons.Rounded.History, true, close, history.size)
                        EventMetaRow(eventVault, event.title, Modifier.padding(vertical = 12.dp))
                    }
                    itemsIndexed(history, key = { _, item -> item.id }) { index, item ->
                        ChoiceRow(item.summary, "${dates.format(item.day)} · \u2066${item.time}\u2069",
                            index, history.size, "tl_history_${item.id}") {
                            eventId = item.id
                            panel = Panel.EVENT
                        }
                    }
                }
                return@TimelinePanel
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                .padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val note = revision
                if (page == Panel.FILTERS) {
                    Filters(today, selected, filters, sources, close, records.mapNotNull { it.itemType }.distinct()) { draft ->
                        dismiss {
                            filters = draft
                            draft.period?.let { selected = records.firstOrNull(draft::matches)?.day ?: it.to }
                        }
                    }
                } else if (page == Panel.CONFIRM && note != null && event != null) {
                    TimelineSheetHeader(stringResource(R.string.tl_confirm), Icons.Rounded.Restore, true, close)
                    EventMetaRow(eventVault, event.title)
                    NotePair(R.string.tl_current, note.current, R.string.tl_replacement, note.before)
                    Text(stringResource(R.string.tl_confirm_body), style = MaterialTheme.typography.bodyMedium)
                    Button({
                        if (!saving) {
                            saving = true
                            scope.launch {
                                try {
                                    journal.restore(note, access)
                                    panel = null
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (_: Exception) {
                                    failed = true
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    }, Modifier.fillMaxWidth().testTag("tl_confirm"), enabled = !saving && !failed) {
                        Text(stringResource(R.string.tl_confirm_action))
                    }
                    TextButton({ panel = Panel.EVENT }, Modifier.fillMaxWidth(), enabled = !saving) { Text(stringResource(R.string.tl_cancel)) }
                } else if (event != null) {
                    TimelineSheetHeader(event.title, Icons.Rounded.History, true, close)
                    EventMetaRow(eventVault, "${dates.format(event.day)} · \u2066${event.time}\u2069")
                    event.itemType?.let { Text(stringResource(it), style = MaterialTheme.typography.labelLarge) }
                    Text(event.summary, style = MaterialTheme.typography.titleMedium)
                    if (note != null) {
                        NotePair(R.string.tl_before, note.before, R.string.tl_after, note.after)
                        if (!event.inTrash && !note.deleted && note.current != note.before && !failed) {
                            Button({ panel = Panel.CONFIRM }, Modifier.fillMaxWidth().testTag("tl_restore")) {
                                Text(stringResource(R.string.tl_restore))
                            }
                        }
                    }
                    if (event.kind == EventKind.PASSWORD) Text(stringResource(R.string.tl_masked))
                    if (event.inTrash) {
                        FilledTonalButton({ dismiss { onTrashTarget(event.itemId); onTrash(event.vault) } }, Modifier.fillMaxWidth().testTag("tl_trash")) {
                            Text(stringResource(R.string.timeline_trash_title))
                        }
                    }
                    if (event.kind != EventKind.SYNC) {
                        FilledTonalButton({ panel = Panel.HISTORY }, Modifier.fillMaxWidth().testTag("tl_history")) {
                            Text(stringResource(R.string.tl_history))
                        }
                    }
                    if (event.vault.startsWith("mdbx_")) {
                        FilledTonalButton({ dismiss { onMdbxHistory(event.vault.substringAfter('_').toLong()) } }, Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.mdbx_commit_history_menu))
                        }
                    }
                }
                if (failed) Text(stringResource(R.string.tl_conflict), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun TimelinePanel(currentPanel: Panel, motion: Boolean, density: Density, content: @Composable (Panel) -> Unit) {
    val scheme = LocalApprovalMotion.current
    AnimatedContent(
        targetState = currentPanel,
        modifier = Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true },
        transitionSpec = {
            if (motion) {
                (fadeIn(scheme.defaultEffectsSpec()) togetherWith fadeOut(scheme.fastEffectsSpec()))
                    .using(SizeTransform { _, _ -> scheme.defaultSpatialSpec() })
            } else (EnterTransition.None togetherWith ExitTransition.None).using(null)
        }, label = "timelinePanel",
    ) { page ->
        CompositionLocalProvider(LocalDensity provides density) { content(page) }
    }
}

@Composable
private fun NotePair(first: Int, before: String, second: Int, after: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(first to before, second to after).forEachIndexed { index, (title, text) ->
            val cs = MaterialTheme.colorScheme
            Surface(shape = staticGroupedShape(index, 2),
                color = if (index == 0) approvalRaisedCardColor() else cs.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(stringResource(title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(text.ifEmpty { "—" }, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun EventMetaRow(
    vault: TimelineVaultOption?,
    detail: String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (vault != null && vault.label.isNotBlank()) {
            VaultSourcePill(vault, Modifier.align(Alignment.CenterVertically))
        }
        Text(
            text = detail,
            modifier = Modifier.align(Alignment.CenterVertically),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChoiceRow(title: String, subtitle: String?, index: Int, count: Int, tag: String, onClick: () -> Unit) {
    Surface(onClick, Modifier.fillMaxWidth().testTag(tag), shape = staticGroupedShape(index, count),
        color = approvalRaisedCardColor()) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun TimelineSheetHeader(title: String, icon: ImageVector, active: Boolean, onDismiss: () -> Unit, count: Int? = null) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ApprovalMorphingBadge(icon, active, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf,
            cs.tertiaryContainer, cs.onTertiaryContainer, cs.primaryContainer, cs.onPrimaryContainer)
        Text(title, Modifier.weight(1f).padding(horizontal = 10.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (count != null) Text("$count", style = MaterialTheme.typography.labelLarge, color = cs.primary)
        IconButton(onDismiss, Modifier.testTag("close")) {
            Icon(Icons.Rounded.Close, stringResource(R.string.close))
        }
    }
}
