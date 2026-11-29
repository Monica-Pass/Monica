package takagi.ru.monica.autofill_ng

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R

internal data class AutofillSaveCandidate(val id: Long, val title: String, val account: String, val source: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutofillSaveReview(candidates: List<AutofillSaveCandidate>, target: String,
                               onSelect: (Long?) -> Unit, onCancel: () -> Unit,
                               incomplete: Boolean = false, unavailableSources: List<String> = emptyList(),
                               onRetry: () -> Unit = {}, loading: Boolean = false,
                               checkedSources: Int = 0, totalSources: Int = 0) {
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.autofill_save_review_title)) },
        navigationIcon = { IconButton(onClick = onCancel) { Icon(Icons.Outlined.Close, stringResource(R.string.cancel)) } }) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
                Button(onClick = { onSelect(null) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.autofill_save_as_new))
                }
                TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
            }
        }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (loading) item {
                AutofillSaveProgress(checkedSources, totalSources)
            }
            if (incomplete) item {
                Surface(Modifier.fillMaxWidth().testTag("autofill_save_scan_incomplete"),
                    shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.autofill_save_scan_incomplete), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.autofill_save_scan_incomplete_description), style = MaterialTheme.typography.bodyMedium)
                        unavailableSources.forEach { Text(it, style = MaterialTheme.typography.labelLarge) }
                        TextButton(onClick = onRetry, enabled = !loading, modifier = Modifier.testTag("autofill_save_scan_retry")) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(12.dp)) {
                    Text(target, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp))
                    if (candidates.isNotEmpty()) Text(stringResource(R.string.autofill_save_review_description), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
            }
            itemsIndexed(candidates, key = { _, candidate -> candidate.id }) { index, candidate ->
                Surface(onClick = { onSelect(candidate.id) }, shape = RoundedCornerShape(
                    topStart = if (index == 0) 24.dp else 6.dp, topEnd = if (index == 0) 24.dp else 6.dp,
                    bottomStart = if (index == candidates.lastIndex) 24.dp else 6.dp,
                    bottomEnd = if (index == candidates.lastIndex) 24.dp else 6.dp)) {
                    ListItem(headlineContent = { Text(candidate.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${candidate.account} · ${candidate.source}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Icon(Icons.Outlined.Key, null) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow))
                }
            }
        }
    }
}

/** Same expressive morphing indicator as NearbySyncStatus; no fixed height for large text. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AutofillSaveProgress(checkedSources: Int = 0, totalSources: Int = 0, checking: Boolean = true) {
    Surface(Modifier.fillMaxWidth().testTag("autofill_save_scan_progress"),
        shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LoadingIndicator(Modifier.size(88.dp).clearAndSetSemantics {}, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(if (checking) R.string.autofill_save_scan_loading else R.string.loading),
                style = MaterialTheme.typography.titleMedium)
            if (checking) {
                Text(stringResource(R.string.autofill_save_scan_loading_description), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (totalSources > 0) Text(stringResource(R.string.autofill_save_scan_progress_count, checkedSources, totalSources),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
internal fun AutofillSaveLoading(onCancel: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            AutofillSaveProgress(checking = false)
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    }
}
