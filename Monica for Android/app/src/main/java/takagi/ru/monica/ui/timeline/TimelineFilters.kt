@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.timeline

import android.text.format.DateFormat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion
import takagi.ru.monica.ui.accountsync.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.accountsync.approvalRaisedCardColor
import takagi.ru.monica.ui.accountsync.staticGroupedShape
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class TimelineFilters(
    val query: String = "",
    val vault: String? = null,
    val kind: EventKind? = null,
    val period: TimelinePeriod? = null,
    val itemType: Int? = null,
) : Serializable {
    val hasContentFilters get() = query.isNotEmpty() || vault != null || kind != null || itemType != null

    fun matches(event: TimelineEvent): Boolean =
        (itemType == null || event.itemType == itemType) &&
            (vault == null || event.vault == vault) &&
            (kind == null || event.kind == kind || (kind == EventKind.NOTE && event.noteId != null)) &&
            event.title.contains(query, ignoreCase = true) &&
            (period == null || period.contains(event))
}

internal data class TimelinePeriod(
    val from: LocalDate,
    val to: LocalDate = from,
    val start: LocalTime? = null,
    val end: LocalTime? = null,
) : Serializable {
    val singleDay get() = from == to
    val valid get() = !singleDay || start == null || end == null || start <= end

    fun contains(event: TimelineEvent): Boolean {
        if (event.day !in from..to) return false
        if (start == null) return true
        val minute = LocalTime.parse(event.time)
        if (end == null) return minute == start
        return (event.day != from || minute >= start) && (event.day != to || minute <= end)
    }

    @Composable
    fun label(): String {
        val locale = LocalResources.current.configuration.locales[0]
        val formatter = remember(locale, from.year, to.year) {
            val pattern = if (from.year == LocalDate.now().year && to.year == from.year) "MMMd" else "yMMMd"
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, pattern), locale)
        }
        val first = from.format(formatter)
        if (singleDay && start == null) return first
        val left = if (start == null) first else "$first $start"
        if (singleDay && end == null) return left
        val right = when {
            singleDay -> end.toString()
            end == null -> to.format(formatter)
            else -> "${to.format(formatter)} $end"
        }
        return stringResource(R.string.tl_span, left, right)
    }
}

@Composable
internal fun Filters(
    today: LocalDate,
    selected: LocalDate,
    applied: TimelineFilters,
    vaults: Map<String, TimelineSource>,
    close: () -> Unit,
    itemTypes: List<Int> = emptyList(),
    apply: (TimelineFilters) -> Unit,
) {
    val vaultOptions = remember(vaults) { resolveTimelineVaultOptions(vaults) }
    val vaultByKey = remember(vaultOptions) { vaultOptions.associateBy { it.key } }
    var draft by rememberSaveable(applied) { mutableStateOf(applied) }
    TimelineSheetHeader(stringResource(R.string.tl_ui_filters), Icons.Rounded.FilterList, true, close)
    val fieldColor = approvalRaisedCardColor()
    TextField(
        value = draft.query,
        onValueChange = { draft = draft.copy(query = it) },
        modifier = Modifier.fillMaxWidth().testTag("tl_search"),
        singleLine = true,
        shape = CircleShape,
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        label = { Text(stringResource(R.string.tl_search)) },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = fieldColor,
            unfocusedContainerColor = fieldColor,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
    )
    DateOptions(today, selected, draft.period) { draft = draft.copy(period = it) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    val cs = MaterialTheme.colorScheme
    val selectedVault = draft.vault?.let { vaultByKey[it] }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        FilterGroup(
            title = R.string.tl_source,
            icon = Icons.Rounded.Storage,
            tag = "tl_vaults",
            index = 0,
            expanded = expanded == "vault",
            toggle = { expanded = if (expanded == "vault") null else "vault" },
            summary = {
                if (selectedVault != null) {
                    VaultSourcePill(selectedVault)
                } else {
                    Text(
                        text = stringResource(R.string.tl_all),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
        ) {
            (listOf<TimelineVaultOption?>(null) + vaultOptions).forEach { option ->
                VaultOptionChip(
                    vault = option,
                    selected = draft.vault == option?.key,
                    tag = "tl_source_${option?.key}",
                ) {
                    draft = draft.copy(vault = option?.key)
                    expanded = null
                }
            }
        }
        FilterGroup(
            title = R.string.tl_type,
            icon = Icons.Rounded.History,
            tag = "tl_kinds",
            index = 1,
            expanded = expanded == "kind",
            toggle = { expanded = if (expanded == "kind") null else "kind" },
            summary = {
                Text(
                    text = stringResource(draft.kind?.filter ?: R.string.tl_all),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (draft.kind != null) cs.primary else cs.onSurfaceVariant,
                    fontWeight = if (draft.kind != null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        ) {
            (listOf(null) + EventKind.entries).forEach { kind ->
                Option(stringResource(kind?.filter ?: R.string.tl_all), draft.kind == kind, "tl_kind_$kind") {
                    draft = draft.copy(kind = kind)
                    expanded = null
                }
            }
        }
        FilterGroup(
            title = R.string.ledger_entry_type,
            icon = Icons.Rounded.FilterList,
            tag = "tl_item_types",
            index = 2,
            expanded = expanded == "item",
            toggle = { expanded = if (expanded == "item") null else "item" },
            summary = { Text(stringResource(draft.itemType ?: R.string.tl_all),
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        ) {
            (listOf<Int?>(null) + itemTypes).forEach { type ->
                Option(stringResource(type ?: R.string.tl_all), draft.itemType == type, "tl_item_$type") {
                    draft = draft.copy(itemType = type)
                    expanded = null
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton({ apply(TimelineFilters()) }, Modifier.testTag("tl_reset")) { Text(stringResource(R.string.tl_reset)) }
        Button(
            onClick = { apply(draft.copy(query = draft.query.trim())) },
            enabled = draft.period?.valid != false,
            modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("tl_apply"),
        ) { Text(stringResource(R.string.tl_apply)) }
    }
}

@Composable
internal fun VaultSourcePill(vault: TimelineVaultOption, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(vault.kind.icon, stringResource(vault.kind.labelRes), Modifier.size(18.dp))
        Text(
            text = vault.label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FilterGroup(
    title: Int,
    icon: ImageVector,
    tag: String,
    index: Int,
    expanded: Boolean,
    toggle: () -> Unit,
    summary: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalApprovalMotionEnabled.current
    val scheme = LocalApprovalMotion.current
    val largeText = LocalDensity.current.fontScale >= 1.35f || LocalConfiguration.current.screenWidthDp < 340
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (motion) scheme.fastSpatialSpec() else snap(),
        label = "filterChevron",
    )
    Surface(shape = staticGroupedShape(index, 3), color = approvalRaisedCardColor()) {
        Column(Modifier.filterResize()) {
            Surface(onClick = toggle, color = Color.Transparent, modifier = Modifier.testTag(tag)) {
                if (largeText) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(icon, null, tint = cs.primary)
                            Text(
                                text = stringResource(title),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                            )
                        }
                        Box(Modifier.padding(start = 36.dp)) {
                            summary()
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(icon, null, tint = cs.primary)
                        Text(
                            text = stringResource(title),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(Modifier.widthIn(max = 168.dp), contentAlignment = Alignment.CenterEnd) {
                            summary()
                        }
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                        )
                    }
                }
            }
            if (expanded) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) { content() }
            }
        }
    }
}

@Composable
private fun VaultOptionChip(
    vault: TimelineVaultOption?,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val radius by animateDpAsState(
        targetValue = if (selected) 12.dp else 20.dp,
        animationSpec = if (LocalApprovalMotionEnabled.current) LocalApprovalMotion.current.fastSpatialSpec() else snap(),
        label = "vaultChipRadius",
    )
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        shape = RoundedCornerShape(radius),
        leadingIcon = {
            Icon(
                imageVector = vault?.kind?.icon ?: Icons.AutoMirrored.Rounded.List,
                contentDescription = vault?.let { stringResource(it.kind.labelRes) },
                modifier = Modifier.size(20.dp),
            )
        },
        label = {
            Text(
                text = vault?.label ?: stringResource(R.string.tl_all),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = scheme.surface,
            selectedContainerColor = scheme.secondaryContainer,
        ),
    )
}

@Composable
private fun Modifier.filterResize(): Modifier = if (LocalApprovalMotionEnabled.current) {
    animateContentSize(LocalApprovalMotion.current.defaultSpatialSpec())
} else this

@Composable
private fun Option(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.testTag(tag),
        shape = CircleShape,
        leadingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }
        } else null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        border = null,
    )
}

private enum class Picker { DATE, EXACT, START, END }

@Composable
private fun DateOptions(today: LocalDate, selected: LocalDate, period: TimelinePeriod?, change: (TimelinePeriod?) -> Unit) {
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    var pendingStart by rememberSaveable { mutableStateOf<LocalTime?>(null) }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = approvalRaisedCardColor()) {
        Crossfade(
            targetState = period,
            modifier = Modifier.fillMaxWidth().filterResize().padding(vertical = 8.dp),
            animationSpec = if (LocalApprovalMotionEnabled.current) LocalApprovalMotion.current.fastEffectsSpec() else snap(),
            label = "timelinePeriod",
        ) { value ->
            DateSummary(today, value, change) { picker = it }
        }
    }
    val dialog = picker ?: return
    val cancel = {
        pendingStart = null
        picker = null
    }
    if (dialog == Picker.DATE) {
        CalendarPicker(today, selected, period, cancel) { dates ->
            change(dates)
            picker = null
        }
    } else if (period != null) {
        // Commit both bounds together so cancelling the second clock restores the previous filter.
        key(dialog) {
            ClockPicker(dialog, period, cancel) { time ->
                when (dialog) {
                    Picker.START -> {
                        pendingStart = time
                        picker = Picker.END
                    }
                    Picker.END -> {
                        change(period.copy(start = pendingStart, end = time))
                        pendingStart = null
                        picker = null
                    }
                    else -> {
                        change(period.copy(start = time, end = null))
                        picker = null
                    }
                }
            }
        }
    }
}

@Composable
private fun DateSummary(
    today: LocalDate,
    period: TimelinePeriod?,
    change: (TimelinePeriod?) -> Unit,
    open: (Picker) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = { open(Picker.DATE) },
                modifier = Modifier.weight(1f).testTag("tl_choose_date"),
                shape = MaterialTheme.shapes.large,
                color = Color.Transparent,
            ) {
                Row(
                    Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CalendarToday, null, tint = cs.primary)
                    Text(
                        text = period?.copy(start = null, end = null)?.label() ?: stringResource(R.string.tl_date_time),
                        modifier = Modifier.weight(1f),
                        style = if (period == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    )
                    if (period == null) Icon(Icons.Rounded.ExpandMore, null)
                }
            }
            if (period != null) {
                IconButton({ change(null) }, Modifier.testTag("tl_remove_period")) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.tl_ui_clear_date_action), tint = cs.onSurfaceVariant)
                }
            }
        }
        if (period == null) {
            val twoRows = LocalDensity.current.fontScale >= 1.35f || LocalConfiguration.current.screenWidthDp < 360
            FlowRow(
                maxItemsInEachRow = if (twoRows) 2 else 4,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val choices = listOf(
                    R.string.tl_ui_today to 0L,
                    R.string.tl_ui_yesterday to 1L,
                    R.string.tl_week to 6L,
                    R.string.tl_month to 29L,
                )
                choices.forEach { (label, offset) ->
                    val from = today.minusDays(offset)
                    val to = if (offset == 1L) from else today
                    FilledTonalButton(
                        onClick = { change(TimelinePeriod(from, to)) },
                        modifier = Modifier.testTag("tl_date_$offset").then(if (twoRows) Modifier.weight(1f) else Modifier),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = cs.surfaceContainer),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text(stringResource(label)) }
                }
            }
        } else {
            TimeOptions(period, change, open)
        }
    }
}

@Composable
private fun TimeOptions(period: TimelinePeriod, change: (TimelinePeriod) -> Unit, open: (Picker) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = when {
        period.start == null -> stringResource(R.string.tl_all_day)
        period.end == null -> period.start.toString()
        else -> stringResource(R.string.tl_span, period.start.toString(), period.end.toString())
    }
    val density = LocalDensity.current
    Box(Modifier.padding(horizontal = 16.dp)) {
        FilledTonalButton(
            onClick = { expanded = true }, modifier = Modifier.testTag("tl_time_menu"),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp))
            Text(label, Modifier.padding(horizontal = 8.dp).weight(1f, fill = false))
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            shape = MaterialTheme.shapes.large,
        ) {
            CompositionLocalProvider(LocalDensity provides density) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tl_all_day)) },
                    modifier = Modifier.testTag("tl_all_day"),
                    onClick = {
                        expanded = false
                        change(period.copy(start = null, end = null))
                    },
                )
                if (period.singleDay) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tl_exact_time)) },
                        modifier = Modifier.testTag("tl_exact_time"),
                        onClick = {
                            expanded = false
                            open(Picker.EXACT)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tl_time_range)) },
                    modifier = Modifier.testTag("tl_time_range"),
                    onClick = {
                        expanded = false
                        open(Picker.START)
                    },
                )
            }
        }
    }
    if (!period.valid) {
        Text(stringResource(R.string.tl_invalid_time), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ClockPicker(mode: Picker, period: TimelinePeriod, cancel: () -> Unit, pick: (LocalTime) -> Unit) {
    val initial = if (mode == Picker.END) period.end ?: LocalTime.of(23, 59) else period.start
    val state = rememberTimePickerState(initial?.hour ?: 0, initial?.minute ?: 0, is24Hour = true)
    val title = when (mode) {
        Picker.START -> R.string.tl_start_label
        Picker.END -> R.string.tl_end_label
        else -> R.string.tl_exact_time
    }
    var input by rememberSaveable { mutableStateOf(false) }
    val displayMode = if (input) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker
    val density = LocalDensity.current
    TimePickerDialog(
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                onDisplayModeChange = { input = !input },
                displayMode = displayMode,
                modifier = Modifier.testTag("tl_clock_mode"),
            )
        },
        onDismissRequest = cancel,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = {
            CompositionLocalProvider(LocalDensity provides density) { Text(stringResource(title)) }
        },
        confirmButton = {
            TextButton({ pick(LocalTime.of(state.hour, state.minute)) }, Modifier.testTag("tl_pick_time")) {
                CompositionLocalProvider(LocalDensity provides density) { Text(stringResource(R.string.tl_done)) }
            }
        },
        dismissButton = {
            CompositionLocalProvider(LocalDensity provides density) {
                TextButton(cancel) { Text(stringResource(R.string.tl_cancel)) }
            }
        },
    ) {
        CompositionLocalProvider(LocalDensity provides density) {
            if (input) {
                TimeInput(state, colors = TimeInputDefaults.colors(timeTextFieldColors = pickerTextColors()))
            } else {
                TimePicker(state = state, colors = TimePickerDefaults.colors())
            }
        }
    }
}

@Composable
private fun pickerTextColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Color.Transparent,
    unfocusedBorderColor = Color.Transparent,
    disabledBorderColor = Color.Transparent,
    errorBorderColor = Color.Transparent,
    focusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    errorContainerColor = MaterialTheme.colorScheme.errorContainer,
)

// Material date pickers encode calendar days as UTC midnights, independent of the device time zone.
private const val DAY_MS = 86_400_000L

@Composable
private fun CalendarPicker(
    today: LocalDate,
    selected: LocalDate,
    period: TimelinePeriod?,
    cancel: () -> Unit,
    pick: (TimelinePeriod) -> Unit,
) {
    val locale = LocalResources.current.configuration.locales[0]
    val allowed = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.toEpochDay() * DAY_MS
            override fun isSelectableYear(year: Int) = year <= today.year
        }
    }
    val years = DatePickerDefaults.YearRange.first..today.year
    val initial = (period?.from ?: selected).coerceAtLeast(LocalDate.of(years.first, 1, 1)).toEpochDay() * DAY_MS
    val colors = DatePickerDefaults.colors(
        todayDateBorderColor = Color.Transparent,
        dividerColor = Color.Transparent,
        dateTextFieldColors = pickerTextColors(),
    )
    var range by rememberSaveable { mutableStateOf(period?.singleDay == false) }
    val day = remember(locale, allowed) {
        DatePickerState(locale, initialSelectedDateMillis = initial, yearRange = years, selectableDates = allowed)
    }
    val span = remember(locale, allowed) {
        val prior = period?.takeUnless { it.singleDay }
        DateRangePickerState(
            locale = locale,
            initialSelectedStartDateMillis = prior?.from?.toEpochDay()?.times(DAY_MS),
            initialSelectedEndDateMillis = prior?.to?.toEpochDay()?.times(DAY_MS),
            initialDisplayedMonthMillis = initial,
            yearRange = years,
            selectableDates = allowed,
        )
    }
    val first = if (range) span.selectedStartDateMillis else day.selectedDateMillis
    val last = if (range) span.selectedEndDateMillis else day.selectedDateMillis
    val motion = LocalApprovalMotionEnabled.current
    val scheme = LocalApprovalMotion.current
    val density = LocalDensity.current
    DatePickerDialog(
        onDismissRequest = cancel,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        confirmButton = {
            TextButton(
                onClick = {
                    if (first != null && last != null) {
                        val from = LocalDate.ofEpochDay(first / DAY_MS)
                        val to = LocalDate.ofEpochDay(last / DAY_MS)
                        val previous = period?.takeIf { it.singleDay == (from == to) }
                        pick(TimelinePeriod(from, to, previous?.start, previous?.end))
                    }
                },
                enabled = first != null && last != null,
                modifier = Modifier.testTag("tl_apply_dates"),
            ) {
                CompositionLocalProvider(LocalDensity provides density) { Text(stringResource(R.string.tl_done)) }
            }
        },
        dismissButton = {
            CompositionLocalProvider(LocalDensity provides density) {
                TextButton(cancel) { Text(stringResource(R.string.tl_cancel)) }
            }
        },
    ) {
        CompositionLocalProvider(LocalDensity provides density) {
            Crossfade(
                targetState = range,
                modifier = Modifier.weight(1f, fill = false).filterResize(),
                animationSpec = if (motion) scheme.fastEffectsSpec() else snap(),
                label = "timelineDateMode",
            ) { showRange ->
                val formatter = timelineDateFormatter(locale, showRange)
                val modes: @Composable () -> Unit = { DateModes(showRange) { range = it } }
                if (showRange) {
                    DateRangePicker(
                        state = span,
                        dateFormatter = formatter,
                        colors = colors,
                        title = modes,
                        headline = { RangeHeadline(span, formatter) },
                    )
                } else {
                    DatePicker(day, dateFormatter = formatter, colors = colors, title = modes)
                }
            }
        }
    }
}

@Composable
private fun timelineDateFormatter(locale: Locale, range: Boolean): DatePickerFormatter {
    // The preview language can differ from the system locale used by the dialog headline.
    return remember(locale, range) {
        val previewLocale = locale
        val defaults = DatePickerDefaults.dateFormatter(selectedDateSkeleton = if (range) "MMMd" else "yMMMd")
        object : DatePickerFormatter by defaults {
            override fun formatDate(dateMillis: Long?, locale: Locale, forContentDescription: Boolean) =
                defaults.formatDate(dateMillis, previewLocale, forContentDescription)
        }
    }
}

@Composable
private fun RangeHeadline(state: DateRangePickerState, formatter: DatePickerFormatter) {
    val start = state.selectedStartDateMillis
    val end = state.selectedEndDateMillis
    val padding = Modifier.padding(start = 24.dp, end = 8.dp)
    if (start == null || end == null) {
        ProvideTextStyle(MaterialTheme.typography.titleMedium) {
            DateRangePickerDefaults.DateRangePickerHeadline(start, end, state.displayMode, formatter, padding)
        }
    } else {
        // Keep both dates in one text layout so the first cannot crowd out the second.
        val dates = TimelinePeriod(LocalDate.ofEpochDay(start / DAY_MS), LocalDate.ofEpochDay(end / DAY_MS))
        val typography = MaterialTheme.typography
        val style = if (LocalDensity.current.fontScale >= 1.35f) typography.titleMedium else typography.titleLarge
        Text(dates.label(), padding, style = style)
    }
}

@Composable
private fun DateModes(range: Boolean, selectRange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        ToggleButton(
            checked = !range,
            onCheckedChange = { selectRange(false) },
            icon = { Icon(Icons.Rounded.CalendarToday, null, Modifier.size(18.dp)) },
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            modifier = Modifier.weight(1f).testTag("tl_day_picker"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        ) { Text(stringResource(R.string.tl_single_day)) }
        ToggleButton(
            checked = range,
            onCheckedChange = { selectRange(true) },
            icon = { Icon(Icons.Rounded.DateRange, null, Modifier.size(18.dp)) },
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            modifier = Modifier.weight(1f).testTag("tl_range_picker"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        ) { Text(stringResource(R.string.tl_date_range)) }
    }
}
