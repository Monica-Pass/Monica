package design.monica.details.support

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Euro
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import design.monica.details.R
import java.util.Locale

@Immutable
internal data class SupportLaunchConfig(
    val dark: Boolean = false,
    val fontScale: Float = 1f,
    val rtl: Boolean = false,
    val reduceMotion: Boolean = false,
    val language: String = DEFAULT_LANGUAGE,
    val densityDpi: Int = DEFAULT_DENSITY_DPI,
) {
    val isEnglish: Boolean
        get() = language.equals("en", ignoreCase = true) ||
            language.startsWith("en-", ignoreCase = true) ||
            language.startsWith("en_", ignoreCase = true)

    fun resolveLocale(): Locale =
        if (isEnglish) Locale.ENGLISH else Locale.SIMPLIFIED_CHINESE

    companion object {
        const val DEFAULT_LANGUAGE = "zh"
        const val DEFAULT_DENSITY_DPI = 480
    }
}

internal enum class SupportPlatform(
    @StringRes val nameRes: Int,
    val url: String,
    val icon: ImageVector,
    val testTag: String,
) {
    KOFI(
        nameRes = R.string.support_platform_kofi_name,
        url = "https://ko-fi.com/joyinjoester",
        icon = Icons.Rounded.LocalCafe,
        testTag = SupportTestTags.PLATFORM_KOFI,
    ),
    AFDIAN(
        nameRes = R.string.support_platform_afdian_name,
        url = "https://afdian.com/a/JoyinJoester/plan",
        icon = Icons.Rounded.Bolt,
        testTag = SupportTestTags.PLATFORM_AFDIAN,
    ),
    PAYPAL(
        nameRes = R.string.support_platform_paypal_name,
        url = "https://www.paypal.com/ncp/payment/BHSYWK73CA8FW",
        icon = PayPalBrandIcon,
        testTag = SupportTestTags.PLATFORM_PAYPAL,
    ),
    LIBERAPAY(
        nameRes = R.string.support_platform_liberapay_name,
        url = "https://liberapay.com/JoyinJoester",
        icon = Icons.Rounded.Euro,
        testTag = SupportTestTags.PLATFORM_LIBERAPAY,
    ),
}

internal object SupportTestTags {
    const val SCREEN_ROOT = "support_screen_root"
    const val TOP_BAR = "support_top_bar"
    const val BACK_BUTTON = "support_back_button"
    const val SCROLL_CONTENT = "support_scroll_content"
    const val HERO_SECTION = "support_hero_section"

    const val QR_CARD = "support_qr_card"
    const val QR_IMAGE_BUTTON = "support_qr_image_button"
    const val FREE_AMOUNT_SWITCH = "support_free_amount_switch"

    const val QR_ZOOM_DIALOG = "support_qr_zoom_dialog"
    const val QR_ZOOM_IMAGE = "support_qr_zoom_image"
    const val QR_ZOOM_SAVE_BUTTON = "support_qr_zoom_save_button"
    const val QR_ZOOM_CLOSE_BUTTON = "support_qr_zoom_close_button"
    const val QR_ZOOM_DISMISS_BUTTON = "support_qr_zoom_dismiss_button"
    const val QR_ZOOM_FEEDBACK = "support_qr_zoom_feedback"

    const val PLATFORMS_GROUP = "support_platforms_group"
    const val PLATFORM_KOFI = "support_platform_kofi"
    const val PLATFORM_AFDIAN = "support_platform_afdian"
    const val PLATFORM_PAYPAL = "support_platform_paypal"
    const val PLATFORM_LIBERAPAY = "support_platform_liberapay"

    const val LINK_SHEET = "support_link_sheet"
    const val LINK_SHEET_URL = "support_link_sheet_url"
    const val LINK_SHEET_CLOSE_BUTTON = "support_link_sheet_close_button"

    const val PLUS_CARD = "support_plus_card"
    const val PLUS_STATUS_BADGE = "support_plus_status_badge"
    const val PLUS_ACTIVATE_BUTTON = "support_plus_activate_button"

    const val PLUS_CONFIRM_DIALOG = "support_plus_confirm_dialog"
    const val PLUS_CONFIRM_CANCEL = "support_plus_confirm_cancel"
    const val PLUS_CONFIRM_PROCEED = "support_plus_confirm_proceed"

    const val SNACKBAR_HOST = "support_snackbar_host"
}

internal val LocalSupportResources = staticCompositionLocalOf<Resources> {
    error("LocalSupportResources must be provided by SupportPreviewActivity")
}

@Composable
internal fun supportString(@StringRes id: Int): String =
    LocalSupportResources.current.getString(id)

@Composable
internal fun supportString(@StringRes id: Int, vararg formatArgs: Any): String =
    LocalSupportResources.current.getString(id, *formatArgs)
