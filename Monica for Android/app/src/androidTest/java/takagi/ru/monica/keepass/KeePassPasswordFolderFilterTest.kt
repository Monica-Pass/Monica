package takagi.ru.monica.keepass

import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Exercise the same list read as PasswordListContent, with real group and entry UUIDs. */
class KeePassPasswordFolderFilterTest {
    @Test fun twoDistinctFoldersAndAStalePath() = checkFolders(duplicateName = false)
    @Test fun sameNamedFoldersWithAndWithoutAnIdentity() = checkFolders(duplicateName = true)

    private fun checkFolders(duplicateName: Boolean) = runBlocking {
        KeePassDeleteInvestigationTest().scenario { model, service, id, _, uri ->
            suspend fun browser() = service.openNativeBrowser(id).getOrThrow()
            val original = browser()
            val root = original.rootGroup.identity.groupUuid
            val name = "个人/登录"
            val first = service.createNativeGroup(id, root, name, original.sourceRevision.sha256).getOrThrow()
            val second = service.createNativeGroup(id, root, if (duplicateName) name else "Work", browser().sourceRevision.sha256).getOrThrow()
            val entries = original.entries.take(2)
            for ((entry, group) in entries.zip(listOf(first, second))) {
                service.moveNativeEntries(id, setOf(entry.identity.entryUuid), group.identity.groupUuid,
                    browser().sourceRevision.sha256).getOrThrow()
            }
            val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
            fun bytes() = resolver.openInputStream(uri)!!.use { it.readBytes() }
            val before = bytes()
            val store = requireNotNull(model.monicaKeePassStore)
            val rows = store.refresh(id).rows
            fun visible(path: String?, uuid: String? = null) =
                model.filterNativeListRows(rows, KeePassPasswordNativeScope(id, path, uuid), "").map { it.keepassEntryUuid }
            val path = requireNotNull(first.legacyPath)
            assertEquals(300, visible(null).size)
            for ((entry, group) in entries.zip(listOf(first, second))) {
                assertEquals(listOf(entry.identity.entryUuid.toString()), visible("Old name", group.identity.groupUuid.toString()))
            }
            if (duplicateName) {
                assertEquals(path, second.legacyPath)
                assertTrue(visible(path).isEmpty())
                assertTrue(visible(name).isEmpty())
            } else {
                assertEquals(listOf(entries[0].identity.entryUuid.toString()), visible(path))
                assertEquals(listOf(entries[0].identity.entryUuid.toString()), visible(name))
                assertEquals(listOf(entries[1].identity.entryUuid.toString()), visible(second.legacyPath))
                assertTrue(visible("No longer present").isEmpty())
            }
            // An explicit but obsolete or malformed UUID must never select the path's new owner.
            assertTrue(visible(path, UUID.randomUUID().toString()).isEmpty())
            assertTrue(visible(path, "invalid-uuid").isEmpty())
            val shortcuts = takagi.ru.monica.ui.buildKeePassGroupQuickFolderShortcuts(
                InstrumentationRegistry.getInstrumentation().targetContext, id,
                service.listGroups(id).getOrThrow(), rows, isSearchActive = false)
            for ((entry, group) in entries.zip(listOf(first, second))) {
                val shortcut = shortcuts.single {
                    (it.targetFilter as? takagi.ru.monica.viewmodel.CategoryFilter.KeePassGroupFilter)?.groupUuid ==
                        group.identity.groupUuid.toString()
                }
                assertEquals(1, shortcut.passwordCount)
                val target = requireNotNull(KeePassPasswordNativeScope.from(shortcut.targetFilter))
                assertEquals(listOf(entry.identity.entryUuid.toString()), visible(target.groupPath, target.groupUuid))
            }
            assertEquals(shortcuts.size, shortcuts.distinctBy { it.key }.size)
            val unknownTarget = rows.first().copy(id = 0, keepassEntryUuid = null, keepassGroupUuid = null,
                keepassGroupPath = if (duplicateName) path else "No longer present")
            val failure = runCatching { store.save(id, listOf(unknownTarget), emptyMap()) }.exceptionOrNull()
            assertEquals("KeePass group is missing or ambiguous", failure?.message)
            assertArrayEquals(before, bytes())
        }
    }
}
