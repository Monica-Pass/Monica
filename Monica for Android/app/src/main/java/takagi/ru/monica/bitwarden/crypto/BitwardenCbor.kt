package takagi.ru.monica.bitwarden.crypto

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Bounded CBOR subset used by Bitwarden COSE and vault documents. No tags, indefinite lengths,
 * duplicate keys, lossy UTF-8, floating point coercion or ignored trailing bytes are accepted. */
internal object BitwardenCbor {
    const val MAX_BYTES = 1024 * 1024
    private const val MAX_DEPTH = 24
    private const val MAX_NODES = 32768

    fun decode(bytes: ByteArray): Any? {
        require(bytes.size <= MAX_BYTES) { "CBOR exceeds limit" }
        return Reader(bytes).run {
            val value = read(0)
            if (position != bytes.size) { wipe(value); throw IllegalArgumentException("Trailing CBOR data") }
            value
        }
    }

    private class Buffer : ByteArrayOutputStream() {
        override fun write(value: Int) { require(count < MAX_BYTES) { "CBOR exceeds limit" }; super.write(value) }
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            require(length <= MAX_BYTES - count) { "CBOR exceeds limit" }
            super.write(bytes, offset, length)
        }
        override fun close() { buf.fill(0); super.close() }
    }

    fun encode(value: Any?): ByteArray = Buffer().use { out ->
        var nodes = 0
        fun head(major: Int, number: Long) {
            require(number >= 0)
            val count = when { number < 24 -> 0; number <= 255 -> 1; number <= 65535 -> 2; number <= 0xffffffffL -> 4; else -> 8 }
            out.write((major shl 5) or when (count) { 0 -> number.toInt(); 1 -> 24; 2 -> 25; 4 -> 26; else -> 27 })
            for (i in count - 1 downTo 0) out.write((number ushr (i * 8)).toInt() and 255)
        }
        fun write(item: Any?, depth: Int) {
            require(depth <= MAX_DEPTH && ++nodes <= MAX_NODES) { "CBOR complexity exceeds limit" }
            when (item) {
                null -> out.write(0xf6)
                is Boolean -> out.write(if (item) 0xf5 else 0xf4)
                is Int -> write(item.toLong(), depth)
                is Long -> if (item >= 0) head(0, item) else head(1, -(item + 1))
                is ByteArray -> { head(2, item.size.toLong()); out.write(item) }
                is String -> {
                    require(item.length <= MAX_BYTES) { "CBOR exceeds limit" }
                    item.toByteArray(Charsets.UTF_8).let { bytes ->
                    try { head(3, bytes.size.toLong()); out.write(bytes) } finally { bytes.fill(0) }
                    }
                }
                is List<*> -> { head(4, item.size.toLong()); item.forEach { write(it, depth + 1) } }
                is Map<*, *> -> {
                    head(5, item.size.toLong())
                    item.forEach { (key, entry) ->
                        require(key is Long || key is String) { "Unsupported CBOR map key" }
                        write(key, depth + 1); write(entry, depth + 1)
                    }
                }
                else -> error("Unsupported CBOR value")
            }
            require(out.size() <= MAX_BYTES) { "CBOR exceeds limit" }
        }
        write(value, 0)
        out.toByteArray()
    }

    fun wipe(value: Any?) {
        when (value) {
            is ByteArray -> value.fill(0)
            is List<*> -> value.forEach(::wipe)
            is Map<*, *> -> value.values.forEach(::wipe)
        }
    }

    private class Reader(val bytes: ByteArray) {
        var position = 0
        var nodes = 0
        fun byte(): Int {
            require(position < bytes.size) { "Truncated CBOR" }
            return bytes[position++].toInt() and 255
        }
        fun number(info: Int): Long {
            if (info < 24) return info.toLong()
            val count = when (info) { 24 -> 1; 25 -> 2; 26 -> 4; 27 -> 8; else -> error("Unsupported CBOR length") }
            require(count <= bytes.size - position) { "Truncated CBOR" }
            var result = 0L
            repeat(count) {
                val next = byte()
                require(it != 0 || count != 8 || next < 128) { "CBOR integer exceeds supported range" }
                result = (result shl 8) or next.toLong()
            }
            return result
        }
        fun read(depth: Int): Any? {
            require(depth <= MAX_DEPTH && ++nodes <= MAX_NODES) { "CBOR complexity exceeds limit" }
            val initial = byte()
            val major = initial ushr 5
            val info = initial and 31
            if (major == 7) return when (info) { 20 -> false; 21 -> true; 22 -> null; else -> error("Unsupported CBOR simple value") }
            require(major in 0..5) { "Unsupported CBOR tag" }
            val size = number(info)
            if (major == 0) return size
            if (major == 1) return -size - 1
            require(size <= bytes.size - position && size <= MAX_BYTES) { "Invalid CBOR length" }
            val count = size.toInt()
            return when (major) {
                2 -> bytes.copyOfRange(position, position + count).also { position += count }
                3 -> Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, position, count)).toString().also { position += count }
                4 -> {
                    require(count <= MAX_NODES - nodes)
                    val list = ArrayList<Any?>(count)
                    try { repeat(count) { list.add(read(depth + 1)) }; list }
                    catch (error: Exception) { wipe(list); throw error }
                }
                5 -> {
                    require(count <= (MAX_NODES - nodes) / 2)
                    val map = linkedMapOf<Any, Any?>()
                    try {
                        repeat(count) {
                            val key = read(depth + 1)
                            if (key !is String && key !is Long) wipe(key)
                            require(key is String || key is Long) { "Unsupported CBOR map key" }
                            require(!map.containsKey(key)) { "Duplicate CBOR map key" }
                            map[key] = read(depth + 1)
                        }
                        map
                    } catch (error: Exception) { wipe(map); throw error }
                }
                else -> error("Unsupported CBOR value")
            }
        }
    }
}
