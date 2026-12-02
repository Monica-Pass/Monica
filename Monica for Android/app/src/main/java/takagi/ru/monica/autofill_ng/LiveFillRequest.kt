package takagi.ru.monica.autofill_ng

import android.app.assist.AssistStructure
import android.text.InputType
import android.view.autofill.AutofillId

/** Recheck the selected source under the short-lived return authorization. */
internal fun interface LiveFillValidation {
    suspend fun validate(authorized: () -> Boolean): Boolean
}

/** Only identifiers and field metadata: never retain the request's entered values. */
internal data class LiveFillRequest(
    val args: AutofillPickerActivityV2.Args,
    val fields: List<Field>,
    val activity: android.content.ComponentName?,
    val webOrigins: Set<Pair<String?, String?>>,
) {
    data class Field(
        val id: AutofillId,
        val resourceId: String?,
        val htmlId: String?,
        val description: String?,
        val hint: String?,
        val password: Boolean,
    )

    companion object {
        fun isPasswordInputType(inputType: Int): Boolean {
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            return when (inputType and InputType.TYPE_MASK_CLASS) {
                InputType.TYPE_CLASS_TEXT -> variation in setOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
                InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                else -> false
            }
        }

        fun from(structure: AssistStructure, args: AutofillPickerActivityV2.Args): LiveFillRequest {
            val wanted = args.autofillIds.orEmpty().toSet()
            val fields = mutableListOf<Field>()
            val origins = mutableSetOf<Pair<String?, String?>>()
            val todo = ArrayDeque<AssistStructure.ViewNode>()
            repeat(structure.windowNodeCount) { todo.add(structure.getWindowNodeAt(it).rootViewNode) }
            var visited = 0
            while (todo.isNotEmpty() && ++visited <= 2_000) {
                val node = todo.removeFirst()
                node.webDomain?.let { host -> origins += (if (android.os.Build.VERSION.SDK_INT >= 28) node.webScheme else null) to host }
                val id = node.autofillId
                if (id in wanted && id != null) {
                    val html = node.htmlInfo?.attributes.orEmpty().associate { it.first to it.second }
                    fields += Field(id,
                        node.idEntry?.let { "${node.idPackage}:id/$it" },
                        html["id"]?.takeIf(String::isNotBlank) ?: html["name"]?.takeIf(String::isNotBlank),
                        node.contentDescription?.toString()?.takeIf(String::isNotBlank),
                        node.hint?.takeIf(String::isNotBlank),
                        html["type"] == "password" || isPasswordInputType(node.inputType))
                }
                if (node.childCount > 2_000 - visited - todo.size) return LiveFillRequest(args, emptyList(), null, emptySet())
                repeat(node.childCount) { todo.add(node.getChildAt(it)) }
            }
            return LiveFillRequest(args, fields.takeIf { todo.isEmpty() && it.map(Field::id).toSet() == wanted }.orEmpty(),
                structure.activityComponent, origins)
        }
    }
}
