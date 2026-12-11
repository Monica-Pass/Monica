package takagi.ru.monica.autofill_ng.builder

import android.content.Context
import android.graphics.drawable.Icon
import android.util.TypedValue
import android.view.View
import android.view.autofill.AutofillId
import android.widget.RemoteViews
import takagi.ru.monica.R
import takagi.ru.monica.utils.AppLocaleStringResolver
import kotlin.math.roundToInt

internal enum class AutofillDropdownPosition(
    val credentialBackground: Int,
    val actionBackground: Int,
    val topPaddingDp: Int,
    val bottomPaddingDp: Int,
) {
    SINGLE(R.drawable.autofill_dd_credential_bg, R.drawable.autofill_dd_action_bg, 4, 4),
    FIRST(R.drawable.autofill_dd_credential_bg_top, R.drawable.autofill_dd_action_bg_top, 4, 1),
    MIDDLE(R.drawable.autofill_dd_credential_bg_middle, R.drawable.autofill_dd_action_bg_middle, 1, 1),
    LAST(R.drawable.autofill_dd_credential_bg_bottom, R.drawable.autofill_dd_action_bg_bottom, 1, 4),
}

/** Each field can show a different subset of the same FillResponse. Count only rows we attached. */
internal class AutofillDropdownOrder(
    private val manualTargets: Set<AutofillId>,
    private val filteredTargets: Set<AutofillId>,
) {
    private val fieldsWithPreviousRows = mutableSetOf<AutofillId>()

    fun position(id: AutofillId, last: Boolean = false): AutofillDropdownPosition {
        // Android owns filtering for a typed value. Keep newly requested filtered rows self-contained.
        if (id in filteredTargets) return AutofillDropdownPosition.SINGLE
        val first = id !in fieldsWithPreviousRows
        return when {
            last && first -> AutofillDropdownPosition.SINGLE
            last -> AutofillDropdownPosition.LAST
            id !in manualTargets -> AutofillDropdownPosition.SINGLE
            first -> AutofillDropdownPosition.FIRST
            else -> AutofillDropdownPosition.MIDDLE
        }
    }

    fun added(ids: Collection<AutofillId>) {
        fieldsWithPreviousRows.addAll(ids)
    }
}

internal object AutofillDropdownPresentation {
    private const val OUTER_HORIZONTAL_PADDING_DP = 4

    fun credential(
        context: Context,
        title: String,
        account: String,
        position: AutofillDropdownPosition,
        entryIcon: Icon? = null,
    ): RemoteViews {
        val primary = account.ifBlank { title }
        val secondary = title.takeIf { it.isNotBlank() && it != primary }
        val sidePad = dp(context, OUTER_HORIZONTAL_PADDING_DP)
        return RemoteViews(context.packageName, R.layout.autofill_dd_row_credential).apply {
            setViewPadding(
                R.id.autofill_dd_credential_root,
                sidePad,
                dp(context, position.topPaddingDp),
                sidePad,
                dp(context, position.bottomPaddingDp),
            )
            setInt(R.id.autofill_dd_credential_card, "setBackgroundResource", position.credentialBackground)
            // Always bind both states: Android may reapply this row to an existing view.
            if (entryIcon != null) setImageViewIcon(R.id.autofill_dd_app_icon, entryIcon)
            setViewVisibility(R.id.autofill_dd_app_icon, if (entryIcon == null) View.GONE else View.VISIBLE)
            setViewVisibility(R.id.autofill_dd_badge_icon, if (entryIcon == null) View.VISIBLE else View.GONE)
            setInt(R.id.autofill_dd_badge_frame, "setBackgroundResource",
                if (entryIcon == null) R.drawable.autofill_dd_badge_bg_indigo else 0)
            setTextViewText(R.id.autofill_dd_primary_label, primary)
            setTextViewText(R.id.autofill_dd_secondary_label, secondary.orEmpty())
            setViewVisibility(R.id.autofill_dd_secondary_row, if (secondary == null) View.GONE else View.VISIBLE)
        }
    }

    fun manual(
        context: Context,
        locked: Boolean,
        position: AutofillDropdownPosition,
    ): RemoteViews = action(
        context = context,
        position = position,
        background = position.actionBackground,
        emblem = if (locked) R.drawable.autofill_dd_ic_clover_lock else R.drawable.autofill_dd_ic_clover_vault,
        title = if (locked) R.string.autofill_dd_unlock_title else R.string.autofill_dd_manual_title,
        subtitle = if (locked) R.string.autofill_dd_unlock_subtitle else R.string.autofill_dd_manual_subtitle,
    )

    fun suggestion(context: Context, position: AutofillDropdownPosition): RemoteViews = action(
        context = context,
        position = position,
        background = position.credentialBackground,
        emblem = R.drawable.autofill_dd_ic_clover_suggest,
        title = R.string.password_suggestion_title,
        subtitle = R.string.autofill_dd_suggest_subtitle,
    )

    private fun action(
        context: Context,
        position: AutofillDropdownPosition,
        background: Int,
        emblem: Int,
        title: Int,
        subtitle: Int,
    ): RemoteViews {
        val strings = AppLocaleStringResolver(context)
        val sidePad = dp(context, OUTER_HORIZONTAL_PADDING_DP)
        return RemoteViews(context.packageName, R.layout.autofill_dd_row_action).apply {
            setViewPadding(
                R.id.autofill_dd_action_root,
                sidePad,
                dp(context, position.topPaddingDp),
                sidePad,
                dp(context, position.bottomPaddingDp),
            )
            setInt(R.id.autofill_dd_action_card, "setBackgroundResource", background)
            setImageViewResource(R.id.autofill_dd_action_emblem, emblem)
            setTextViewText(R.id.autofill_dd_action_title, strings.get(title))
            setTextViewText(R.id.autofill_dd_action_subtitle, strings.get(subtitle))
        }
    }

    private fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).roundToInt()
}
