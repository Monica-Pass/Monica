package takagi.ru.monica.utils

import android.content.Context
import kotlinx.coroutines.flow.flowOf
import takagi.ru.monica.data.AppSettings

/** The standalone module renders the production theme at its untuned defaults. */
internal class SettingsManager(@Suppress("UNUSED_PARAMETER") context: Context) {
    val settingsFlow = flowOf<AppSettings?>(null)
}
