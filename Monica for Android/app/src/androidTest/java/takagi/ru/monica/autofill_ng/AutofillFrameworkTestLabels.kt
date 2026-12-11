package takagi.ru.monica.autofill_ng

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo
import takagi.ru.monica.R

internal fun AccessibilityNodeInfo.hasMonicaPickerLabel(context: Context): Boolean {
    return listOf(R.string.autofill_dd_manual_title, R.string.autofill_dd_unlock_title, R.string.autofill_manual_entry_title)
        .any { id ->
            val label = context.getString(id)
            text?.toString() == label || contentDescription?.toString() == label
        }
}
