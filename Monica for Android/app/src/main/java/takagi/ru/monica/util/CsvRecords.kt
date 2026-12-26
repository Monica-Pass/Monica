package takagi.ru.monica.util

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.InputStream
import java.io.InputStreamReader

/** RFC 4180 records; preserve CR/LF, spaces and escaped quotes inside fields. */
internal object CsvRecords {
    internal const val MAX_RECORD_CHARS = 4 * 1024 * 1024

    // A fresh decoder reports malformed or truncated bytes instead of changing credentials.
    fun utf8Reader(input: InputStream): BufferedReader =
        InputStreamReader(input, Charsets.UTF_8.newDecoder()).buffered()

    fun read(reader: BufferedReader): String? {
        val record = StringBuilder()
        var quoted = false
        while (true) {
            val next = reader.read()
            if (next < 0) {
                require(!quoted) { "Unterminated CSV field" }
                return record.toString().takeIf { it.isNotEmpty() }
            }
            val char = next.toChar()
            if (char == '"') quoted = !quoted
            if (!quoted && (char == '\r' || char == '\n')) {
                if (char == '\r') {
                    reader.mark(1)
                    if (reader.read() != '\n'.code) reader.reset()
                }
                return record.toString()
            }
            require(record.length < MAX_RECORD_CHARS) { "CSV record is too large" }
            record.append(char)
        }
    }

    fun fields(record: String, allowQuotePadding: Boolean = false): List<String> {
        if ('"' !in record && '\r' !in record && '\n' !in record) return record.split(',')
        val fields = mutableListOf<String>()
        val value = StringBuilder()
        var quoted = false
        var closedQuote = false
        var index = 0
        while (index < record.length) {
            val char = record[index]
            when {
                quoted && char == '"' && record.getOrNull(index + 1) == '"' -> {
                    value.append('"')
                    index++
                }
                quoted && char == '"' -> { quoted = false; closedQuote = true }
                quoted -> value.append(char)
                char == ',' -> { fields += value.toString(); value.clear(); closedQuote = false }
                // Older password backups can have spaces or tabs outside the quotes.
                // Wait for the opening quote before discarding any leading whitespace.
                char == '"' && !closedQuote -> {
                    require(value.isEmpty() || (allowQuotePadding && value.all { it == ' ' || it == '\t' })) {
                        "Malformed CSV field"
                    }
                    value.clear()
                    quoted = true
                }
                closedQuote && allowQuotePadding && (char == ' ' || char == '\t') -> Unit
                else -> {
                    require(!closedQuote && char != '\r' && char != '\n') { "Malformed CSV field" }
                    value.append(char)
                }
            }
            index++
        }
        require(!quoted) { "Unterminated CSV field" }
        fields += value.toString()
        return fields
    }

    fun writeRow(writer: BufferedWriter, vararg fields: String) {
        fields.forEachIndexed { index, field ->
            if (index > 0) writer.write(",")
            if (field.none { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
                writer.write(field)
            } else {
                writer.write("\"")
                var start = 0
                for (i in field.indices) {
                    if (field[i] != '"') continue
                    writer.write(field, start, i - start + 1)
                    writer.write("\"")
                    start = i + 1
                }
                writer.write(field, start, field.length - start)
                writer.write("\"")
            }
        }
        writer.newLine()
    }
}

/** One reader per import. Only one incomplete record can span blocks. */
internal class CsvRecordStream(private val reader: BufferedReader) : Closeable {
    private val block = CharArray(32 * 1024)
    private val records = iterator {
        var quoted = false
        var afterCr = false
        val partial = StringBuilder()
        while (true) {
            val count = reader.read(block)
            if (count < 0) break
            val ends = kotlinBoundaries(block, count, quoted)
            quoted = ends.last() == 1
            var start = 0
            for (i in ends.indices) {
                val complete = i < ends.lastIndex
                val end = if (complete) ends[i] else count
                if (complete && afterCr && start == end && block[end] == '\n') {
                    afterCr = false
                    start++
                    continue
                }
                val size = end - start
                require(size <= CsvRecords.MAX_RECORD_CHARS - partial.length) { "CSV record is too large" }
                if (!complete) {
                    if (size > 0) {
                        afterCr = false
                        partial.append(block, start, size)
                    }
                    break
                }
                if (partial.isEmpty()) {
                    yield(String(block, start, size))
                } else {
                    yield(partial.append(block, start, size).toString())
                    partial.clear()
                }
                afterCr = block[end] == '\r'
                start = end + 1
            }
        }
        require(!quoted) { "Unterminated CSV field" }
        if (partial.isNotEmpty()) yield(partial.toString())
    }

    fun read(): String? = if (records.hasNext()) records.next() else null

    override fun close() {
        block.fill('\u0000')
        reader.close()
    }

    companion object {
        internal fun kotlinBoundaries(block: CharArray, count: Int, initiallyQuoted: Boolean): IntArray {
            var quoted = initiallyQuoted
            var ends = IntArray(32)
            var size = 0
            for (i in 0 until count) {
                when (block[i]) {
                    '"' -> quoted = !quoted
                    '\r', '\n' -> if (!quoted) {
                        if (size == ends.lastIndex) ends = ends.copyOf(ends.size * 2)
                        ends[size++] = i
                    }
                }
            }
            ends[size] = if (quoted) 1 else 0
            return ends.copyOf(size + 1)
        }
    }
}
