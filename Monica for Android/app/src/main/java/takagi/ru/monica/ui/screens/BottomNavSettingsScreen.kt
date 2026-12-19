package takagi.ru.monica.ui.screens

import takagi.ru.monica.data.DockLayout
import takagi.ru.monica.data.dockLayout
import takagi.ru.monica.ui.dockfab.DockEditor
import takagi.ru.monica.ui.dockfab.icon
import takagi.ru.monica.ui.dockfab.label
import takagi.ru.monica.viewmodel.SettingsViewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.DockEntry as Entry
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import takagi.ru.monica.ui.theme.LocalPureBlackAppearance
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

@Composable
fun BottomNavSettingsScreen(viewModel: SettingsViewModel, onNavigateBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val palette = if (colors.surface.luminance() < 0.5f && !LocalPureBlackAppearance.current) {
        colors.copy(
            background = colors.surfaceContainerLow,
            surface = colors.surfaceContainerLow,
            surfaceContainerLow = colors.surfaceContainer,
            surfaceContainerLowest = colors.surfaceContainerHigh,
        )
    } else colors
    MaterialTheme(colorScheme = palette) {
        BottomNavSettingsContent(viewModel, onNavigateBack)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BottomNavSettingsContent(viewModel: SettingsViewModel, onNavigateBack: () -> Unit) {
    val settings by viewModel.settings.collectAsState()
    val loaded by viewModel.settingsLoaded.collectAsState()
    if (!loaded) return

    // Reorderable needs the new order synchronously, before DataStore emits the change.
    var layout by remember(viewModel) { mutableStateOf(settings.dockLayout()) }
    fun save(next: DockLayout) {
        layout = next
        viewModel.updateDockLayout(next)
    }
    var selection by rememberSaveable { mutableStateOf(layout.dock.first()) }
    val selected = selection.takeIf { it in layout.dock } ?: layout.dock.first()
    val actionSlots = Entry.actions.filter {
        selected.acceptsAction(it) && (it != Entry.RECENT || settings.passwordListQuickAccessEnabled)
    }
    val slots = layout.slots(selected).map { it?.takeIf { item -> !item.action || item in actionSlots } }
    var editing by remember { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf<Entry?>(null) }
    var reset by remember { mutableStateOf(false) }
    DockEditor(layout.dock, selected, slots, layout.unused, layout.autoHide,
        onSelect = { selection = it }, onSlot = { editing = it },
        onSwap = { save(layout.copy(saved = layout.saved + (selected to layout.slots(selected).reversed()))) },
        onReorder = { from, to ->
            save(layout.copy(dock = layout.dock.toMutableList().apply { add(to, removeAt(from)) }))
        },
        onAdd = { page ->
            save(layout.add(page))
            selection = page
        },
        onHide = { page ->
            save(layout.hide(page))
            if (selected == page) selection = layout.dock.first()
        },
        onAutoHide = { save(layout.copy(autoHide = it)) }, onReset = { reset = true }, onBack = onNavigateBack,
    )
    val target = pending
    if (reset || target != null) {
        val source = target?.let { layout.owner(it) }
        fun cancel() { pending = null; reset = false }
        AlertDialog(onDismissRequest = ::cancel, title = {
            Text(if (target == null) stringResource(R.string.dock_reset_question) else
                stringResource(R.string.dock_move, stringResource(target.label), stringResource(source?.label ?: R.string.dock_title)))
        }, text = if (target != null && target in layout.dock && layout.slots(target).any { it != null }) {
            { Text(stringResource(R.string.dock_pause)) }
        } else null, confirmButton = {
            Button(modifier = Modifier.semantics { testTagsAsResourceId = true }.testTag("confirm"), onClick = {
                if (target == null) { save(DockLayout()); selection = Entry.PASSWORDS }
                else save(layout.assign(selected, checkNotNull(editing), target))
                editing = null; cancel()
            }) { Text(stringResource(if (reset) R.string.interface_scale_reset else R.string.move)) }
        }, dismissButton = { TextButton(onClick = ::cancel) { Text(stringResource(R.string.cancel)) } })
    } else editing?.let { index ->
        val options = actionSlots +
            (layout.unused + layout.dock + Entry.pages).distinct().filter { it != Entry.VAULT_V2 && it != selected }
        ModalBottomSheet(onDismissRequest = { editing = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.semantics { testTagsAsResourceId = true }.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.dock_choose), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (slots[index] != null) TextButton(modifier = Modifier.testTag("clear"), onClick = {
                        save(layout.assign(selected, index, null)); editing = null
                    }) { Text(stringResource(R.string.remove)) }
                }
                options.forEachIndexed { i, item ->
                    val owner = if (item.action) null else layout.owner(item)
                    val current = item == slots[index]
                    val colors = MaterialTheme.colorScheme
                    val top = if (i == 0) 22.dp else 5.dp
                    val bottom = if (i == options.lastIndex) 22.dp else 5.dp
                    Surface(shape = RoundedCornerShape(top, top, bottom, bottom),
                        color = if (current) colors.primaryContainer else colors.surfaceContainerHighest,
                        onClick = {
                            if (item in layout.dock || (owner != null && owner != selected)) pending = item
                            else { save(layout.assign(selected, index, item)); editing = null }
                        }, modifier = Modifier.testTag("choice_${item.name}")) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(item.icon, null, tint = colors.primary)
                            Text(stringResource(item.label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            when {
                                current -> Icon(Icons.Default.Check, null)
                                item == slots[1-index] -> Icon(Icons.Default.SwapHoriz, stringResource(R.string.dock_swap))
                                owner != null || item in layout.dock -> Text(stringResource(owner?.label ?: R.string.dock_title),
                                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
