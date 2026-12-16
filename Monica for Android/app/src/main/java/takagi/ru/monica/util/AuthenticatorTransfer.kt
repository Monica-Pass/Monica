package takagi.ru.monica.util

import takagi.ru.monica.data.model.OtpType
import takagi.ru.monica.data.model.TotpData
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64

internal class GoogleMigrationBatch {
    private val pages = mutableMapOf<Int, TotpUriParser.MigrationPage>()
    val received get() = pages.size
    val size get() = pages.values.firstOrNull()?.size ?: 0

    fun accept(uri: String): List<TotpParseResult>? {
        val page = TotpUriParser.migrationPage(uri)
        val first = pages.values.firstOrNull()
        require(first == null || (page.id == first.id && page.size == first.size))
        val previous = pages[page.index]
        require(previous == null || previous.items == page.items)
        pages[page.index] = page
        return if (received == size) (0 until size).flatMap { pages.getValue(it).items } else null
    }
}

internal object AuthenticatorTransfer {
    private const val prefix = "otpauth-migration://offline?data="
    // QR version 40-M carries 2331 bytes. Budget for the largest page metadata before splitting.
    private const val maxUri = 2300
    private val algorithms = mapOf("SHA1" to 1, "SHA256" to 2, "SHA512" to 3)

    fun supportsGoogle(item: TotpData): Boolean =
        (item.otpType == OtpType.HOTP || (item.otpType == OtpType.TOTP && item.period == 30)) &&
            item.digits in listOf(6, 8) && item.algorithm in algorithms && item.counter >= 0 &&
            (item.issuer.isNotBlank() || item.accountName.isNotBlank())

    private fun secret(item: TotpData): String? =
        TotpDataResolver.normalizeBase32Secret(item.secret).trimEnd('=').takeIf { value ->
            value.isNotEmpty() && value.all { it in 'A'..'Z' || it in '2'..'7' }
        }

    fun csv(items: List<TotpData>): String = buildString {
        fun quote(value: String): String {
            val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
            return "\"" + safe.replace("\"", "\"\"") + "\""
        }
        append("issuer,account,secret,algorithm,digits,period\r\n")
        for (item in items) {
            require(item.otpType == OtpType.TOTP && item.algorithm in algorithms)
            appendLineCsv(quote(item.issuer), quote(item.accountName), requireNotNull(secret(item)), item)
        }
    }

    private fun StringBuilder.appendLineCsv(issuer: String, name: String, key: String, item: TotpData) {
        append(issuer).append(',').append(name).append(',').append(key).append(',')
        append(item.algorithm).append(',').append(item.digits).append(',').append(item.period).append("\r\n")
    }

    class GoogleExport(val pages: List<String>, val count: Int)

    fun googlePages(items: List<TotpData>): GoogleExport {
        val id = SecureRandom().nextInt(Int.MAX_VALUE)
        val groups = mutableListOf<MutableList<ByteArray>>()
        for (item in items) {
            val entry = encodeItem(item) ?: continue
            val current = groups.lastOrNull()
            if (current == null || current.size == 10 || uri(current + entry, 512, 511, id).length > maxUri) {
                if (uri(listOf(entry), 512, 511, id).length > maxUri) continue
                require(groups.size < 512)
                groups.add(mutableListOf(entry))
            } else current.add(entry)
        }
        val pages = groups.mapIndexed { index, group ->
            uri(group, groups.size, index, id).also { require(it.length <= 2331) }
        }
        return GoogleExport(pages, groups.sumOf { it.size })
    }

    private fun encodeItem(item: TotpData): ByteArray? {
        if (!supportsGoogle(item) || item.issuer.length > maxUri || item.accountName.length > maxUri) return null
        val key = secret(item) ?: return null
        // Use the same complete bytes as the displayed OTP, including for legacy unpadded lengths.
        if (key.length.toLong() * 5 / 8 !in 1L..1024L) return null
        val raw = TotpGenerator.decodeBase32(key)
        return try {
            Proto().apply {
                bytes(1, raw)
                bytes(2, (if (item.issuer.isBlank()) item.accountName else item.issuer + ":" + item.accountName).toByteArray())
                if (item.issuer.isNotBlank()) bytes(3, item.issuer.toByteArray())
                number(4, algorithms.getValue(item.algorithm).toLong())
                number(5, if (item.digits == 6) 1 else 2)
                number(6, if (item.otpType == OtpType.HOTP) 1 else 2)
                if (item.otpType == OtpType.HOTP) number(7, item.counter)
            }.toByteArray()
        } finally { raw.fill(0) }
    }

    private fun uri(entries: List<ByteArray>, size: Int, index: Int, id: Int): String {
        val payload = Proto().apply {
            entries.forEach { bytes(1, it) }
            number(2, 1)
            number(3, size.toLong())
            number(4, index.toLong())
            number(5, id.toLong())
        }.toByteArray()
        return prefix + URLEncoder.encode(Base64.getEncoder().encodeToString(payload), "UTF-8")
    }

    private class Proto : ByteArrayOutputStream() {
        private fun variable(value: Long) {
            var next = value
            while (next >= 128) {
                write((next.toInt() and 127) or 128)
                next = next ushr 7
            }
            write(next.toInt())
        }
        fun number(field: Int, value: Long) {
            write(field shl 3)
            variable(value)
        }
        fun bytes(field: Int, value: ByteArray) {
            write((field shl 3) or 2)
            variable(value.size.toLong())
            write(value)
        }
    }
}
