package design.monica.details.dockfab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import design.monica.details.R
import takagi.ru.monica.ui.components.MonicaExpandableContent

/** Full-window UI fixture. Only the search button follows the animated IME inset. */
@Composable
internal fun SearchFabPreview(onBack: () -> Unit) {
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val nav = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val ime = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    val searchBottom = maxOf(nav + 154.dp, ime + 12.dp)
    fun close() { searching = false; keyboard?.hide() }
    BackHandler { if (searching) close() else onBack() }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { close(); onBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.df_back))
                }
                Text(stringResource(R.string.qs_tab_passwords), style = MaterialTheme.typography.titleLarge)
            }
            MonicaExpandableContent(searching) {
                LaunchedEffect(searching) {
                    if (searching) {
                        withFrameNanos { }
                        focus.requestFocus()
                        // Wait for the text input connection to follow the focus request.
                        withFrameNanos { }
                        keyboard?.show()
                    }
                }
                TextField(query, { query = it }, modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("search_field"),
                    singleLine = true, shape = RoundedCornerShape(28.dp),
                    placeholder = { Text(stringResource(R.string.df_search_passwords)) },
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 150.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(18) { index ->
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Default.Lock, null)
                            Column {
                                Text(listOf("github.com", "accounts.google.com", "example.com")[index % 3], style = MaterialTheme.typography.titleMedium)
                                Text("https://example.com/login", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        // Fixed window anchors: no imePadding and no shared FAB parent with IME insets.
        FloatingActionButton(onClick = {}, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = nav + 90.dp)
            .size(56.dp).testTag("fixed_main")) { Icon(Icons.Default.Add, null) }
        SmallFloatingActionButton(onClick = {}, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 84.dp, bottom = nav + 95.dp)
            .testTag("fixed_recent")) { Icon(Icons.Default.History, stringResource(R.string.df_recent)) }
        SmallFloatingActionButton(onClick = { if (searching) close() else searching = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = searchBottom)
                .testTag("moving_search")) {
            Icon(if (searching) Icons.Default.Close else Icons.Default.Search, stringResource(R.string.df_search))
        }
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = nav + 8.dp),
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                listOf(Icons.Default.Lock, Icons.Default.Security, Icons.Default.Wallet, Icons.Default.Settings).forEach { Icon(it, null) }
            }
        }
    }
}
