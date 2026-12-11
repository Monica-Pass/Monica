package takagi.ru.monica.bitwarden.service

import kotlinx.coroutines.CancellationException
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey

/** Only schema paths and fixed categories are diagnostic data; never include field names/values. */
internal class BitwardenCipherFieldException(val fieldPath: String, val category: String) :
    SecurityException("Bitwarden decrypt failed at $fieldPath ($category)")

internal object BitwardenCipherFieldValidator {
    inline fun <T> at(path: String, block: () -> T): T = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: BitwardenCipherFieldException) {
        throw error
    } catch (error: Exception) {
        val category = when {
            error is SecurityException && error.message == "MAC verification failed" -> "MAC"
            error is IllegalArgumentException || error is java.time.format.DateTimeParseException -> "FORMAT"
            else -> "DECRYPT"
        }
        // Deliberately omit the original message/cause: providers may embed user data in them.
        throw BitwardenCipherFieldException(path, category)
    }

    fun validate(cipher: CipherApiResponse, key: SymmetricCryptoKey) {
        fun encrypted(path: String, value: String?) {
            if (!value.isNullOrEmpty()) at(path) { BitwardenCrypto.decryptToString(value, key) }
        }
        // Keep the existing compatibility rule for old plaintext extension metadata.
        fun compatible(path: String, value: String?) {
            val dot = value?.indexOf('.') ?: -1
            if (dot > 0 && value!!.substring(0, dot).all(Char::isDigit)) encrypted(path, value)
        }
        encrypted("name", requireNotNull(cipher.name))
        encrypted("notes", cipher.notes)
        cipher.login?.let { login ->
            encrypted("login.username", login.username)
            encrypted("login.password", login.password)
            encrypted("login.totp", login.totp)
            login.uris.orEmpty().forEachIndexed { i, uri ->
                encrypted("login.uris[$i].uri", uri.uri)
                encrypted("login.uris[$i].uriChecksum", uri.uriChecksum)
            }
            login.fido2Credentials.orEmpty().forEachIndexed { i, credential ->
                listOf("credentialId" to credential.credentialId, "keyType" to credential.keyType,
                    "keyAlgorithm" to credential.keyAlgorithm, "keyCurve" to credential.keyCurve,
                    "keyValue" to credential.keyValue, "rpId" to credential.rpId, "rpName" to credential.rpName,
                    "counter" to credential.counter, "userHandle" to credential.userHandle,
                    "userName" to credential.userName, "userDisplayName" to credential.userDisplayName,
                    "discoverable" to credential.discoverable, "creationDate" to credential.creationDate)
                    .forEach { (name, value) -> compatible("login.fido2Credentials[$i].$name", value) }
            }
        }
        cipher.card?.let { card ->
            listOf("cardholderName" to card.cardholderName, "brand" to card.brand, "number" to card.number,
                "expMonth" to card.expMonth, "expYear" to card.expYear, "code" to card.code)
                .forEach { (name, value) -> encrypted("card.$name", value) }
        }
        cipher.identity?.let { identity ->
            listOf("title" to identity.title, "firstName" to identity.firstName, "middleName" to identity.middleName,
                "lastName" to identity.lastName, "address1" to identity.address1, "address2" to identity.address2,
                "address3" to identity.address3, "city" to identity.city, "state" to identity.state,
                "postalCode" to identity.postalCode, "country" to identity.country, "company" to identity.company,
                "email" to identity.email, "phone" to identity.phone, "ssn" to identity.ssn,
                "username" to identity.username, "passportNumber" to identity.passportNumber,
                "licenseNumber" to identity.licenseNumber).forEach { (name, value) -> encrypted("identity.$name", value) }
        }
        cipher.sshKey?.let { ssh ->
            encrypted("sshKey.privateKey", ssh.privateKey)
            encrypted("sshKey.publicKey", ssh.publicKey)
            encrypted("sshKey.keyFingerprint", ssh.keyFingerprint)
        }
        cipher.fields.orEmpty().forEachIndexed { i, field ->
            compatible("fields[$i].name", field.name)
            compatible("fields[$i].value", field.value)
        }
        cipher.attachments.orEmpty().forEachIndexed { i, attachment -> compatible("attachments[$i].fileName", attachment.fileName) }
        at("passwordHistory") { BitwardenPasswordHistory.decode(cipher.passwordHistory, key) }
    }
}
