package takagi.ru.monica.attachments

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.security.crypto.MasterKey
import java.io.File
import java.util.Base64
import java.util.Date
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import takagi.ru.monica.attachments.executor.BitwardenAttachmentExecutor
import takagi.ru.monica.attachments.executor.KeePassAttachmentExecutor
import takagi.ru.monica.attachments.executor.LocalAttachmentExecutor
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.attachments.repository.AttachmentRepository
import takagi.ru.monica.attachments.storage.AttachmentKeyVault
import takagi.ru.monica.attachments.storage.AttachmentPreviewCache
import takagi.ru.monica.attachments.storage.AttachmentStorage
import takagi.ru.monica.security.PreparedSecureStore
import takagi.ru.monica.security.SecurePreferencesStore
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.api.CipherCardApiData
import takagi.ru.monica.bitwarden.api.CipherFieldApiData
import takagi.ru.monica.bitwarden.api.CipherIdentityApiData
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.service.CipherSyncProcessor
import takagi.ru.monica.bitwarden.service.CipherSyncResult
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.CardFaceAttachment
import takagi.ru.monica.data.model.CardFaceConfig
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.data.model.CardWalletDataCodec
import takagi.ru.monica.data.model.DocumentData
import takagi.ru.monica.data.model.DocumentType
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.repository.walletFaceAttachment

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = Application::class,
    shadows = [
        CardFaceSyncAndTransferTest.SecureStoreShadow::class,
        CardFaceSyncAndTransferTest.PreparedStoreShadow::class,
        CardFaceSyncAndTransferTest.SecurityShadow::class
    ]
)
class CardFaceSyncAndTransferTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var database: PasswordDatabase
    private var previousDb: PasswordDatabase? = null
    private lateinit var storageDir: File

    @Before
    fun setUp() {
        previousDb = ReflectionHelpers.getStaticField(PasswordDatabase::class.java, "INSTANCE")
        database = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        ReflectionHelpers.setStaticField(PasswordDatabase::class.java, "INSTANCE", database)
        storageDir = File(context.filesDir, "test_card_face_attachments_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        ReflectionHelpers.setStaticField(PasswordDatabase::class.java, "INSTANCE", previousDb)
        storageDir.deleteRecursively()
    }

    @Test
    fun syncCardAndIdentityBackfillExternalCardFaceWhenRevisionDateIsUnchanged() = runBlocking {
        val vault = BitwardenVault(
            id = 1L,
            email = "user@example.com",
            serverUrl = "https://vault.example",
            isLocked = false
        )
        database.bitwardenVaultDao().insert(vault)

        val key = BitwardenCrypto.SymmetricCryptoKey(
            encKey = ByteArray(32) { (it + 1).toByte() },
            macKey = ByteArray(32) { (it + 33).toByte() }
        )
        val revision = "2026-12-20T10:32:38.0000000Z"
        val processor = CipherSyncProcessor(context)

        // 1. Existing BANK_CARD with same revisionDate and cardFace == null (previously dropped)
        val existingCard = SecureItem(
            itemType = ItemType.BANK_CARD,
            title = "BOC",
            itemData = CardWalletDataCodec.encodeBankCardData(
                BankCardData(
                    cardNumber = "621700001234",
                    cardholderName = "Alice",
                    expiryMonth = "12",
                    expiryYear = "2030",
                    cardFace = null
                )
            ),
            bitwardenVaultId = vault.id,
            bitwardenCipherId = "card-cipher-1",
            bitwardenRevisionDate = revision,
            syncStatus = "SYNCED",
            bitwardenLocalModified = false,
            createdAt = Date(),
            updatedAt = Date()
        )
        val cardId = database.secureItemDao().insert(existingCard)
        val cardFaceJson = """{"imageAttachmentName":"boc-front.png","displayMode":"ALL","showBrandIcon":true}"""
        val cardCipher = CipherApiResponse(
            id = "card-cipher-1",
            type = 3,
            name = BitwardenCrypto.encryptString("BOC", key),
            card = CipherCardApiData(
                number = BitwardenCrypto.encryptString("621700001234", key),
                cardholderName = BitwardenCrypto.encryptString("Alice", key)
            ),
            fields = listOf(
                CipherFieldApiData(
                    name = BitwardenCrypto.encryptString("Monica Card Face", key),
                    value = BitwardenCrypto.encryptString(cardFaceJson, key),
                    type = 0
                )
            ),
            revisionDate = revision
        )

        val cardResult = processor.syncCipherFromServer(vault, cardCipher, key)
        assertTrue("Expected card backfill update, got $cardResult", cardResult is CipherSyncResult.Updated)
        val updatedCard = database.secureItemDao().getItemById(cardId)!!
        val parsedCard = CardWalletDataCodec.parseBankCardData(updatedCard.itemData)
        assertEquals("boc-front.png", parsedCard?.cardFace?.imageAttachmentName)
        assertFalse(updatedCard.bitwardenLocalModified)

        // Second sync with same revisionDate and matching cardFace should skip cleanly
        val secondCardResult = processor.syncCipherFromServer(vault, cardCipher, key)
        assertTrue("Expected unchanged skip, got $secondCardResult", secondCardResult is CipherSyncResult.Skipped)

        val changed = cardCipher.copy(fields = listOf(cardCipher.fields!!.single().copy(
            value = BitwardenCrypto.encryptString(cardFaceJson.replace("boc-front.png", "other.png"), key)
        )))
        val dirty = updatedCard.copy(bitwardenLocalModified = true, syncStatus = "PENDING")
        database.secureItemDao().updateItem(dirty)
        assertTrue(processor.syncCipherFromServer(vault, changed, key) is CipherSyncResult.Skipped)
        assertEquals(dirty.itemData, database.secureItemDao().getItemById(cardId)?.itemData)
        database.secureItemDao().updateItem(updatedCard)
        assertTrue(processor.syncCipherFromServer(vault, cardCipher.copy(fields = null), key) is CipherSyncResult.Skipped)
        assertTrue(processor.syncCipherFromServer(vault, changed, key) is CipherSyncResult.Updated)
        val refreshed = requireNotNull(database.secureItemDao().getItemById(cardId))
        assertEquals("other.png", CardWalletDataCodec.parseBankCardData(refreshed.itemData)?.cardFace?.imageAttachmentName)
        val deleted = changed.copy(deletedDate = revision)
        processor.syncCipherFromServer(vault, deleted, key)
        assertTrue(database.secureItemDao().getItemById(cardId)?.isDeleted == true)

        // 2. Existing DOCUMENT with same revisionDate and cardFace == null
        val existingDoc = SecureItem(
            itemType = ItemType.DOCUMENT,
            title = "Passport",
            itemData = CardWalletDataCodec.encodeDocumentData(
                DocumentData(
                    documentType = DocumentType.PASSPORT,
                    documentNumber = "E123456",
                    fullName = "Alice",
                    cardFace = null
                )
            ),
            bitwardenVaultId = vault.id,
            bitwardenCipherId = "doc-cipher-1",
            bitwardenRevisionDate = revision,
            syncStatus = "SYNCED",
            bitwardenLocalModified = false,
            createdAt = Date(),
            updatedAt = Date()
        )
        val docId = database.secureItemDao().insert(existingDoc)
        val docFaceJson = """{"imageAttachmentName":"passport-cover.webp","displayMode":"HIDDEN","showBrandIcon":false}"""
        val docCipher = CipherApiResponse(
            id = "doc-cipher-1",
            type = 4,
            name = BitwardenCrypto.encryptString("Passport", key),
            identity = CipherIdentityApiData(
                passportNumber = BitwardenCrypto.encryptString("E123456", key)
            ),
            fields = listOf(
                CipherFieldApiData(
                    name = BitwardenCrypto.encryptString("Monica Card Face", key),
                    value = BitwardenCrypto.encryptString(docFaceJson, key),
                    type = 0
                )
            ),
            revisionDate = revision
        )

        val docResult = processor.syncCipherFromServer(vault, docCipher, key)
        assertTrue("Expected document backfill update, got $docResult", docResult is CipherSyncResult.Updated)
        val updatedDoc = database.secureItemDao().getItemById(docId)!!
        val parsedDoc = CardWalletDataCodec.parseDocumentData(updatedDoc.itemData)
        assertEquals("passport-cover.webp", parsedDoc?.cardFace?.imageAttachmentName)
        assertEquals(CardFaceDisplayMode.HIDDEN, parsedDoc?.cardFace?.displayMode)
        assertFalse(updatedDoc.bitwardenLocalModified)

        val secondDocResult = processor.syncCipherFromServer(vault, docCipher, key)
        assertTrue("Expected unchanged skip, got $secondDocResult", secondDocResult is CipherSyncResult.Skipped)
    }

    @Test
    fun replacingOrClearingCardFaceDoesNotDeleteExternalAttachmentsAndCrossBackendMoveSucceeds() = runBlocking {
        val managedOld = CardFaceAttachment.fileNameFor("0123456789abcdef")
        val managedNew = CardFaceAttachment.fileNameFor("fedcba9876543210")

        // Policy checks
        assertFalse(shouldCleanupPreviousCardFaceAttachment("cmb-front.png", managedNew, "cmb-front.png", ownerBackendChanged = false))
        assertFalse(shouldCleanupPreviousCardFaceAttachment("cmb-front.png", null, "cmb-front.png", ownerBackendChanged = false))
        assertTrue(shouldCleanupPreviousCardFaceAttachment(managedOld, managedNew, managedOld, ownerBackendChanged = false))
        assertTrue(shouldCleanupPreviousCardFaceAttachment(managedOld, null, managedOld, ownerBackendChanged = false))
        assertTrue(shouldCleanupPreviousCardFaceAttachment("cmb-front.png", "cmb-front.png", "cmb-front.png", ownerBackendChanged = true))

        // End-to-end CardFaceAttachmentManager checks with real AttachmentFacade + Room
        val facade = testFacade()
        val itemRepo = SecureItemRepository(database.secureItemDao())
        val manager = CardFaceAttachmentManager(itemRepo, facade, null)

        val pngBytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        )
        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)

        val cardId = itemRepo.insertItem(
            SecureItem(
                itemType = ItemType.BANK_CARD,
                title = "CMB",
                itemData = CardWalletDataCodec.encodeBankCardData(
                    BankCardData(
                        cardNumber = "622588001234",
                        cardholderName = "Alice",
                        expiryMonth = "08",
                        expiryYear = "2030",
                        cardFace = CardFaceConfig("cmb-front.png")
                    )
                )
            )
        )

        // 1. Saving / moving an external PNG card face must not throw and preserves PNG MIME type
        manager.update(
            secureItemId = cardId,
            config = CardFaceConfig("cmb-front.png"),
            imageBytes = pngBytes,
            previousAttachmentName = null
        ).getOrThrow()

        val savedExternal = facade.list(AttachmentOwner.secureItem(cardId)).single()
        assertEquals("cmb-front.png", savedExternal.fileName)
        assertEquals("image/png", savedExternal.mimeType)

        // 2. Replacing external card face with a managed one keeps the external attachment intact
        manager.update(
            secureItemId = cardId,
            config = CardFaceConfig(managedNew),
            imageBytes = jpegBytes,
            previousAttachmentName = "cmb-front.png"
        ).getOrThrow()

        val afterReplace = facade.list(AttachmentOwner.secureItem(cardId))
        assertTrue("External attachment must not be deleted on replace", afterReplace.any { it.fileName == "cmb-front.png" })
        assertTrue("New managed attachment must exist", afterReplace.any { it.fileName == managedNew })

        // 3. Clearing external card face keeps the external attachment intact
        manager.update(
            secureItemId = cardId,
            config = null,
            imageBytes = null,
            previousAttachmentName = "cmb-front.png"
        ).getOrThrow()
        assertTrue(
            "External attachment must not be deleted on clear",
            facade.list(AttachmentOwner.secureItem(cardId)).any { it.fileName == "cmb-front.png" }
        )

        // 4. Clearing managed card face removes the managed attachment
        manager.update(
            secureItemId = cardId,
            config = null,
            imageBytes = null,
            previousAttachmentName = managedNew
        ).getOrThrow()
        assertFalse(
            "Managed attachment should be deleted on clear",
            facade.list(AttachmentOwner.secureItem(cardId)).any { it.fileName == managedNew }
        )

        // 5. Cross-backend move with external card face succeeds without throwing and forgets old row
        val oldId = facade.list(AttachmentOwner.secureItem(cardId)).single().id
        manager.update(
            secureItemId = cardId,
            config = CardFaceConfig("cmb-front.png"),
            imageBytes = pngBytes,
            previousAttachmentName = "cmb-front.png",
            ownerBackendChanged = true
        ).getOrThrow()
        val moved = facade.list(AttachmentOwner.secureItem(cardId)).single()
        assertEquals("cmb-front.png", moved.fileName)
        assertEquals("image/png", moved.mimeType)
        assertTrue(moved.id != oldId)
    }

    @Test
    fun ambiguousManagedNamesArePreservedOnClearAndReplace() = runBlocking {
        val facade = testFacade()
        val items = SecureItemRepository(database.secureItemDao())
        val manager = CardFaceAttachmentManager(items, facade, null)
        val id = items.insertItem(SecureItem(itemType = ItemType.DOCUMENT, title = "test", itemData = "{}"))
        val owner = AttachmentOwner.secureItem(id)
        val name = CardFaceAttachment.newFileName()
        repeat(2) { index ->
            facade.addInlineAttachment(AttachmentFacade.InlineUploadRequest(
                owner = owner, source = AttachmentSource.LOCAL, fileName = name,
                mimeType = "image/jpeg", bytes = byteArrayOf(1, 2, index.toByte()), isPlusActivated = true
            ))
        }
        val originals = facade.list(owner).map { it.id }.toSet()
        assertEquals(2, originals.size)
        manager.update(id, null, null, name).getOrThrow()
        assertEquals(originals, facade.list(owner).map { it.id }.toSet())
        manager.update(id, CardFaceConfig(CardFaceAttachment.newFileName()), byteArrayOf(4, 5), name).getOrThrow()
        assertEquals(originals, facade.list(owner).filter { it.fileName == name }.map { it.id }.toSet())
    }

    @Test
    fun walletFaceAttachmentSupportsManagedAndExternalNamesForCardAndDocument() {
        val cardPayload = CardWalletDataCodec.encodeBankCardData(
            BankCardData(
                cardNumber = "622588001234",
                cardholderName = "Alice",
                expiryMonth = "08",
                expiryYear = "2030",
                cardFace = CardFaceConfig("cmb-front.png")
            )
        )
        val docPayload = CardWalletDataCodec.encodeDocumentData(
            DocumentData(
                documentType = DocumentType.ID_CARD,
                documentNumber = "110101199001011234",
                fullName = "Alice",
                cardFace = CardFaceConfig("id-front.webp")
            )
        )
        val unsafePayload = """{"cardNumber":"4242","cardFace":{"imageAttachmentName":"../evil.png"}}"""

        assertEquals("cmb-front.png", walletFaceAttachment(ItemType.BANK_CARD, cardPayload) { it })
        assertEquals("id-front.webp", walletFaceAttachment(ItemType.DOCUMENT, docPayload) { it })
        assertNull(walletFaceAttachment(ItemType.BANK_CARD, unsafePayload) { it })
    }

    private fun testFacade(): AttachmentFacade {
        val repo = AttachmentRepository(database.attachmentDao())
        val storage = AttachmentStorage(context)
        val keyVault = AttachmentKeyVault(SecurityManager(context))
        val previewCache = AttachmentPreviewCache(context)
        val localExecutor = LocalAttachmentExecutor(context, storage, keyVault)
        val bwExecutor = BitwardenAttachmentExecutor(context, storage, keyVault)
        val kpExecutor = KeePassAttachmentExecutor(
            context = context,
            kdbxServiceProvider = { error("KeePass unused in test") },
            storage = storage,
            keyVault = keyVault
        )
        return AttachmentFacade(
            context = context,
            repository = repo,
            localExecutor = localExecutor,
            bitwardenExecutor = bwExecutor,
            keepassExecutor = kpExecutor,
            storage = storage,
            keyVault = keyVault,
            previewCache = previewCache,
            fileProviderAuthority = "${context.packageName}.fileprovider"
        )
    }

    @Implements(value = SecurePreferencesStore::class, isInAndroidSdk = false)
    internal class SecureStoreShadow {
        companion object {
            @JvmStatic
            @Implementation
            fun open(context: Context, name: String, alias: String): SecurePreferencesStore.Opened =
                SecurePreferencesStore.Opened(
                    ReflectionHelpers.callConstructor(
                        MasterKey::class.java,
                        ClassParameter.from(String::class.java, "fixture-master"),
                        ClassParameter.from(Any::class.java, null)
                    ),
                    context.getSharedPreferences("fixture-$name", Context.MODE_PRIVATE)
                )
        }
    }

    @Implements(value = PreparedSecureStore::class, isInAndroidSdk = false)
    internal class PreparedStoreShadow {
        @Implementation
        fun open(context: Context): SecurePreferencesStore.Opened =
            SecureStoreShadow.open(context, SecurePreferencesStore.MONICA, MasterKey.DEFAULT_MASTER_KEY_ALIAS)
    }

    @Implements(value = SecurityManager::class, isInAndroidSdk = false)
    class SecurityShadow {
        @Implementation
        fun encryptData(value: String): String = seal(value)

        @Implementation
        fun encryptDataLegacyCompat(value: String): String = value

        @Implementation
        fun decryptData(value: String): String = if (value.startsWith("fixture|")) open(value) else value

        @Implementation
        fun decryptDataIfMonicaCiphertext(value: String): String = decryptData(value)

        private fun seal(value: String): String {
            val nonce = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(ByteArray(32) { 9 }, "AES"), GCMParameterSpec(128, nonce))
            return "fixture|" + Base64.getEncoder().encodeToString(nonce + cipher.doFinal(value.toByteArray()))
        }

        private fun open(value: String): String {
            val bytes = Base64.getDecoder().decode(value.removePrefix("fixture|"))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(ByteArray(32) { 9 }, "AES"),
                GCMParameterSpec(128, bytes.copyOfRange(0, 12))
            )
            return String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)))
        }
    }
}
