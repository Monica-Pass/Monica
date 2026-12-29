package takagi.ru.monica.passkey.hardware

import android.content.Context
import android.util.Base64
import androidx.annotation.RequiresApi
import androidx.credentials.provider.CallingAppInfo
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import takagi.ru.monica.passkey.PasskeyBrowserOrigin
import java.net.URI
import java.util.concurrent.TimeUnit

/** Shared web origin checks and hardware/native app association verification. */
object HardwareRequestOrigin {
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(5, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS).callTimeout(8, TimeUnit.SECONDS).build()
    @Volatile private var suffixes: Set<String>? = null

    private fun toAscii(value: String): String {
        val info = android.icu.text.IDNA.Info()
        val result = StringBuilder()
        android.icu.text.IDNA.getUTS46Instance(android.icu.text.IDNA.USE_STD3_RULES or android.icu.text.IDNA.NONTRANSITIONAL_TO_ASCII or
            android.icu.text.IDNA.CHECK_BIDI or android.icu.text.IDNA.CHECK_CONTEXTJ).nameToASCII(value, result, info)
        require(!info.hasErrors()) { "Unsupported IDN" }
        return result.toString().lowercase(java.util.Locale.ROOT)
    }

    fun canonicalHost(value: String): String {
        require(value.isNotEmpty() && value.length <= 253 && value == value.trim() && !value.endsWith('.') && !value.contains(':'))
        val host = toAscii(value)
        require(host.contains('.') && host.split('.').all { it.isNotEmpty() && it.length <= 63 } && !host.all { it.isDigit() || it == '.' })
        return host
    }

    internal fun registrable(host: String, rules: Set<String>): Boolean {
        val labels = host.split('.')
        var suffixCount = 1
        for (i in labels.indices) {
            val part = labels.drop(i).joinToString(".")
            if ("!$part" in rules) return labels.size > labels.size - i - 1
            if (part in rules) suffixCount = maxOf(suffixCount, labels.size - i)
            if (i > 0 && "*.$part" in rules) suffixCount = maxOf(suffixCount, labels.size - i + 1)
        }
        return labels.size > suffixCount
    }

    fun requireWebOrigin(rpId: String, origin: String, rules: Set<String>): String {
        val rp = canonicalHost(rpId)
        require(registrable(rp, rules)) { "RP ID is a public suffix" }
        val (host, webOrigin) = parseWebOrigin(origin)
        require(host == rp || host.endsWith(".$rp")) { "RP ID does not match origin" }
        return webOrigin
    }

    private fun parseWebOrigin(origin: String): Pair<String, String> {
        val uri = try {
            URI(origin)
        } catch (e: java.net.URISyntaxException) {
            throw IllegalArgumentException("Malformed web origin", e)
        }
        require(uri.port in -1..65535 && uri.rawAuthority?.endsWith(':') == false) { "Invalid origin port" }
        require(uri.scheme == "https" && uri.userInfo == null && uri.query == null && uri.fragment == null &&
            (uri.path.isNullOrEmpty() || uri.path == "/")) { "Untrusted origin" }
        val host = canonicalHost(uri.host ?: error("Missing origin host"))
        val port = if (uri.port == -1 || uri.port == 443) "" else ":${uri.port}"
        return host to "https://$host$port"
    }

    /** A request field may confirm a verified origin, but cannot establish one. */
    internal fun matchesRequestOrigin(request: JSONObject, verified: String): Boolean {
        if (!request.has("origin")) return true
        val supplied = request.opt("origin") as? String ?: return false
        if (verified.startsWith("android:apk-key-hash:")) return supplied == verified
        return runCatching { parseWebOrigin(supplied).second == verified }.getOrDefault(false)
    }

    internal fun publicSuffixRules(context: Context): Set<String> =
        suffixes ?: synchronized(this) {
            suffixes ?: context.assets.open("hardware_passkey_public_suffix_list.dat").bufferedReader().useLines { lines ->
                lines.map(String::trim).filter { it.isNotEmpty() && !it.startsWith("//") }.mapNotNull { rule ->
                    val prefix = when { rule.startsWith("!") -> "!"; rule.startsWith("*.") -> "*."; else -> "" }
                    // Older Android ICU releases cannot represent every new IDN rule. Those
                    // domains also fail canonicalHost validation; unrelated RPs remain usable.
                    runCatching { prefix + toAscii(rule.removePrefix(prefix)) }.getOrNull()
                }.toSet()
            }.also { suffixes = it }
        }

    @RequiresApi(34)
    fun resolve(
        context: Context,
        caller: CallingAppInfo,
        rpId: String,
        suppliedHash: ByteArray?,
        requireLoginDelegation: Boolean = false,
        trustScope: PasskeyBrowserOrigin.Scope = PasskeyBrowserOrigin.Scope.HARDWARE,
    ): String {
        val rules = publicSuffixRules(context)
        val rp = try {
            canonicalHost(rpId)
        } catch (e: IllegalArgumentException) {
            throw HardwareRequestException(HardwareRequestFailure.INVALID_REQUEST)
        }
        if (!registrable(rp, rules)) throw HardwareRequestException(HardwareRequestFailure.INVALID_REQUEST)
        if (caller.isOriginPopulated()) {
            val origin = PasskeyBrowserOrigin.read(context, caller, trustScope)
                ?: throw HardwareRequestException(HardwareRequestFailure.BROWSER_NOT_TRUSTED)
            require(suppliedHash == null || suppliedHash.size == 32) { "Invalid client data hash" }
            return try {
                requireWebOrigin(rp, origin, rules)
            } catch (e: IllegalArgumentException) {
                throw HardwareRequestException(HardwareRequestFailure.ORIGIN_MISMATCH)
            }
        }
        require(suppliedHash == null) { "Client data hash requires a trusted browser" }
        val cert = caller.signingInfo.apkContentsSigners.singleOrNull()?.toByteArray()
            ?: throw HardwareRequestException(HardwareRequestFailure.APP_NOT_ASSOCIATED)
        val hash = HardwarePin.sha(cert)
        val fingerprint = hash.joinToString(":") { "%02X".format(it) }
        try {
            client.newCall(Request.Builder().url("https://$rp/.well-known/assetlinks.json").build()).execute().use { response ->
                require(response.isSuccessful) { "App association unavailable" }
                val body = response.body ?: error("Empty app association")
                require(body.contentLength() <= 262144) { "App association too large" }
                val output = java.io.ByteArrayOutputStream()
                val input = body.byteStream()
                val buffer = ByteArray(4096)
                while (output.size() <= 262144) {
                    val read = input.read(buffer, 0, minOf(buffer.size, 262145 - output.size()))
                    if (read < 0) break
                    output.write(buffer, 0, read)
                }
                val bytes = output.toByteArray()
                require(bytes.size <= 262144)
                require(associated(JSONArray(String(bytes, Charsets.UTF_8)), caller.packageName, fingerprint, requireLoginDelegation)) { "App not associated with RP" }
            }
        } catch (cancelled: java.util.concurrent.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            throw HardwareRequestException(HardwareRequestFailure.APP_NOT_ASSOCIATED)
        }
        return "android:apk-key-hash:" + Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    internal fun associated(statements: JSONArray, packageName: String, fingerprint: String, requireLoginDelegation: Boolean = false): Boolean =
        (0 until statements.length()).any { index ->
            val statement = statements.optJSONObject(index) ?: return@any false
            val target = statement.optJSONObject("target") ?: return@any false
            val relation = statement.optJSONArray("relation") ?: return@any false
            val hashes = target.optJSONArray("sha256_cert_fingerprints") ?: return@any false
            target.optString("namespace") == "android_app" && target.optString("package_name") == packageName &&
                (0 until relation.length()).any { relation.optString(it) == "delegate_permission/common.get_login_creds" ||
                    (!requireLoginDelegation && relation.optString(it) == "delegate_permission/common.handle_all_urls") } &&
                (0 until hashes.length()).any { hashes.optString(it).equals(fingerprint, ignoreCase = true) }
        }
}
