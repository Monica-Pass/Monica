package takagi.ru.monica.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.MonicaTileGrid
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

/** Database handles are dragged by identity, never by grid indexes (the count is a header). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> DatabaseManagementReorderableGrid(
    databases: List<T>,
    idOf: (T) -> Long,
    state: LazyGridState,
    testTag: String,
    onReorder: suspend (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    tile: @Composable (T, Modifier, Boolean) -> Unit,
) {
    var preferred by remember { mutableStateOf<List<Long>?>(null) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticFeedback()
    val motion = databaseManagementMotionEnabled()
    val latestSave by rememberUpdatedState(onReorder)
    val ids = databases.map(idOf)
    val lookup = databases.associateBy(idOf)
    val orderedIds = (preferred.orEmpty().filter { it in lookup } + ids).distinct()
    val ordered = orderedIds.mapNotNull(lookup::get)
    val latestIds by rememberUpdatedState(ids)
    val latestOrder by rememberUpdatedState(orderedIds)
    val reorder = rememberReorderableLazyGridState(state) { from, to ->
        val order = latestOrder.toMutableList()
        val source = order.indexOf(from.key)
        val target = order.indexOf(to.key)
        if (!saving && source >= 0 && target >= 0 && source != target) {
            order.add(target, order.removeAt(source))
            preferred = order
        }
    }
    LaunchedEffect(ids, reorder.isAnyItemDragging, saving) {
        if (!reorder.isAnyItemDragging && !saving && preferred == ids) preferred = null
    }
    fun saveOrder() {
        haptic.performSuccess()
        val order = latestOrder
        if (order == latestIds) return
        saving = true
        failed = false
        scope.launch {
            try { latestSave(order) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { preferred = null; failed = true }
            finally { saving = false }
        }
    }
    MonicaTileGrid(
        state = state,
        columns = GridCells.Adaptive(156.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
        modifier = modifier.testTag(testTag),
    ) {
        item(key = "database-count", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DatabaseManagementSectionHeader(
                    title = stringResource(R.string.mdbx_ui_database_count, databases.size),
                    modifier = Modifier.padding(top = 0.dp, bottom = 4.dp),
                )
                if (failed) {
                    Text(
                        text = stringResource(R.string.save_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
        items(ordered, key = idOf, contentType = { "database" }) { database ->
            ReorderableItem(reorder, key = idOf(database), enabled = !saving) { dragging ->
                val elevation by animateDpAsState(
                    targetValue = if (dragging) 10.dp else 0.dp,
                    animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                    label = "database_drag_elevation"
                )
                val scale by animateFloatAsState(
                    targetValue = if (dragging) 1.03f else 1f,
                    animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                    label = "database_drag_scale"
                )
                tile(
                    database,
                    Modifier
                        .graphicsLayer {
                            shadowElevation = elevation.toPx()
                            scaleX = scale
                            scaleY = scale
                        }
                        .longPressDraggableHandle(
                            enabled = !saving,
                            onDragStarted = { haptic.performLongPress() },
                            onDragStopped = { saveOrder() }
                        ),
                    reorder.isAnyItemDragging
                )
            }
        }
    }
}
