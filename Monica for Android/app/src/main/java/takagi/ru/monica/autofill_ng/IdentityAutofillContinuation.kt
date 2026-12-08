package takagi.ru.monica.autofill_ng

import android.app.assist.AssistStructure
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.security.SecurityManager
import java.util.UUID

/** A short-lived ranking hint, never a fill authorization or a cache of profile values. */
internal object IdentityAutofillContinuation {
    private const val KEY = "monica.identity.continuation"
    private const val TTL = 90_000L
    internal data class Scope(val target: String, val form: String, val fields: Set<AutofillId>)
    private data class Entry(val token: String, val scope: Scope, val itemKey: List<Any?>,
        val generation: Long, val until: Long)
    private var entry: Entry? = null

    private fun key(item: SecureItem): List<Any?> = listOf(item.id, item.itemType,
        item.keepassDatabaseId, item.keepassEntryUuid, item.bitwardenVaultId, item.bitwardenCipherId,
        item.mdbxDatabaseId, item.mdbxNativeRef, item.bitwardenRevisionDate,
        // Embedded wallet projections get fresh timestamps on each decode. Compare content,
        // retaining only a digest, rather than treating projection creation time as a revision.
        java.security.MessageDigest.getInstance("SHA-256").digest(item.itemData.toByteArray(Charsets.UTF_8)).toList())

    @Synchronized fun clear() { entry = null }
    @Synchronized fun clientState(state: Bundle?): Bundle? {
        val current = current() ?: return null
        if (state?.getString(KEY) != current.token) return null
        return Bundle().apply { putString(KEY, current.token) }
    }

    @Synchronized fun remember(scope: Scope?, item: SecureItem): Bundle? {
        clear()
        if (Build.VERSION.SDK_INT < 28 || scope == null || item.isDeleted || item.isArchived) return null
        val token = UUID.randomUUID().toString()
        entry = Entry(token, scope, key(item), SecurityManager.dataReadGeneration.value,
            SystemClock.elapsedRealtime() + TTL)
        return Bundle().apply { putString(KEY, token) }
    }

    @Synchronized fun matches(state: Bundle?, scope: Scope?, item: SecureItem): Boolean {
        val current = current() ?: return false
        return state?.getString(KEY) == current.token && scope != null &&
            sameFormWithNewFields(current.scope, scope) && !item.isDeleted && !item.isArchived &&
            current.itemKey == key(item)
    }

    internal fun sameFormWithNewFields(previous: Scope, next: Scope): Boolean =
        previous.target == next.target && previous.form == next.form &&
            previous.fields.intersect(next.fields).isNotEmpty() &&
            (next.fields - previous.fields).isNotEmpty()

    private fun current(): Entry? {
        val value = entry ?: return null
        if (SystemClock.elapsedRealtime() >= value.until ||
            SecurityManager.dataReadGeneration.value != value.generation) { clear(); return null }
        return value
    }

    /** Refuse continuation if the provider cannot identify the current form and a surviving anchor.
     * The parser's scoped IDs are the only targets; traversing parents never adds fill fields.
     */
    fun scope(intent: Intent, args: AutofillPickerActivityV2.Args): Scope? {
        val ids = args.autofillIds.orEmpty().toSet()
        if (ids.isEmpty() || ids.size > 100) return null
        val structure = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(AutofillManager.EXTRA_ASSIST_STRUCTURE, AssistStructure::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<AssistStructure>(AutofillManager.EXTRA_ASSIST_STRUCTURE)
        } ?: return null
        if (structure.activityComponent?.packageName != args.applicationId) return null
        data class Node(val node: AssistStructure.ViewNode, val parent: AutofillId?, val form: String?)
        val pending = ArrayDeque<Node>()
        repeat(structure.windowNodeCount) { pending.add(Node(structure.getWindowNodeAt(it).rootViewNode, null, null)) }
        val keys = mutableSetOf<String>()
        val members = mutableMapOf<String, MutableSet<AutofillId>>()
        val found = mutableSetOf<AutofillId>()
        var visited = 0
        while (pending.isNotEmpty() && visited++ < 10_000) {
            val (node, parent, ancestorForm) = pending.removeFirst()
            val attrs = node.htmlInfo.validAttributes().associate { it.first.lowercase() to it.second }
            val form = if (node.htmlInfo?.tag.equals("form", true)) {
                attrs["id"]?.takeIf(String::isNotBlank)?.let { "id:$it" }
                    ?: attrs["name"]?.takeIf(String::isNotBlank)?.let { "name:$it" }
            } else ancestorForm
            val id = node.autofillId
            val web = args.isWebView || !args.webDomain.isNullOrBlank()
            val formKey = if (web) attrs["form"]?.takeIf(String::isNotBlank)?.let { "id:$it" } ?: form
                else parent?.toString()
            if (formKey != null && formKey.length <= 512) {
                val detail = attrs["autocomplete"]?.let(AutofillHtmlHintTokens::detail)
                val key = listOf(formKey, detail?.section, detail?.mode, detail?.contact).toString()
                if (id != null && node.autofillType in setOf(android.view.View.AUTOFILL_TYPE_TEXT, android.view.View.AUTOFILL_TYPE_LIST)) {
                    members.getOrPut(key) { mutableSetOf() }.add(id)
                }
                if (id in ids) { keys += key; if (id != null) found += id }
            }
            repeat(node.childCount) { pending.add(Node(node.getChildAt(it), id, form)) }
        }
        if (pending.isNotEmpty() || found != ids || keys.size != 1) return null
        val fields = members[keys.single()]?.takeIf { it.size in 1..100 } ?: return null
        return Scope(listOf(structure.activityComponent.flattenToString(), args.applicationId,
            args.webScheme, args.webDomain).toString(), keys.single(), fields)
    }
}
