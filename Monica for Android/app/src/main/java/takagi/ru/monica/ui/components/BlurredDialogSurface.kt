package takagi.ru.monica.ui.components

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*

private val LocalBackdropRequests = staticCompositionLocalOf<MutableIntState?> { null }

/** The dialog is a separate window. Blur only the live activity content beneath it. */
@Composable
internal fun DialogBackdropHost(content: @Composable () -> Unit) {
    val requests = remember { mutableIntStateOf(0) }
    val canBlur = Build.VERSION.SDK_INT >= 31 && LocalView.current.isHardwareAccelerated
    CompositionLocalProvider(LocalBackdropRequests provides requests.takeIf { canBlur }) {
        val backdrop = if (canBlur && requests.intValue > 0) Modifier.blur(24.dp) else Modifier
        Box(Modifier.fillMaxSize().then(backdrop), propagateMinConstraints = true) { content() }
    }
}

@Composable
internal fun BlurredDialogSurface(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val configuration = LocalConfiguration.current
    val dialogDensity = LocalDensity.current
    val dialogContext = LocalContext.current
    val dialogDirection = LocalLayoutDirection.current
    val requests = LocalBackdropRequests.current
    val maximumHeight = (configuration.screenHeightDp.dp - 32.dp).coerceAtLeast(96.dp)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.Inherit),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(requests, window) {
            val previousDim = window?.attributes?.dimAmount
            window?.setDimAmount(if (requests != null) 0.24f else 0.48f)
            if (requests != null) requests.intValue++
            onDispose {
                if (requests != null) requests.intValue--
                if (previousDim != null) window?.setDimAmount(previousDim)
            }
        }
        CompositionLocalProvider(
            LocalDensity provides dialogDensity,
            LocalConfiguration provides configuration,
            LocalContext provides dialogContext,
            LocalLayoutDirection provides dialogDirection,
        ) {
            Surface(
                modifier = Modifier.padding(horizontal = 20.dp).widthIn(max = 560.dp)
                    .fillMaxWidth().heightIn(max = maximumHeight).then(modifier),
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
            ) {
                content()
            }
        }
    }
}
