package design.monica.details.sheetlab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import design.monica.details.approvaldesign.approvalSheetContainerColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import design.monica.details.R
import kotlinx.coroutines.delay

internal data class Sample(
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

@Composable
internal fun passwordSamples(): List<Sample> {
    val work = stringResource(R.string.pc_work)
    val personal = stringResource(R.string.pc_personal)
    val shared = stringResource(R.string.pc_shared)
    val finance = stringResource(R.string.pc_finance)
    return listOf(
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PasswordCardsDemo(initialStatus: Rail, onBack: () -> Unit, keepass: Boolean = false) {
    val samples = passwordSamples()
    val work = stringResource(R.string.pc_work)
    val shared = stringResource(R.string.pc_shared)
    val personal = stringResource(R.string.pc_personal)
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
    var status by rememberSaveable { mutableStateOf(initialStatus) }
    var path by rememberSaveable {
        mutableStateOf(when {
            status.locked -> listOf(R.string.fm_root)
            keepass -> listOf(R.string.fm_root, R.string.pc_work, R.string.pc_shared)
            else -> listOf(R.string.fm_root, R.string.fm_accounts)
        })
    }
    // Fixture IDs stay stable across edits, even when two groups have the same display name.
    var changes by rememberSaveable { mutableStateOf(emptyMap<Int, PreviewGroup>()) }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    @Composable fun group(id: Int): PreviewGroup {
        val art = when {
            !keepass -> GroupArt()
            id == R.string.pc_work -> GroupArt(GroupIcon.HomeBanking)
            id == R.string.pc_shared -> GroupArt(GroupIcon.UserCommunication)
            id == R.string.pc_long -> GroupArt(GroupIcon.Figma)
            id == R.string.pc_dev -> GroupArt(GroupIcon.Console)
            else -> GroupArt()
        }
        return changes[id] ?: PreviewGroup(stringResource(id), art)
    }
    val canEdit = keepass && !choosing && !searching && !onlyFavorites && !status.locked
    val hideList = status.locked || status == Rail.Loading || status == Rail.Failed
    val readOnly = status == Rail.Previous
    val listState = rememberLazyListState()
    var openingWork by remember { mutableStateOf(false) }
    var slow by remember(openingWork) { mutableStateOf(false) }
    fun dismissSearch() { searching = false; query = "" }
    fun navigate(destination: List<Int>) {
        openingWork = false
        selected = emptyList()
        dismissSearch()
        onlyFavorites = false
        path = destination
        listState.requestScrollToItem(0)
    }
    // One slow folder in the demo exercises the in-place loading indicator.
    LaunchedEffect(openingWork) {
        if (!openingWork) return@LaunchedEffect
        delay(180)
        slow = true
        delay(1200)
        navigate(path + R.string.pc_work)
    }
    fun selectStatus(next: Rail) {
        if (!next.path) openingWork = false
        if (next.locked) {
            editing = null
            changes = emptyMap()
            navigate(listOf(R.string.fm_root))
            open = -1
            stackOpen = false
        }
        status = next
    }
    fun back() {
        when {
            status.locked -> onBack()
            openingWork -> openingWork = false
            choosing -> selected = emptyList()
            searching -> dismissSearch()
            !status.path && !keepass -> selectStatus(Rail.Path)
            path.size > 1 -> navigate(path.dropLast(1))
            else -> onBack()
        }
    }
    BackHandler(openingWork || choosing || searching || path.size > 1 || (!status.path && !keepass), onBack = ::back)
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
            navigationIcon = { IconButton(::back) { Icon(if (choosing) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.df_back)) } },
            actions = {
                if (!choosing && !hideList) IconToggleButton(onlyFavorites, { onlyFavorites = it },
                    enabled = !readOnly && !openingWork && favorites.isNotEmpty()) {
                    Icon(if (onlyFavorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        stringResource(if (onlyFavorites) R.string.pc_all else R.string.pc_favorites))
                }
                if (canEdit && path.size > 1) {
                    IconButton({ editing = path.last() }, Modifier.testTag("edit_group")) {
                        Icon(Icons.Rounded.Edit, stringResource(R.string.lab_group_settings))
                    }
                }
                if (!keepass && !choosing && !searching && !status.locked) PasswordStatusPicker(status, ::selectStatus)
            },
        )
    }) { inset ->
        val children = when {
            onlyFavorites || searching -> emptyList()
            path.last() == R.string.fm_root -> listOf(R.string.fm_accounts, R.string.pc_work)
            path.last() == R.string.pc_work -> listOf(R.string.pc_shared)
            path.last() == R.string.pc_shared -> listOf(R.string.pc_long)
            path.last() == R.string.pc_long -> listOf(R.string.pc_dev)
            else -> emptyList()
        }
        val folderLabels = path.drop(1).filterNot { it == R.string.fm_accounts }.map { stringResource(it) }
        val visible = remember(entries, onlyFavorites, favorites, query, folderLabels) {
            val candidates = when {
                onlyFavorites -> favorites
                query.isBlank() -> samples.indices.toList()
                else -> entries.indices.toList()
            }
            candidates.filter { index ->
                val entry = entries[index]
                entry.labels.containsAll(folderLabels) &&
                    (entry.name + " " + entry.account.orEmpty()).contains(query.trim(), ignoreCase = true)
            }
                .sortedWith(compareBy({ entries[it].section == '#' }, { entries[it].name }))
        }
        val sections = remember(visible, entries) { visible.map { entries[it].section }.distinct() }
        val section = remember(listState, entries, visible, children.size) {
            derivedStateOf {
                val first = visible.getOrNull(listState.firstVisibleItemIndex - children.size) ?: visible.firstOrNull()
                first?.let { entries[it].section } ?: '#'
            }
        }
        Column(Modifier.fillMaxSize().padding(inset)) {
            PasswordStatusBar(status, section, sections, path.map { group(it) }, slow, keepass,
                onNavigate = { navigate(path.take(it + 1)) }, select = ::selectStatus)
            if (hideList) return@Column
            ElasticPullList(Modifier.weight(1f), listState, enabled = !choosing && !searching && !readOnly && !openingWork,
                onSearch = { searching = true }) {
                items(children, key = { "folder-$it" }) { folder ->
                    val child = group(folder)
                    val settings = stringResource(R.string.lab_group_settings)
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.combinedClickable(
                            enabled = !choosing && !readOnly, role = Role.Button,
                            onLongClickLabel = if (canEdit) settings else null,
                            onLongClick = if (canEdit) ({ editing = folder }) else null,
                            onClick = {
                                if (!keepass && status.path && folder == R.string.pc_work) openingWork = true
                                else navigate(path + folder)
                            },
                        ).padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                                child.art.Glyph(Modifier.size(24.dp))
                            }
                            Text(child.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                        }
                    }
                }
                items(visible, key = { it }) { index ->
                    @Composable
                    fun EntryCard(id: Int, inner: Boolean = false, modifier: Modifier = Modifier) {
                        val item = entries[id]
                        val favorite = id in favorites
                        PasswordPreviewCard(item.name, item.account, item.labels, item.icon,
                            isKeePass = item.isKeePass, passkey = item.key, otp = item.otp,
                            favorite = favorite, expanded = open == id,
                            onToggle = {
                                if (readOnly) return@PasswordPreviewCard
                                if (choosing) selected = if (id in selected) selected - id else selected + id
                                else if (item.labels.size > 1) open = if (open == id) -1 else id
                            },
                            onFavorite = {
                                if (readOnly) return@PasswordPreviewCard
                                favorites = if (favorite) favorites - id else favorites + id
                                if (favorites.isEmpty()) onlyFavorites = false
                            },
                            favoriteLabel = stringResource(if (favorite) R.string.pc_unstar else R.string.pc_star),
                            keyLabel = stringResource(R.string.pc_key), otpLabel = stringResource(R.string.pc_otp),
                            modifier = modifier, selecting = choosing, checked = id in selected,
                            onLongClick = if (choosing || readOnly || openingWork) null else ({ selected = listOf(id) }), inGroup = inner)
                    }
                    if (index != 1 || onlyFavorites || query.isNotBlank() || readOnly) {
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
    editing?.takeIf { canEdit }?.let { id ->
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { editing = null }, sheetState = sheet,
            containerColor = approvalSheetContainerColor()) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                FormDemo(onDismiss = { editing = null }, initial = group(id)) { updated ->
                    changes = changes + (id to updated)
                    editing = null
                }
            }
        }
    }
}
