package takagi.ru.monica.credentialexchange

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.passkey.*
import takagi.ru.monica.utils.KeePassKdbxService

class CxfPasskeyBlobsDeviceTest {
    @Test fun selectedVaultRetainsProtectedBytesOrSkipsOnlyTheAffectedCredential() = runBlocking {
        val fixture = TransferFixture()
        try { with(fixture) {
            val ext = Json.parseToJsonElement("""{"credBlob":"AP_-","largeBlob":{"data":"y0jNyckHAA","uncompressedSize":5}}""").jsonObject
            val original = decoded().items.single()
            val item = original.copy(passkeys = original.passkeys.map { it.copy(blobs = PasskeyBlobs.parse(ext)) })
            val source = CxfCredentialCodec.decode(CxfCredentialCodec.encode(listOf(item), "Fixture", setOf("basic-auth", "passkey")))
            for (target in listOf(ImportDestination.Local, keepass(), mdbx(), bitwarden())) {
                val preview = target.eligibleExchange(source)
                val result = importer.importExchange(source, target)
                assertEquals(target.kind.name, 0, result.failed)
                if (target.bitwardenId != null) {
                    assertEquals(0, preview.passkeyCount)
                    assertEquals(1, result.imported)
                    assertEquals(mapOf(CxfCredentialCodec.SkipReason.BITWARDEN_BLOB to 1), result.skippedDuringDecode)
                    assertTrue(importedKeys(target).isEmpty())
                    continue
                }
                assertEquals(1, preview.passkeyCount)
                assertEquals(target.kind.name, 2, result.imported)
                assertEquals(0, result.skipped)
                val row = importedKeys(target).single()
                assertTrue(PasskeyPrivateKeyStore.isProtectedReference(row.privateKeyAlias))
                val parts = checkNotNull(PasskeyBlobMaterial.unpack(PasskeyPrivateKeyStore.resolve(context, row.privateKeyAlias)))
                assertKeySigns(parts.key)
                val read = PasskeyBlobAssertion.read(JSONObject("""{"getCredBlob":true,"largeBlob":{"read":true}}"""), parts.blobs)
                assertArrayEquals(byteArrayOf(0xa1.toByte(), 0x68) + "credBlob".toByteArray() + byteArrayOf(0x43, 0, -1, -2), read.signedExtensions)
                assertEquals("aGVsbG8", read.clientResults.getJSONObject("largeBlob").getString("blob"))
                val write = PasskeyBlobAssertion.read(JSONObject("""{"largeBlob":{"write":"YQ"}}"""), parts.blobs)
                assertFalse(write.clientResults.getJSONObject("largeBlob").getBoolean("written"))
                target.keepassId?.let { KeePassKdbxService.invalidateProcessCache(it) }
                // Parse actual exporter output independently of the CXF codec.
                val entries = JSONObject(CredentialExchangeExporter(context).prepare(target, setOf("passkey")).json)
                    .getJSONArray("accounts").getJSONObject(0).getJSONArray("items")
                val credential = (0 until entries.length()).map { entries.getJSONObject(it).getJSONArray("credentials").getJSONObject(0) }
                    .single { it.getString("credentialId") == credentialId }
                assertEquals(item.passkeys.single().key, credential.getString("key"))
                val out = credential.getJSONObject("fido2Extensions")
                assertEquals("AP_-", out.getString("credBlob"))
                assertEquals(5, out.getJSONObject("largeBlob").getInt("uncompressedSize"))
                assertEquals("y0jNyckHAA", out.getJSONObject("largeBlob").getString("data"))
            }
        } } finally { fixture.close() }
    }
}
