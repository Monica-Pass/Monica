package takagi.ru.monica.keepass

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import app.keemobile.kotpass.constants.PredefinedIcon
import app.keemobile.kotpass.models.CustomIcon
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.runBlocking
import androidx.test.platform.app.InstrumentationRegistry
import takagi.ru.monica.ui.images.*
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.password.design.*
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.KeePassKdbxService

class KeePassGroupDesignTest {
    @get:Rule val compose = createComposeRule()

    @Test fun standardAndImportedIconsRoundTripWithoutDuplicatingThePool() = runBlocking {
        assertEquals(PredefinedIcon.entries.map { it.name }, GroupIcon.entries.filter { it.vector != null }.map { it.name })
        KeePassDeleteInvestigationTest().scenario { _, service, id, _, _ ->
            suspend fun reopen(): KeePassNativeBrowserSnapshot {
                KeePassKdbxService.invalidateProcessCache(id)
                return service.openNativeBrowser(id).getOrThrow()
            }
            val original = reopen()
            val image = Bitmap.createBitmap(2048, 1536, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
            val properties = KeePassNativeGroupUpdate(notes = "Keep", tags = listOf("alpha", "beta"),
                defaultAutoTypeSequence = "{USERNAME}{TAB}").withGroupArt(
                GroupArt(GroupIcon.Imported, thumbnail = image.asImageBitmap()), null)
            val group = service.createNativeGroup(id, original.rootGroup.identity.groupUuid, "Design fixture",
                original.sourceRevision.sha256, properties).getOrThrow()
            val uuid = group.identity.groupUuid
            val saved = reopen()
            val current = saved.group(group.identity)!!
            val iconId = requireNotNull(current.customIconUuid)
            val icon = saved.customIcons.getValue(iconId)
            val preview = requireNotNull(groupThumbnail(icon.data))
            assertEquals(192, preview.width)
            assertEquals(144, preview.height)
            assertSame(preview, groupThumbnail(icon.data))
            assertEquals(iconId, current.customIconUuid)
            val standard = KeePassNativeGroupUpdate().withGroupArt(GroupArt(GroupIcon.Star), current)
            assertTrue(service.updateNativeGroupProperties(id, uuid, standard, original.sourceRevision.sha256).isFailure)
            service.updateNativeGroupProperties(id, uuid, standard, saved.sourceRevision.sha256).getOrThrow()
            val changed = reopen()
            val starred = changed.group(group.identity)!!
            assertEquals(PredefinedIcon.Star, starred.icon)
            assertNull(starred.customIconUuid)
            assertEquals("Keep", starred.notes)
            assertEquals(listOf("alpha", "beta"), starred.tags)
            assertEquals("{USERNAME}{TAB}", starred.defaultAutoTypeSequence)
            val reuse = KeePassNativeGroupUpdate().withGroupArt(
                GroupArt(GroupIcon.Imported, GroupArtwork.Vault(iconId, icon)), starred)
            service.updateNativeGroupProperties(id, uuid, reuse, changed.sourceRevision.sha256).getOrThrow()
            val restored = reopen()
            assertEquals(iconId, restored.group(group.identity)!!.customIconUuid)
            assertEquals(saved.customIcons.keys, restored.customIcons.keys)
            assertArrayEquals(icon.data, restored.customIcons.getValue(iconId).data)
            assertEquals(original.entries.size, restored.entries.size)
            repeat(500) {
                assertSame(restored.customIcons.getValue(iconId),
                    KeePassKdbxService.cachedGroupArtwork(id, uuid.toString(), "Design fixture")?.second)
            }
            KeePassKdbxService.invalidateProcessCache(id)
            assertNull(KeePassKdbxService.cachedGroupArtwork(id, uuid.toString(), "Design fixture"))
        }
    }

    @Test fun subscribedPicturesAndBundledIconsBecomePortablePng() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val key = UUID.randomUUID().toString()
        val url = "https://example.invalid/$key.png"
        val source = ImageSubscription(name = "Synthetic source", url = "https://example.invalid/$key.json",
            kind = ImageSourceKind.ICON, images = listOf(SubscribedImage("Synthetic image", url)))
        val store = ImageSubscriptionStore(context)
        val fileName = java.security.MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) } + ".image"
        val cached = File(File(context.cacheDir, "subscribed-images").apply { mkdirs() }, fileName)
        check(cached.createNewFile())
        try {
            cached.outputStream().use {
                Bitmap.createBitmap(512, 384, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
                    .compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            store.save(source)
            var chosen: GroupArt? = null
            compose.setContent { MonicaTheme {
                GroupIconBrowser(GroupIconPage.Subscriptions, GroupArt()) { chosen = it }
            } }
            val item = compose.onNodeWithContentDescription("Synthetic image")
            compose.waitUntil(10000) { runCatching { item.assertIsEnabled() }.isSuccess }
            item.performClick()
            compose.waitForIdle()
            val bundled = GroupArtwork.Library("monica", "Monica")
            val icons = listOf(requireNotNull(chosen),
                GroupArt(GroupIcon.Imported, bundled, requireNotNull(bundled.load(context, false))),
                GroupArt(GroupIcon.Imported, GroupArtwork.Emoji("\u2B50")))
            for (art in icons) {
                val icon = requireNotNull(KeePassNativeGroupUpdate().withGroupArt(art, null).customIcon)
                assertTrue(KeePassCustomIconEditor.validateImageBytes(icon.bytes).isSuccess)
                val image = requireNotNull(groupThumbnail(icon.bytes))
                assertTrue(maxOf(image.width, image.height) <= 192)
                assertFalse(icon.name.orEmpty().contains(url))
            }
        } finally {
            store.remove(source.id)
            cached.delete()
        }
        Unit
    }

    @Test fun pickerUsesRealPoolAndCancelDoesNotSave() {
        val uuid = UUID.randomUUID()
        val png = ByteArrayOutputStream().apply {
            Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
                .compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        val pool = mapOf(uuid to CustomIcon(data = png, name = "Existing", lastModified = null))
        val open = mutableStateOf(true)
        var saved: KeePassNativeGroupUpdate? = null
        compose.setContent { MonicaTheme {
            if (open.value) GroupSettingsSheet(null, pool, { open.value = false }) { change, done ->
                saved = change
                done(null)
            }
        } }
        fun click(tag: String) = compose.onNodeWithTag(tag).performClick()
        fun selectExisting() {
            click("icons_custom")
            compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasTestTag("icon_import")))
                .performScrollToKey(uuid.toString())
            click("icon_$uuid")
        }
        click("form_icon")
        click("icon_World")
        click("form_icon")
        compose.onNodeWithTag("icon_World").assertIsSelected()
        selectExisting()
        click("close")
        compose.runOnIdle { assertNull(saved); open.value = true }
        click("form_icon")
        selectExisting()
        compose.onNodeWithTag("group_name").performScrollTo().performTextInput("New")
        click("group_create")
        compose.waitUntil(5000) { saved != null }
        assertEquals(uuid, saved?.customIconUuid)
        assertNull(saved?.customIcon)
    }
}
