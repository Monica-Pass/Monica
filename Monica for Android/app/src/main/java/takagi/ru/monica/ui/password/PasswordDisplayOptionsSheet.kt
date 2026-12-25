package takagi.ru.monica.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordCardDisplayMode
import takagi.ru.monica.ui.components.GroupedItemDefaults
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.MonicaExpansionChevron
import takagi.ru.monica.ui.password.StackCardMode

private data class Choice<T>(val value: T, @StringRes val title: Int, @StringRes val description: Int, val icon: ImageVector)
private val displayChoices = listOf(
    Choice(StackCardMode.AUTO, R.string.stack_mode_auto, R.string.stack_mode_auto_desc, Icons.Default.AutoAwesome),
    Choice(StackCardMode.ALWAYS_EXPANDED, R.string.stack_mode_expand, R.string.stack_mode_expand_desc, Icons.Default.UnfoldMore),
)
private val groupingChoices = listOf(
    Choice("smart", R.string.group_mode_smart, R.string.group_mode_smart_desc, Icons.Default.DashboardCustomize),
    Choice("note", R.string.group_mode_note, R.string.group_mode_note_desc, Icons.Default.Description),
    Choice("website", R.string.group_mode_website, R.string.group_mode_website_desc, Icons.Default.Language),
    Choice("account", R.string.group_mode_account, R.string.group_mode_account_desc, Icons.Default.AccountCircle),
    Choice("app", R.string.group_mode_app, R.string.group_mode_app_desc, Icons.Default.Apps),
    Choice("title", R.string.group_mode_title, R.string.group_mode_title_desc, Icons.Default.Title),
    Choice("folder", R.string.group_mode_folder, R.string.group_mode_folder_desc, Icons.Default.Folder),
)
private val contentChoices = listOf(
    Choice(PasswordCardDisplayMode.SHOW_ALL, R.string.display_mode_all, R.string.display_mode_all_desc, Icons.Default.Visibility),
    Choice(PasswordCardDisplayMode.TITLE_USERNAME, R.string.display_mode_title_username, R.string.display_mode_title_username_desc, Icons.Default.Person),
    Choice(PasswordCardDisplayMode.TITLE_ONLY, R.string.display_mode_title_only, R.string.display_mode_title_only_desc, Icons.Default.Title),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PasswordDisplayOptionsSheet(
    stackCardMode: StackCardMode,
    groupMode: String,
    passwordCardDisplayMode: PasswordCardDisplayMode,
    onDismiss: () -> Unit,
    onStackCardModeSelected: (StackCardMode) -> Unit,
    onGroupModeSelected: (String) -> Unit,
    onPasswordCardDisplayModeSelected: (PasswordCardDisplayMode) -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var expanded by rememberSaveable { mutableStateOf<Int?>(null) }
    var closing by remember { mutableStateOf(false) }
    fun finish(action: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            if (sheet.isVisible) sheet.hide()
            onDismiss()
            action()
        }
    }
    fun toggle(id: Int) { expanded = if (expanded == id) null else id }

    ModalBottomSheet(onDismissRequest = { finish() }, sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.display_options_menu_title), Modifier.padding(start = 4.dp, bottom = 8.dp)
                .semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            ChoiceSection(R.string.stack_mode_menu_title, Icons.Default.Layers, displayChoices, stackCardMode,
                expanded == 0, { toggle(0) }) { finish { onStackCardModeSelected(it) } }
            ChoiceSection(R.string.group_mode_menu_title, Icons.Default.DashboardCustomize, groupingChoices, groupMode,
                expanded == 1, { toggle(1) }) { finish { onGroupModeSelected(it) } }
            ChoiceSection(R.string.password_card_display_mode_title, Icons.Default.Visibility, contentChoices, passwordCardDisplayMode,
                expanded == 2, { toggle(2) }) { finish { onPasswordCardDisplayModeSelected(it) } }
        }
    }
}

@Composable
private fun <T> ChoiceSection(
    @StringRes title: Int, icon: ImageVector, choices: List<Choice<T>>, selected: T,
    expanded: Boolean, onToggle: () -> Unit, onSelect: (T) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column {
        Surface(onClick = onToggle,
            modifier = Modifier.semantics {
                if (expanded) collapse { onToggle(); true } else expand { onToggle(); true }
            },
            shape = GroupedItemDefaults.shape(0, if (expanded) choices.size + 1 else 1),
            color = colors.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, null, tint = colors.primary)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                    choices.firstOrNull { it.value == selected }?.let {
                        Text(stringResource(it.title), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                MonicaExpansionChevron(expanded, contentDescription = null)
            }
        }
        MonicaExpandableContent(expanded) {
            Column(Modifier.selectableGroup().padding(top = GroupedItemDefaults.Spacing),
                verticalArrangement = Arrangement.spacedBy(GroupedItemDefaults.Spacing)) {
                choices.forEachIndexed { index, choice ->
                    StackChoiceRow(stringResource(choice.title), stringResource(choice.description),
                        selected == choice.value, index + 1, choices.size + 1, { onSelect(choice.value) }, choice.icon)
                }
            }
        }
    }
}
