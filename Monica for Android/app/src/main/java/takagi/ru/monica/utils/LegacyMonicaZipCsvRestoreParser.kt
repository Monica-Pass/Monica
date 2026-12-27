package takagi.ru.monica.utils

import java.io.File
import java.io.IOException
import takagi.ru.monica.R
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.util.CsvRecords
import takagi.ru.monica.util.DataExportImportManager

internal enum class LegacyMonicaSecureCsvRole {
    GENERIC_SECURE,
    NOTES_ONLY,
    TOTP_ONLY,
    CARDS_DOCS_ONLY
}

internal data class LegacyCsvFailure(val record: Int, val type: ItemType?, val reason: String)

internal data class LegacyMonicaCsvParseResult(
    val items: List<DataExportImportManager.ExportItem>,
    val failures: List<LegacyCsvFailure>
)

internal object LegacyMonicaZipCsvRestoreParser {
    private val columns = listOf(
        "ID", "Type", "Title", "Data", "Notes", "IsFavorite", "ImagePaths", "CreatedAt", "UpdatedAt",
        "CategoryId", "KeePassDatabaseId", "KeePassGroupPath", "BitwardenVaultId", "BitwardenFolderId"
    )
    private const val REQUIRED_COLUMNS = 9

    private val optionalIds = intArrayOf(9, 10, 12)

    fun parseSecureItems(
        file: File,
        role: LegacyMonicaSecureCsvRole,
        strings: StringResolver,
        sourceName: String = file.name,
    ): LegacyMonicaCsvParseResult {
        val items = mutableListOf<DataExportImportManager.ExportItem>()
        val failures = mutableListOf<LegacyCsvFailure>()
        val fixedType = when (role) {
            LegacyMonicaSecureCsvRole.NOTES_ONLY -> ItemType.NOTE
            LegacyMonicaSecureCsvRole.TOTP_ONLY -> ItemType.TOTP
            else -> null
        }
        var record = 0
        var width: Int? = null
        fun fail(type: ItemType? = fixedType, reason: String = strings.get(R.string.backup_report_parse_failed, "CSV")) {
            failures += LegacyCsvFailure(record, type, reason)
        }

        CsvRecords.utf8Reader(file.inputStream()).use { reader ->
            while (true) {
                record++
                // Once record boundaries are lost, only the already completed rows are safe to merge.
                val raw = try {
                    CsvRecords.read(reader) ?: break
                } catch (_: IOException) {
                    fail()
                    break
                } catch (_: IllegalArgumentException) {
                    fail()
                    break
                }
                val line = if (record == 1) raw.removePrefix("\uFEFF") else raw
                if (line.isBlank()) continue
                val fields = try {
                    CsvRecords.fields(line, allowQuotePadding = true)
                } catch (_: IllegalArgumentException) {
                    fail()
                    continue
                }
                if (width == null && fields.first().trim().equals("ID", ignoreCase = true)) {
                    if (fields.size !in REQUIRED_COLUMNS..columns.size ||
                        fields.indices.any { !fields[it].trim().equals(columns[it], ignoreCase = true) }
                    ) {
                        fail(null)
                        break
                    }
                    width = fields.size
                    continue
                }

                val type = fixedType ?: SecureItemRestoreTypeResolver.resolve(
                    fields.getOrNull(1), fields.getOrNull(3).orEmpty(), sourceName
                )
                if (fields.size < (width ?: REQUIRED_COLUMNS)) {
                    fail(type, strings.get(R.string.backup_legacy_csv_missing_fields, sourceName, record))
                    continue
                }
                if (fields.size > columns.size || (width != null && fields.size != width)) {
                    fail(type)
                    continue
                }
                if (role == LegacyMonicaSecureCsvRole.CARDS_DOCS_ONLY &&
                    type != ItemType.BANK_CARD && type != ItemType.DOCUMENT
                ) {
                    fail(null, strings.get(R.string.backup_legacy_csv_unrecognized_card, sourceName, record))
                    continue
                }
                val id = fields[0].trim().toLongOrNull()
                val created = fields[7].trim().toLongOrNull()
                val updated = fields[8].trim().toLongOrNull()
                val favorite = fields[5].trim().lowercase().toBooleanStrictOrNull()
                if (type == null || id == null || created == null || updated == null || favorite == null ||
                    fields[3].isBlank() || optionalIds.any { index ->
                        val value = fields.getOrNull(index)?.trim()
                        !value.isNullOrEmpty() && value.toLongOrNull() == null
                    }
                ) {
                    fail(type)
                    continue
                }
                if (width == null) width = fields.size
                items += DataExportImportManager.ExportItem(
                    id = id,
                    itemType = type.name,
                    title = fields[2],
                    itemData = fields[3],
                    notes = fields[4],
                    isFavorite = favorite,
                    imagePaths = fields[6],
                    createdAt = created,
                    updatedAt = updated,
                    categoryId = fields.getOrNull(9)?.trim()?.toLongOrNull(),
                    keepassDatabaseId = fields.getOrNull(10)?.trim()?.toLongOrNull(),
                    keepassGroupPath = fields.getOrNull(11)?.takeIf { it.isNotBlank() },
                    bitwardenVaultId = fields.getOrNull(12)?.trim()?.toLongOrNull(),
                    bitwardenFolderId = fields.getOrNull(13)?.takeIf { it.isNotBlank() }
                )
            }
        }
        if (items.isEmpty() && failures.isEmpty()) fail(null)
        return LegacyMonicaCsvParseResult(items, failures)
    }
}
