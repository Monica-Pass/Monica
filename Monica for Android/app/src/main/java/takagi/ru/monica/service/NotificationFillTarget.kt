package takagi.ru.monica.service

import takagi.ru.monica.autofill_ng.AutofillRequestContextPolicy
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.autofill.AutofillId
import takagi.ru.monica.autofill_ng.AutofillHostPolicy
import takagi.ru.monica.autofill_ng.LiveFillRequest

/** A short-lived handle to the original controls. No rescanning for substitute destinations. */
internal class NotificationFillTarget private constructor(
    private val request: LiveFillRequest,
    private val windowId: Int,
    private val rootNode: AccessibilityNodeInfo,
    private val documents: List<AccessibilityNodeInfo>,
    private val nodes: Map<AutofillId, AccessibilityNodeInfo>,
    private val address: String?,
    private val roots: () -> List<AccessibilityNodeInfo>,
    private val browserAddress: (AccessibilityNodeInfo) -> String?,
) {
    private fun snapshot(): Snapshot? = roots().singleOrNull { it.windowId == windowId }
        ?.let { scan(request, it, browserAddress) }

    fun isCurrent(): Boolean {
        val current = snapshot() ?: return false
        return current.root == rootNode && current.documents == documents && current.nodes == nodes && current.address == address
    }

    suspend fun fill(values: Map<AutofillId, String>, authorized: suspend () -> Boolean): Boolean {
        if (values.isEmpty() || !nodes.keys.containsAll(values.keys)) return false
        for ((id, value) in values) {
            // Revalidate both origin and selected credential before EACH write. Never paste or retry another node.
            if (!authorized() || !isCurrent()) return false
            val node = nodes.getValue(id)
            if (!node.refresh() || !node.isEditable || !node.isVisibleToUser || !node.isEnabled) return false
            if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
                })) return false
        }
        return true
    }

    companion object {
        private data class Snapshot(val root: AccessibilityNodeInfo, val documents: List<AccessibilityNodeInfo>,
            val nodes: Map<AutofillId, AccessibilityNodeInfo>, val address: String?)

        fun capture(request: LiveFillRequest, windows: () -> List<AccessibilityWindowInfo>,
            browserAddress: (AccessibilityNodeInfo) -> String?): NotificationFillTarget? {
            val roots = { windows().filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .mapNotNull { it.root }.filter { it.packageName?.toString() == request.args.applicationId } }
            val found = roots().mapNotNull { scan(request, it, browserAddress) }.singleOrNull() ?: return null
            // The framework identified the focused field before showing its suggestion window.
            // Accessibility focus can already belong to that window; require a unique form instead.
            return NotificationFillTarget(request, found.root.windowId, found.root, found.documents,
                found.nodes, found.address, roots, browserAddress)
        }

        private fun scan(request: LiveFillRequest, root: AccessibilityNodeInfo,
            browserAddress: (AccessibilityNodeInfo) -> String?): Snapshot? {
            if (request.fields.isEmpty() || root.packageName?.toString() != request.args.applicationId) return null
            val editable = mutableListOf<AccessibilityNodeInfo>()
            val documents = mutableListOf<AccessibilityNodeInfo>()
            val todo = ArrayDeque<AccessibilityNodeInfo>()
            todo.add(root)
            var count = 0
            while (todo.isNotEmpty()) {
                if (++count > 1_000) return null
                val node = todo.removeFirst()
                if (node.className?.toString()?.endsWith("WebView") == true) documents += node
                if (node.isEditable && node.isVisibleToUser && node.isEnabled && node.packageName == root.packageName) editable += node
                if (node.childCount > 1_000 - count - todo.size) return null
                repeat(node.childCount) { node.getChild(it)?.let(todo::add) }
            }
            val nodes = linkedMapOf<AutofillId, AccessibilityNodeInfo>()
            for (field in request.fields) {
                val matches = editable.filter { candidate ->
                    (candidate.isPassword || LiveFillRequest.isPasswordInputType(candidate.inputType)) == field.password && when {
                        field.htmlId != null -> candidate.viewIdResourceName?.substringAfterLast(":id/") == field.htmlId
                        field.resourceId != null -> candidate.viewIdResourceName == field.resourceId
                        field.description != null -> candidate.contentDescription?.toString() == field.description
                        field.hint != null -> candidate.hintText?.toString() == field.hint
                        else -> false
                    }
                }
                val node = matches.singleOrNull() ?: return null
                if (node in nodes.values) return null
                nodes[field.id] = node
            }
            val address = browserAddress(root)
            // Known browsers must supply a current, matching address; an empty address fails closed.
            if (AutofillRequestContextPolicy.isKnownBrowser(request.args.applicationId.orEmpty())) {
                val url = AutofillHostPolicy.explicitAddress(address) ?: return null
                if (url.host != AutofillHostPolicy.host(request.args.webDomain) ||
                    !url.scheme.equals(request.args.webScheme, true)) return null
                if (documents.isEmpty() || nodes.values.any { field ->
                        generateSequence(field.parent) { it.parent }.take(32).none { it in documents }
                    }) return null
                val parent = nodes.values.firstOrNull()?.parent ?: return null
                if (nodes.values.any { it.parent != parent }) return null
                if (nodes.size > 1 && parent.className?.toString()?.endsWith("WebView") == true) return null
            }
            return Snapshot(root, documents, nodes, address)
        }
    }
}
