package takagi.ru.monica.keepass

import takagi.ru.monica.ui.password.LocalKeePassTags
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import takagi.ru.monica.repository.CustomFieldRepository
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.vaultv2.*

class KeePassVaultRowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun nativeLoginWithOtpAndPasskeyUsesOneCardWithoutWritingTheFile() = runBlocking {
        KeePassDeleteInvestigationTest().scenario { model, service, id, room, uri ->
            val pair = java.security.KeyPairGenerator.getInstance("EC").apply {
                initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
            }.generateKeyPair()
            val encode: (ByteArray) -> String = { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }
            val browser = service.openNativeBrowser(id).getOrThrow()
            val entry = browser.entries.first()
            service.replaceNativeEntryFields(id, entry.identity.entryUuid,
                entry.fields.map { KeePassFieldChange(it.name, it.rawValue, it.isProtected) } + listOf(
                    KeePassFieldChange("otp", "otpauth://totp/Fixture:demo?secret=JBSWY3DPEHPK3PXP&issuer=Fixture", true),
                    KeePassFieldChange(KeePassDxPasskeyCodec.FIELD_PASSKEY, ""),
                    KeePassFieldChange(KeePassDxPasskeyCodec.FIELD_USERNAME, "fixture-user"),
                    KeePassFieldChange(KeePassDxPasskeyCodec.FIELD_PRIVATE_KEY, "-----BEGIN PRIVATE KEY-----\n${encode(pair.private.encoded)}\n-----END PRIVATE KEY-----", true),
                    KeePassFieldChange(KeePassDxPasskeyCodec.FIELD_CREDENTIAL_ID, encode(UUID.randomUUID().toString().toByteArray())),
                    KeePassFieldChange(KeePassDxPasskeyCodec.FIELD_USER_HANDLE, "c3ludGhldGljLXVzZXI"),
                    KeePassFieldChange(KeePassDxPasskeyCodec.FIELD_RELYING_PARTY, "example.test")),
                browser.sourceRevision.sha256).getOrThrow()
            val labels = listOf("work-220", "Passkey")
            service.replaceNativeEntryPresentation(id, entry.identity.entryUuid,
                KeePassNativeEntryPresentationUpdate(tags = labels),
                service.openNativeBrowser(id).getOrThrow().sourceRevision.sha256).getOrThrow()
            val store = requireNotNull(model.monicaKeePassStore)
            model.holdNativeKeePassRead(id).use {
                val snapshot = store.refresh(id)
                val target = snapshot.rows.single { it.keepassEntryUuid == entry.identity.entryUuid.toString() }
                assertTrue(target.authenticatorKey.isNotBlank())
                val passkey = snapshot.passkeys.single()
                val otp = snapshot.secureItems.single { it.itemType == ItemType.TOTP }
                for (rowId in listOf(target.id, otp.id, passkey.id)) assertEquals(labels, store.tags(rowId))
                assertEquals(listOf(target), model.filterNativeListRows(snapshot.rows, KeePassPasswordNativeScope(id), "WORK-220"))
                model.updateSearchQuery("work-220")
                val search = model.nativeListSearch(snapshot.rows, snapshot)
                assertEquals(listOf(target), search.first())
                val stale = snapshot.rows.map { if (it.id == target.id) it.copy(title = "Old title") else it }
                assertTrue(store.filterScope(stale, KeePassPasswordNativeScope(id)).isEmpty())
                model.updateSearchQuery("")
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                val security = SecurityManager(context)
                fun bytes() = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                val before = bytes()
                val passwords = buildVaultV2PasswordItems(snapshot.rows)
                val parts = buildVaultV2PasskeyItems(snapshot.passkeys, store::passkeyEntryUuid) +
                    requireNotNull(buildVaultV2TotpItem(otp, security, setOf(target.id)))
                val computed = prepareVaultV2Rows(passwords + parts)
                val rows = mergeVaultV2ImmediatePasswordItems(computed, passwords)
                assertEquals(300, computed.size)
                assertEquals(300, rows.size)
                val row = rows.single { it.passwordEntry?.id == target.id }
                assertEquals(2, row.keepassParts.size)
                val overview = buildVaultOverviewSnapshot(rows, listOf(VaultOverviewSource("keepass:$id", "Test", "KeePass")),
                    "all", VaultOverviewConfig(), emptyMap(), emptyMap(), emptyList(), emptyList(), emptyMap(), emptyList())
                assertEquals(rows.size, overview.items.size)
                assertEquals(1, overview.typeCounts[VaultV2ItemType.PASSKEY])
                assertEquals(1, overview.typeCounts[VaultV2ItemType.AUTHENTICATOR])
                var opened: VaultV2Item? = null
                var login = false
                compose.setContent {
                    MaterialTheme {
                        androidx.compose.runtime.CompositionLocalProvider(LocalKeePassTags provides snapshot.tagsById) {
                            VaultV2ItemCard(row, null, AppSettings(), security, false, MaterialTheme.shapes.large,
                                { login = true }, {}, onOpenPart = { opened = it })
                        }
                    }
                }
                labels.forEach { label ->
                    compose.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
                }
                compose.onNodeWithTag("vault_item_${row.key}").assertIsDisplayed()
                compose.onNodeWithTag("vault_passkey_${row.key}").performClick()
                compose.runOnIdle {
                    assertEquals(passkey.id, opened?.passkeyEntry?.id)
                    assertFalse(login)
                }
                compose.onNodeWithTag("vault_otp_totp:${otp.id}").assertIsDisplayed().performClick()
                compose.runOnIdle {
                    assertEquals(otp.id, opened?.totpItem?.id)
                    assertFalse(login)
                }
                compose.onNodeWithTag("vault_item_${row.key}").performClick()
                compose.runOnIdle { assertTrue(login) }
                assertNotNull(store.getPasskey(passkey.id))
                assertNotNull(store.getSecure(otp.id))
                assertTrue(room.passkeyDao().getAllPasskeysSync().isEmpty())
                // The All view can read indexed copies after the native list has been closed.
                val indexed = target.copy(id = 1L, password = "", authenticatorKey = "")
                val duplicate = indexed.copy(id = 2L, keepassEntryUuid = UUID.randomUUID().toString())
                val otherFile = indexed.copy(id = 3L, keepassDatabaseId = id + 1)
                val logins = listOf(indexed, duplicate, otherFile)
                val fields = CustomFieldRepository(room.customFieldDao())
                val credential = store.fields(target.id).single { it.title == KeePassDxPasskeyCodec.FIELD_CREDENTIAL_ID }
                logins.forEach { room.passwordEntryDao().insertPasswordEntry(it) }
                fields.insertFields(listOf(indexed, otherFile).map { credential.copy(entryId = it.id, id = 0) })
                val keys = listOf(passkey.copy(id = 41), passkey.copy(id = 42, keepassDatabaseId = id + 1))
                val matches = fields.indexedKeePassPasskeyUuids(logins, keys)
                val owners = matches.first()
                assertEquals(mapOf(41L to indexed.keepassEntryUuid, 42L to otherFile.keepassEntryUuid), owners)
                val allRows = prepareVaultV2Rows(buildVaultV2PasswordItems(logins) +
                    buildVaultV2PasskeyItems(keys) { owners[it.id] })
                assertEquals(3, allRows.size)
                fields.insertField(credential.copy(entryId = duplicate.id, id = 0))
                assertEquals(mapOf(42L to otherFile.keepassEntryUuid), matches.first())
                assertArrayEquals(before, bytes())
                store.clear(id)
                assertTrue(search.first().isEmpty())
                assertNull(store.passkeyEntryUuid(passkey))
                assertTrue(store.tags(target.id).isEmpty())
                assertTrue(store.tags(passkey.id).isEmpty())
            }
        }
    }
}
