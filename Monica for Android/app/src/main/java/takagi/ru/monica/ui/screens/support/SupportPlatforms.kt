package takagi.ru.monica.ui.screens.support

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Euro
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.ui.graphics.vector.ImageVector
import takagi.ru.monica.R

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
        nameRes = R.string.payment_platform_afdian,
        url = "https://afdian.com/a/JoyinJoester/plan",
        icon = Icons.Rounded.Bolt,
        testTag = SupportTestTags.PLATFORM_AFDIAN,
    ),
    PAYPAL(
        nameRes = R.string.payment_platform_paypal,
        url = "https://www.paypal.com/ncp/payment/BHSYWK73CA8FW",
        icon = PayPalBrandIcon,
        testTag = SupportTestTags.PLATFORM_PAYPAL,
    ),
    LIBERAPAY(
        nameRes = R.string.payment_platform_liberapay,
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

    const val PLATFORMS_GROUP = "support_platforms_group"
    const val PLATFORM_KOFI = "support_platform_kofi"
    const val PLATFORM_AFDIAN = "support_platform_afdian"
    const val PLATFORM_PAYPAL = "support_platform_paypal"
    const val PLATFORM_LIBERAPAY = "support_platform_liberapay"
}
