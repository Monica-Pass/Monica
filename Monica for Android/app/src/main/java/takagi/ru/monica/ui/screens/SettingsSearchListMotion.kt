package takagi.ru.monica.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

private data class SettingsSearchPresentation(
    val query: String,
    val sections: List<GroupedSettingsSearchResults>,
)

internal object SettingsSearchListMotion {
    private val enterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val panelLift = 12.dp
    val panelEnter = tween<Float>(175, easing = enterEasing)
    val panelExit = tween<Float>(135, easing = FastOutSlowInEasing)
    val panelPlacement = spring<IntOffset>(
        dampingRatio = 0.86f, stiffness = 540f, visibilityThreshold = IntOffset.VisibilityThreshold,
    )
    val itemEnter = tween<Float>(190, easing = enterEasing)
    val itemExit = tween<Float>(115, easing = LinearOutSlowInEasing)
    val itemPlacement = spring<IntOffset>(
        dampingRatio = 0.82f, stiffness = 520f, visibilityThreshold = IntOffset.VisibilityThreshold,
    )
}

/** Only entering or leaving search replaces the panel; typing updates the same keyed list. */
@Composable
internal fun SettingsSearchResultsPanel(
    searchOpen: Boolean,
    query: String,
    groupedSections: List<GroupedSettingsSearchResults>,
    listState: LazyListState,
    topContentPadding: Dp,
    dockPadding: PaddingValues,
    motionEnabled: Boolean,
    onSelectResult: (SettingsSearchEntry) -> Unit,
) {
    val presentation = remember(searchOpen, query, groupedSections) {
        if (searchOpen && query.isNotBlank()) SettingsSearchPresentation(query, groupedSections) else null
    }
    val latestPresentation by rememberUpdatedState(presentation)
    val select: (SettingsSearchEntry) -> Unit = { candidate ->
        latestPresentation?.sections?.firstNotNullOfOrNull { section ->
            section.items.firstOrNull { it.id == candidate.id }
        }?.let(onSelectResult)
    }
    val results: @Composable (SettingsSearchPresentation) -> Unit = { shown ->
        val interactive = latestPresentation != null
        SettingsSearchResultsOverlay(
            query = shown.query,
            groupedSections = shown.sections,
            listState = listState,
            topContentPadding = topContentPadding,
            dockPadding = dockPadding,
            onSelectResult = select,
            motionEnabled = motionEnabled,
            interactive = interactive,
            modifier = if (interactive) Modifier else Modifier.clearAndSetSemantics { },
        )
    }
    if (!motionEnabled) {
        if (presentation != null) results(presentation)
        return
    }

    val lift = with(LocalDensity.current) { SettingsSearchListMotion.panelLift.roundToPx() }
    AnimatedContent(
        targetState = presentation,
        contentKey = { it != null },
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState != null) {
                val enter = fadeIn(SettingsSearchListMotion.panelEnter) +
                    slideInVertically(SettingsSearchListMotion.panelPlacement) { lift }
                (enter togetherWith fadeOut(SettingsSearchListMotion.panelExit)).using(null)
            } else {
                (fadeIn(tween(100)) togetherWith fadeOut(SettingsSearchListMotion.panelExit)).using(null)
            }
        },
        label = "settingsSearchResultsPanel",
    ) { shown ->
        if (shown != null) results(shown)
    }
}
