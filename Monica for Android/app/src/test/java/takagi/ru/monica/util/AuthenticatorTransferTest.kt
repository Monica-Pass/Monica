package takagi.ru.monica.util

import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.model.OtpType
import takagi.ru.monica.data.model.TotpData

class AuthenticatorTransferTest {
    private val sample = TotpData(secret = "AEBAGBAF", issuer = "Example", accountName = "user@example.test")

    private fun scan(text: String): String {
        val code = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 960, 960,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
        val rgb = IntArray(code.width * code.height) { if (code[it % code.width, it / code.width]) 0 else 0xffffff }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(code.width, code.height, rgb)))
        // The writer produces an aligned symbol on a blank background, with no camera perspective.
        return QRCodeReader().decode(bitmap, mapOf(DecodeHintType.PURE_BARCODE to true)).text
    }

    @Test fun pagesRoundTripThroughRealQrAndAcceptOutOfOrder() {
        val accounts = List(21) { sample.copy(accountName = "测试:$it") }.toMutableList()
        accounts[0] = sample.copy(otpType = OtpType.HOTP, counter = 12345678901L, digits = 8, algorithm = "SHA256")
        accounts[1] = sample.copy(algorithm = "SHA512", secret = "AEBAGBAFAY")
        val pages = AuthenticatorTransfer.googlePages(accounts).pages.map(::scan)
        assertEquals(listOf(10, 10, 1), pages.map { TotpUriParser.migrationPage(it).items.size })
        val batch = GoogleMigrationBatch()
        assertNull(batch.accept(pages[2]))
        assertNull(batch.accept(pages[2]))
        assertEquals(1, batch.received)
        assertNull(batch.accept(pages[0]))
        assertEquals(accounts, batch.accept(pages[1])!!.map { it.totpData })
        assertEquals(1, AuthenticatorTransfer.googlePages(accounts.take(10)).pages.size)
        assertEquals(2, AuthenticatorTransfer.googlePages(accounts.take(11)).pages.size)
    }

    @Test fun legacyLengthsKeepTheSameOtpAfterScanning() {
        val accounts = (16..23).map { length ->
            sample.copy(secret = "AEBAGBAF".repeat(3).take(length), accountName = "user$length")
        }
        val result = AuthenticatorTransfer.googlePages(accounts)
        assertEquals(accounts.size, result.count)
        val scanned = TotpUriParser.migrationPage(scan(result.pages.single())).items
        assertEquals(accounts.size, scanned.size)
        for ((before, after) in accounts.zip(scanned)) {
            assertEquals(before.accountName, after.totpData.accountName)
            for (time in listOf(1234567890L, 1234567920L)) {
                assertEquals(TotpGenerator.generateTotp(before.secret, time),
                    TotpGenerator.generateTotp(after.totpData.secret, time))
            }
        }
    }

    @Test fun invalidOrOversizeEntriesDoNotAbortOtherPages() {
        val invalid = listOf(sample.copy(secret = ""), sample.copy(secret = "A"),
            sample.copy(secret = "INVALID!"), sample.copy(secret = "A".repeat(1640)),
            sample.copy(accountName = "名".repeat(900)), sample.copy(period = 60))
        val accounts = List(11) { sample.copy(accountName = "user$it") }
        val result = AuthenticatorTransfer.googlePages(accounts.take(10) + invalid + accounts.last())
        assertEquals(11, result.count)
        assertEquals(2, result.pages.size)
        val batch = GoogleMigrationBatch()
        assertNull(batch.accept(scan(result.pages.first())))
        assertEquals(accounts, batch.accept(scan(result.pages.last()))!!.map { it.totpData })
        val empty = AuthenticatorTransfer.googlePages(invalid)
        assertEquals(0, empty.count)
        assertTrue(empty.pages.isEmpty())
    }

    @Test fun largeNamesSplitBeforeCapacityAndMixedBatchesDoNotMerge() {
        val long = List(4) { sample.copy(accountName = "名字".repeat(100) + it) }
        val pages = AuthenticatorTransfer.googlePages(long).pages
        assertTrue(pages.size > 1)
        val batch = GoogleMigrationBatch()
        assertNull(batch.accept(pages.first()))
        assertTrue(runCatching { batch.accept(AuthenticatorTransfer.googlePages(listOf(sample)).pages.single()) }.isFailure)
        assertEquals(1, batch.received)
        assertEquals(long, pages.drop(1).map { batch.accept(it) }.last()!!.map { it.totpData })
    }

    @Test fun noSilentParameterLossAndSafeCsvLabels() {
        assertFalse(AuthenticatorTransfer.supportsGoogle(sample.copy(period = 60)))
        assertFalse(AuthenticatorTransfer.supportsGoogle(sample.copy(otpType = OtpType.STEAM)))
        assertFalse(AuthenticatorTransfer.supportsGoogle(sample.copy(digits = 7)))
        val csv = AuthenticatorTransfer.csv(listOf(sample.copy(issuer = "=1+1", accountName = "Alice, \"A\"", period = 60)))
        assertTrue(csv.contains("\"'=1+1\",\"Alice, \"\"A\"\"\",AEBAGBAF,SHA1,6,60\r\n"))
    }
}
