package takagi.ru.monica.cloud.data

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import takagi.ru.monica.data.PasswordDatabase

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class MonicaCloudSchemaMigrationTest {
    @Test
    fun migration89To90CreatesTablesAndIndexIdempotently() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(RuntimeEnvironment.getApplication())
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(89) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            PasswordDatabase.MIGRATION_89_90.migrate(db)
            PasswordDatabase.MIGRATION_89_90.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }
            assertTrue("monica_cloud_links" in tables)
            assertTrue("monica_cloud_payload_extras" in tables)

            val indexes = db.query("SELECT name FROM sqlite_master WHERE type = 'index'").use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }
            assertTrue("index_monica_cloud_links_object_type_local_id" in indexes)
        } finally {
            helper.close()
        }
    }

    @Test
    fun roomDaoRoundTripsLinksAndPayloadExtrasWithoutIdCollision() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            PasswordDatabase::class.java,
        ).build()
        try {
            val dao = db.monicaCloudDao()
            val passwordLink = MonicaCloudLinkEntity(
                objectType = MonicaCloudLinkEntity.TYPE_PASSWORD,
                cloudId = "cloud-pwd-1",
                localId = 1L,
                revision = "2026-12-26T00:00:00.123456Z",
                contentHash = "abc",
                isTrashed = false,
                itemKeyEnc = "1.iv.cipher",
            )
            val secureLink = MonicaCloudLinkEntity(
                objectType = MonicaCloudLinkEntity.TYPE_SECURE_ITEM,
                cloudId = "cloud-sec-1",
                localId = 1L,
                revision = "2026-12-26T00:00:01.000000Z",
                contentHash = "def",
                isTrashed = true,
                itemKeyEnc = null,
            )

            dao.upsertLinks(listOf(passwordLink, secureLink))
            assertEquals(passwordLink, dao.getLinkByCloudId(MonicaCloudLinkEntity.TYPE_PASSWORD, "cloud-pwd-1"))
            assertEquals(secureLink, dao.getLinkByLocalId(MonicaCloudLinkEntity.TYPE_SECURE_ITEM, 1L))
            assertEquals(1, dao.getLinksByType(MonicaCloudLinkEntity.TYPE_PASSWORD).size)
            assertEquals(2, dao.getAllLinks().size)

            val extras = MonicaCloudPayloadExtrasEntity(
                objectType = MonicaCloudLinkEntity.TYPE_PASSKEY,
                localId = 1L,
                extrasJson = """{"futureField":true}""",
            )
            dao.upsertExtras(extras)
            assertEquals(extras, dao.getExtras(MonicaCloudLinkEntity.TYPE_PASSKEY, 1L))
            assertNull(dao.getExtras(MonicaCloudLinkEntity.TYPE_PASSWORD, 1L))

            dao.deleteLinkByLocalId(MonicaCloudLinkEntity.TYPE_PASSWORD, 1L)
            assertNull(dao.getLinkByCloudId(MonicaCloudLinkEntity.TYPE_PASSWORD, "cloud-pwd-1"))
            dao.clearLinks()
            dao.clearExtras()
            assertTrue(dao.getAllLinks().isEmpty())
            assertNull(dao.getExtras(MonicaCloudLinkEntity.TYPE_PASSKEY, 1L))
        } finally {
            db.close()
        }
    }
}
