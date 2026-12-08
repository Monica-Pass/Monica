package design.monica.details.settings

import android.animation.ValueAnimator
import androidx.compose.runtime.Immutable

@Immutable
data class SettingsPreviewOptions(
    val plusActivated: Boolean = false,
    val initialSearchOpen: Boolean = false,
    val initialQuery: String = "",
    val showKeyboard: Boolean = false,
    val reduceMotion: Boolean = false,
) {
    fun isMotionEnabled(): Boolean = !reduceMotion && ValueAnimator.areAnimatorsEnabled()
}

@Immutable
data class SettingsPreviewCallbacks(
    val onOpenSetting: (id: String) -> Unit = {},
    val onPlus: () -> Unit = {},
    val onAnalysis: () -> Unit = {},
    val onSelectTab: (tabKey: String) -> Unit = {},
)

object SettingsPreviewTestTags {
    const val HOME = "settings_home"
    const val LIST = "settings_list"
    const val PLUS_CARD = "settings_plus_card"
    const val ANALYSIS_CARD = "settings_analysis_card"
    const val SEARCH_FAB = "settings_search_fab"
    const val SEARCH_BAR = "settings_search_bar"
    const val SEARCH_INPUT = "settings_search_input"
    const val SEARCH_CLOSE = "settings_search_close"
    const val RESULTS = "settings_results"
    const val RESULTS_EMPTY = "settings_results_empty"
    const val BOTTOM_NAV = "settings_bottom_nav"

    fun result(id: String): String = "settings_result_$id"
    fun homeItem(id: String): String = "settings_item_$id"
    fun bottomNavTab(key: String): String = "settings_bottom_nav_$key"
}
