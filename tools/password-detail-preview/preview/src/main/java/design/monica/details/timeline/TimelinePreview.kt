@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.timeline

import android.content.res.Resources
import android.text.format.DateFormat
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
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

private val vaults = listOf(R.string.tl_personal, R.string.tl_work, R.string.tl_cloud)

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
        id, today.minusDays(days), time, item, name, vault, res.getString(vaults[vault]),
        res.getString(kind.description), kind, before, after,
    )
    return listOf(
        event("notes", 0, earlier(8), "gh", "GitHub", 0, EventKind.EDIT, R.string.tl_middle, R.string.tl_new),
        event("password", 0, earlier(47), "mail", "Proton Mail", 1, EventKind.PASSWORD),
        event("trash", 0, earlier(123), "figma", "Figma", 0, EventKind.DELETE),
        event("sync", 0, earlier(203), "sync", "Bitwarden", 2, EventKind.SYNC),
        event("work", 1, "20:12", "gh", "GitHub", 1, EventKind.PASSWORD),
        event("notion", 1, "11:32", "notion", "Notion", 2, EventKind.CREATE),
        event("prior", 3, "18:10", "gh", "GitHub", 0, EventKind.EDIT, R.string.tl_old, R.string.tl_middle),
        event("key", 5, "09:46", "gh", "GitHub", 0, EventKind.PASSWORD),
        event("mail", 6, "08:16", "mail", "Proton Mail", 1, EventKind.CREATE),
        event("old", 9, "21:30", "slack", "Slack", 1, EventKind.DELETE),
        event("design", 12, "15:02", "figma", "Figma", 0, EventKind.CREATE),
        event("team", 12, "09:50", "sync", "Bitwarden", 2, EventKind.SYNC),
        event("store", 16, "16:52", "store", "Steam", 0, EventKind.PASSWORD),
        event("repo", 19, "18:31", "gh", "GitHub", 1, EventKind.CREATE),
        event("create", 23, "11:28", "gh", "GitHub", 0, EventKind.CREATE),
        event("drive", 31, "14:06", "drive", "Google Drive", 1, EventKind.PASSWORD),
        event("archive", 42, "10:14", "store", "Steam", 0, EventKind.CREATE),
        event("first", 62, "20:55", "drive", "Google Drive", 1, EventKind.CREATE),
    )
}

private enum class Panel { DATES, FILTERS, EVENT, HISTORY, CONFIRM }

@Composable
internal fun TimelinePreview(startInCalendar: Boolean, motion: Boolean, onBack: () -> Unit) {
    val res = LocalResources.current
    val today = rememberSaveable { LocalDate.now() }
    val locale = res.configuration.locales[0]
    val dates = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val shortDates = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
    }
    var records by rememberSaveable { mutableStateOf(sampleEvents(today, res)) }
    var selected by rememberSaveable { mutableStateOf(today) }
    var calendar by rememberSaveable { mutableStateOf(startInCalendar) }
    var start by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var end by rememberSaveable { mutableStateOf(today) }
    var query by rememberSaveable { mutableStateOf("") }
    var vault by rememberSaveable { mutableStateOf<Int?>(null) }
    var kind by rememberSaveable { mutableStateOf<EventKind?>(null) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var event by remember { mutableStateOf(records.first()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val first = start.takeUnless { calendar }
    val matches = records.filter {
        (first == null || it.day in first..end) && (vault == null || it.vault == vault) &&
            (kind == null || it.kind == kind || (kind == EventKind.EDIT && it.after != null)) &&
            it.title.contains(query, ignoreCase = true)
    }
    fun applyDates(from: LocalDate, to: LocalDate) {
        selected = to
        calendar = from == to
        start = from.takeUnless { calendar }
        end = to
    }
    TimelineScreen(
        today, selected, calendar,
        rangeLabel = first?.let {
            val formatter = if (it.year == today.year && end.year == today.year) shortDates else dates
            stringResource(R.string.tl_span, formatter.format(it), formatter.format(end))
        },
        events = matches, motion = motion, onBack = onBack,
        onCalendar = { calendar = it }, onDay = { selected = it; start = null },
        onDateFilter = { panel = Panel.DATES }, onClearDate = { start = null },
        onFilters = { panel = Panel.FILTERS },
        filtersActive = query.isNotEmpty() || vault != null || kind != null,
        onEvent = { event = it; panel = Panel.EVENT },
    )
    if (picking) {
        CustomDates(today, first ?: selected, first?.let { end }, onDismiss = { picking = false }) { from, to ->
            applyDates(from, to)
            picking = false
        }
    }
    val currentPanel = panel ?: return
    val sheet = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    val scheme = LocalApprovalMotion.current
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
    ModalBottomSheet(onDismissRequest = { panel = null }, sheetState = sheet,
        containerColor = approvalSheetContainerColor()) {
        BackHandler(currentPanel == Panel.HISTORY || currentPanel == Panel.CONFIRM) { panel = Panel.EVENT }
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
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                .padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val close = { dismiss() }
                when (page) {
                    Panel.DATES -> {
                        LabHeader(stringResource(R.string.tl_ui_date_filter), Icons.Rounded.DateRange, first != null, close)
                        DateOptions(today, onPick = { from, to -> dismiss { applyDates(from, to) } },
                            onCustom = { dismiss { picking = true } })
                    }
                    Panel.FILTERS -> Filters(query, vault, kind, close) { text, source, type ->
                        dismiss { query = text.trim(); vault = source; kind = type }
                    }
                    Panel.EVENT -> {
                        LabHeader(event.title, Icons.Rounded.History, true, close)
                        Text("${event.source} · ${dates.format(event.day)} · ${event.time}",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Text("${event.title} · ${event.source}")
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            history.forEachIndexed { index, item ->
                                ChoiceRow(item.summary, "${dates.format(item.day)} · ${item.time}",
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
                        Text("${event.title} · ${event.source}")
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
private fun DateOptions(today: LocalDate, onPick: (LocalDate, LocalDate) -> Unit, onCustom: () -> Unit) {
    val choices = listOf(R.string.tl_ui_today to 0L, R.string.tl_ui_yesterday to 1L,
        R.string.tl_week to 6L, R.string.tl_month to 29L)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        choices.forEachIndexed { index, (title, offset) ->
            ChoiceRow(stringResource(title), null, index, choices.size + 1, "tl_date_$offset") {
                val from = today.minusDays(offset)
                onPick(from, if (offset == 1L) from else today)
            }
        }
        ChoiceRow(stringResource(R.string.tl_custom), null, choices.size, choices.size + 1, "tl_custom", onCustom)
    }
}

// Material date pickers encode calendar days as UTC midnights regardless of the device time zone.
private const val DAY_MS = 86_400_000L

@Composable
private fun CustomDates(today: LocalDate, initial: LocalDate, end: LocalDate?, onDismiss: () -> Unit,
    onPick: (LocalDate, LocalDate) -> Unit) {
    val allowed = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.toEpochDay() * DAY_MS
            override fun isSelectableYear(year: Int) = year <= today.year
        }
    }
    val locale = LocalResources.current.configuration.locales[0]
    val state = remember(locale, initial, end, allowed) {
        DateRangePickerState(
            locale = locale,
            initialSelectedStartDateMillis = end?.let { initial.toEpochDay() * DAY_MS },
            initialSelectedEndDateMillis = end?.toEpochDay()?.times(DAY_MS),
            initialDisplayedMonthMillis = initial.toEpochDay() * DAY_MS,
            yearRange = DatePickerDefaults.YearRange.first..today.year,
            selectableDates = allowed,
        )
    }
    DatePickerDialog(onDismissRequest = onDismiss, confirmButton = {
        TextButton({
            val start = state.selectedStartDateMillis ?: return@TextButton
            onPick(LocalDate.ofEpochDay(start / DAY_MS), LocalDate.ofEpochDay((state.selectedEndDateMillis ?: start) / DAY_MS))
        }, Modifier.testTag("tl_apply_dates"), enabled = state.selectedStartDateMillis != null) {
            Text(stringResource(R.string.tl_apply))
        }
    }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.tl_cancel)) } }) {
        DateRangePicker(state, Modifier.weight(1f).semantics { testTagsAsResourceId = true }, title = null,
            headline = {
                val formatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
                val from = state.selectedStartDateMillis?.let { formatter.format(LocalDate.ofEpochDay(it / DAY_MS)) }
                val to = state.selectedEndDateMillis?.let { formatter.format(LocalDate.ofEpochDay(it / DAY_MS)) }
                val label = when {
                    from == null -> stringResource(R.string.tl_custom)
                    to == null -> from
                    else -> stringResource(R.string.tl_span, from, to)
                }
                Text(label, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.titleMedium)
            }, showModeToggle = false)
    }
}

@Composable
private fun Filters(query: String, vault: Int?, kind: EventKind?, close: () -> Unit,
    apply: (String, Int?, EventKind?) -> Unit) {
    var text by remember { mutableStateOf(query) }
    var source by remember { mutableStateOf(vault) }
    var type by remember { mutableStateOf(kind) }
    LabHeader(stringResource(R.string.tl_ui_filters), Icons.Rounded.FilterList, true, close)
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().testTag("tl_search"), singleLine = true,
        shape = MaterialTheme.shapes.large, leadingIcon = { Icon(Icons.Rounded.Search, null) },
        label = { Text(stringResource(R.string.tl_search)) })
    Text(stringResource(R.string.tl_source), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (listOf(null) + vaults.indices).forEach { index ->
            FilterChip(source == index, { source = index },
                { Text(stringResource(index?.let { vaults[it] } ?: R.string.tl_all)) }, Modifier.testTag("tl_source_$index"))
        }
    }
    Text(stringResource(R.string.tl_type), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (listOf(null) + EventKind.entries).forEach { option ->
            FilterChip(type == option, { type = option }, { Text(stringResource(option?.filter ?: R.string.tl_all)) },
                Modifier.testTag("tl_kind_$option"))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({ apply("", null, null) }, Modifier.testTag("tl_reset")) { Text(stringResource(R.string.tl_reset)) }
        Button({ apply(text, source, type) }, Modifier.weight(1f).testTag("tl_apply")) { Text(stringResource(R.string.tl_apply)) }
    }
}
