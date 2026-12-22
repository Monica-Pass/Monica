@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.timeline

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import design.monica.details.R
import design.monica.details.approvaldesign.ApprovalShapedBadge
import design.monica.details.approvaldesign.LocalApprovalMotion
import design.monica.details.approvaldesign.LocalApprovalMotionEnabled
import design.monica.details.approvaldesign.approvalRaisedCardColor
import design.monica.details.approvaldesign.rememberExpressiveGroupedShape
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters.previousOrSame
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

private const val TimelineSpatialStiffness = 410f

@Composable
internal fun TimelineScreen(
    today: LocalDate,
    selected: LocalDate,
    calendar: Boolean,
    rangeLabel: String?,
    events: List<TimelineEvent>,
    motion: Boolean,
    onBack: () -> Unit,
    onCalendar: (Boolean) -> Unit,
    onDay: (LocalDate) -> Unit,
    onDateFilter: () -> Unit,
    onClearDate: () -> Unit,
    onFilters: () -> Unit,
    filtersActive: Boolean,
    onEvent: (TimelineEvent) -> Unit,
) {
    CompositionLocalProvider(
        LocalApprovalMotionEnabled provides motion,
        LocalExpansionAnimationsEnabled provides motion,
    ) {
        val cs = MaterialTheme.colorScheme
        val motionScheme = LocalApprovalMotion.current
        val configuration = LocalConfiguration.current
        val locale = remember(configuration) {
            configuration.locales.takeIf { !it.isEmpty }?.get(0) ?: Locale.getDefault()
        }
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val largeText = LocalDensity.current.fontScale >= 1.35f

        val eventsByDay = remember(events) { events.groupBy { it.day } }
        val groupedDays = remember(eventsByDay) { eventsByDay.entries.toList() }
        val selectedDayEvents = remember(eventsByDay, selected) { eventsByDay[selected].orEmpty() }

        val currentMonth = remember(today) { YearMonth.from(today) }
        val displayedMonth = YearMonth.from(selected)
        var weekView by rememberSaveable { mutableStateOf(false) }
        fun openMonth(month: YearMonth) {
            val latest = eventsByDay.keys.firstOrNull { YearMonth.from(it) == month }
            val sameDay = month.atDay(minOf(selected.dayOfMonth, month.lengthOfMonth()))
            onDay(latest ?: minOf(sameDay, today))
        }

        // Preserve the outgoing range label while the active-range banner collapses.
        var lastRangeLabel by remember { mutableStateOf(rangeLabel.orEmpty()) }
        if (rangeLabel != null) lastRangeLabel = rangeLabel

        val listState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        // Reserve space for the date heading and one readable event below the calendar.
        val minimumDaySpace = with(LocalDensity.current) {
            (148.dp * maxOf(1f, fontScale)).roundToPx()
        }
        fun selectDay(day: LocalDate) {
            onDay(day)
            val layout = listState.layoutInfo
            val section = layout.visibleItemsInfo.firstOrNull { it.key == "calendar_day_section" }
            val visibleSpace = section?.let { layout.viewportEndOffset - layout.afterContentPadding - it.offset } ?: 0
            if (visibleSpace >= minimumDaySpace) return

            scope.launch {
                // The date banner and calendar occupy the first two list slots.
                if (motion) listState.animateScrollToItem(2) else listState.scrollToItem(2)
            }
        }
        LaunchedEffect(calendar, rangeLabel, events) {
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                if (motion) listState.animateScrollToItem(0) else listState.scrollToItem(0)
            }
        }
        val scrolled by remember {
            derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
        }
        val headerSurface by animateColorAsState(
            targetValue = if (scrolled) cs.surfaceContainerLow else cs.surface,
            animationSpec = if (motion) motionScheme.fastEffectsSpec() else snap(),
            label = "tlHeaderSurface",
        )

        val horizontalCutout = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
        val topInsets = WindowInsets.statusBars.union(
            WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        )
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        val itemFadeSpec = remember(motion, motionScheme) {
            if (motion) motionScheme.fastEffectsSpec<Float>() else null
        }
        val itemPlacementSpec = remember(motion) {
            if (motion) {
                spring<IntOffset>(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = TimelineSpatialStiffness,
                    visibilityThreshold = IntOffset.VisibilityThreshold,
                )
            } else {
                null
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .semantics { testTagsAsResourceId = true },
            color = cs.surface,
            contentColor = cs.onSurface,
        ) {
            Column(Modifier.fillMaxSize()) {
                TimelineHeader(
                    surfaceColor = headerSurface,
                    topInsets = topInsets,
                    calendar = calendar,
                    rangeLabel = rangeLabel,
                    filtersActive = filtersActive,
                    eventCount = if (calendar) selectedDayEvents.size else events.size,
                    motion = motion,
                    largeText = largeText,
                    onBack = onBack,
                    onCalendar = onCalendar,
                    onDateFilter = onDateFilter,
                    onFilters = onFilters,
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .windowInsetsPadding(horizontalCutout),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = navBottom + 24.dp,
                    ),
                ) {
                    item(key = "range_banner") {
                        TimelineHeightReveal(
                            visible = rangeLabel != null,
                            motion = motion,
                        ) {
                            ActiveRangeBanner(
                                label = lastRangeLabel,
                                largeText = largeText,
                                onEdit = onDateFilter,
                                onClear = onClearDate,
                                modifier = Modifier.padding(bottom = 12.dp),
                            )
                        }
                    }

                    item(key = "calendar_card") {
                        TimelineHeightReveal(
                            visible = calendar,
                            motion = motion,
                        ) {
                            TimelineCalendarCard(
                                today = today,
                                selected = selected,
                                weekView = weekView,
                                onWeekView = { weekView = it },
                                displayedMonth = displayedMonth,
                                currentMonth = currentMonth,
                                eventsByDay = eventsByDay,
                                locale = locale,
                                motion = motion,
                                rtl = rtl,
                                largeText = largeText,
                                onPrevious = {
                                    if (weekView) onDay(selected.minusWeeks(1))
                                    else openMonth(displayedMonth.minusMonths(1))
                                },
                                onNext = {
                                    if (weekView) onDay(minOf(selected.plusWeeks(1), today))
                                    else openMonth(displayedMonth.plusMonths(1))
                                },
                                onToday = { selectDay(today) },
                                onSelectDay = ::selectDay,
                                modifier = Modifier.padding(bottom = 14.dp),
                            )
                        }
                    }

                    if (calendar) {
                        item(key = "calendar_day_section") {
                            SelectedDaySection(
                                today = today,
                                selected = selected,
                                dayEvents = selectedDayEvents,
                                hasAnyEvents = events.isNotEmpty(),
                                hasRange = rangeLabel != null,
                                filtersActive = filtersActive,
                                locale = locale,
                                motion = motion,
                                rtl = rtl,
                                largeText = largeText,
                                onEvent = onEvent,
                                onClearDate = onClearDate,
                                onFilters = onFilters,
                                onViewAll = { onCalendar(false) },
                            )
                        }
                    } else if (groupedDays.isEmpty()) {
                        item(key = "list_empty") {
                            TimelineEmptyCard(
                                title = stringResource(
                                    if (filtersActive || rangeLabel != null) {
                                        R.string.tl_ui_empty_filtered_title
                                    } else {
                                        R.string.tl_ui_empty_list_title
                                    },
                                ),
                                body = stringResource(
                                    if (filtersActive || rangeLabel != null) {
                                        R.string.tl_ui_empty_filtered_body
                                    } else {
                                        R.string.tl_ui_empty_list_body
                                    },
                                ),
                                icon = if (filtersActive || rangeLabel != null) {
                                    Icons.Rounded.EventBusy
                                } else {
                                    Icons.Rounded.History
                                },
                                hasRange = rangeLabel != null,
                                filtersActive = filtersActive,
                                showViewAll = false,
                                onClearDate = onClearDate,
                                onFilters = onFilters,
                                onViewAll = {},
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .animateItem(
                                        fadeInSpec = itemFadeSpec,
                                        placementSpec = itemPlacementSpec,
                                        fadeOutSpec = itemFadeSpec,
                                    ),
                            )
                        }
                    } else {
                        groupedDays.forEachIndexed { groupIndex, (day, dayEvents) ->
                            item(key = "day_header_$day") {
                                DayGroupHeader(
                                    day = day,
                                    today = today,
                                    count = dayEvents.size,
                                    locale = locale,
                                    largeText = largeText,
                                    modifier = Modifier
                                        .padding(top = if (groupIndex == 0) 4.dp else 18.dp, bottom = 8.dp)
                                        .animateItem(
                                            fadeInSpec = itemFadeSpec,
                                            placementSpec = itemPlacementSpec,
                                            fadeOutSpec = itemFadeSpec,
                                        ),
                                )
                            }
                            itemsIndexed(
                                items = dayEvents,
                                key = { _, event -> "list_event_${event.id}" },
                            ) { index, event ->
                                TimelineEventCard(
                                    event = event,
                                    index = index,
                                    count = dayEvents.size,
                                    largeText = largeText,
                                    onClick = { onEvent(event) },
                                    modifier = Modifier
                                        .padding(bottom = if (index < dayEvents.lastIndex) 2.dp else 0.dp)
                                        .animateItem(
                                            fadeInSpec = itemFadeSpec,
                                            placementSpec = itemPlacementSpec,
                                            fadeOutSpec = itemFadeSpec,
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineHeader(
    surfaceColor: Color,
    topInsets: WindowInsets,
    calendar: Boolean,
    rangeLabel: String?,
    filtersActive: Boolean,
    eventCount: Int,
    motion: Boolean,
    largeText: Boolean,
    onBack: () -> Unit,
    onCalendar: (Boolean) -> Unit,
    onDateFilter: () -> Unit,
    onFilters: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val inlineFilters = LocalConfiguration.current.screenWidthDp >= 680
    Surface(color = surfaceColor, contentColor = cs.onSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(topInsets)
                .padding(bottom = 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.tl_ui_back),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tl_ui_title),
                        style = if (largeText) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pluralStringResource(R.plurals.tl_ui_event_count, eventCount, eventCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (inlineFilters) {
                    DateFilterHeroButton(rangeLabel, motion, onDateFilter, Modifier.width(224.dp))
                    FiltersActionButton(filtersActive, motion, onFilters, compact = largeText)
                }
                ModeTogglePill(
                    calendar = calendar,
                    motion = motion,
                    onToggle = onCalendar,
                )
            }

            if (!inlineFilters) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DateFilterHeroButton(
                        rangeLabel = rangeLabel,
                        motion = motion,
                        onClick = onDateFilter,
                        modifier = Modifier.weight(1f),
                    )
                    FiltersActionButton(
                        active = filtersActive,
                        motion = motion,
                        onClick = onFilters,
                        compact = largeText,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    calendar: Boolean,
    motion: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val motionScheme = LocalApprovalMotion.current
    val slide by animateFloatAsState(
        targetValue = if (calendar) 1f else 0f,
        animationSpec = if (motion) motionScheme.fastSpatialSpec() else snap(),
        label = "tlModeSlide",
    )
    val listTint by animateColorAsState(
        targetValue = if (!calendar) cs.onPrimaryContainer else cs.onSurfaceVariant,
        animationSpec = if (motion) motionScheme.fastEffectsSpec() else snap(),
        label = "tlListTint",
    )
    val calTint by animateColorAsState(
        targetValue = if (calendar) cs.onPrimaryContainer else cs.onSurfaceVariant,
        animationSpec = if (motion) motionScheme.fastEffectsSpec() else snap(),
        label = "tlCalTint",
    )
    Box(
        modifier = Modifier.width(96.dp).height(48.dp).clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxWidth().height(42.dp).clip(CircleShape)
                .background(cs.surfaceContainerHigh).padding(3.dp),
        ) {
            Box(
                Modifier.align(BiasAlignment(-1f + 2f * slide, 0f))
                    .width(45.dp).height(36.dp).clip(CircleShape).background(cs.primaryContainer),
            )
        }
        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier.size(48.dp).testTag("tl_list")
                    .selectable(!calendar, role = Role.Tab) { onToggle(false) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, stringResource(R.string.tl_ui_view_list),
                    Modifier.size(20.dp), tint = listTint)
            }
            Box(
                Modifier.size(48.dp).testTag("tl_calendar")
                    .selectable(calendar, role = Role.Tab) { onToggle(true) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.CalendarMonth, stringResource(R.string.tl_ui_view_calendar),
                    Modifier.size(20.dp), tint = calTint)
            }
        }
    }
}

@Composable
private fun DateFilterHeroButton(
    rangeLabel: String?,
    motion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val motionScheme = LocalApprovalMotion.current
    val active = rangeLabel != null
    val colorSpec = if (motion) motionScheme.fastEffectsSpec<Color>() else snap()
    val container by animateColorAsState(
        targetValue = if (active) cs.primaryContainer else cs.secondaryContainer,
        animationSpec = colorSpec,
        label = "tlDateBtnBg",
    )
    val content by animateColorAsState(
        targetValue = if (active) cs.onPrimaryContainer else cs.onSecondaryContainer,
        animationSpec = colorSpec,
        label = "tlDateBtnFg",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val radius by animateDpAsState(
        targetValue = if (pressed) 13.dp else 20.dp,
        animationSpec = if (motion) motionScheme.fastSpatialSpec() else snap(),
        label = "tlDateBtnRadius",
    )

    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 50.dp)
            .testTag("tl_date"),
        shape = RoundedCornerShape(radius),
        color = container,
        contentColor = content,
        interactionSource = interactionSource,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(content.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DateRange,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = stringResource(if (active) R.string.tl_ui_date_filtered else R.string.tl_ui_date_filter),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun FiltersActionButton(
    active: Boolean,
    motion: Boolean,
    onClick: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val motionScheme = LocalApprovalMotion.current
    val colorSpec = if (motion) motionScheme.fastEffectsSpec<Color>() else snap()
    val container by animateColorAsState(
        targetValue = if (active) cs.tertiaryContainer else cs.surfaceContainerHigh,
        animationSpec = colorSpec,
        label = "tlFilterBtnBg",
    )
    val content by animateColorAsState(
        targetValue = if (active) cs.onTertiaryContainer else cs.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "tlFilterBtnFg",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val radius by animateDpAsState(
        targetValue = if (pressed) 13.dp else 20.dp,
        animationSpec = if (motion) motionScheme.fastSpatialSpec() else snap(),
        label = "tlFilterBtnRadius",
    )
    val activeDesc = if (active) stringResource(R.string.tl_ui_filters_active) else null

    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 50.dp)
            .testTag("tl_filters")
            .semantics {
                if (activeDesc != null) stateDescription = activeDesc
            },
        shape = RoundedCornerShape(radius),
        color = container,
        contentColor = content,
        interactionSource = interactionSource,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.FilterList,
                contentDescription = if (compact) stringResource(R.string.tl_ui_filters) else null,
                modifier = Modifier.size(19.dp),
            )
            if (!compact) Text(
                text = stringResource(R.string.tl_ui_filters),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (active) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(cs.tertiary),
                )
            }
        }
    }
}

@Composable
private fun ActiveRangeBanner(
    label: String,
    largeText: Boolean,
    onEdit: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onEdit,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = cs.primaryContainer.copy(alpha = 0.72f),
        contentColor = cs.onPrimaryContainer,
    ) {
        if (largeText) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DateRange,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.tl_ui_date_range_label),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("tl_clear"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.tl_ui_clear_date_action))
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DateRange,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tl_ui_date_range_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onPrimaryContainer.copy(alpha = 0.78f),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("tl_clear").heightIn(min = 40.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.tl_ui_clear_date))
                }
            }
        }
    }
}

@Composable
private fun TimelineCalendarCard(
    today: LocalDate,
    selected: LocalDate,
    weekView: Boolean,
    onWeekView: (Boolean) -> Unit,
    displayedMonth: YearMonth,
    currentMonth: YearMonth,
    eventsByDay: Map<LocalDate, List<TimelineEvent>>,
    locale: Locale,
    motion: Boolean,
    rtl: Boolean,
    largeText: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val motionScheme = LocalApprovalMotion.current
    val firstDayOfWeek = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val weekdays = remember(firstDayOfWeek) {
        List(7) { offset -> firstDayOfWeek.plus(offset.toLong()) }
    }
    val monthFormatter = remember(locale) {
        safeDateFormatter(locale, "yMMMM", "MMMM yyyy")
    }
    val monthEventCount = remember(eventsByDay, displayedMonth) {
        eventsByDay.entries
            .filter { YearMonth.from(it.key) == displayedMonth }
            .sumOf { it.value.size }
    }
    val fold = remember { CalendarFold(weekView) }
    val weekStart = selected.with(previousOrSame(firstDayOfWeek))
    val weekEnd = weekStart.plusDays(6)
    val dayFormatter = remember(locale) { safeDateFormatter(locale, "MMMd", "MMM d") }
    val subtitle = when {
        weekView -> stringResource(R.string.tl_span, weekStart.format(dayFormatter), weekEnd.format(dayFormatter))
        monthEventCount == 0 -> stringResource(R.string.tl_ui_month_empty)
        else -> pluralStringResource(R.plurals.tl_ui_month_events, monthEventCount, monthEventCount)
    }
    val canGoNext = if (weekView) weekEnd < today else displayedMonth.isBefore(currentMonth)
    val onTodayAlready = selected == today && displayedMonth == currentMonth

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = cs.surfaceContainerLow,
        contentColor = cs.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 14.dp),
        ) {
            CalendarBar(
                displayedMonth = displayedMonth,
                monthTitle = displayedMonth.atDay(1).format(monthFormatter),
                subtitle = subtitle,
                weekView = weekView,
                canGoNext = canGoNext,
                onTodayAlready = onTodayAlready,
                motion = motion,
                rtl = rtl,
                largeText = largeText,
                onPrevious = onPrevious,
                onNext = onNext,
                onToday = onToday,
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
            ) {
                weekdays.forEach { dow ->
                    val shortLabel = remember(dow, locale) {
                        dow.getDisplayName(TextStyle.NARROW_STANDALONE, locale)
                    }
                    val fullLabel = remember(dow, locale) {
                        dow.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                    }
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = fullLabel },
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Single height animation owner for 4/5/6-week month transitions inside the calendar card.
            AnimatedContent(
                targetState = selected,
                contentKey = { date ->
                    if (weekView) date.with(previousOrSame(firstDayOfWeek)) else date.withDayOfMonth(1)
                },
                transitionSpec = {
                    if (!motion) {
                        (EnterTransition.None togetherWith ExitTransition.None).using(null)
                    } else {
                        val forward = targetState.isAfter(initialState)
                        val sign = if (forward xor rtl) 1 else -1
                        (slideInHorizontally(motionScheme.defaultSpatialSpec()) { it * sign } +
                            fadeIn(motionScheme.fastEffectsSpec()))
                            .togetherWith(
                                slideOutHorizontally(motionScheme.defaultSpatialSpec()) { -it * sign } +
                                    fadeOut(motionScheme.fastEffectsSpec()),
                            )
                            .using(
                                SizeTransform(clip = true) { _, _ ->
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = TimelineSpatialStiffness,
                                        visibilityThreshold = IntSize.VisibilityThreshold,
                                    )
                                },
                            )
                    }
                },
                label = "tlCalendarGrid",
            ) { date ->
                CalendarGrid(
                    fold = fold,
                    today = today,
                    selected = date,
                    firstDayOfWeek = firstDayOfWeek,
                    eventsByDay = eventsByDay,
                    locale = locale,
                    motion = motion,
                    onSelectDay = onSelectDay,
                )
            }
            CalendarHandle(fold, weekView, motion, onWeekView)
        }
    }
}

@Composable
private fun CalendarBar(
    displayedMonth: YearMonth,
    monthTitle: String,
    subtitle: String,
    weekView: Boolean,
    canGoNext: Boolean,
    onTodayAlready: Boolean,
    motion: Boolean,
    rtl: Boolean,
    largeText: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val motionScheme = LocalApprovalMotion.current
    val todayContainer by animateColorAsState(
        targetValue = if (onTodayAlready) cs.surfaceContainerHigh else cs.primaryContainer,
        animationSpec = if (motion) motionScheme.fastEffectsSpec() else snap(),
        label = "tlTodayBg",
    )
    val todayContent by animateColorAsState(
        targetValue = if (onTodayAlready) cs.onSurfaceVariant else cs.onPrimaryContainer,
        animationSpec = if (motion) motionScheme.fastEffectsSpec() else snap(),
        label = "tlTodayFg",
    )

    val titleBlock: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod.padding(horizontal = 4.dp)) {
            AnimatedContent(
                targetState = displayedMonth to monthTitle,
                transitionSpec = {
                    if (!motion) {
                        (EnterTransition.None togetherWith ExitTransition.None).using(null)
                    } else {
                        val forward = targetState.first.isAfter(initialState.first)
                        val sign = if (forward xor rtl) 1 else -1
                        (slideInHorizontally(motionScheme.fastSpatialSpec()) { (it / 3) * sign } +
                            fadeIn(motionScheme.fastEffectsSpec()))
                            .togetherWith(
                                slideOutHorizontally(motionScheme.fastSpatialSpec()) { -(it / 3) * sign } +
                                    fadeOut(motionScheme.fastEffectsSpec()),
                            )
                            .using(null)
                    }
                },
                label = "tlMonthLabel",
            ) { (_, label) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
            }
            AnimatedContent(subtitle, transitionSpec = {
                if (motion) (fadeIn(motionScheme.fastEffectsSpec()) togetherWith
                    fadeOut(motionScheme.fastEffectsSpec())).using(null)
                else (EnterTransition.None togetherWith ExitTransition.None).using(null)
            }, label = "tlPeriodSummary") { summary ->
                Text(summary, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    val controls: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                onClick = onToday,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .testTag("tl_today"),
                shape = CircleShape,
                color = todayContainer,
                contentColor = todayContent,
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.tl_ui_today),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            FilledTonalIconButton(
                onClick = onPrevious,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("tl_prev"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = cs.surfaceContainerHigh,
                    contentColor = cs.onSurface,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(if (weekView) R.string.tl_prev_week else R.string.tl_ui_prev_month),
                )
            }
            FilledTonalIconButton(
                onClick = onNext,
                enabled = canGoNext,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("tl_next"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = cs.surfaceContainerHigh,
                    contentColor = cs.onSurface,
                    disabledContainerColor = cs.surfaceContainer,
                    disabledContentColor = cs.onSurface.copy(alpha = 0.28f),
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(if (weekView) R.string.tl_next_week else R.string.tl_ui_next_month),
                )
            }
        }
    }

    if (largeText) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            titleBlock(Modifier.fillMaxWidth())
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                controls()
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            titleBlock(Modifier.weight(1f))
            controls()
        }
    }
}

private class CalendarFold(weekView: Boolean) {
    var fraction by mutableFloatStateOf(if (weekView) 1f else 0f)
    var travelPx = 1f
    var settling: Job? = null
}

@Composable
private fun CalendarHandle(fold: CalendarFold, weekView: Boolean, motion: Boolean, onWeekView: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val flingSpeed = with(LocalDensity.current) { 480.dp.toPx() }
    val description = stringResource(if (weekView) R.string.tl_expand_month else R.string.tl_collapse_week)
    var dragging by remember { mutableStateOf(false) }
    fun settle(toWeek: Boolean, velocity: Float = 0f) {
        dragging = false
        fold.settling?.cancel()
        onWeekView(toWeek)
        val target = if (toWeek) 1f else 0f
        if (!motion) {
            fold.fraction = target
            return
        }
        fold.settling = scope.launch {
            animate(fold.fraction, target, initialVelocity = -velocity / fold.travelPx,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = TimelineSpatialStiffness, visibilityThreshold = 0.001f)) { value, _ ->
                fold.fraction = value.coerceIn(0f, 1f)
            }
        }
    }
    val handleWidth by animateDpAsState(if (dragging) 56.dp else 38.dp,
        if (motion) LocalApprovalMotion.current.fastSpatialSpec() else snap(), label = "tlHandleWidth")
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().height(40.dp).testTag("tl_calendar_handle")
            .semantics { contentDescription = description }
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    fold.fraction = (fold.fraction - delta / fold.travelPx).coerceIn(0f, 1f)
                },
                onDragStarted = {
                    fold.settling?.cancel()
                    dragging = true
                },
                onDragStopped = { velocity ->
                    val toWeek = when {
                        velocity < -flingSpeed -> true
                        velocity > flingSpeed -> false
                        else -> fold.fraction >= 0.5f
                    }
                    settle(toWeek, velocity)
                },
            )
            .clickable(role = Role.Button, interactionSource = null, indication = null) { settle(!weekView) },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(handleWidth).height(4.dp).background(
            if (dragging) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.48f), CircleShape))
    }
}

@Composable
private fun CalendarGrid(
    fold: CalendarFold,
    today: LocalDate,
    selected: LocalDate,
    firstDayOfWeek: DayOfWeek,
    eventsByDay: Map<LocalDate, List<TimelineEvent>>,
    locale: Locale,
    motion: Boolean,
    onSelectDay: (LocalDate) -> Unit,
) {
    val month = YearMonth.from(selected)
    val gridStart = month.atDay(1).with(previousOrSame(firstDayOfWeek))
    val selectedRow = (selected.toEpochDay() - gridStart.toEpochDay()).toInt() / 7
    val weekCount = (month.atEndOfMonth().toEpochDay() - gridStart.toEpochDay()).toInt() / 7 + 1
    val fullDateFormatter = remember(locale) {
        safeDateFormatter(locale, "yMMMMd", "MMMM d, yyyy")
    }

    Layout(modifier = Modifier.fillMaxWidth().clipToBounds(), content = {
        for (week in 0 until weekCount) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (col in 0 until 7) {
                    val date = gridStart.plusDays(week * 7L + col)
                    val adjacentMonth = YearMonth.from(date) != month
                    if (adjacentMonth && (week != selectedRow || fold.fraction == 0f)) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val dayNumber = date.dayOfMonth
                        val dayRecords = eventsByDay[date].orEmpty()
                        CalendarDayCell(
                            date = date,
                            dayLabel = remember(dayNumber, locale) { String.format(locale, "%d", dayNumber) },
                            fullDateLabel = remember(date, fullDateFormatter) { date.format(fullDateFormatter) },
                            isSelected = date == selected,
                            isToday = date == today,
                            isFuture = date.isAfter(today),
                            dayRecords = dayRecords,
                            motion = motion,
                            onClick = { onSelectDay(date) },
                            modifier = Modifier.weight(1f).then(
                                if (adjacentMonth) Modifier.graphicsLayer { alpha = fold.fraction } else Modifier,
                            ),
                        )
                    }
                }
            }
        }
    }) { children, constraints ->
        val rows = children.map { it.measure(constraints.copy(minHeight = 0)) }
        val rowHeight = rows.maxOf { it.height }
        val stride = rowHeight + 4.dp.roundToPx()
        val travel = stride * (weekCount - 1)
        fold.travelPx = travel.toFloat()
        // Clip above and below the selected week in proportion to its position in the month.
        val height = rowHeight + (travel * (1f - fold.fraction)).roundToInt()
        val offset = (selectedRow * stride * fold.fraction).roundToInt()
        layout(constraints.maxWidth, height) {
            rows.forEachIndexed { index, row ->
                val top = index * stride - offset
                if (top < height && top + row.height > 0) row.placeRelative(0, top)
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    dayLabel: String,
    fullDateLabel: String,
    isSelected: Boolean,
    isToday: Boolean,
    isFuture: Boolean,
    dayRecords: List<TimelineEvent>,
    motion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val motionScheme = LocalApprovalMotion.current
    val hasEvents = dayRecords.isNotEmpty()
    val colorSpec = if (motion) motionScheme.fastEffectsSpec<Color>() else snap()
    val dpSpec = if (motion) motionScheme.fastSpatialSpec<Dp>() else snap()

    val container by animateColorAsState(
        targetValue = when {
            isSelected -> cs.primary
            isToday -> cs.primaryContainer.copy(alpha = 0.55f)
            hasEvents && !isFuture -> cs.surfaceContainerHigh
            else -> Color.Transparent
        },
        animationSpec = colorSpec,
        label = "tlDayBg",
    )
    val content by animateColorAsState(
        targetValue = when {
            isSelected -> cs.onPrimary
            isFuture -> cs.onSurface.copy(alpha = 0.28f)
            isToday -> cs.onPrimaryContainer
            else -> cs.onSurface
        },
        animationSpec = colorSpec,
        label = "tlDayFg",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isSelected) 14.dp else 22.dp,
        animationSpec = dpSpec,
        label = "tlDayCorner",
    )

    val countDesc = if (hasEvents) {
        pluralStringResource(R.plurals.tl_ui_event_count, dayRecords.size, dayRecords.size)
    } else {
        null
    }
    val todayLabel = if (isToday) stringResource(R.string.tl_ui_today) else null
    val futureLabel = if (isFuture) stringResource(R.string.tl_ui_future_day) else null
    val a11yDescription = listOfNotNull(fullDateLabel, todayLabel, countDesc, futureLabel).joinToString(", ")

    val dotKinds = remember(dayRecords) { dayRecords.map { it.kind }.distinct().take(3) }

    Surface(
        onClick = { if (!isFuture) onClick() },
        enabled = !isFuture,
        modifier = modifier
            .heightIn(min = 44.dp)
            .testTag("tl_day_$date")
            .semantics {
                selected = isSelected
                contentDescription = a11yDescription
            },
        shape = RoundedCornerShape(cornerRadius),
        color = container,
        contentColor = content,
        border = if (isToday && !isSelected) BorderStroke(1.5.dp, cs.primary) else null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = dayLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = when {
                    isSelected || isToday -> FontWeight.Bold
                    hasEvents && !isFuture -> FontWeight.SemiBold
                    else -> FontWeight.Normal
                },
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height(3.dp))
            Box(
                modifier = Modifier.height(5.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (hasEvents && !isFuture) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        dotKinds.forEach { kind ->
                            val dotColor = if (isSelected) {
                                cs.onPrimary.copy(alpha = 0.92f)
                            } else {
                                eventDotColor(kind)
                            }
                            Box(
                                modifier = Modifier
                                    .size(if (dotKinds.size == 1) 5.dp else 4.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class DayPanelState(
    val day: LocalDate,
    val events: List<TimelineEvent>,
)

@Composable
private fun SelectedDaySection(
    today: LocalDate,
    selected: LocalDate,
    dayEvents: List<TimelineEvent>,
    hasAnyEvents: Boolean,
    hasRange: Boolean,
    filtersActive: Boolean,
    locale: Locale,
    motion: Boolean,
    rtl: Boolean,
    largeText: Boolean,
    onEvent: (TimelineEvent) -> Unit,
    onClearDate: () -> Unit,
    onFilters: () -> Unit,
    onViewAll: () -> Unit,
) {
    val motionScheme = LocalApprovalMotion.current
    val panelState = DayPanelState(selected, dayEvents)

    // Single height animation owner for day selection, filtering, and empty-state transitions.
    AnimatedContent(
        targetState = panelState,
        modifier = Modifier.fillMaxWidth(),
        transitionSpec = {
            if (!motion) {
                (EnterTransition.None togetherWith ExitTransition.None).using(null)
            } else {
                val contentTransition = if (targetState.day != initialState.day) {
                    val forward = targetState.day.isAfter(initialState.day)
                    val sign = if (forward xor rtl) 1 else -1
                    (slideInHorizontally(motionScheme.defaultSpatialSpec()) { (it / 2) * sign } +
                        fadeIn(motionScheme.fastEffectsSpec()))
                        .togetherWith(
                            slideOutHorizontally(motionScheme.defaultSpatialSpec()) { -(it / 2) * sign } +
                                fadeOut(motionScheme.fastEffectsSpec()),
                        )
                } else {
                    fadeIn(motionScheme.fastEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec())
                }
                contentTransition.using(
                    SizeTransform(clip = true) { _, _ ->
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = TimelineSpatialStiffness,
                            visibilityThreshold = IntSize.VisibilityThreshold,
                        )
                    },
                )
            }
        },
        label = "tlSelectedDayPanel",
    ) { state ->
        Column(modifier = Modifier.fillMaxWidth()) {
            DayGroupHeader(
                day = state.day,
                today = today,
                count = state.events.size,
                locale = locale,
                largeText = largeText,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            if (state.events.isEmpty()) {
                TimelineEmptyCard(
                    title = stringResource(R.string.tl_ui_empty_day_title),
                    body = stringResource(
                        if (filtersActive || hasRange) {
                            R.string.tl_ui_empty_filtered_body
                        } else {
                            R.string.tl_ui_empty_day_body
                        },
                    ),
                    icon = Icons.Rounded.EventBusy,
                    hasRange = hasRange,
                    filtersActive = filtersActive,
                    showViewAll = !filtersActive && !hasRange && hasAnyEvents,
                    onClearDate = onClearDate,
                    onFilters = onFilters,
                    onViewAll = onViewAll,
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    state.events.forEachIndexed { index, event ->
                        TimelineEventCard(
                            event = event,
                            index = index,
                            count = state.events.size,
                            largeText = largeText,
                            onClick = { onEvent(event) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayGroupHeader(
    day: LocalDate,
    today: LocalDate,
    count: Int,
    locale: Locale,
    largeText: Boolean,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val todayText = stringResource(R.string.tl_ui_today)
    val yesterdayText = stringResource(R.string.tl_ui_yesterday)
    val title = remember(day, today, locale, todayText, yesterdayText) {
        formatDayHeading(day, today, locale, todayText, yesterdayText)
    }
    val isToday = day == today
    val countText = pluralStringResource(R.plurals.tl_ui_event_count, count, count)

    if (largeText) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .semantics { heading() },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isToday) cs.primary else cs.onSurface,
            )
            Text(
                text = countText,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .semantics { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isToday) cs.primary else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = CircleShape,
                color = if (count > 0) cs.surfaceContainerHigh else cs.surfaceContainer,
                contentColor = cs.onSurfaceVariant,
            ) {
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TimelineEventCard(
    event: TimelineEvent,
    index: Int,
    count: Int,
    largeText: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberExpressiveGroupedShape(
        index = index,
        count = count,
        pressed = pressed,
        outer = 22.dp,
        inner = 6.dp,
        pressedRadius = 14.dp,
    )
    val visual = eventKindVisual(event.kind)
    val kindLabel = stringResource(visual.labelRes)
    val isolatedTime = "\u2066${event.time}\u2069"

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("tl_event_${event.id}"),
        shape = shape,
        color = approvalRaisedCardColor(),
        contentColor = cs.onSurface,
        interactionSource = interactionSource,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ApprovalShapedBadge(
                icon = visual.icon,
                polygon = visual.polygon,
                containerColor = visual.container,
                contentColor = visual.content,
                size = 40.dp,
                iconSize = 20.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (largeText) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (event.time.isNotBlank()) {
                            Text(
                                text = isolatedTime,
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (event.summary.isNotBlank()) {
                    Text(
                        text = event.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        maxLines = if (largeText) 4 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FlowRow(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MetadataChip(
                        text = kindLabel,
                        containerColor = visual.container.copy(alpha = 0.65f),
                        contentColor = visual.content,
                    )
                    if (event.source.isNotBlank()) {
                        MetadataChip(
                            text = event.source,
                            containerColor = cs.surfaceContainerHigh,
                            contentColor = cs.onSurfaceVariant,
                        )
                    }
                    if (largeText && event.time.isNotBlank()) {
                        MetadataChip(
                            text = isolatedTime,
                            containerColor = cs.surfaceContainerHigh,
                            contentColor = cs.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!largeText) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun MetadataChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun TimelineEmptyCard(
    title: String,
    body: String,
    icon: ImageVector,
    hasRange: Boolean,
    filtersActive: Boolean,
    showViewAll: Boolean,
    onClearDate: () -> Unit,
    onFilters: () -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = cs.surfaceContainerLow,
        contentColor = cs.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ApprovalShapedBadge(
                icon = icon,
                polygon = MaterialShapes.Cookie9Sided,
                containerColor = cs.secondaryContainer,
                contentColor = cs.onSecondaryContainer,
                size = 56.dp,
                iconSize = 26.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (hasRange || filtersActive || showViewAll) {
                FlowRow(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (hasRange) {
                        FilledTonalButton(onClick = onClearDate) {
                            Text(stringResource(R.string.tl_ui_clear_date_action))
                        }
                    }
                    if (filtersActive) {
                        FilledTonalButton(onClick = onFilters) {
                            Text(stringResource(R.string.tl_ui_adjust_filters))
                        }
                    }
                    if (showViewAll) {
                        FilledTonalButton(onClick = onViewAll) {
                            Text(stringResource(R.string.tl_ui_view_all))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Single critically-damped spatial height reveal so expanding/collapsing banners and the calendar
 * displace following content smoothly in exact pixel lockstep and reverse cleanly mid-flight.
 */
@Composable
private fun TimelineHeightReveal(
    visible: Boolean,
    motion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val visibility = remember(motion) { MutableTransitionState(visible) }
    visibility.targetState = visible
    val transition = rememberTransition(visibility, label = "tlHeightReveal")
    val progress by transition.animateFloat(
        transitionSpec = {
            if (!motion) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = TimelineSpatialStiffness,
                    visibilityThreshold = 0.001f,
                )
            }
        },
        label = "tlHeightProgress",
    ) { shown -> if (shown) 1f else 0f }

    HighRefreshDuringMotion(motion && !visibility.isIdle, enabled = motion)

    val retains = if (motion) {
        visibility.currentState || visibility.targetState || !visibility.isIdle
    } else {
        visible
    }
    if (!retains) return

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        content = { Box(Modifier.fillMaxWidth()) { content() } },
    ) { measurables, constraints ->
        val placeable = measurables.single().measure(
            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
        )
        val p = if (motion) progress.coerceIn(0f, 1f) else if (visible) 1f else 0f
        val height = constraints.constrainHeight((placeable.height * p).roundToInt())
        layout(constraints.constrainWidth(placeable.width), height) {
            placeable.placeRelativeWithLayer(0, (-10.dp.toPx() * (1f - p)).roundToInt()) {
                alpha = p
                val scale = 0.97f + 0.03f * p
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
            }
        }
    }
}

private data class EventKindVisual(
    val icon: ImageVector,
    val polygon: RoundedPolygon,
    val container: Color,
    val content: Color,
    val labelRes: Int,
)

@Composable
private fun eventKindVisual(kind: EventKind): EventKindVisual {
    val cs = MaterialTheme.colorScheme
    return when (kind) {
        EventKind.CREATE -> EventKindVisual(
            icon = Icons.Rounded.Add,
            polygon = MaterialShapes.Clover4Leaf,
            container = cs.primaryContainer,
            content = cs.onPrimaryContainer,
            labelRes = R.string.tl_ui_kind_create,
        )
        EventKind.EDIT -> EventKindVisual(
            icon = Icons.Rounded.Edit,
            polygon = MaterialShapes.Cookie7Sided,
            container = cs.secondaryContainer,
            content = cs.onSecondaryContainer,
            labelRes = R.string.tl_ui_kind_edit,
        )
        EventKind.PASSWORD -> EventKindVisual(
            icon = Icons.Rounded.Key,
            polygon = MaterialShapes.Cookie9Sided,
            container = cs.tertiaryContainer,
            content = cs.onTertiaryContainer,
            labelRes = R.string.tl_ui_kind_password,
        )
        EventKind.DELETE -> EventKindVisual(
            icon = Icons.Rounded.DeleteOutline,
            polygon = MaterialShapes.SoftBurst,
            container = cs.errorContainer,
            content = cs.onErrorContainer,
            labelRes = R.string.tl_ui_kind_delete,
        )
        EventKind.RESTORE -> EventKindVisual(
            icon = Icons.Rounded.Restore,
            polygon = MaterialShapes.Cookie6Sided,
            container = cs.primaryContainer,
            content = cs.onPrimaryContainer,
            labelRes = R.string.tl_ui_kind_restore,
        )
        EventKind.SYNC -> EventKindVisual(
            icon = Icons.Rounded.Sync,
            polygon = MaterialShapes.Sunny,
            container = cs.secondaryContainer,
            content = cs.onSecondaryContainer,
            labelRes = R.string.tl_ui_kind_sync,
        )
    }
}

@Composable
private fun eventDotColor(kind: EventKind): Color {
    val cs = MaterialTheme.colorScheme
    return when (kind) {
        EventKind.CREATE, EventKind.RESTORE -> cs.primary
        EventKind.PASSWORD -> cs.tertiary
        EventKind.DELETE -> cs.error
        EventKind.EDIT, EventKind.SYNC -> cs.secondary
    }
}

private fun safeDateFormatter(
    locale: Locale,
    skeleton: String,
    fallbackPattern: String,
): DateTimeFormatter = runCatching {
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    DateTimeFormatter.ofPattern(pattern, locale)
}.getOrElse {
    runCatching { DateTimeFormatter.ofPattern(fallbackPattern, locale) }
        .getOrElse { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
}

private fun formatDayHeading(
    day: LocalDate,
    today: LocalDate,
    locale: Locale,
    todayLabel: String,
    yesterdayLabel: String,
): String {
    val shortDate = day.format(safeDateFormatter(locale, "MMMd", "MMM d"))
    return when (day) {
        today -> "$todayLabel · $shortDate"
        today.minusDays(1) -> "$yesterdayLabel · $shortDate"
        else -> {
            val formatter = if (day.year == today.year) {
                safeDateFormatter(locale, "EEEMMMd", "EEE, MMM d")
            } else {
                safeDateFormatter(locale, "yEEEMMMd", "EEE, MMM d, yyyy")
            }
            day.format(formatter)
        }
    }
}
