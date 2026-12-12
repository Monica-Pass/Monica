package takagi.ru.monica.keepass

import kotlinx.serialization.json.Json
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.BillingAddressData
import takagi.ru.monica.data.model.DocumentData
import takagi.ru.monica.data.model.NoteData
import takagi.ru.monica.data.model.PaymentAccountData
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.data.model.OtpType

/** A marker alone never makes an entry a usable specialized projection. */
internal data class KeePassSecureItemPayload(val type: ItemType, val data: String) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun resolve(
            typeName: String,
            raw: String,
            standardTotp: TotpData?,
            rebuild: (ItemType) -> String?
        ): KeePassSecureItemPayload? {
            val type = ItemType.entries.firstOrNull { it.name.equals(typeName.trim(), ignoreCase = true) }
                ?.takeUnless { it == ItemType.PASSWORD } ?: return null
            if (type == ItemType.TOTP) {
                val data = resolveTotp(raw, standardTotp) ?: return null
                return KeePassSecureItemPayload(type, json.encodeToString(TotpData.serializer(), data))
            }
            val valid = runCatching {
                when (type) {
                    ItemType.NOTE -> json.decodeFromString<NoteData>(raw)
                    ItemType.BANK_CARD -> json.decodeFromString<BankCardData>(raw)
                    ItemType.DOCUMENT -> json.decodeFromString<DocumentData>(raw)
                    ItemType.BILLING_ADDRESS -> json.decodeFromString<BillingAddressData>(raw)
                    ItemType.PAYMENT_ACCOUNT -> json.decodeFromString<PaymentAccountData>(raw)
                    else -> return null
                }
            }.isSuccess
            val data = if (valid) raw else rebuild(type)?.takeIf(String::isNotBlank) ?: return null
            return KeePassSecureItemPayload(type, data)
        }

        fun resolveTotp(raw: String, standard: TotpData?): TotpData? {
            if (raw.isBlank()) return standard
            val stored = runCatching { json.decodeFromString<TotpData>(raw) }.getOrNull()
                ?.takeIf { it.secret.isNotBlank() } ?: return standard
            if (standard == null) return stored
            // Other KeePass clients edit standard OTP fields without updating Monica's JSON.
            val sameCredential = standard.otpType == stored.otpType && standard.secret == stored.secret
            val sameSteam = sameCredential && standard.otpType == OtpType.STEAM
            // A changed native seed must never reuse the old account's secondary secrets.
            val metadata = if (stored.otpType == OtpType.STEAM && !sameCredential) stored.copy(
                steamFingerprint = "", steamDeviceId = "", steamSerialNumber = "", steamSharedSecretBase64 = "",
                steamRevocationCode = "", steamIdentitySecret = "", steamTokenGid = "", steamRawJson = ""
            ) else stored
            return metadata.copy(
                secret = standard.secret, issuer = standard.issuer, accountName = standard.accountName,
                // The native Steam writer always emits 30s/SHA1, even when an imported
                // record carries historical settings. Keep those settings in the protected
                // metadata without changing the native Steam credential or its generated codes.
                period = if (sameSteam && standard.period == 30) stored.period else standard.period,
                digits = standard.digits,
                algorithm = when {
                    sameCredential && standard.otpType == OtpType.MOTP -> stored.algorithm // motp:// has no algorithm
                    sameSteam && standard.algorithm == "SHA1" -> stored.algorithm
                    else -> standard.algorithm
                },
                otpType = standard.otpType, counter = standard.counter,
                link = standard.link.ifBlank { if (sameCredential) stored.link else "" },
                pin = standard.pin.ifBlank { if (sameCredential) stored.pin else "" }
            )
        }
    }
}
