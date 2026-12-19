package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlinx.coroutines.flow.first

/** The dock and result list read the current IME inset in layout, in the same frame as the IME. */
@Composable
internal fun rememberSettingsSearchDockPadding(
    searchOpen: Boolean,
    expandProgress: State<Float>,
    hostBottomInset: State<Float>,
    ime: WindowInsets = WindowInsets.ime,
    navigationBars: WindowInsets = WindowInsets.navigationBars,
): PaddingValues {
    val density = LocalDensity.current
    val imeBottom = rememberSearchImeBottom(searchOpen, ime)
    return remember(density, expandProgress, hostBottomInset, imeBottom, navigationBars) {
        SettingsSearchVerticalPadding {
            val systemBottom = navigationBars.getBottom(density)
            val remainingPx = (maxOf(systemBottom, imeBottom.value) - hostBottomInset.value).coerceAtLeast(0f)
            with(density) { remainingPx.toDp() } + lerp(16.dp, 12.dp, expandProgress.value.coerceIn(0f, 1f))
        }
    }
}

@Composable
internal fun rememberSearchImeBottom(searchOpen: Boolean, ime: WindowInsets = WindowInsets.ime): State<Int> {
    val density = LocalDensity.current
    val open by rememberUpdatedState(searchOpen)
    var followClosingIme by remember { mutableStateOf(false) }
    LaunchedEffect(searchOpen, ime, density) {
        if (searchOpen) {
            followClosingIme = true
        } else if (followClosingIme) {
            // The morph can finish first. Keep following this keyboard until it is offscreen.
            snapshotFlow { ime.getBottom(density) == 0 }.first { it }
            followClosingIme = false
        }
    }
    return remember(density, ime) {
        derivedStateOf { if (open || followClosingIme) ime.getBottom(density) else 0 }
    }
}

@Stable
internal class SettingsSearchVerticalPadding(
    private val top: Dp = 0.dp,
    private val bottom: () -> Dp,
) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = 0.dp
    override fun calculateTopPadding(): Dp = top
    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = 0.dp
    override fun calculateBottomPadding(): Dp = bottom()
}
