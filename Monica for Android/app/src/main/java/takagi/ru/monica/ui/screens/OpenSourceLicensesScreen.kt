package takagi.ru.monica.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import takagi.ru.monica.R

internal data class OpenSourceLibrary(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val license: String,
    val url: String,
    val text: String,
)

/** Reviewed metadata and original notices; reading the page never requires network access. */
internal fun loadOpenSourceLibraries(context: Context): List<OpenSourceLibrary> {
    val json = context.assets.open("licenses/catalog.json").bufferedReader().use { JSONArray(it.readText()) }
    return (0 until json.length()).map { index ->
        val item = json.getJSONObject(index)
        val files = item.getJSONArray("texts")
        val text = (0 until files.length()).joinToString("\n\n────────\n\n") { i ->
            context.assets.open(files.getString(i)).bufferedReader().use { it.readText() }
        }
        OpenSourceLibrary(item.getString("id"), item.getString("name"), item.getString("version"),
            item.getString("author"), item.getString("description"), item.getString("license"),
            item.getString("url"), text)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OpenSourceLicensesScreen(onNavigateBack: () -> Unit, onOpenLink: (String) -> Unit) {
    val context = LocalContext.current
    var reload by remember { mutableIntStateOf(0) }
    val result by produceState<Result<List<OpenSourceLibrary>>?>(null, context, reload) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { loadOpenSourceLibraries(context) } }
    }
    val libraries = result?.getOrNull().orEmpty()
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = libraries.firstOrNull { it.id == selectedId }
    val listState = rememberLazyListState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val goBack = { if (selectedId != null) selectedId = null else onNavigateBack() }
    BackHandler(enabled = selectedId != null) { selectedId = null }
    val filtered = remember(libraries, query) {
        val term = query.trim()
        libraries.filter { library ->
            listOf(library.name, library.author, library.license, library.description).any { it.contains(term, ignoreCase = true) }
        }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize().testTag("open-source-licenses").nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(selected?.name ?: stringResource(Setting.OPEN_SOURCE_LICENSES.titleRes)) },
                navigationIcon = {
                    IconButton(onClick = goBack, modifier = Modifier.testTag("licenses-back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    Surface(Modifier.padding(end = 16.dp).size(44.dp), shape = MaterialShapes.Sunny.toShape(),
                        color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.WorkspacePremium, null, Modifier.size(24.dp)) }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                result == null -> CircularProgressIndicator(Modifier.padding(32.dp))
                result?.isFailure == true -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.licenses_load_error))
                    Button(onClick = { reload++ }) { Text(stringResource(R.string.retry)) }
                }
                selected != null -> key(selected.id) {
                    Column(Modifier.widthIn(max = 840.dp).fillMaxSize().testTag("license-detail")
                        .verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        LibraryCard(selected, 0, 1, onClick = null)
                        FilledTonalButton(onClick = { onOpenLink(selected.url) }, modifier = Modifier.testTag("license-project")) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.licenses_project))
                        }
                        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
                            SelectionContainer {
                                Text(selected.text, Modifier.fillMaxWidth().padding(20.dp).testTag("license-full-text"),
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                else -> LazyColumn(Modifier.widthIn(max = 840.dp).fillMaxSize().testTag("licenses-list"), state = listState,
                    contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    item(key = "search") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(Setting.OPEN_SOURCE_LICENSES.summaryRes), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium)
                            OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth().testTag("licenses-search"),
                                singleLine = true, shape = MaterialTheme.shapes.extraLarge,
                                label = { Text(stringResource(R.string.licenses_search)) },
                                leadingIcon = { Icon(Icons.Default.Search, null) })
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    if (filtered.isEmpty()) item(key = "empty") {
                        Text(stringResource(R.string.licenses_empty), Modifier.padding(24.dp))
                    }
                    itemsIndexed(filtered, key = { _, library -> library.id }) { index, library ->
                        LibraryCard(library, index, filtered.size) { selectedId = library.id }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryCard(library: OpenSourceLibrary, index: Int, total: Int, onClick: (() -> Unit)?) {
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(library.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (library.version.isNotEmpty()) Surface(shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.tertiaryContainer) {
                    Text(library.version, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
            if (library.description.isNotEmpty()) Text(library.description, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(library.license, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
                }
                Text(library.author, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    val modifier = Modifier.fillMaxWidth().testTag("library-${library.id}")
    if (onClick != null) Surface(onClick = onClick, modifier = modifier, shape = settingsSectionItemShape(index, total),
        color = MaterialTheme.colorScheme.surfaceContainer, content = content)
    else Surface(modifier = modifier, shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer, content = content)
}
