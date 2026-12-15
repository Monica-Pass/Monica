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
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(code.width, code.height, rgb)))).text
    }

    @Test fun pagesRoundTripThroughRealQrAndAcceptOutOfOrder() {
        val accounts = List(21) { sample.copy(accountName = "测试:$it") }.toMutableList()
        accounts[0] = sample.copy(otpType = OtpType.HOTP, counter = 12345678901L, digits = 8, algorithm = "SHA256")
        accounts[1] = sample.copy(algorithm = "SHA512", secret = "AEBAGBAFAY")
        val pages = AuthenticatorTransfer.googlePages(accounts).map(::scan)
        assertEquals(listOf(10, 10, 1), pages.map { TotpUriParser.migrationPage(it).items.size })
        val batch = GoogleMigrationBatch()
        assertNull(batch.accept(pages[2]))
        assertNull(batch.accept(pages[2]))
        assertEquals(1, batch.received)
        assertNull(batch.accept(pages[0]))
        assertEquals(accounts, batch.accept(pages[1])!!.map { it.totpData })
        assertEquals(1, AuthenticatorTransfer.googlePages(accounts.take(10)).size)
        assertEquals(2, AuthenticatorTransfer.googlePages(accounts.take(11)).size)
    }

    @Test fun largeNamesSplitBeforeCapacityAndMixedBatchesDoNotMerge() {
        val long = List(4) { sample.copy(accountName = "名字".repeat(100) + it) }
        val pages = AuthenticatorTransfer.googlePages(long)
        assertTrue(pages.size > 1)
        val batch = GoogleMigrationBatch()
        assertNull(batch.accept(pages.first()))
        assertTrue(runCatching { batch.accept(AuthenticatorTransfer.googlePages(listOf(sample)).single()) }.isFailure)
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
