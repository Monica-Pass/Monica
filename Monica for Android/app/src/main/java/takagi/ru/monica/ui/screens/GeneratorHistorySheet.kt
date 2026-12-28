package takagi.ru.monica.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.GeneratorHistoryRecords
import takagi.ru.monica.data.HistoryFilterSettings
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordGenerationHistory
import takagi.ru.monica.data.PasswordHistoryManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.GroupedItemDefaults
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.utils.ClipboardUtils
import takagi.ru.monica.viewmodel.PasswordViewModel
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GeneratorHistorySheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    historyList: List<PasswordGenerationHistory>,
    filterSettings: HistoryFilterSettings,
    onFilterChange: (HistoryFilterSettings) -> Unit,
    historyManager: PasswordHistoryManager,
    scope: CoroutineScope,
    context: Context,
    passwordViewModel: PasswordViewModel
) {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    // Remove sheet, menus, dialogs, and outgoing animation layers immediately when the vault locks.
    if (!visible || !unlocked) return

    val animate = !LocalReduceAnimations.current && LocalExpansionAnimationsEnabled.current
    val filterState = remember(animate) { MutableTransitionState(filterSettings) }
    filterState.targetState = filterSettings
    val transition = rememberTransition(filterState, label = "historyFilter")
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val movement = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()

    val records = remember(historyList) { buildKeyedHistoryRecords(historyList) }
    val currentFilteredCount = remember(historyList, filterSettings) {
        historyList.count { filterSettings.shouldShow(it) }
    }
    val hasActiveFilter = !filterSettings.isAll || filterSettings.usage != "ALL"

    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var headerMenuOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var activeMenuKey by remember { mutableStateOf<String?>(null) }
    var viewingRecord by remember { mutableStateOf<PasswordGenerationHistory?>(null) }
    var copiedTokens by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var savedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var savingKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    val localeTag = context.resources.configuration.locales.toLanguageTags()
    val dateFormat = remember(localeTag) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    }
    val numberFormat = remember(localeTag) {
        NumberFormat.getIntegerInstance()
    }

    LaunchedEffect(filterSettings) {
        activeMenuKey = null
    }
    LaunchedEffect(records, filterSettings) {
        if (historyList.isEmpty()) {
            headerMenuOpen = false
        }
        val openKey = activeMenuKey
        if (openKey != null && records.none { it.first == openKey && filterSettings.shouldShow(it.second) }) {
            activeMenuKey = null
        }
        val currentViewing = viewingRecord
        if (currentViewing != null) {
            val latest = historyList.firstOrNull { GeneratorHistoryRecords.sameRecord(it, currentViewing) }
            viewingRecord = latest
        }
    }

    fun dismiss(after: () -> Unit = {}) {
        activeMenuKey = null
        headerMenuOpen = false
        viewingRecord = null
        scope.launch {
            sheet.hide()
            onDismiss()
            after()
        }
    }

    fun mutate(block: suspend () -> Unit) {
        if (!SessionManager.isUnlocked.value) return
        val expectedGeneration = SessionManager.lockGeneration.value
        scope.launch {
            try {
                if (!SessionManager.isUnlocked.value || SessionManager.lockGeneration.value != expectedGeneration) return@launch
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, R.string.save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun copyRecord(itemKey: String?, record: PasswordGenerationHistory, showToast: Boolean = false) {
        if (!SessionManager.isUnlocked.value) return
        val copiedOk = runCatching {
            ClipboardUtils.copyToClipboard(
                context = context,
                text = record.password,
                label = context.getString(R.string.password),
                sensitive = true,
            )
        }.isSuccess
        if (!copiedOk) {
            Toast.makeText(context, R.string.generator_history_copy_failed, Toast.LENGTH_SHORT).show()
            return
        }
        if (showToast) {
            Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
        }
        if (itemKey != null) {
            val nextToken = (copiedTokens[itemKey] ?: 0) + 1
            copiedTokens = copiedTokens + (itemKey to nextToken)
            scope.launch {
                delay(1800)
                if (copiedTokens[itemKey] == nextToken) {
                    copiedTokens = copiedTokens - itemKey
                }
            }
        }
        mutate { historyManager.markHistoryUsage(record, "COPIED") }
    }

    fun saveRecordToVault(itemKey: String, record: PasswordGenerationHistory, origin: String) {
        if (!SessionManager.isUnlocked.value || itemKey in savedKeys || itemKey in savingKeys) return
        val expectedGeneration = SessionManager.lockGeneration.value
        savingKeys = savingKeys + itemKey
        val fromGenerator = record.packageName == "generator"
        passwordViewModel.addPasswordEntryWithResult(
            PasswordEntry(
                title = origin,
                website = if (fromGenerator) "" else record.domain,
                username = record.username,
                password = record.password,
                appPackageName = if (fromGenerator) "" else record.packageName,
                notes = context.getString(
                    R.string.saved_from_generator_history,
                    dateFormat.format(Date(record.timestamp)),
                ),
                createdAt = Date(),
                updatedAt = Date(),
            )
        ) { id ->
            savingKeys = savingKeys - itemKey
            val savedOk = id != null && id > 0
            if (savedOk) {
                savedKeys = savedKeys + itemKey
                if (SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == expectedGeneration) {
                    mutate { historyManager.markHistoryUsage(record, "USED") }
                }
            }
            Toast.makeText(
                context,
                if (savedOk) R.string.saved_to_vault else R.string.save_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun deleteRecord(itemKey: String, record: PasswordGenerationHistory) {
        if (activeMenuKey == itemKey) activeMenuKey = null
        if (viewingRecord?.let { GeneratorHistoryRecords.sameRecord(it, record) } == true) {
            viewingRecord = null
        }
        mutate { historyManager.deleteHistory(record) }
    }

    ModalBottomSheet(
        onDismissRequest = { dismiss() },
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        HighRefreshDuringMotion(animate && (transition.isRunning || sheet.currentValue != sheet.targetValue))
        // Filters change only this viewport's content, never the sheet's expansion anchor.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .testTag("generator-history-sheet"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(24.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.history),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    val countText = if (hasActiveFilter && historyList.isNotEmpty()) {
                        "${numberFormat.format(currentFilteredCount)} / ${numberFormat.format(historyList.size)}"
                    } else {
                        numberFormat.format(historyList.size)
                    }
                    Text(
                        text = countText,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
                IconButton(
                    onClick = {
                        activeMenuKey = null
                        headerMenuOpen = false
                        showHelp = true
                    },
                ) {
                    Icon(Icons.Rounded.Info, stringResource(R.string.help))
                }
                Box {
                    IconButton(
                        onClick = hapticClick {
                            activeMenuKey = null
                            headerMenuOpen = true
                        },
                        enabled = historyList.isNotEmpty(),
                    ) {
                        Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options))
                    }
                    HistoryHeaderOverflowMenu(
                        expanded = headerMenuOpen,
                        onDismiss = { headerMenuOpen = false },
                        onClearHistory = { confirmClear = true },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            HistoryUsageFilterRow(
                selectedUsage = filterSettings.usage,
                onUsageSelected = { usage ->
                    onFilterChange(filterSettings.copy(usage = usage))
                },
            )

            Spacer(Modifier.height(6.dp))

            HistoryTypeFilterRow(
                filterSettings = filterSettings,
                onFilterChange = onFilterChange,
                animate = animate,
            )

            Spacer(Modifier.height(4.dp))

            transition.AnimatedContent(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
                    .testTag("history-filter-content"),
                transitionSpec = {
                    if (animate) {
                        (fadeIn(effects) + slideInVertically(movement) { it / 30 })
                            .togetherWith(fadeOut(effects))
                            .using(SizeTransform(sizeAnimationSpec = { _, _ -> snap() }))
                    } else {
                        (EnterTransition.None togetherWith ExitTransition.None)
                            .using(SizeTransform(sizeAnimationSpec = { _, _ -> snap() }))
                    }
                },
            ) { activeFilter ->
                val filteredRecords = remember(records, activeFilter) {
                    records.filter { activeFilter.shouldShow(it.second) }
                }
                if (filteredRecords.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 28.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(20.dp)
                                    .size(36.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Text(
                            text = stringResource(
                                if (historyList.isEmpty()) R.string.no_history
                                else R.string.generator_history_no_matches
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        if (historyList.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = { onFilterChange(HistoryFilterSettings()) },
                                modifier = Modifier.testTag("history-reset-filter"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.generator_history_show_all))
                            }
                        }
                        Text(
                            text = stringResource(R.string.generator_history_description),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    val listState = rememberLazyListState()
                    LaunchedEffect(listState.isScrollInProgress) {
                        if (listState.isScrollInProgress && activeMenuKey != null) {
                            activeMenuKey = null
                        }
                    }
                    HighRefreshDuringMotion(animate && listState.isScrollInProgress)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("generator-history-list"),
                        state = listState,
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(GroupedItemDefaults.Spacing),
                    ) {
                        itemsIndexed(filteredRecords, key = { _, pair -> pair.first }) { index, (itemKey, record) ->
                            val origin = historyOriginLabel(record)
                            val formattedTime = remember(record.timestamp, dateFormat) {
                                dateFormat.format(Date(record.timestamp))
                            }
                            val menuExpanded = activeMenuKey == itemKey && activeFilter == filterSettings
                            HistoryRecordCard(
                                record = record,
                                origin = origin,
                                formattedTime = formattedTime,
                                index = index,
                                totalCount = filteredRecords.size,
                                menuExpanded = menuExpanded,
                                recentlyCopied = itemKey in copiedTokens,
                                saved = itemKey in savedKeys,
                                saving = itemKey in savingKeys,
                                animate = animate,
                                onOpenMenu = {
                                    headerMenuOpen = false
                                    activeMenuKey = itemKey
                                },
                                onDismissMenu = {
                                    if (activeMenuKey == itemKey) activeMenuKey = null
                                },
                                onCopy = { copyRecord(itemKey, record) },
                                onViewFull = { viewingRecord = record },
                                onSaveToVault = { saveRecordToVault(itemKey, record, origin) },
                                onDelete = { deleteRecord(itemKey, record) },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = effects.takeIf { animate },
                                    placementSpec = movement.takeIf { animate },
                                    fadeOutSpec = effects.takeIf { animate },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    viewingRecord?.let { record ->
        val origin = historyOriginLabel(record)
        val formattedTime = remember(record.timestamp, dateFormat) {
            dateFormat.format(Date(record.timestamp))
        }
        val itemKey = remember(records, record) {
            records.firstOrNull { GeneratorHistoryRecords.sameRecord(it.second, record) }?.first
        }
        HistoryFullValueDialog(
            record = record,
            origin = origin,
            formattedTime = formattedTime,
            onCopy = { copyRecord(itemKey, record, showToast = true) },
            onDismiss = { viewingRecord = null },
        )
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            shape = RoundedCornerShape(28.dp),
            icon = { Icon(Icons.Rounded.History, null) },
            title = { Text(stringResource(R.string.history)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.generator_history_description))
                    Text(stringResource(R.string.generator_history_vault_hint))
                }
            },
            confirmButton = {
                TextButton(onClick = { showHelp = false }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text(stringResource(R.string.clear_history)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        activeMenuKey = null
                        viewingRecord = null
                        mutate { historyManager.clearHistory() }
                    },
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
