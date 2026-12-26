package takagi.ru.monica.data

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.data.model.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.util.TotpGenerator

@RunWith(AndroidJUnit4::class)
class LocalOtpUpgradeIntegrityTest {
    @Test fun schema77UpgradeAndSecondOpenRetainEveryLocalOtpAndPasswordField() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val security = SecurityManager(context)
        val template = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val name = "otp-upgrade-${java.util.UUID.randomUUID()}.db"
        try {
            val samples = OtpType.entries.mapIndexed { index, type ->
                val data = TotpData(secret = "JBSWY3DPEHPK3PXP", issuer = "Upgrade", accountName = "$type",
                    otpType = type, counter = 19, pin = "1234")
                val payload = Json.encodeToString(data)
                SecureItem(id = index + 1L, itemType = ItemType.TOTP, title = "$type",
                    itemData = if (index % 2 == 0) payload else security.encryptDataLegacyCompat(payload))
            } + SecureItem(id = 99, itemType = ItemType.TOTP, title = "trash", itemData = "OLD", isDeleted = true)
            samples.forEach { template.secureItemDao().insertItem(it) }
            val password = PasswordEntry(id = 55, title = "bound", username = "alice", website = "", password = "ciphertext-unchanged",
                authenticatorKey = security.encryptDataLegacyCompat("JBSWY3DPEHPK3PXP"))
            template.passwordEntryDao().insert(password)
            template.customFieldDao().insert(CustomField(entryId = 55, title = "Recovery", value = "synthetic recovery"))
            val fields = template.customFieldDao().getFieldsByEntryIdSync(55)
            val source = template.openHelper.writableDatabase
            // Reconstruct the pre-78 columns from the frozen fixture, independent of today's Room DDL.
            val laterColumns = mapOf(
                "local_keepass_databases" to listOf("key_file_internal_path", "key_file_name", "key_file_fingerprint"),
                "password_entries" to listOf("password_group_id"),
                "passkeys" to listOf("backup_eligible", "backup_state"),
                "secure_items" to listOf("isArchived", "archivedAt", "bitwarden_archive_intent"),
                "bitwarden_sends" to listOf("auth_type", "recipient_emails", "encrypted_cache", "cache_version"),
                "bitwarden_vaults" to listOf("environment_preset", "web_vault_url", "notifications_url", "transport_revision", "transport_secret_ref"),
            )
            val laterObjects = listOf("room_master_table", "key_file_fingerprint` ON", "bitwarden_cipher_sources",
                "bitwarden_password_history_states", "single_vault_dedup_recovery", "timeline_events", "timeline_targets")
            val schema = InstrumentationRegistry.getInstrumentation().context.assets.open("compat/schema86.sql")
                .bufferedReader().use { it.readLines() }
                .filter { line -> line.startsWith("CREATE ") && laterObjects.none { it in line } }
                .map { line ->
                    val table = line.substringAfter('`').substringBefore('`')
                    laterColumns[table].orEmpty().fold(line) { sql, column ->
                        sql.replace(Regex(", `$column` [^,)]*"), "")
                    }
                }
            val helper = FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name).callback(object : SupportSQLiteOpenHelper.Callback(77) {
                    override fun onCreate(db: SupportSQLiteDatabase) { schema.forEach(db::execSQL) }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }).build())
            try {
                val old = helper.writableDatabase
                for (table in listOf("password_entries", "secure_items", "custom_fields")) {
                    val columns = old.query("SELECT * FROM $table LIMIT 0").use { it.columnNames.joinToString { name -> "`$name`" } }
                    source.query("SELECT $columns FROM $table").use { c ->
                        val sql = "INSERT INTO $table (${c.columnNames.joinToString { "`$it`" }}) VALUES (${c.columnNames.joinToString { "?" }})"
                        while (c.moveToNext()) {
                            val args = Array<Any?>(c.columnCount) { i -> when (c.getType(i)) {
                                android.database.Cursor.FIELD_TYPE_NULL -> null
                                android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                                android.database.Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                                android.database.Cursor.FIELD_TYPE_BLOB -> c.getBlob(i)
                                else -> c.getString(i)
                            } }
                            old.execSQL(sql, args)
                        }
                    }
                }
                assertEquals(77, old.version)
            } finally { helper.close() }
            repeat(2) {
                val upgraded = Room.databaseBuilder(context, PasswordDatabase::class.java, name)
                    .addMigrations(
                        PasswordDatabase.MIGRATION_77_78, PasswordDatabase.MIGRATION_78_79,
                        PasswordDatabase.MIGRATION_79_80, PasswordDatabase.MIGRATION_80_81,
                        PasswordDatabase.MIGRATION_81_82, PasswordDatabase.MIGRATION_82_83,
                        PasswordDatabase.MIGRATION_83_84, PasswordDatabase.MIGRATION_84_85,
                        PasswordDatabase.MIGRATION_85_87, PasswordDatabase.MIGRATION_87_88,
                        PasswordDatabase.MIGRATION_88_89, PasswordDatabase.MIGRATION_89_90,
                    ).build()
                try {
                    assertEquals(samples, upgraded.secureItemDao().getItemsByIds(samples.map { it.id }).sortedBy { it.id })
                    assertEquals(password, upgraded.passwordEntryDao().getPasswordEntryById(55))
                    assertEquals(fields, upgraded.customFieldDao().getFieldsByEntryIdSync(55))
                    assertEquals(5, upgraded.secureItemDao().getActiveLocalItemsByTypeSync(ItemType.TOTP).size)
                    for (item in samples.filterNot { it.isDeleted }) {
                        val parsed = requireNotNull(TotpDataResolver.parseStoredItemData(item.itemData,
                            decryptIfNeeded = security::decryptDataIfMonicaCiphertext))
                        assertTrue(TotpGenerator.generateOtp(parsed, currentSeconds = 1_700_000_000).isNotEmpty())
                    }
                    assertEquals(source.version, upgraded.openHelper.writableDatabase.version)
                } finally { upgraded.close() }
            }
        } finally { template.close(); context.deleteDatabase(name) }
    }
}
