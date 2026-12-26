package takagi.ru.monica.rustcore

import java.io.ByteArrayOutputStream
import okio.utf8Size
import takagi.ru.monica.data.PasswordEntry

/**
 * Single-batch JNI facade for secret-free password-list metadata.
 *
 * The native boundary deliberately excludes PasswordEntry.password and every other
 * sensitive credential value. If the native library is unavailable or rejects a
 * batch, callers get null and must keep the Kotlin/Room fallback path.
 */
object RustPasswordListCore {
    /** Search metadata only; the keyboard keeps credentials outside the native batch. */
    data class SearchRow(
        val title: String,
        val username: String,
        val website: String,
        val appName: String,
        val packageName: String,
        val extraFields: List<String> = emptyList(),
    )

    class PreparedSearch internal constructor(
        internal val bytes: ByteArray,
        internal val count: Int,
        internal val nativeEligible: Boolean = true,
    )

    fun prepareSearch(rows: List<SearchRow>): PreparedSearch = prepareSearch(rows.size, rows::get)

    // UTF-8 encoders replace isolated UTF-16 surrogates, which can turn a literal search
    // into a match for a different field. Leave those snapshots and queries to Kotlin.
    private fun searchBytes(value: String, remaining: Int = MAX_SEARCH_BYTES): ByteArray? {
        if (value.length > remaining) return null
        if (value.length > remaining / 3 && value.utf8Size() > remaining) return null
        var index = 0
        while (index < value.length) {
            val char = value[index++]
            if (!char.isSurrogate()) continue
            if (!char.isHighSurrogate() || index == value.length || !value[index].isLowSurrogate()) return null
            index++
        }
        return value.toByteArray(Charsets.UTF_8)
    }

    internal fun prepareSearch(count: Int, rowAt: (Int) -> SearchRow): PreparedSearch {
        fun fallback() = PreparedSearch(ByteArray(0), count, false)
        // MPF2 needs an 8-byte header, a field count and at least five lengths per row.
        if (count !in 0..(MAX_SEARCH_BYTES - 8) / 24) return fallback()
        val output = SearchFrame(count)
        output.putInt(METADATA_BATCH_MAGIC_V2)
        output.putInt(count)
        for (index in 0 until count) {
            val row = rowAt(index)
            if (row.extraFields.size > MAX_SEARCH_FIELDS - 5) return fallback()
            if (!output.putInt(5 + row.extraFields.size) || !output.putText(row.title) ||
                !output.putText(row.username) || !output.putText(row.website) ||
                !output.putText(row.appName) || !output.putText(row.packageName)) return fallback()
            for (extra in row.extraFields) if (!output.putText(extra)) return fallback()
        }
        return PreparedSearch(output.finish(), count)
    }

    // Pack directly into the JNI frame. The writer is confined to one preparation job.
    private class SearchFrame(rows: Int) {
        private var bytes = ByteArray(8 + rows.coerceAtMost(16_384) * 96)
        private var end = 0

        private fun reserve(length: Int): Boolean {
            if (length > MAX_SEARCH_BYTES - end) return false
            if (end + length > bytes.size) {
                bytes = bytes.copyOf(maxOf(end + length, bytes.size * 2).coerceAtMost(MAX_SEARCH_BYTES))
            }
            return true
        }

        fun putInt(value: Int): Boolean {
            if (!reserve(4)) return false
            bytes[end++] = value.toByte()
            bytes[end++] = (value ushr 8).toByte()
            bytes[end++] = (value ushr 16).toByte()
            bytes[end++] = (value ushr 24).toByte()
            return true
        }

        fun putText(value: String): Boolean {
            if (value.isEmpty()) return putInt(0)
            val text = searchBytes(value, MAX_SEARCH_BYTES - end - 4) ?: return false
            if (!putInt(text.size) || !reserve(text.size)) return false
            text.copyInto(bytes, end)
            end += text.size
            return true
        }

        fun finish(): ByteArray = if (end == bytes.size) bytes else bytes.copyOf(end)
    }

    fun filterIndices(prepared: PreparedSearch, query: String): IntArray? {
        if (query.isBlank()) return IntArray(prepared.count) { it }
        if (!prepared.nativeEligible || !ensureLoaded()) return null
        val indices = runCatching { nativeFilterIndices(prepared.bytes, query) }.getOrNull() ?: return null
        return indices.takeIf { values -> values.all { it in 0 until prepared.count } }
    }

    /** Both the prepared fields and whitespace-delimited terms use the IME's Locale.ROOT normalization. */
    internal fun filterImeTerms(prepared: PreparedSearch, terms: List<String>): IntArray? {
        if (!prepared.nativeEligible || terms.size !in 1..64 || !ensureLoaded()) return null
        if (terms.any { it.isEmpty() || ' ' in it }) return null
        val query = searchBytes(terms.joinToString(" ")) ?: return null
        val indices = runCatching { nativeFilterImeTerms(prepared.bytes, query) }.getOrNull() ?: return null
        var previous = -1
        for (index in indices) {
            if (index <= previous || index >= prepared.count) return null
            previous = index
        }
        return indices
    }

    /** Searches Kotlin-normalized fields without applying a second locale transform in Rust. */
    internal fun filterNormalized(prepared: PreparedSearch, query: String): IntArray? {
        if (query.isEmpty() || !prepared.nativeEligible || !ensureLoaded()) return null
        val encoded = searchBytes(query) ?: return null
        val indices = runCatching { nativeFilterNormalized(prepared.bytes, encoded) }.getOrNull() ?: return null
        var previous = -1
        for (index in indices) {
            if (index <= previous || index >= prepared.count) return null
            previous = index
        }
        return indices
    }

    private const val METADATA_BATCH_MAGIC = 0x3146504D
    private const val METADATA_BATCH_MAGIC_V2 = 0x3246504D // "MPF2" as little-endian u32.
    private const val MAX_SEARCH_FIELDS = 256
    private const val MAX_SEARCH_BYTES = 64 * 1024 * 1024

    @Volatile
    private var loadAttempted = false

    @Volatile
    private var nativeAvailable = false

    private fun ensureLoaded(): Boolean {
        if (!loadAttempted) {
            synchronized(this) {
                if (!loadAttempted) {
                    nativeAvailable = runCatching {
                        System.loadLibrary("monica_rust_jni")
                        nativeSelfTest()
                    }.getOrDefault(false)
                    loadAttempted = true
                }
            }
        }
        return nativeAvailable
    }

    fun filterEntries(entries: List<PasswordEntry>, query: String): List<PasswordEntry>? {
        if (entries.isEmpty()) return emptyList()

        // The initial password screen normally has no search term. Returning the
        // existing list here deliberately avoids loading the JNI library during
        // cold start; native code is loaded only once the user actually searches.
        if (query.isBlank()) return entries
        if (!ensureLoaded()) return null

        // Pack all searchable, non-secret metadata into one versioned UTF-8 frame.
        // JNI now crosses the Java/native boundary once for the whole list instead
        // of retrieving five Java String objects for every password row.
        val metadata = encodeMetadata(entries)
        val selectedIndices = runCatching {
            nativeFilterIndices(metadata = metadata, query = query)
        }.getOrNull() ?: return null

        return buildList(selectedIndices.size) {
            for (index in selectedIndices) {
                if (index in entries.indices) {
                    add(entries[index])
                }
            }
        }
    }

    private fun encodeMetadata(entries: List<PasswordEntry>): ByteArray {
        // Cap only the pre-allocation hint; ByteArrayOutputStream still grows for
        // larger lists and no entry/functionality is truncated.
        val initialCapacity = 8 + entries.size.coerceAtMost(2048) * 96
        val output = ByteArrayOutputStream(initialCapacity)
        writeIntLe(output, METADATA_BATCH_MAGIC)
        writeIntLe(output, entries.size)

        for (entry in entries) {
            writeUtf8(output, entry.title)
            writeUtf8(output, entry.username)
            writeUtf8(output, entry.website)
            writeUtf8(output, entry.appName)
            writeUtf8(output, entry.appPackageName)
        }
        return output.toByteArray()
    }

    private fun writeUtf8(output: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeIntLe(output, bytes.size)
        output.write(bytes)
    }

    private fun writeIntLe(output: ByteArrayOutputStream, value: Int) {
        output.write(value and 0xff)
        output.write((value ushr 8) and 0xff)
        output.write((value ushr 16) and 0xff)
        output.write((value ushr 24) and 0xff)
    }

    fun diagnosticLabel(): String = if (!ensureLoaded()) {
        "Rust core unavailable"
    } else {
        runCatching { nativeVersion() }.getOrDefault("Rust core loaded")
    }

    @JvmStatic
    private external fun nativeVersion(): String

    @JvmStatic
    private external fun nativeSelfTest(): Boolean

    @JvmStatic
    private external fun nativeFilterImeTerms(metadata: ByteArray, terms: ByteArray): IntArray?

    @JvmStatic
    private external fun nativeFilterNormalized(metadata: ByteArray, query: ByteArray): IntArray?

    @JvmStatic
    private external fun nativeFilterIndices(
        metadata: ByteArray,
        query: String,
    ): IntArray?
}
