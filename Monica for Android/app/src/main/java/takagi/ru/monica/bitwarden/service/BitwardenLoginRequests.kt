package takagi.ru.monica.bitwarden.service

import java.io.IOException
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Base64
import javax.crypto.Cipher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okio.BufferedSink
import takagi.ru.monica.bitwarden.api.BitwardenVaultApi
import takagi.ru.monica.bitwarden.crypto.BitwardenAccountFingerprint
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey

internal data class LoginRequest(
    val id: String, val deviceId: String?, val device: String, val ip: String,
    val createdAt: Long, val publicKey: String, val phrase: String,
    val owner: String, val vaultId: Long, val generation: Long, val appGeneration: Long,
) {
    val expiresAt get() = createdAt + 15 * 60_000L
    override fun toString() = "LoginRequest(redacted)"
}

internal class LoginRequestChanged : IOException()
internal class LoginAnswerUnconfirmed : IOException()

/** Account-scoped requests. Re-read before both decisions; never substitute a new recipient. */
internal class BitwardenLoginRequests(
    private val api: BitwardenVaultApi, private val authorization: String, private val vaultId: Long,
    private val generation: Long, private val appGeneration: Long, private val email: String,
    private val deviceId: String, private val words: List<String>, private val current: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private fun JsonObject.field(name: String): JsonElement? {
        val matches = entries.filter { it.key.equals(name, true) }
        require(matches.size <= 1)
        return matches.singleOrNull()?.value?.takeUnless { it is JsonNull }
    }

    private fun JsonObject.string(name: String, limit: Int): String? = field(name)?.jsonPrimitive?.let {
        require(it.isString && it.content.length <= limit)
        it.content.takeIf(String::isNotBlank)
    }

    private class Candidate(val raw: JsonObject, val id: String, val device: String?, val created: Long)

    suspend fun pending(): List<LoginRequest> {
        check(current())
        var response = api.pendingLogins(authorization)
        if (response.code() in listOf(400, 404)) {
            response.errorBody()?.close()
            check(current())
            response = api.allLogins(authorization)
        }
        response.errorBody()?.close()
        check(current() && response.isSuccessful)
        val root = requireNotNull(response.body())
        check(root.field("continuationToken") == null)
        val rows = requireNotNull(root.field("data")).jsonArray
        require(rows.size <= 4096)
        val candidates = rows.map { element ->
            val raw = element.jsonObject
            val id = requireNotNull(raw.string("id", 128))
            require(ID.matches(id))
            val created = Instant.parse(requireNotNull(raw.string("creationDate", 64))).toEpochMilli()
            require(created > 0 && created < Long.MAX_VALUE - 900_000)
            Candidate(raw, id, raw.string("requestDeviceIdentifier", 256), created)
        }
        require(candidates.distinctBy { it.id }.size == candidates.size)
        val at = now()
        // Group before filtering: an answered or malformed newer attempt retires the old one.
        return candidates.groupBy { it.device?.let { d -> "device:$d" } ?: "id:${it.id}" }.values.mapNotNull { group ->
            val latest = group.maxOf { it.created }
            val row = group.singleOrNull { it.created == latest } ?: return@mapNotNull null
            val raw = row.raw
            if (row.device == deviceId || latest > at + 30_000 || at >= latest + 900_000 ||
                raw.field("responseDate") != null || raw.field("requestApproved")?.let { it != JsonPrimitive(false) } == true ||
                raw.string("key", 4096) != null || raw.string("masterPasswordHash", 4096) != null) return@mapNotNull null
            val encoded = raw.string("publicKey", 1024) ?: return@mapNotNull null
            val phrase = try {
                val bytes = Base64.getDecoder().decode(encoded)
                val rsa = rsaKey(bytes)
                require(rsa.encoded.contentEquals(bytes))
                BitwardenAccountFingerprint.loginPhrase(email, bytes, words)
            } catch (_: Exception) { return@mapNotNull null }
            LoginRequest(row.id, row.device, raw.string("requestDeviceType", 96).orEmpty(),
                raw.string("requestIpAddress", 128).orEmpty(), latest, encoded, phrase,
                email, vaultId, generation, appGeneration)
        }.sortedByDescending { it.createdAt }
    }

    suspend fun answer(shown: LoginRequest, approve: Boolean, userKey: SymmetricCryptoKey) {
        if (shown !in pending() || !current() || now() >= shown.expiresAt) throw LoginRequestChanged()
        val envelope = if (approve) {
            val cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-1AndMGF1Padding")
            cipher.init(Cipher.ENCRYPT_MODE, rsaKey(Base64.getDecoder().decode(shown.publicKey)))
            val encoded = userKey.toEncoded()
            try { "4." + Base64.getEncoder().encodeToString(cipher.doFinal(encoded)) }
            finally { encoded.fill(0) }
        } else ""
        val json = buildJsonObject {
            put("deviceIdentifier", deviceId)
            put("key", envelope)
            put("requestApproved", approve)
        }.toString().toByteArray()
        val job = currentCoroutineContext()
        val body = object : RequestBody() {
            override fun contentType() = "application/json; charset=utf-8".toMediaType()
            override fun contentLength() = json.size.toLong()
            override fun isOneShot() = true
            override fun writeTo(sink: BufferedSink) {
                if (!job.isActive || !runCatching(current).getOrDefault(false) || now() >= shown.expiresAt) throw LoginRequestChanged()
                sink.write(json)
            }
        }
        job.ensureActive()
        if (!current() || now() >= shown.expiresAt) throw LoginRequestChanged()
        try {
            val result = api.answerLogin(authorization, shown.id, body)
            result.errorBody()?.close()
            if (!result.isSuccessful) throw LoginAnswerUnconfirmed()
        } catch (e: LoginRequestChanged) { throw e }
        catch (_: IOException) { throw LoginAnswerUnconfirmed() }
        check(current())
    }

    private fun rsaKey(bytes: ByteArray): RSAPublicKey {
        val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(bytes)) as RSAPublicKey
        require(key.modulus.bitLength() == 2048 && key.publicExponent == java.math.BigInteger.valueOf(65537))
        return key
    }

    private companion object { val ID = Regex("[a-zA-Z0-9_-]{1,128}") }
}
