package takagi.ru.monica.ui

import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** Attach a real View for ripple handling and record feedback independently of motor hardware. */
@Composable
internal fun rememberHapticRecorder(requests: MutableList<Int>): View {
    val context = LocalContext.current
    val recorder = remember(context, requests) {
        object : FrameLayout(context) {
            override fun performHapticFeedback(constant: Int, flags: Int): Boolean {
                requests.add(constant)
                return true
            }
        }
    }
    AndroidView(factory = { recorder }, modifier = Modifier.size(1.dp))
    return recorder
}
