package takagi.ru.monica.ui.base

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge

/**
 * Global immersive system bars: content draws behind a transparent status bar
 * and navigation bar on every Activity, with no contrast scrim added by the
 * system. Call before super.onCreate(); screens keep their content clear of
 * the bars through Scaffold / WindowInsets padding.
 */
internal fun ComponentActivity.enableMonicaEdgeToEdge() {
    enableEdgeToEdge()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
    }
}
