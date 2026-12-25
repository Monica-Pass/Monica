package takagi.ru.monica.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardWalletDataCodecTest {

    @Test
    fun billingEditorOrderPreservesIndependentFieldsAndAcceptsOlderRecords() {
        val old = requireNotNull(CardWalletDataCodec.parseBillingAddressData("""{"fullName":"Unsplit name","phone":"00123"}"""))
        assertTrue(old.editorSectionOrder.isEmpty())
        val updated = old.copy(firstName = "Separate", lastName = "Value", homePhone = "00456",
            editorSectionOrder = listOf("address_extra", "name_parts", "contact"))
        assertEquals(updated, CardWalletDataCodec.parseBillingAddressData(CardWalletDataCodec.encodeBillingAddressData(updated)))
        assertEquals("Unsplit name", updated.fullName)
        assertEquals("00123", updated.phone)
        assertFalse(old.isEmpty())
        assertTrue(BillingAddressData(editorSectionOrder = listOf("name_parts")).isEmpty())
    }

    @Test
    fun styleWithoutAttachmentSurvivesEditingAndPortableMetadata() {
        for (layout in CardFaceLayout.entries) {
            val face = CardFaceConfig(autoMatch = false, layout = layout, brightness = 72, blur = 31, weight = 700, width = 80)
            val metadata = CardWalletDataCodec.encodeCardFaceConfig(face)
            assertEquals(face, CardWalletDataCodec.parseCardFaceConfig(metadata))
            val data = BillingAddressData(cardFace = face)
            assertEquals(face, CardWalletDataCodec.parseBillingAddressData(CardWalletDataCodec.encodeBillingAddressData(data))?.cardFace)
            val withImage = face.copy(imageAttachmentName = CardFaceAttachment.newFileName())
            assertEquals(face, withImage.copy(imageAttachmentName = null).validatedOrNull())
        }
        val legacy = requireNotNull(CardWalletDataCodec.parseCardFaceConfig(
            """{"imageAttachmentName":"monica_card_face_0123456789abcdef.jpg"}"""
        ))
        assertEquals(false, legacy.autoMatch)
        assertEquals(100, legacy.brightness)
        assertEquals(0, legacy.blur)
        assertEquals(null, legacy.copy(imageAttachmentName = "../unsafe.jpg").validatedOrNull())
    }

    @Test
    fun bankCardFaceConfigRoundTrips() {
        val data = BankCardData(
            cardNumber = "4242424242424242",
            cardholderName = "Monica User",
            expiryMonth = "12",
            expiryYear = "30",
            cardFace = CardFaceConfig(
                imageAttachmentName = CardFaceAttachment.fileNameFor("0123456789abcdef"),
                displayMode = CardFaceDisplayMode.CARD_NUMBER_ONLY,
                showBrandIcon = false
            )
        )

        val encoded = CardWalletDataCodec.encodeBankCardData(data)
        val decoded = CardWalletDataCodec.parseBankCardData(encoded)

        assertEquals(data, decoded)
        assertTrue(encoded.contains("cardFace"))
    }

    @Test
    fun brandIconPreferenceSurvivesSyncMetadataAndOlderCardFacesKeepTheirDefault() {
        val face = CardFaceConfig(
            imageAttachmentName = CardFaceAttachment.fileNameFor("0123456789abcdef"),
            displayMode = CardFaceDisplayMode.CARD_NUMBER_ONLY,
            showBrandIcon = false
        )
        assertEquals(face, CardWalletDataCodec.parseCardFaceConfig(CardWalletDataCodec.encodeCardFaceConfig(face)))
        val legacy = """{"imageAttachmentName":"monica_card_face_0123456789abcdef.jpg","displayMode":"ALL"}"""
        assertTrue(requireNotNull(CardWalletDataCodec.parseCardFaceConfig(legacy)).showBrandIcon)
    }

    @Test
    fun legacyBankCardWithoutCardFaceKeepsOriginalLayout() {
        val legacy = """
            {
              "cardNumber": "4242424242424242",
              "cardholderName": "Monica User",
              "expiryMonth": "12",
              "expiryYear": "30"
            }
        """.trimIndent()

        val decoded = CardWalletDataCodec.parseBankCardData(legacy)

        assertNotNull(decoded)
        assertNull(decoded?.cardFace)
    }

    @Test
    fun untrustedCardFaceAttachmentNameIsDiscarded() {
        val raw = """
            {
              "cardNumber": "4242424242424242",
              "cardholderName": "Monica User",
              "expiryMonth": "12",
              "expiryYear": "30",
              "cardFace": {
                "imageAttachmentName": "../../secret.jpg",
                "displayMode": "HIDDEN"
              }
            }
        """.trimIndent()

        val decoded = CardWalletDataCodec.parseBankCardData(raw)

        assertNull(decoded?.cardFace)
    }

    @Test
    fun billingAddressDataRoundTrips() {
        val data = BillingAddressData(
            fullName = "Monica User",
            company = "Monica Pass",
            streetAddress = "1 Test Street",
            apartment = "Room 2",
            city = "Tokyo",
            stateProvince = "Tokyo",
            postalCode = "100-0001",
            country = "JP",
            phone = "+81 00 0000 0000",
            email = "monica@example.com",
            isDefault = true
        )

        val encoded = CardWalletDataCodec.encodeBillingAddressData(data)
        val decoded = CardWalletDataCodec.parseBillingAddressData(encoded)

        assertEquals(data, decoded)
    }

    @Test
    fun documentAndBillingCardFacesRoundTripAndValidateAttachmentName() {
        val face = CardFaceConfig(
            imageAttachmentName = CardFaceAttachment.fileNameFor("fedcba9876543210"),
            displayMode = CardFaceDisplayMode.HIDDEN,
            showBrandIcon = false
        )
        val document = DocumentData(
            documentType = DocumentType.PASSPORT,
            documentNumber = "P1234567",
            fullName = "Monica User",
            cardFace = face
        )
        val billing = BillingAddressData(
            fullName = "Monica User",
            streetAddress = "1 Test Street",
            cardFace = face
        )

        assertEquals(document, CardWalletDataCodec.parseDocumentData(CardWalletDataCodec.encodeDocumentData(document)))
        assertEquals(billing, CardWalletDataCodec.parseBillingAddressData(CardWalletDataCodec.encodeBillingAddressData(billing)))

        val untrustedDocument = """{
            "documentType":"PASSPORT",
            "documentNumber":"P1234567",
            "fullName":"Monica User",
            "cardFace":{"imageAttachmentName":"../../secret.jpg"}
        }"""
        val untrustedBilling = """{
            "fullName":"Monica User",
            "streetAddress":"1 Test Street",
            "cardFace":{"imageAttachmentName":"file:///secret.jpg"}
        }"""
        assertEquals(null, CardWalletDataCodec.parseDocumentData(untrustedDocument)?.cardFace)
        assertEquals(null, CardWalletDataCodec.parseBillingAddressData(untrustedBilling)?.cardFace)
    }

    @Test
    fun legacyBillingAddressJsonParsesAsBillingAddressData() {
        val legacy = BillingAddress(
            streetAddress = "1 Test Street",
            apartment = "Room 2",
            city = "Tokyo",
            stateProvince = "Tokyo",
            postalCode = "100-0001",
            country = "JP"
        )
        val encoded = CardWalletDataCodec.encodeBillingAddress(legacy)

        val decoded = CardWalletDataCodec.parseBillingAddressData(encoded)

        assertNotNull(decoded)
        assertEquals("1 Test Street", decoded?.streetAddress)
        assertEquals("Room 2", decoded?.apartment)
        assertEquals("Tokyo", decoded?.city)
        assertFalse(decoded?.isEmpty() ?: true)
    }

    @Test
    fun paymentAccountDataRoundTrips() {
        val data = PaymentAccountData(
            paymentType = PaymentAccountType.PAYMENT_APP,
            provider = "PayPal",
            accountName = "Shopping",
            accountHolderName = "Monica User",
            email = "monica@example.com",
            phone = "+1 000 000 0000",
            username = "monica",
            accountId = "acct_123",
            linkedCardLast4 = "4242",
            billingAddress = CardWalletDataCodec.encodeBillingAddress(
                BillingAddress(
                    streetAddress = "1 Test Street",
                    city = "Tokyo",
                    postalCode = "100-0001",
                    country = "JP"
                )
            ),
            website = "https://paypal.com",
            currency = "USD",
            notes = "Primary payment app",
            isDefault = true,
            customFields = listOf(SecureCustomField(label = "Customer ID", value = "C-123"))
        )

        val encoded = CardWalletDataCodec.encodePaymentAccountData(data)
        val decoded = CardWalletDataCodec.parsePaymentAccountData(encoded)

        assertEquals(data, decoded)
    }

    @Test
    fun legacyPaymentAccountJsonParsesAsPaymentAccountData() {
        val legacy = """
            {
              "type": "bank_account",
              "service": "Wise",
              "name": "Travel balance",
              "holderName": "Monica User",
              "email": "monica@example.com",
              "accountNumber": "****1234",
              "swift": "TRWIBEB1",
              "address1": "1 Test Street",
              "city": "Tokyo",
              "zip": "100-0001",
              "country": "JP"
            }
        """.trimIndent()

        val decoded = CardWalletDataCodec.parsePaymentAccountData(legacy)

        assertNotNull(decoded)
        assertEquals(PaymentAccountType.BANK_ACCOUNT, decoded?.paymentType)
        assertEquals("Wise", decoded?.provider)
        assertEquals("Travel balance", decoded?.accountName)
        assertEquals("****1234", decoded?.maskedAccountNumber)
        assertEquals("TRWIBEB1", decoded?.swiftBic)
        assertEquals("Tokyo", CardWalletDataCodec.parseBillingAddress(decoded?.billingAddress.orEmpty()).city)
        assertFalse(decoded?.isEmpty() ?: true)
    }

    @Test
    fun externalCardFaceAttachmentNamesRoundTripForBankCardAndDocument() {
        val validNames = listOf(
            "cmb-front.png",
            "招行卡面.webp",
            "passport face (1).jpg",
            CardFaceAttachment.fileNameFor("0123456789abcdef"),
            "wallet-cardface-315"
        )
        for (name in validNames) {
            val face = CardFaceConfig(
                imageAttachmentName = name,
                displayMode = CardFaceDisplayMode.ALL,
                showBrandIcon = true
            )
            val card = BankCardData(
                cardNumber = "4242424242424242",
                cardholderName = "Alice",
                expiryMonth = "12",
                expiryYear = "2030",
                cardFace = face
            )
            assertEquals(face, CardWalletDataCodec.parseBankCardData(CardWalletDataCodec.encodeBankCardData(card))?.cardFace)

            val doc = DocumentData(
                documentType = DocumentType.PASSPORT,
                documentNumber = "P123",
                fullName = "Alice",
                cardFace = face
            )
            assertEquals(face, CardWalletDataCodec.parseDocumentData(CardWalletDataCodec.encodeDocumentData(doc))?.cardFace)

            val encodedFace = CardWalletDataCodec.encodeCardFaceConfig(face)
            assertEquals(face, CardWalletDataCodec.parseCardFaceConfig(encodedFace))
        }
    }

    @Test
    fun unsafeCardFaceAttachmentNamesAreRejectedForBankCardAndDocument() {
        val invalidNames = listOf(
            "",
            "   ",
            ".",
            "..",
            "../secret.jpg",
            "../../secret.jpg",
            "a..b.png",
            "dir/card.png",
            "dir\\card.png",
            "file:///secret.jpg",
            "content://provider/card.png",
            "C:card.png",
            " card.png",
            "card.png ",
            "card\n.png",
            "card\u0000.png",
            "a".repeat(256) + ".png"
        )
        for (name in invalidNames) {
            assertFalse("Expected invalid name to be rejected: $name", CardFaceAttachment.isValidAttachmentName(name))
            assertEquals(null, CardFaceConfig(imageAttachmentName = name).validatedOrNull())

            val escaped = name
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\u0000", "\\u0000")
            val cardJson = """{"cardNumber":"4242","cardFace":{"imageAttachmentName":"$escaped"}}"""
            val docJson = """{"documentType":"PASSPORT","cardFace":{"imageAttachmentName":"$escaped"}}"""
            assertEquals(null, CardWalletDataCodec.parseBankCardData(cardJson)?.cardFace)
            assertEquals(null, CardWalletDataCodec.parseDocumentData(docJson)?.cardFace)
        }
    }

    @Test
    fun cardFaceMimeTypeDetectsMagicBytesAndFallsBackToExtension() {
        val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val jpegMagic = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val webpMagic = "RIFF1234WEBP".encodeToByteArray()
        val gifMagic = "GIF89a".encodeToByteArray()

        assertEquals("image/png", CardFaceAttachment.mimeTypeFor("card.bin", pngMagic))
        assertEquals("image/jpeg", CardFaceAttachment.mimeTypeFor("card.bin", jpegMagic))
        assertEquals("image/webp", CardFaceAttachment.mimeTypeFor("card.bin", webpMagic))
        assertEquals("image/gif", CardFaceAttachment.mimeTypeFor("card.bin", gifMagic))
        assertEquals("image/png", CardFaceAttachment.mimeTypeFor("cmb.PNG"))
        assertEquals("image/webp", CardFaceAttachment.mimeTypeFor("front.webp"))
        assertEquals("image/jpeg", CardFaceAttachment.mimeTypeFor("card.jpg"))
    }
}
