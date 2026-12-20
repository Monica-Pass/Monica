package takagi.ru.monica.ui.components

import androidx.compose.material3.ModalBottomSheetProperties
import takagi.ru.monica.utils.rememberDialogScreenshotPolicy
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun BottomSheetAnimatedVisibility(
    visible: Boolean,
    enter: EnterTransition,
    exit: ExitTransition,
    content: @Composable () -> Unit
) {
    // Android 14+ still has intermittent placement jitter/crash cases when
    // ModalBottomSheet and AnimatedVisibility both mutate layout in the same frame.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        if (visible) {
            content()
        }
        return
    }

    AnimatedVisibility(
        visible = visible,
        enter = enter,
        exit = exit
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MonicaModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    tonalElevation: Dp = 0.dp,
    showDragHandle: Boolean = true,
    contentWindowInsets: @Composable () -> WindowInsets = {
        BottomSheetDefaults.modalWindowInsets
    },
    content: @Composable ColumnScope.() -> Unit
) {
    val contentIndication = LocalIndication.current
    // Material 3 wraps the handle in a rectangular clickable/tooltip hit target. Its
    // bounded state layer paints a square on hover/focus; retain the official handle
    // actions while giving that hit target a round Material ripple instead.
    CompositionLocalProvider(LocalIndication provides ripple(bounded = false, radius = 24.dp)) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = rememberDialogScreenshotPolicy()),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = containerColor,
        tonalElevation = tonalElevation,
        contentWindowInsets = contentWindowInsets,
        dragHandle = if (showDragHandle) {
            {
                BottomSheetDefaults.DragHandle(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    width = 40.dp
                )
            }
        } else {
            null
        },
        content = {
            CompositionLocalProvider(
                LocalOverscrollConfiguration provides null,
                LocalIndication provides contentIndication,
            ) {
                content()
            }
        }
    )
    }
}
