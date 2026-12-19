package takagi.ru.monica.repository

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.*

class MdbxPasswordEditorPayloadTest {
    private fun detail(payload: String, version: UInt = 1u) = MdbxNativeObjectDetail(
        MdbxNativeObjectSummary("native-id", "folder", "login", "Original", version, "revision"), payload, emptyList())
    private val base = PasswordEntry(id = 2, title = "Stale", website = "old", username = "old", password = "old", mdbxDatabaseId = 3)
    private fun decode(d: MdbxNativeObjectDetail) = MdbxPasswordEditorPayload.decode(d, base, "root", { it }, { it })

    @Test fun portableDictionaryIsProtectedAndCannotInjectStackMetadataOrBeRewrittenAsAnArray() {
        val d = detail("""{"url":"https://example.test","custom_fields":{"account":"42","__monica_no_stack":"1"}}""")
        val (entry, fields) = MdbxPasswordEditorPayload.readDetail(d, base, "root", { it }, { it })
        assertEquals("https://example.test", entry.website)
        assertEquals(listOf("account", "[__monica_no_stack]"), fields.map { it.title })
        assertTrue(fields.all { it.isProtected && it.entryId == base.id })
        assertThrows(IllegalArgumentException::class.java) { MdbxPasswordEditorPayload.fields(d, base.id) }
    }

    @Test fun detailAcceptsNullFieldsAndSshObjectsButStillRejectsMalformedValues() {
        val d = detail("""{"website":"","url":"old","custom_fields":null,"ssh_key_data":{"name":"imported"}}""")
        val (entry, fields) = MdbxPasswordEditorPayload.readDetail(d, base, "root", { it }, { it })
        assertEquals("", entry.website)
        assertTrue(fields.isEmpty())
        assertEquals("imported", Json.parseToJsonElement(entry.sshKeyData).jsonObject.getValue("name").jsonPrimitive.content)
        assertThrows(IllegalStateException::class.java) { decode(d) }
        val malformed = detail("""{"customFields":{"nested":{"value":"secret"}}}""")
        assertThrows(IllegalArgumentException::class.java) {
            MdbxPasswordEditorPayload.readDetail(malformed, base, "root", { it }, { it })
        }
    }

    @Test fun nativeValuesOverrideStaleRoomAndPreserveEmptyPassword() {
        val d = detail("""{"password_plain":"","password":"old","username":"native","website":"","notes":""}""")
        val read = decode(d)
        assertEquals("", read.password); assertEquals("native", read.username); assertEquals("", read.website)
        assertEquals("native-id", read.replicaGroupId); assertEquals("folder", read.mdbxFolderId)
    }

    @Test fun editPreservesFutureNestedFieldsNumbersNullAndFieldMetadata() {
        val d = detail("""{"password_plain":"secret","username":"native","future":{"n":900719925474099312345,"f":1.234567890123456789,"a":[null,false,""]},"custom_fields":[{"title":" same ","value":"one","is_protected":true,"uuid":"first","future":{"n":900719925474099312345}},{"title":" same ","value":"two","is_protected":false,"uuid":"second"}]}""")
        val read = decode(d)
        val fields = MdbxPasswordEditorPayload.fields(d, read.id).map(CustomFieldDraft::fromCustomField)
        val edited = listOf(fields[1], fields[0].copy(value = "changed"))
        val result = Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(d, read, read.copy(password = "new"), edited, { it })).jsonObject
        val original = Json.parseToJsonElement(d.payload).jsonObject
        assertEquals(original["future"], result["future"])
        assertFalse(result.keys.all { it in MdbxPasswordEditorPayload.ownedPayloadKeys })
        val saved = result.getValue("custom_fields").jsonArray
        assertEquals("second", saved[0].jsonObject.getValue("uuid").jsonPrimitive.content)
        assertEquals("first", saved[1].jsonObject.getValue("uuid").jsonPrimitive.content)
        assertEquals(original.getValue("custom_fields").jsonArray[0].jsonObject["future"], saved[1].jsonObject["future"])
        assertEquals(" same ", saved[1].jsonObject.getValue("title").jsonPrimitive.content)
        assertTrue(saved[1].jsonObject.getValue("is_protected").jsonPrimitive.boolean)
    }

    @Test fun noOpDoesNotAddDefaultsOrChangeUnknownFields() {
        val d = detail("""{"username":null,"password_plain":"literal","future":false,"customFields":[{"label":"x","value":"","isProtected":true,"extra":null}]}""")
        val read = decode(d)
        val result = MdbxPasswordEditorPayload.encode(d, read, read, MdbxPasswordEditorPayload.fields(d, read.id).map(CustomFieldDraft::fromCustomField), { it })
        assertEquals(Json.parseToJsonElement(d.payload), Json.parseToJsonElement(result))
    }

    @Test fun futureSchemaAndStructuredKnownFieldsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { decode(detail("{}", 2u)) }
        assertThrows(IllegalStateException::class.java) { decode(detail("""{"username":{"unexpected":true}}""")) }
    }

    @Test fun newFieldsNeverStealExistingFieldMetadata() {
        val d = detail("""{"custom_fields":[{"title":"original","value":"x","uuid":"retained"}]}""")
        val read = decode(d)
        val result = Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(d, read, read,
            listOf(CustomFieldDraft(id = -1, title = "new", value = "y")), { it })).jsonObject
        assertNull(result.getValue("custom_fields").jsonArray.single().jsonObject["uuid"])
    }

    @Test fun nativeUuidIsNeverRehashedAsRoomIdentity() {
        val id = "900da173-9cb6-45db-b077-8ec507b81799"
        assertEquals(id, mdbxPasswordObjectId(base.copy(replicaGroupId = id)))
        assertEquals(id, mdbx2PhysicalEntryId("vault", id))
        assertNotEquals("password:2", mdbx2PhysicalEntryId("vault", "password:2"))
    }

    @Test fun legacyLogicalIdentityIsPreservedForExistingImporters() {
        assertEquals("password:999", decode(detail("""{"monica_entry_id":"password:999"}""")).replicaGroupId)
    }

    @Test fun noteBindingPreservesUnchangedReferenceAndRequiresNativeTargetForChanges() {
        val d = detail("""{"bound_note_entry_id":"note:original","bound_note_room_id":999}""")
        val before = decode(d).copy(boundNoteId = 7)
        val retained = MdbxPasswordEditorPayload.encode(d, before, before, emptyList(), { it })
        assertEquals(Json.parseToJsonElement(d.payload), Json.parseToJsonElement(retained))
        val cleared = Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(d, before,
            before.copy(boundNoteId = null), emptyList(), { it })).jsonObject
        assertEquals(JsonNull, cleared["bound_note_entry_id"])
        assertEquals(JsonNull, cleared["bound_note_room_id"])
        assertThrows(IllegalArgumentException::class.java) {
            MdbxPasswordEditorPayload.encode(d, before, before.copy(boundNoteId = 8), emptyList(), { it })
        }
    }

    @Test fun passwordChangesWritePlaintextMarkerAndSynchronizeLegacyPassword() {
        val d = detail("""{"password":"legacy","username":"native"}""")
        val read = decode(d)
        assertEquals("legacy", read.password)
        val unchanged = Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(d, read, read, emptyList(), { it })).jsonObject
        assertFalse(unchanged.containsKey("monica_password_encoding"))
        assertEquals(Json.parseToJsonElement(d.payload), JsonObject(unchanged))

        val changed = Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(d, read,
            read.copy(password = "new"), emptyList(), { it })).jsonObject
        assertEquals("new", changed.getValue("password_plain").jsonPrimitive.content)
        assertEquals("plaintext-v1", changed.getValue("monica_password_encoding").jsonPrimitive.content)
        assertEquals("new", changed.getValue("password").jsonPrimitive.content)
    }

    @Test fun legacyCustomFieldsReadAndStaySynchronizedWhenEdited() {
        val d = detail("""{"password_plain":"secret","customFields":[{"label":"legacy","value":"one","isProtected":true,"extra":null}]}""")
        val read = decode(d)
        val fields = MdbxPasswordEditorPayload.fields(d, read.id)
        assertEquals("legacy", fields.single().title)
        assertTrue(fields.single().isProtected)
        val changed = Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(d, read, read,
            fields.map { CustomFieldDraft.fromCustomField(it).copy(value = "two") }, { it })).jsonObject
        val saved = changed.getValue("custom_fields").jsonArray.single().jsonObject
        assertEquals("legacy", saved.getValue("title").jsonPrimitive.content)
        assertEquals("two", saved.getValue("value").jsonPrimitive.content)
        assertEquals(JsonNull, saved["extra"])
        assertEquals(changed["custom_fields"], changed["customFields"])
    }

    @Test fun archivedBitIsReadAndWrittenByTheEditor() {
        val d = detail("""{"is_archived":true}""")
        val read = decode(d)
        assertTrue(read.isArchived)
        val changed = Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(d, read,
            read.copy(isArchived = false), emptyList(), { it })).jsonObject
        assertFalse(changed.getValue("is_archived").jsonPrimitive.boolean)
        val created = Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(null, null,
            base.copy(isArchived = true), emptyList(), { it })).jsonObject
        assertTrue(created.getValue("is_archived").jsonPrimitive.boolean)
    }

    @Test fun newPayloadsDoNotProduceReadOnlyCompatibilityAliases() {
        val requested = base.copy(password = "secret", appPackageName = "com.example.synthetic",
            appName = "Synthetic", wifiMetadata = """{"ssid":"synthetic"}""")
        val result = Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(null, null,
            requested, emptyList(), { it })).jsonObject
        assertTrue(result.keys.none { it in MdbxPasswordEditorPayload.readOnlyCompatibilityKeys })
        assertEquals("com.example.synthetic", result.getValue("app_package_name").jsonPrimitive.content)
        assertEquals("Synthetic", result.getValue("app_name").jsonPrimitive.content)
        assertEquals(JsonPrimitive(requested.wifiMetadata), result["wifi_metadata"])
    }
}
