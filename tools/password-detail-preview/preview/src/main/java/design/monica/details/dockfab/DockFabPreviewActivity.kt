package design.monica.details.dockfab

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import takagi.ru.monica.ui.main.navigation.SteamDockIcon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.shape.RoundedCornerShape
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import design.monica.details.R
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import design.monica.details.approvaldesign.ApprovalDesignTheme
import java.util.Locale

class DockFabPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val configuration = Configuration(resources.configuration).apply {
            intent.getStringExtra("lang")?.let { setLocale(Locale.forLanguageTag(it)) }
        }
        val localized = createConfigurationContext(configuration).resources
        val dark = intent.getBooleanExtra(
            "dark",
            configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
        )
        val reduced = intent.getBooleanExtra("reduceMotion", false)
        val motion = !reduced && Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
        val fontScale = intent.getFloatExtra("fontScale", configuration.fontScale)
            .takeIf { it.isFinite() }?.coerceIn(0.8f, 2.2f) ?: configuration.fontScale
        val rtl = configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.auto(0, 0) { dark })
        window.decorView.layoutDirection = configuration.layoutDirection
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalResources provides localized,
                LocalConfiguration provides configuration,
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                ApprovalDesignTheme(darkTheme = dark, motionEnabled = motion) {
                    val original = MaterialTheme.colorScheme
                    val palette = if (dark) original.copy(
                        background = original.surfaceContainerLow,
                        surface = original.surfaceContainerLow,
                        surfaceContainerLow = original.surfaceContainer,
                        surfaceContainerLowest = original.surfaceContainerHigh,
                    ) else original
                    MaterialTheme(colorScheme = palette) {
                    CompositionLocalProvider(LocalExpansionAnimationsEnabled provides motion) {
                        var searchPreview by remember { mutableStateOf(intent.getStringExtra("view") == "search") }
                        Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                            if (searchPreview) SearchFabPreview { searchPreview = false }
                            else DockFabDesign(onPreviewSearch = { searchPreview = true }, onBack = { finish() })
                        }
                    }
                    }
                }
            }
        }
    }
}

internal enum class Entry(val icon: ImageVector, @androidx.annotation.StringRes val label: Int) {
    VAULT(Icons.Default.Home, R.string.qs_tab_vault),
    PASSWORDS(Icons.Default.Lock, R.string.qs_tab_passwords),
    AUTHENTICATOR(Icons.Default.Security, R.string.qs_tab_authenticator),
    CARD_WALLET(Icons.Default.Wallet, R.string.qs_tab_card_wallet),
    GENERATOR(Icons.Default.AutoAwesome, R.string.qs_tab_generator),
    NOTES(Icons.Default.Note, R.string.qs_tab_notes),
    SEND(Icons.Default.Send, R.string.qs_tab_send),
    PASSKEY(Icons.Default.Key, R.string.df_passkey),
    STEAM(SteamDockIcon, R.string.qs_tab_steam),
    SEARCH(Icons.Default.Search, R.string.df_search),
    TOP(Icons.Default.KeyboardArrowUp, R.string.df_top),
    RECENT(Icons.Default.History, R.string.df_recent);

    val action get() = this == TOP || this == RECENT || this == SEARCH
    val supportsActions get() = this == PASSWORDS || this == VAULT
}

private val defaults = listOf(Entry.PASSWORDS, Entry.AUTHENTICATOR, Entry.CARD_WALLET, Entry.NOTES)
private val pages = Entry.entries.filterNot { it.action }
private val actionSlots = listOf(Entry.TOP, Entry.RECENT)

// Only Dock pages own active shortcuts. Dormant layouts never reserve a destination.
private data class Layout(
    val dock: List<Entry> = defaults,
    val saved: Map<Entry, List<Entry?>> = mapOf(Entry.PASSWORDS to actionSlots, Entry.VAULT to actionSlots),
) {
    fun slots(page: Entry) = saved[page] ?: listOf(null, null)
    fun owner(item: Entry) = dock.firstOrNull { item in slots(it) }
    val unused get() = pages.filter { it !in dock && owner(it) == null }

    fun add(page: Entry): Layout {
        if (page !in unused) return this
        val restored = slots(page).map { it?.takeIf { child -> child.action || child in unused } }
        return copy(dock = dock + page, saved = saved + (page to restored))
    }

    fun assign(page: Entry, index: Int, item: Entry?): Layout {
        require(page in dock && page != item && item != Entry.VAULT)
        require(item?.action != true || item == Entry.SEARCH || page.supportsActions)
        val next = slots(page).toMutableList()
        if (item != null && next[1-index] == item) next.reverse() else next[index] = item
        val updated = if (item == null || item.action) saved else saved.mapValues { (_, pair) ->
            pair.map { it.takeUnless { target -> target == item } }
        }
        return copy(dock = dock.filterNot { it == item }, saved = updated + (page to next))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DockFabDesign(onPreviewSearch: () -> Unit, onBack: () -> Unit) {
    var layout by remember { mutableStateOf(Layout()) }
    var selected by remember { mutableStateOf(Entry.PASSWORDS) }
    var autoHide by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf<Entry?>(null) }
    var reset by remember { mutableStateOf(false) }
    val slots = layout.slots(selected)
    DockEditor(layout.dock, selected, slots, layout.unused, autoHide,
        onSelect = { selected = it }, onSlot = { editing = it },
        onSwap = { layout = layout.copy(saved = layout.saved + (selected to slots.reversed())) },
        onReorder = { from, to -> layout = layout.copy(dock = layout.dock.toMutableList().apply { add(to, removeAt(from)) }) },
        onAdd = { layout = layout.add(it); selected = it },
        onHide = { page ->
            if (layout.dock.size > 1) {
                layout = layout.copy(dock = layout.dock - page)
                if (selected == page) selected = layout.dock.first()
            }
        },
        onAutoHide = { autoHide = it }, onReset = { reset = true }, onBack = onBack,
        onPreviewSearch = onPreviewSearch,
    )
    val target = pending
    if (reset || target != null) {
        val source = target?.let { layout.owner(it) }
        fun cancel() { pending = null; reset = false }
        AlertDialog(onDismissRequest = ::cancel, title = {
            Text(if (target == null) stringResource(R.string.df_reset_question) else
                stringResource(R.string.df_move, stringResource(target.label), stringResource(source?.label ?: R.string.df_dock)))
        }, text = if (target != null && target in layout.dock && layout.slots(target).any { it != null }) {
            { Text(stringResource(R.string.df_pause)) }
        } else null, confirmButton = {
            Button(modifier = Modifier.semantics { testTagsAsResourceId = true }.testTag("confirm"), onClick = {
                if (target == null) { layout = Layout(); selected = Entry.PASSWORDS; autoHide = false }
                else layout = layout.assign(selected, checkNotNull(editing), target)
                editing = null; cancel()
            }) { Text(stringResource(if (reset) R.string.df_reset else R.string.df_confirm)) }
        }, dismissButton = { TextButton(onClick = ::cancel) { Text(stringResource(R.string.df_cancel)) } })
    } else editing?.let { index ->
        val options = listOf(Entry.SEARCH) + (if (selected.supportsActions) actionSlots else emptyList()) +
            (layout.unused + layout.dock + pages).distinct().filter { it != Entry.VAULT && it != selected }
        ModalBottomSheet(onDismissRequest = { editing = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.semantics { testTagsAsResourceId = true }.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.df_choose), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (slots[index] != null) TextButton(modifier = Modifier.testTag("clear"), onClick = {
                        layout = layout.assign(selected, index, null); editing = null
                    }) { Text(stringResource(R.string.df_remove)) }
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
                            else { layout = layout.assign(selected, index, item); editing = null }
                        }, modifier = Modifier.testTag("choice_${item.name}")) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(item.icon, null, tint = colors.primary)
                            Text(stringResource(item.label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            when {
                                current -> Icon(Icons.Default.Check, null)
                                item == slots[1-index] -> Icon(Icons.Default.SwapHoriz, stringResource(R.string.df_swap))
                                owner != null || item in layout.dock -> Text(stringResource(owner?.label ?: R.string.df_dock),
                                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
