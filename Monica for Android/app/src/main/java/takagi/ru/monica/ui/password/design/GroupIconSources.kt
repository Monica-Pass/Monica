@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.password.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.ui.icons.*
import takagi.ru.monica.ui.images.ImageSubscription
import takagi.ru.monica.ui.images.ImageSubscriptionStore
import takagi.ru.monica.ui.images.ImageSourceKind

internal enum class GroupIconPage(val title: Int, val icon: ImageVector) {
    Library(R.string.kp_folder_library, Icons.Rounded.Widgets),
    Subscriptions(R.string.image_sources_title, Icons.Rounded.Subscriptions),
    Installed(R.string.custom_icon_pick_installed, Icons.Rounded.Apps),
    Emoji(R.string.kp_folder_emoji, Icons.Rounded.EmojiEmotions),
}

@Composable
internal fun GroupSourceTiles(enabled: Boolean, onPage: (GroupIconPage) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fills = listOf(colors.primaryContainer, colors.tertiaryContainer, colors.secondaryContainer, colors.surfaceContainerHighest)
    val shapes = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, MaterialShapes.Square, MaterialShapes.Pill)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in GroupIconPage.entries.chunked(2)) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (page in row) {
                    val i = page.ordinal
                    val outer = 26.dp
                    val inner = 9.dp
                    Surface(onClick = hapticClick { onPage(page) }, enabled = enabled, color = fills[i],
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("group_source_${page.name}"),
                        shape = RoundedCornerShape(if (i == 0) outer else inner, if (i == 1) outer else inner,
                            if (i == 3) outer else inner, if (i == 2) outer else inner)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(shape = shapes[i].toShape(), color = LocalContentColor.current.copy(alpha = .12f),
                                contentColor = LocalContentColor.current) {
                                Icon(page.icon, null, Modifier.size(40.dp).padding(9.dp))
                            }
                            Text(stringResource(page.title), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GroupIconBrowser(page: GroupIconPage, art: GroupArt, onSelect: (GroupArt) -> Unit) {
    val current = art.source.takeIf { art.icon == GroupIcon.Imported }
    when (page) {
        GroupIconPage.Emoji -> EmojiGrid(current, onSelect)
        GroupIconPage.Installed -> InstalledGrid(current, onSelect)
        GroupIconPage.Library, GroupIconPage.Subscriptions -> LibraryGrid(page, current, onSelect)
    }
}

@Composable
private fun LibraryGrid(page: GroupIconPage, current: GroupArtwork?, onSelect: (GroupArt) -> Unit) {
    val context = LocalContext.current
    if (page == GroupIconPage.Library) {
        val catalog by produceState<List<GroupArtwork.Library>?>(null, context) {
            value = withContext(Dispatchers.Default) {
                SimpleIconCatalog.search(context, "").map { GroupArtwork.Library(it.slug, it.label) }
            }
        }
        if (catalog == null) LoadingIcons() else SearchGrid(catalog.orEmpty(), current, onSelect)
        return
    }
    var sources by remember { mutableStateOf<List<ImageSubscription>?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(context) {
        try {
            sources = ImageSubscriptionStore(context).read().filter { it.kind == ImageSourceKind.ICON }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val active = sources?.firstOrNull { it.id == selected } ?: sources?.firstOrNull()
    when {
        failed -> IconNotice(R.string.custom_icon_installed_load_failed)
        sources == null -> LoadingIcons()
        active == null -> IconNotice(R.string.custom_icon_search_empty)
        else -> {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(sources.orEmpty(), key = { it.id }) { source ->
                    FilterChip(selected = source == active, onClick = hapticClick { selected = source.id },
                        label = { Text(source.name, maxLines = 1) }, border = null)
                }
            }
            key(active.id) {
                val options = remember(active) {
                    active.images.distinctBy { it.url }.map { GroupArtwork.Subscription(it.url, it.name) }
                }
                SearchGrid(options, current, onSelect)
            }
        }
    }
}

@Composable
private fun SourceSwitch(second: Boolean, firstTitle: Int, secondTitle: Int, onChange: (Boolean) -> Unit) {
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (right in listOf(false, true)) {
            val active = right == second
            Surface(onClick = hapticClick { onChange(right) }, shape = if (active) CircleShape else RoundedCornerShape(14.dp),
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { selected = active; role = Role.Tab }) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    if (active) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                    Text(stringResource(if (right) secondTitle else firstTitle), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun InstalledGrid(current: GroupArtwork?, onSelect: (GroupArt) -> Unit) {
    val context = LocalContext.current
    var packs by remember { mutableStateOf(false) }
    var selectedPackage by remember { mutableStateOf<String?>(null) }
    SourceSwitch(packs, R.string.exchange_apps, R.string.custom_icon_installed_packs) { packs = it }
    var packList by remember { mutableStateOf<List<InstalledIconPack>?>(null) }
    val active = packList?.firstOrNull { it.packageName == selectedPackage } ?: packList?.firstOrNull()
    var failed by remember(packs, active) { mutableStateOf(false) }
    var entries by remember(packs, active) { mutableStateOf<List<GroupArtwork.Installed>?>(null) }
    LaunchedEffect(packs, active) {
        try {
            val icons = when {
                !packs -> InstalledIconCatalog.applications(context)
                packList == null -> {
                    packList = InstalledIconCatalog.packs(context)
                    return@LaunchedEffect
                }
                active == null -> emptyList()
                else -> InstalledIconCatalog.icons(context, active)
            }
            entries = icons.map { GroupArtwork.Installed(it.packageName, it.label, it.drawableName) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    if (packs && active != null) {
        val labelCounts = remember(packList) { packList.orEmpty().groupingBy { it.label }.eachCount() }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(packList.orEmpty(), key = { it.packageName }) { pack ->
                FilterChip(selected = active == pack, onClick = hapticClick { selectedPackage = pack.packageName },
                    label = {
                        Column(Modifier.widthIn(max = 188.dp).padding(vertical = 6.dp)) {
                            Text(pack.label)
                            if (labelCounts.getValue(pack.label) > 1) {
                                Text(pack.packageName, style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1, overflow = TextOverflow.StartEllipsis)
                            }
                        }
                    }, border = null)
            }
        }
    }
    when {
        failed -> IconNotice(R.string.custom_icon_installed_load_failed)
        packs && packList?.isEmpty() == true -> IconNotice(R.string.custom_icon_installed_empty_packs)
        entries == null -> LoadingIcons()
        else -> key(packs, active) { SearchGrid(entries.orEmpty(), current, onSelect) }
    }
}

@Composable
private fun LoadingIcons() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun IconNotice(text: Int) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SearchGrid(options: List<GroupArtwork.Option>, current: GroupArtwork?, onSelect: (GroupArt) -> Unit) {
    var query by remember { mutableStateOf("") }
    val results = remember(options, query) {
        val term = query.trim()
        if (term.isEmpty()) options else options.filter { it.label.contains(term, true) || (it !is GroupArtwork.Subscription && it.id.contains(term, true)) }
    }
    TextField(query, { query = it }, singleLine = true, shape = CircleShape,
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).testTag("group_icon_search"),
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        placeholder = { Text(stringResource(R.string.custom_icon_search_hint)) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(hapticClick { query = "" }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.clear_search))
            }
        }, colors = borderlessFieldColors())
    if (results.isEmpty()) {
        IconNotice(R.string.custom_icon_search_empty)
        return
    }
    val state = rememberLazyGridState()
    LaunchedEffect(query) { state.scrollToItem(0) }
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    LazyVerticalGrid(GridCells.Adaptive(74.dp), state = state, contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(results, key = { it.id }) { option ->
            var failed by remember(option, dark) { mutableStateOf(false) }
            val image by produceState<ImageBitmap?>(null, option, dark) {
                value = option.load(context, dark)
                failed = value == null
            }
            IconTile(option == current, image != null, option.label,
                onClick = { onSelect(GroupArt(GroupIcon.Imported, option, image)) }) {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                        val bitmap = image
                        if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize())
                        else if (failed) Icon(Icons.Rounded.BrokenImage, stringResource(R.string.custom_icon_installed_load_failed))
                    }
                    val lines = if (option is GroupArtwork.Installed) 2 else 1
                    Text(option.label, minLines = lines, maxLines = lines, overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun borderlessFieldColors() = TextFieldDefaults.colors(
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    errorIndicatorColor = Color.Transparent,
)

@Composable
private fun IconTile(chosen: Boolean, enabled: Boolean, name: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(hapticClick(onClick), enabled = enabled, shape = RoundedCornerShape(if (chosen) 30.dp else 18.dp),
        color = if (chosen) colors.primaryContainer else colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth().semantics { selected = chosen; contentDescription = name }) {
        Box(contentAlignment = Alignment.Center) {
            content()
            if (chosen) Surface(Modifier.align(Alignment.TopEnd), shape = CircleShape, color = colors.primary) {
                Icon(Icons.Rounded.Check, null, Modifier.size(20.dp).padding(3.dp))
            }
        }
    }
}

@Composable
private fun EmojiGrid(current: GroupArtwork?, onSelect: (GroupArt) -> Unit) {
    var input by remember { mutableStateOf("") }
    val valid = remember(input) { normalizeEmojiIcon(input) }
    val invalid = input.isNotEmpty() && valid == null
    fun choose(value: String) = onSelect(GroupArt(GroupIcon.Imported, GroupArtwork.Emoji(value)))
    LazyVerticalGrid(GridCells.Adaptive(56.dp), contentPadding = PaddingValues(top = 10.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                TextField(input, { input = it }, modifier = Modifier.fillMaxWidth().testTag("group_emoji_input"),
                    shape = RoundedCornerShape(24.dp), singleLine = true, isError = invalid,
                    leadingIcon = { Icon(Icons.Rounded.EmojiEmotions, null) },
                    placeholder = { Text(stringResource(R.string.custom_icon_emoji_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = {
                        IconButton(hapticClick { valid?.let(::choose) }, enabled = valid != null) {
                            Icon(Icons.Rounded.Check, stringResource(R.string.custom_icon_use_emoji))
                        }
                    }, colors = borderlessFieldColors())
                if (invalid) Text(stringResource(R.string.custom_icon_emoji_invalid), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                Text(stringResource(R.string.password_quick_access_frequent), style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 6.dp, top = 20.dp, bottom = 8.dp))
            }
        }
        items(QUICK_PICK_EMOJI_ICONS, key = { it }) { emoji ->
            IconTile((current as? GroupArtwork.Emoji)?.value == emoji, true, emoji, { choose(emoji) }) {
                EmojiIconText(emoji, 30.dp, Modifier.aspectRatio(1f))
            }
        }
    }
}
