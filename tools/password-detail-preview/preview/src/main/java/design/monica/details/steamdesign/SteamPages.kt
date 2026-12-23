@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.steamdesign

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.sheetlab.groupShape
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize

internal val steamPreviewAccounts = listOf("Orbit", "Nova", "Pixel")

@Composable
internal fun SteamConfirmationsScreen(onBack: () -> Unit) = SteamScaffold(R.string.sm_confirm, onBack) { SteamReviewPanel(it) }

@Composable
internal fun SteamInventoryScreen(onBack: () -> Unit) = SteamScaffold(R.string.sm_inventory, onBack) { key(it) { CommunityItems(it, market = false) } }

@Composable
internal fun SteamMarketScreen(onBack: () -> Unit) = SteamScaffold(R.string.sm_market, onBack) { key(it) { CommunityItems(it, market = true) } }

@Composable
private fun SteamScaffold(title: Int, onBack: () -> Unit, content: @Composable (Int) -> Unit) {
    val accounts = steamPreviewAccounts
    var account by rememberSaveable { mutableIntStateOf(0) }
    var picker by remember { mutableStateOf(false) }
    var refreshing by remember(account) { mutableStateOf(false) }
    LaunchedEffect(account, refreshing) {
        if (refreshing) { kotlinx.coroutines.delay(750); refreshing = false }
    }
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.df_back)) }
            Text(str(title), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (title != R.string.sm_confirm && account != 2) {
                IconButton({ refreshing = true },enabled = !refreshing) {
                    if (refreshing && LocalExpansionAnimationsEnabled.current) LoadingIndicator(Modifier.size(28.dp))
                    else Icon(Icons.Rounded.Refresh, str(R.string.sr_action_refresh))
                }
            }
            Box {
                Surface(onClick = { picker = true }, shape = CircleShape, color = cs.surfaceContainerHigh) {
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = cs.primaryContainer) {
                            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Text(accounts[account].take(1), fontWeight = FontWeight.Bold) }
                        }
                        Text(accounts[account], style = MaterialTheme.typography.titleSmall)
                        Icon(Icons.Rounded.ExpandMore, str(R.string.sm_account), Modifier.size(20.dp))
                    }
                }
                DropdownMenu(picker, { picker = false }) {
                    accounts.forEachIndexed { i, name ->
                        DropdownMenuItem(text = { Text(name) }, onClick = { account = i; picker = false },
                            trailingIcon = { if (i == account) Icon(Icons.Rounded.Check, null) })
                    }
                }
            }
        }
        content(account)
    }
}

private data class Collectible(val title: Int, val icon: ImageVector, val game: String, val count: Int, val amount: String, val net: String,
    val tradable: Boolean = true, val wear: String? = null) {
    val marketable get() = amount.isNotEmpty()
}
private val catalog = listOf(
    Collectible(R.string.sm_case, Icons.Rounded.Inventory2, "CS2", 6, "¥ 5.75", "¥ 5.00"),
    Collectible(R.string.sm_sticker, Icons.Rounded.AutoAwesome, "CS2", 2, "¥ 2.30", "¥ 2.00", tradable = false),
    Collectible(R.string.sm_medal, Icons.Rounded.MilitaryTech, "CS2", 1, "", "", tradable = false),
    Collectible(R.string.sm_skin, Icons.Rounded.ColorLens, "CS2", 1, "¥ 147.78", "¥ 128.50", wear = "0.183427"),
    Collectible(R.string.sm_token, Icons.Rounded.Token, "Steam", 1, "", ""),
    Collectible(R.string.sm_pack, Icons.Rounded.Layers, "Steam", 3, "¥ 1.15", "¥ 1.00"),
    Collectible(R.string.sm_chest, Icons.Rounded.Redeem, "Dota 2", 2, "¥ 13.80", "¥ 12.00"),
    Collectible(R.string.sm_shield, Icons.Rounded.Shield, "Dota 2", 1, "¥ 9.20", "¥ 8.00"),
    Collectible(R.string.sm_foil, Icons.Rounded.Style, "Steam", 4, "¥ 3.45", "¥ 3.00"),
    Collectible(R.string.sm_gem, Icons.Rounded.Diamond, "Steam", 8, "¥ 4.60", "¥ 4.00"),
)

@Composable
private fun Artwork(item: Collectible, large: Boolean) {
    val cs = MaterialTheme.colorScheme
    val i = catalog.indexOf(item)
    val shape = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst, MaterialShapes.Clover4Leaf)[i % 3].toShape()
    val color = listOf(cs.tertiaryContainer, cs.primaryContainer, cs.secondaryContainer)[i % 3]
    Surface(shape = shape, color = color) {
        Box(Modifier.size(if (large) 64.dp else 48.dp), contentAlignment = Alignment.Center) {
            Icon(item.icon, null, Modifier.size(if (large) 36.dp else 25.dp))
        }
    }
}

@Composable
private fun CommunityItems(account: Int, market: Boolean) {
    val cs = MaterialTheme.colorScheme
    var tradable by rememberSaveable { mutableStateOf(false) }
    var marketable by rememberSaveable { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    var game by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<Collectible>()) }
    var review by remember { mutableStateOf(emptySet<Collectible>()) }
    val choosing = selected.isNotEmpty()
    fun toggle(item: Collectible) {
        selected = if (item in selected) selected - item else selected + item
    }
    BackHandler(choosing || searching) {
        if (choosing) selected = emptySet() else { searching = false; query = "" }
    }
    if (account == 2) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(str(R.string.sr_unavailable_body)) }
        return
    }
    val all = when {
        market && account == 1 -> emptyList()
        market -> catalog.filter { it.marketable }
        else -> catalog.drop(account * 3)
    }
    val titles = catalog.map { str(it.title) }
    val visible = all.filter {
        (game.isEmpty() || it.game == game) && (!tradable || it.tradable) && (!marketable || it.marketable) &&
            listOf(titles[catalog.indexOf(it)], it.game, it.wear.orEmpty()).any { field -> field.contains(query.trim(), true) }
    }
    LaunchedEffect(tradable, marketable, game, query) { if (!market && visible.isNotEmpty()) grid.scrollToItem(0) }
    val action = str(if (market) R.string.sm_withdraw else R.string.sm_sell)
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().animateMonicaContentSize().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (choosing) {
                IconButton({ selected = emptySet() }) { Icon(Icons.Rounded.Close, str(R.string.sm_clear)) }
                Text(str(R.string.sm_selected, selected.size), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                if (market) TextButton({ selected = visible.toSet() }) { Text(str(R.string.sm_all)) }
                Button({ review = selected }) { Text(action) }
            } else if (searching) {
                TextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(20.dp),
                    placeholder = { Text(str(R.string.sm_search)) }, trailingIcon = {
                        IconButton({ searching = false; query = "" }) { Icon(Icons.Rounded.Close, str(R.string.sm_close)) }
                    })
            } else {
                if (market) {
                    Text(str(R.string.sm_listed) + "  ·  " + visible.size, Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.titleMedium)
                } else {
                    LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(listOf("") + all.map { it.game }.distinct()) { label ->
                            FilterChip(selected = game == label, onClick = { game = label }, border = null,
                                colors = FilterChipDefaults.filterChipColors(containerColor = cs.surfaceContainer),
                                shape = CircleShape, label = { Text(if (label.isEmpty()) str(R.string.sr_filter_all) else label) })
                        }
                    }
                }
                if (!market) SteamFilterControl(tradable, marketable) { trade, sell ->
                    tradable = trade
                    marketable = sell
                }
                IconButton({ searching = true }) { Icon(Icons.Rounded.Search, str(R.string.sm_search)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(str(R.string.sm_none)) }
        } else if (market) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(visible, key = { _, item -> item.title }) { i, item ->
                    Surface(shape = groupShape(i == 0, i == visible.lastIndex), color = if (item in selected) cs.secondaryContainer else cs.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().combinedClickable(onClick = { if (choosing) toggle(item) else review = setOf(item) },
                            onLongClick = { toggle(item) }).padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Artwork(item, false)
                            Column(Modifier.weight(1f)) {
                                Text(str(item.title), style = MaterialTheme.typography.titleSmall)
                                Text(item.game, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            Column(Modifier.widthIn(max = 120.dp), horizontalAlignment = Alignment.End) {
                                Text(item.amount, style = MaterialTheme.typography.titleSmall, color = cs.primary)
                                Text(str(R.string.sm_receive) + " " + item.net, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            if (choosing) Checkbox(item in selected, null, Modifier.size(40.dp))
                            else IconButton({ review = setOf(item) }) { Icon(Icons.Rounded.RemoveCircleOutline, action) }
                        }
                    }
                }
            }
        } else {
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            val statusLines = if (rtl) 2 else 1
            LazyVerticalGrid(GridCells.Adaptive((if (rtl) 166.dp else 154.dp) * scale), state = grid, horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(visible, key = { it.title }) { item ->
                    Surface(modifier = if (LocalExpansionAnimationsEnabled.current) Modifier.animateItem() else Modifier, shape = RoundedCornerShape(18.dp), color = if (item in selected) cs.secondaryContainer else cs.surfaceContainer) {
                        Column(Modifier.combinedClickable(enabled = item.amount.isNotEmpty(),
                            onClick = { if (choosing) toggle(item) else review = setOf(item) }, onLongClick = { toggle(item) }).padding(12.dp)) {
                            Box(Modifier.fillMaxWidth().height(76.dp)) {
                                Box(Modifier.align(Alignment.Center)) { Artwork(item, true) }
                                if (item in selected) Icon(Icons.Rounded.CheckCircle, null, Modifier.align(Alignment.TopEnd), tint = cs.primary)
                                else if (item.count > 1) Text("×" + item.count, Modifier.align(Alignment.TopEnd), style = MaterialTheme.typography.labelMedium)
                            }
                            Text(str(item.title), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(item.game, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                item.wear?.let { Text(str(R.string.sm_wear, it), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            }
                            val trade = str(if (item.tradable) R.string.sm_tradable else R.string.sm_locked)
                            val listing = str(if (item.marketable) R.string.sm_marketable else R.string.sm_unavailable)
                            Text(androidx.compose.ui.text.buildAnnotatedString {
                                append(trade + " · ")
                                pushStyle(androidx.compose.ui.text.SpanStyle(color = if (item.marketable) cs.primary else cs.onSurfaceVariant))
                                append(listing)
                                pop()
                            }, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                                minLines = statusLines, maxLines = statusLines, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    if (review.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { review = emptySet() }) {
            Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(action + " · " + review.size, style = MaterialTheme.typography.headlineSmall)
                review.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Artwork(item, false)
                        Text(str(item.title), Modifier.weight(1f))
                        if (market) Column(horizontalAlignment = Alignment.End) {
                            Text(str(R.string.sm_buyer) + "  " + item.amount, style = MaterialTheme.typography.labelLarge)
                            Text(str(R.string.sm_receive) + "  " + item.net, style = MaterialTheme.typography.labelMedium, color = cs.primary)
                        } else Text("×" + item.count)
                    }
                }
                Text(str(R.string.sm_preview), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Button({ review = emptySet() }, Modifier.fillMaxWidth().padding(bottom = 12.dp)) { Text(str(R.string.sm_close)) }
            }
        }
    }
}
