package takagi.ru.monica.ui.cardwallet

import takagi.ru.monica.data.model.CardFaceConfig
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.BillingAddressData
import takagi.ru.monica.data.model.CardBrand
import takagi.ru.monica.data.model.CardBrandDetector
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.data.model.DocumentData
import takagi.ru.monica.data.model.DocumentType
import takagi.ru.monica.ui.components.BankCardShape
import takagi.ru.monica.ui.theme.LocalPureBlackAppearance

/** Display content only. Images and persistence stay outside the drawing component. */
data class CardFacePreviewData(
    val title: String,
    val subtitle: String = "",
    val identifier: String = "",
    val footerStart: String = "",
    val footerEnd: String = "",
    val identifierLabel: String = "",
    val maskIdentifier: Boolean = true,
    val brand: CardBrand? = null,
    val icon: ImageVector = Icons.Default.CreditCard,
    val hasServiceNumber: Boolean = false,
    val walletTemplate: String = "",
    val config: CardFaceConfig? = null
)

@Composable
fun bankCardFacePreviewData(title: String, data: BankCardData) = CardFacePreviewData(
    title = title,
    config = data.cardFace,
    subtitle = data.bankName,
    identifier = data.cardNumber,
    footerStart = data.cardholderName,
    footerEnd = listOf(data.expiryMonth, data.expiryYear).filter(String::isNotBlank).joinToString("/"),
    identifierLabel = stringResource(R.string.card_face_identifier_bank),
    brand = CardBrandDetector.detectStoredCard(
        number = data.cardNumber,
        storedBrand = listOf(data.brand, title, data.nickname, data.bankName).joinToString(" ")
    )
)

@Composable
fun documentCardFacePreviewData(title: String, data: DocumentData) = CardFacePreviewData(
    title = title.ifBlank {
        stringResource(when (data.documentType) {
            DocumentType.ID_CARD -> R.string.id_card
            DocumentType.PASSPORT -> R.string.passport
            DocumentType.DRIVER_LICENSE -> R.string.drivers_license
            DocumentType.SOCIAL_SECURITY -> R.string.social_security_card
            DocumentType.OTHER -> R.string.other_document
        })
    },
    config = data.cardFace,
    subtitle = data.issuedBy,
    walletTemplate = data.walletTemplate,
    hasServiceNumber = !data.walletFields["serviceNumber"].isNullOrBlank(),
    identifier = data.documentNumber,
    footerStart = data.fullName,
    footerEnd = data.walletFields["serviceNumber"].orEmpty().ifBlank { data.expiryDate },
    identifierLabel = stringResource(if (data.walletTemplate == "TRAVEL") R.string.wallet_pass_booking else if (data.walletTemplate.isNotBlank()) R.string.wallet_pass_number else R.string.card_face_identifier_document),
    icon = Icons.Default.Badge
)

@Composable
fun billingAddressCardFacePreviewData(title: String, data: BillingAddressData) = CardFacePreviewData(
    title = title,
    config = data.cardFace,
    subtitle = data.fullName,
    identifier = listOf(data.streetAddress, data.apartment).filter(String::isNotBlank).joinToString(" "),
    footerStart = listOf(data.city, data.stateProvince).filter(String::isNotBlank).joinToString(" "),
    footerEnd = listOf(data.postalCode, data.country).filter(String::isNotBlank).joinToString(" "),
    identifierLabel = stringResource(R.string.card_face_identifier_address),
    maskIdentifier = false,
    icon = Icons.Default.Home
)

@Composable
fun CardFaceArtwork(
    previewData: CardFacePreviewData,
    bitmap: Bitmap?,
    displayMode: CardFaceDisplayMode,
    modifier: Modifier = Modifier,
    showBrandIcon: Boolean = true,
    reservedTopEndWidth: Dp = 0.dp,
    compact: Boolean = false,
    folded: () -> Float = { if (compact) 1f else 0f },
    bottom: () -> Float = { 0f },
) {
    val saved = previewData.config ?: CardFaceConfig()
    val style = saved.copy(displayMode = displayMode, showBrandIcon = showBrandIcon && saved.showBrandIcon)
    val matched = when {
        !style.autoMatch -> null
        previewData.walletTemplate == "TRAVEL" -> WalletFaceTemplate.Travel
        previewData.walletTemplate == "REWARDS" -> WalletFaceTemplate.Cafe
        previewData.icon == Icons.Default.Badge -> WalletFaceTemplate.Membership
        previewData.icon == Icons.Default.Home -> WalletFaceTemplate.Dusk
        else -> WalletFaceTemplate.Bank
    }
    val photo = bitmap?.takeIf { !style.autoMatch && style.imageAttachmentName != null }
    val palette = style.layout.palette?.takeIf { style.autoMatch && displayMode != CardFaceDisplayMode.HIDDEN }
    val colors = MaterialTheme.colorScheme
    val base = when {
        palette != null -> palette.background
        LocalPureBlackAppearance.current && photo == null -> colors.surfaceContainerLow
        else -> matched?.tone ?: colors.surfaceContainerHighest
    }
    val gain = style.brightness / 100f
    val adjusted = Color((base.red * gain).coerceAtMost(1f), (base.green * gain).coerceAtMost(1f),
        (base.blue * gain).coerceAtMost(1f))
    val darkInk = photo == null && adjusted.luminance() > .32f
    val ink = if (darkInk) Color(0xff182316) else palette?.foreground ?: Color.White
    Box(modifier.clip(BankCardShape).background(adjusted)) {
        CardFaceBackground(photo, matched?.takeIf { palette == null }, base, gain, style.blur)
        if (displayMode == CardFaceDisplayMode.HIDDEN) return@Box
        if (photo != null) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.4f), 0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.56f)
            )))
        }
        val shadow = if (photo != null) Shadow(Color.Black.copy(.85f), Offset(0f, 1.5f), 5f) else null
        WalletLettering(previewData, style, ink, palette?.accent ?: ink, shadow, reservedTopEndWidth, folded, bottom)
    }
}

@Composable
fun BankCardFaceArtwork(
    title: String,
    cardData: BankCardData,
    bitmap: Bitmap?,
    displayMode: CardFaceDisplayMode,
    modifier: Modifier = Modifier,
    reservedTopEndWidth: Dp = 0.dp
) = CardFaceArtwork(
    previewData = bankCardFacePreviewData(title, cardData),
    bitmap = bitmap,
    displayMode = displayMode,
    showBrandIcon = cardData.cardFace?.showBrandIcon ?: true,
    reservedTopEndWidth = reservedTopEndWidth,
    modifier = modifier
)

internal fun maskedCardFaceIdentifier(value: String): String {
    val clean = value.filterNot(Char::isWhitespace)
    return if (clean.length < 4) "••••" else "••••  ••••  ••••  ${clean.takeLast(4)}"
}

internal fun maskedCardNumber(cardNumber: String): String = maskedCardFaceIdentifier(cardNumber.filter(Char::isDigit))
