@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.timeline

import android.content.res.Resources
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.*
import design.monica.details.sheetlab.LabHeader
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal enum class EventKind(val filter: Int, val description: Int) {
    EDIT(R.string.tl_notes, R.string.tl_updated),
    PASSWORD(R.string.tl_ui_kind_password, R.string.tl_changed),
    DELETE(R.string.tl_ui_kind_delete, R.string.tl_deleted),
    CREATE(R.string.tl_ui_kind_create, R.string.tl_created),
    RESTORE(R.string.tl_ui_kind_restore, R.string.tl_restored),
    SYNC(R.string.tl_ui_kind_sync, R.string.tl_synced),
}

internal data class TimelineVault(val label: Int, val sourceLabel: Int, val icon: ImageVector)

internal val vaults = listOf(
    TimelineVault(R.string.tl_monica, R.string.lab_local, Icons.Rounded.Smartphone),
    TimelineVault(R.string.lab_work, R.string.lab_kp, Icons.Rounded.Key),
    TimelineVault(R.string.lab_personal, R.string.lab_mdbx, Icons.Rounded.Storage),
    TimelineVault(R.string.pc_shared, R.string.lab_bw, Icons.Rounded.CloudSync),
)

internal data class TimelineEvent(
    val id: String,
    val day: LocalDate,
    val time: String,
    val itemId: String,
    val title: String,
    val vault: Int,
    val source: String,
    val summary: String,
    val kind: EventKind,
    val before: Int? = null,
    val after: Int? = null,
) : java.io.Serializable

private fun sampleEvents(today: LocalDate, res: Resources): List<TimelineEvent> {
    val elapsed = LocalTime.now().toSecondOfDay()
    val clock = DateTimeFormatter.ofPattern("HH:mm")
    fun earlier(minutes: Int) = LocalTime.ofSecondOfDay((elapsed - minutes * 60L).coerceAtLeast(0)).format(clock)
    fun event(id: String, days: Long, time: String, item: String, name: String, vault: Int,
        kind: EventKind, before: Int? = null, after: Int? = null) = TimelineEvent(
        id, today.minusDays(days), time, item, name, vault, res.getString(vaults[vault].label),
        res.getString(kind.description), kind, before, after,
    )
    return listOf(
        event("notes", 0, earlier(8), "gh", "GitHub", 0, EventKind.EDIT, R.string.tl_middle, R.string.tl_new),
        event("password", 0, earlier(47), "mail", "Proton Mail", 1, EventKind.PASSWORD),
        event("mdbx_notes", 0, earlier(82), "cf", "Cloudflare", 2, EventKind.EDIT, R.string.tl_middle, R.string.tl_new),
        event("trash", 0, earlier(123), "figma", "Figma", 0, EventKind.DELETE),
        event("sync", 0, earlier(203), "sync", "Bitwarden", 3, EventKind.SYNC),
        event("work", 1, "20:12", "gh", "GitHub", 1, EventKind.PASSWORD),
        event("notion", 1, "11:32", "notion", "Notion", 3, EventKind.CREATE),
        event("mdbx_pw", 2, "16:40", "cf", "Cloudflare", 2, EventKind.PASSWORD),
        event("prior", 3, "18:10", "gh", "GitHub", 0, EventKind.EDIT, R.string.tl_old, R.string.tl_middle),
        event("key", 5, "09:46", "gh", "GitHub", 0, EventKind.PASSWORD),
        event("mail", 6, "08:16", "mail", "Proton Mail", 1, EventKind.CREATE),
        event("mdbx_create", 8, "10:24", "cf", "Cloudflare", 2, EventKind.CREATE),
        event("old", 9, "21:30", "slack", "Slack", 1, EventKind.DELETE),
        event("design", 12, "15:02", "figma", "Figma", 0, EventKind.CREATE),
        event("team", 12, "09:50", "sync", "Bitwarden", 3, EventKind.SYNC),
        event("mdbx_sync", 14, "19:05", "mdbx_sync", "Sky", 2, EventKind.SYNC),
        event("store", 16, "16:52", "store", "Steam", 0, EventKind.PASSWORD),
        event("repo", 19, "18:31", "gh", "GitHub", 1, EventKind.CREATE),
        event("create", 23, "11:28", "gh", "GitHub", 0, EventKind.CREATE),
        event("drive", 31, "14:06", "drive", "Google Drive", 1, EventKind.PASSWORD),
        event("archive", 42, "10:14", "store", "Steam", 0, EventKind.CREATE),
        event("first", 62, "20:55", "drive", "Google Drive", 1, EventKind.CREATE),
    )
}

private enum class Panel { FILTERS, EVENT, HISTORY, CONFIRM }

@Composable
internal fun TimelinePreview(startInCalendar: Boolean, motion: Boolean, onBack: () -> Unit) {
    val res = LocalResources.current
    val today = rememberSaveable { LocalDate.now() }
    val locale = res.configuration.locales[0]
    val dates = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    var records by rememberSaveable { mutableStateOf(sampleEvents(today, res)) }
    var selected by rememberSaveable { mutableStateOf(today) }
    var calendar by rememberSaveable { mutableStateOf(startInCalendar) }
    var filters by rememberSaveable { mutableStateOf(TimelineFilters()) }
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var event by rememberSaveable { mutableStateOf(records.first()) }
    val matches = remember(records, filters) { records.filter(filters::matches) }
    TimelineScreen(
        today, selected, calendar,
        rangeLabel = filters.period?.label(),
        events = matches, motion = motion, onBack = onBack,
        onCalendar = { calendar = it }, onDay = { selected = it },
        onClearDate = { filters = filters.copy(period = null) },
        onFilters = { panel = Panel.FILTERS },
        filtersActive = filters.hasContentFilters,
        onEvent = { event = it; panel = Panel.EVENT },
    )
    val currentPanel = panel ?: return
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
    val history = records.filter { it.itemId == event.itemId && it.vault == event.vault }
    val currentNote = history.firstNotNullOfOrNull { it.after }
    val previewDensity = LocalDensity.current
    ModalBottomSheet(onDismissRequest = { panel = null }, sheetState = sheet,
        containerColor = approvalSheetContainerColor()) {
        BackHandler(currentPanel == Panel.HISTORY || currentPanel == Panel.CONFIRM) { panel = Panel.EVENT }
        TimelinePanel(currentPanel, motion, previewDensity) { page ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                .padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val close = { dismiss() }
                when (page) {
                    Panel.FILTERS -> Filters(today, selected, filters, close) { draft ->
                        dismiss {
                            filters = draft
                            draft.period?.let { period ->
                                selected = records.firstOrNull(draft::matches)?.day ?: period.to
                            }
                        }
                    }
                    Panel.EVENT -> {
                        LabHeader(event.title, Icons.Rounded.History, true, close)
                        EventMetaRow(event, "${dates.format(event.day)} · \u2066${event.time}\u2069")
                        Text(event.summary, style = MaterialTheme.typography.titleMedium)
                        when (event.kind) {
                            EventKind.EDIT, EventKind.RESTORE -> {
                                NotePair(R.string.tl_before, event.before!!, R.string.tl_after, event.after!!)
                                if (currentNote != event.before) {
                                    Button({ panel = Panel.CONFIRM }, Modifier.fillMaxWidth().testTag("tl_restore")) {
                                        Text(stringResource(R.string.tl_restore))
                                    }
                                }
                            }
                            EventKind.PASSWORD -> Text(stringResource(R.string.tl_masked))
                            EventKind.SYNC -> Text(stringResource(R.string.tl_sync_only))
                            EventKind.DELETE -> Text(stringResource(R.string.tl_trash))
                            EventKind.CREATE -> Unit
                        }
                        if (event.kind != EventKind.SYNC) {
                            FilledTonalButton({ panel = Panel.HISTORY }, Modifier.fillMaxWidth().testTag("tl_history")) {
                                Text(stringResource(R.string.tl_history))
                            }
                        }
                    }
                    Panel.HISTORY -> {
                        LabHeader(stringResource(R.string.tl_history), Icons.Rounded.History, true, close, history.size)
                        EventMetaRow(event, event.title)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            history.forEachIndexed { index, item ->
                                ChoiceRow(item.summary, "${dates.format(item.day)} · \u2066${item.time}\u2069",
                                    index, history.size, "tl_history_${item.id}") {
                                    event = item
                                    panel = Panel.EVENT
                                }
                            }
                        }
                    }
                    Panel.CONFIRM -> {
                        val previous = requireNotNull(event.before)
                        LabHeader(stringResource(R.string.tl_confirm), Icons.Rounded.Restore, true, close)
                        EventMetaRow(event, event.title)
                        NotePair(R.string.tl_current, requireNotNull(currentNote), R.string.tl_replacement, previous)
                        Text(stringResource(R.string.tl_confirm_body), style = MaterialTheme.typography.bodyMedium)
                        Button({
                            val restored = event.copy(id = "restore_${records.size}", day = today,
                                time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
                                kind = EventKind.RESTORE, summary = res.getString(R.string.tl_restored),
                                before = currentNote, after = previous)
                            records = listOf(restored) + records
                            event = restored
                            panel = Panel.EVENT
                        }, Modifier.fillMaxWidth().testTag("tl_confirm")) { Text(stringResource(R.string.tl_confirm_action)) }
                        TextButton({ panel = Panel.EVENT }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.tl_cancel)) }
                    }
                }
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
private fun NotePair(first: Int, before: Int, second: Int, after: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(first to before, second to after).forEachIndexed { index, (title, text) ->
            val cs = MaterialTheme.colorScheme
            Surface(shape = staticGroupedShape(index, 2),
                color = if (index == 0) approvalRaisedCardColor() else cs.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(stringResource(title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun EventMetaRow(event: TimelineEvent, detail: String) {
    val vault = vaults.getOrNull(event.vault)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (vault != null) {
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
