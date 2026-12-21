package takagi.ru.monica.repository

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.model.*
import takagi.ru.monica.util.TotpDataResolver

/** Card faces refer to attachment bytes by name; copying the JSON alone cannot recreate an image. */
internal fun walletFaceAttachment(type: ItemType, payload: String, decrypt: (String) -> String): String? {
    val face = when (type) {
        ItemType.BANK_CARD -> CardWalletDataCodec.parseBankCardData(payload, decrypt)?.cardFace
        ItemType.DOCUMENT -> CardWalletDataCodec.parseDocumentData(payload, decrypt)?.cardFace
        ItemType.BILLING_ADDRESS -> CardWalletDataCodec.parseBillingAddressData(payload, decrypt)?.cardFace
        else -> null
    }
    return face?.imageAttachmentName?.takeIf(CardFaceAttachment::isValidAttachmentName)
}

/** A native writer may spell out default properties or reorder a JSON object. Unknown properties
 * must match literally: decoding with ignoreUnknownKeys here would authorize data loss. */
internal fun walletTransferContentMatches(type: ItemType, source: String, target: String): Boolean {
    if (source == target) return true
    return try {
        if (Json.parseToJsonElement(source) == Json.parseToJsonElement(target)) return true
        when (type) {
            ItemType.NOTE -> Json.decodeFromString<NoteData>(source) == Json.decodeFromString<NoteData>(target)
            ItemType.TOTP -> TotpDataResolver.transferContentMatches(source, target)
            ItemType.BANK_CARD -> Json.decodeFromString<BankCardData>(source) == Json.decodeFromString<BankCardData>(target)
            ItemType.DOCUMENT -> Json.decodeFromString<DocumentData>(source) == Json.decodeFromString<DocumentData>(target)
            ItemType.BILLING_ADDRESS -> Json.decodeFromString<BillingAddressData>(source) == Json.decodeFromString<BillingAddressData>(target)
            ItemType.PAYMENT_ACCOUNT -> Json.decodeFromString<PaymentAccountData>(source) == Json.decodeFromString<PaymentAccountData>(target)
            ItemType.PASSWORD -> false
        }
    } catch (_: SerializationException) { false }
}
