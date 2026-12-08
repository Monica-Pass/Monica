package takagi.ru.monica.keepass

import app.keemobile.kotpass.models.*
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class KeePassTransferReferencesTest {
    private fun entry(vararg fields: Pair<String, String>) = Entry(UUID.randomUUID(),
        fields = EntryFields.of(*fields.map { it.first to EntryValue.Plain(it.second) }.toTypedArray()))
    private fun rejected(entries: List<Entry>, selected: Entry, move: Boolean = true) {
        assertThrows(IllegalStateException::class.java) {
            KeePassTransferReferences.requireTransfer(entries, setOf(selected.uuid), move)
        }
    }
    @Test fun uuidConsumerPreventsMovingItsTargetButAllowsCopyingTarget() {
        val target = entry("Password" to "synthetic")
        val consumer = entry("Password" to "{REF:P@I:${target.uuid.toString().replace("-", "")}}")
        rejected(listOf(target, consumer), target)
        KeePassTransferReferences.requireTransfer(listOf(target, consumer), setOf(target.uuid), false)
    }
    @Test fun outgoingReferencesNeverBecomeDanglingCopies() {
        val source = entry("Password" to "{REF:P@T:Elsewhere}")
        rejected(listOf(source), source, false)
        rejected(listOf(source), source, true)
    }
    @Test fun allSearchScopesIncludePartialAndIndirectFieldValues() {
        for ((code, field) in mapOf("T" to "Title", "U" to "UserName", "P" to "Password",
            "A" to "URL", "N" to "Notes", "O" to "Custom")) {
            val target = entry(field to "prefix NEEDLE suffix")
            rejected(listOf(target, entry("Password" to "{ref:P@$code:needle}")), target)
        }
        val target = entry("Title" to "{S:Alias}", "Alias" to "needle")
        rejected(listOf(target, entry("Password" to "{REF:P@T:needle}")), target)
    }
    @Test fun historyAndAutoTypeAndGroupReferencesAreProtected() {
        val target = entry("Title" to "needle")
        val ref = "{REF:P@T:needle}"
        val versions = listOf(entry().copy(history = listOf(entry("Password" to ref))),
            entry().copy(overrideUrl = ref),
            entry().copy(autoType = AutoTypeData(true, defaultSequence = ref)),
            entry().copy(autoType = AutoTypeData(true, items = listOf(AutoTypeItem(ref, "{ENTER}")))))
        versions.forEach { rejected(listOf(target, it), target) }
        assertThrows(IllegalStateException::class.java) {
            KeePassTransferReferences.requireTransfer(listOf(target), setOf(target.uuid), true, listOf(ref))
        }
    }
    @Test fun unrelatedReferencesAllowMovingIndependentRecords() {
        val target = entry("Title" to "independent")
        val other = entry("Title" to "other")
        KeePassTransferReferences.requireTransfer(listOf(target, other,
            entry("Password" to "{REF:P@T:other}")), setOf(target.uuid), true)
    }
    @Test fun copiedEmptyGroupsCannotCarryDatabaseScopedReferences() {
        val group = Group(UUID.randomUUID(), "Synthetic group", notes = "{REF:P@T:elsewhere}")
        assertThrows(IllegalStateException::class.java) {
            KeePassTransferReferences.requireTransfer(group, emptySet(), false, setOf(group.uuid))
        }
        val autoType = group.copy(notes = "", defaultAutoTypeSequence = "{REF:U@T:elsewhere}")
        assertThrows(IllegalStateException::class.java) {
            KeePassTransferReferences.requireTransfer(autoType, emptySet(), true, setOf(group.uuid))
        }
        KeePassTransferReferences.requireTransfer(group.copy(notes = "ordinary notes"), emptySet(), true, setOf(group.uuid))
    }
    @Test fun unknownOrDynamicReferenceSyntaxFailsClosed() {
        val target = entry("Title" to "needle")
        for (ref in listOf("{REF:P@T:{S:Search}}", "{REF:X@Z:needle}", "{REF:broken")) {
            rejected(listOf(target, entry("Password" to ref)), target)
        }
    }
}
