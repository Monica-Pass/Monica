package design.monica.details.sheetlab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import design.monica.details.R
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.QuickStatusBar

private data class Sample(
    val name: String,
    val account: String? = null,
    val labels: List<String> = emptyList(),
    val icon: ImageVector? = null,
    val key: Boolean = false,
    val otp: Boolean = false,
    val isKeePass: Boolean = false,
) {
    val section = name.firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#'
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PasswordCardsDemo(onBack: () -> Unit) {
    val work = stringResource(R.string.pc_work)
    val personal = stringResource(R.string.pc_personal)
    val shared = stringResource(R.string.pc_shared)
    val finance = stringResource(R.string.pc_finance)
    val samples = listOf(
        Sample(stringResource(R.string.pc_internal), labels = listOf("vghb"), isKeePass = true),
        Sample("Google", "lin@example.com", listOf(personal, stringResource(R.string.pc_travel)), key = true),
        Sample("GitHub", "lin-dev", listOf(work, stringResource(R.string.pc_dev), shared,
            stringResource(R.string.pc_long), stringResource(R.string.pc_archive)), Icons.Rounded.Code, key = true, otp = true),
        Sample(stringResource(R.string.pc_router), icon = Icons.Rounded.Wifi, isKeePass = true),
        Sample("Microsoft 365", "studio@example.org", listOf(work, shared), otp = true, isKeePass = true),
        Sample(stringResource(R.string.pc_bank), "•••• 6812", listOf(finance, personal), Icons.Rounded.AccountBalance),
        Sample("Proton Mail", "lin@example.net", icon = Icons.Rounded.Mail, isKeePass = true),
        Sample("GitHub Enterprise Cloud", "long-account-name@example.org", listOf(stringResource(R.string.pc_long), work, shared), Icons.Rounded.Code, otp = true),
        Sample("Adobe", "lin@example.com", listOf(work), key = true),
        Sample("Airbnb", "lin@example.net", listOf(personal)),
        Sample("Apple", "studio@example.org", otp = true),
        Sample("Bitbucket", "lin-dev", listOf(work), Icons.Rounded.Code),
        Sample("Bluesky", "lin.example.org", listOf(personal)),
        Sample("Canva", "studio@example.org", listOf(work, shared)),
        Sample("Cloudflare", "lin@example.net", otp = true),
        Sample("Discord", "lin@example.com", listOf(personal)),
        Sample("Dropbox", "studio@example.org", listOf(work), Icons.Rounded.Cloud),
        Sample("Etsy", "lin@example.net"),
        Sample("Figma", "lin@example.com", listOf(work, shared)),
        Sample("Linear", "studio@example.org", listOf(work)),
        Sample("Notion", "lin@example.com", listOf(personal, shared)),
        Sample("Slack", "lin@example.net", listOf(work)),
        Sample("Zoom", "studio@example.org", listOf(work)),
    )
    val additionalAccounts = listOf(
        Sample("Google", "studio@example.org", listOf(work, shared), otp = true),
        Sample("Google", "family@example.net", listOf(personal), key = true),
    )
    val entries = samples + additionalAccounts
    var stackOpen by rememberSaveable { mutableStateOf(false) }
    var favorites by rememberSaveable { mutableStateOf(listOf(1, 4)) }
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableIntStateOf(-1) }
    var order by rememberSaveable { mutableStateOf(listOf(1, samples.size, samples.size + 1)) }
    var selected by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val choosing = selected.isNotEmpty()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    fun dismissSearch() { searching = false; query = "" }
    BackHandler(searching && !choosing) { dismissSearch() }
    BackHandler(choosing) { selected = emptyList() }
    Scaffold(topBar = {
        TopAppBar(
            title = {
                if (searching && !choosing) {
                    val focus = remember { FocusRequester() }
                    BasicTextField(query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus),
                        singleLine = true, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        decorationBox = { field ->
                            Box {
                                if (query.isEmpty()) Text(stringResource(R.string.df_search), style = MaterialTheme.typography.titleMedium)
                                field()
                            }
                        })
                    LaunchedEffect(focus) { focus.requestFocus() }
                } else Text(if (choosing) stringResource(R.string.pc_selected, selected.size) else stringResource(R.string.pc_title))
            },
            navigationIcon = { IconButton({ if (choosing) selected = emptyList() else if (searching) dismissSearch() else onBack() }) { Icon(if (choosing) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.df_back)) } },
            actions = {
                if (!choosing) IconToggleButton(onlyFavorites, { onlyFavorites = it }, enabled = favorites.isNotEmpty()) {
                    Icon(if (onlyFavorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        stringResource(if (onlyFavorites) R.string.pc_all else R.string.pc_favorites))
                }
            },
        )
    }) { inset ->
        val listState = rememberLazyListState()
        val visible = remember(entries, onlyFavorites, favorites, query) {
            val candidates = when {
                onlyFavorites -> favorites
                query.isBlank() -> samples.indices.toList()
                else -> entries.indices.toList()
            }
            candidates.filter { entries[it].run { (name + " " + account.orEmpty()).contains(query.trim(), ignoreCase = true) } }
                .sortedWith(compareBy({ entries[it].section == '#' }, { entries[it].name }))
        }
        val sections = remember(visible, entries) { visible.map { entries[it].section }.distinct() }
        val section = remember(listState, entries, visible) {
            derivedStateOf {
                val first = visible.getOrNull(listState.firstVisibleItemIndex) ?: visible.firstOrNull()
                first?.let { entries[it].section } ?: '#'
            }
        }
        Column(Modifier.fillMaxSize().padding(inset)) {
            PasswordSectionPath(section, sections)
            ElasticPullList(Modifier.weight(1f), listState, enabled = !choosing && !searching,
                onSearch = { searching = true }) {
                items(visible, key = { it }) { index ->
                    @Composable
                    fun EntryCard(id: Int, inner: Boolean = false, modifier: Modifier = Modifier) {
                        val item = entries[id]
                        val favorite = id in favorites
                        PasswordPreviewCard(item.name, item.account, item.labels, item.icon,
                            isKeePass = item.isKeePass, passkey = item.key, otp = item.otp,
                            favorite = favorite, expanded = open == id,
                            onToggle = {
                                if (choosing) selected = if (id in selected) selected - id else selected + id
                                else if (item.labels.size > 1) open = if (open == id) -1 else id
                            },
                            onFavorite = {
                                favorites = if (favorite) favorites - id else favorites + id
                                if (favorites.isEmpty()) onlyFavorites = false
                            },
                            favoriteLabel = stringResource(if (favorite) R.string.pc_unstar else R.string.pc_star),
                            keyLabel = stringResource(R.string.pc_key), otpLabel = stringResource(R.string.pc_otp),
                            modifier = modifier, selecting = choosing, checked = id in selected,
                            onLongClick = if (choosing) null else ({ selected = listOf(id) }), inGroup = inner)
                    }
                    if (index != 1 || onlyFavorites || query.isNotBlank()) {
                        EntryCard(index)
                    } else {
                        PasswordPreviewStack(order, stackOpen, choosing, { stackOpen = !stackOpen }, { order = it }) { id, handle ->
                            EntryCard(id, true, handle)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordSectionPath(section: State<Char>, sections: List<Char>) {
    val colors = MaterialTheme.colorScheme
    QuickStatusBar(
        itemSpacing = 4.dp,
        indicator = {
            val letter = section.value
            SectionLetterBadge(letter, sections.indexOf(letter).coerceAtLeast(0), LocalExpansionAnimationsEnabled.current)
        },
        breadcrumb = {
            Row(
                Modifier.weight(1f).background(colors.surfaceVariant.copy(alpha = .35f), RoundedCornerShape(14.dp))
                    .heightIn(min = 42.dp).padding(6.dp).horizontalScroll(rememberScrollState(), reverseScrolling = true),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.fm_root),
                    Modifier.background(colors.secondaryContainer.copy(alpha = .68f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    color = colors.onSecondaryContainer, style = MaterialTheme.typography.labelMedium)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
                Text(stringResource(R.string.fm_accounts),
                    Modifier.background(colors.primaryContainer, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
            }
        },
    )
}
