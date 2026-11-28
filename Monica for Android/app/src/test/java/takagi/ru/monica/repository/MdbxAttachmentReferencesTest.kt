package takagi.ru.monica.repository

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class MdbxAttachmentReferencesTest {
    @Test fun publishedWrapperRemapsButOpaqueExtensionIsPreserved() {
        val source="""{"data":{"item":{"storagePath":"mdbx:old","future":900719925474099312345},"extension":{"storagePath":"mdbx:old"}}}"""
        val before=Json.parseToJsonElement(source).jsonObject["data"]!!.jsonObject
        val after=Json.parseToJsonElement(remapMdbxAttachmentReferences(source,"document-ref",1u,mapOf("old" to "new"))).jsonObject["data"]!!.jsonObject
        assertEquals("mdbx:new",after["item"]!!.jsonObject["storagePath"]!!.jsonPrimitive.content)
        assertEquals(before["item"]!!.jsonObject["future"],after["item"]!!.jsonObject["future"])
        assertEquals(before["extension"],after["extension"])
        assertTrue(runCatching { remapMdbxAttachmentReferences(source,"document-ref",2u,mapOf("old" to "new")) }.isFailure)
    }

    @Test fun unknownOrdinaryContentAndEmptyPathsRemainEditable() {
        val source="""{"content":"ordinary text with mdbx:old","storagePath":"","future":1e400}"""
        assertEquals(source,remapMdbxAttachmentReferences(source,"com.example.future",17u,mapOf("old" to "new")))
    }
    @Test fun copyRemapsOwnedSlotsAndKeepsUnknownNumbersAndStrings() {
        val source="""{"storagePath":"mdbx:old","device_sync_assets":[{"local_id":"old","future":900719925474099312345}],"item_data":"{\"content\":\"![x](mdbx:old)\",\"photoPaths\":\"[\\\"mdbx:old\\\"]\"}","opaque":{"storagePath":"mdbx:old","number":1.234567890123456789}}"""
        val before=Json.parseToJsonElement(source).jsonObject
        val after=Json.parseToJsonElement(remapMdbxAttachmentReferences(source,"note",1u,mapOf("old" to "new"))).jsonObject
        assertEquals("mdbx:new",after["storagePath"]!!.jsonPrimitive.content)
        assertEquals("new",after["device_sync_assets"]!!.jsonArray[0].jsonObject["local_id"]!!.jsonPrimitive.content)
        assertEquals(before["opaque"],after["opaque"])
        assertEquals(before["device_sync_assets"]!!.jsonArray[0].jsonObject["future"],after["device_sync_assets"]!!.jsonArray[0].jsonObject["future"])
        assertTrue(after["item_data"]!!.jsonPrimitive.content.contains("mdbx:new"))
    }
    @Test fun missingOwnedReferenceFailsButUnchangedIdentityPreservesFutureSchema() {
        assertTrue(runCatching { remapMdbxAttachmentReferences("""{"storagePath":"mdbx:missing"}""","login",1u,mapOf("old" to "new")) }.isFailure)
        val source="""{"storagePath":"mdbx:old"}"""
        assertEquals(source,remapMdbxAttachmentReferences(source,"future",2u,mapOf("old" to "old")))
    }
}
