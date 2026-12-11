package design.monica.details.autofilldesign

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.RemoteViews
import design.monica.details.R
import java.util.Locale

/**
 * Worker-safe Android RemoteViews builders for Monica's native vertical autofill dropdown.
 *
 * Uses only standard @RemoteView widgets and @RemotableViewMethod mutations so the exact same
 * XML layouts and resource contracts inflate safely inside Android's system FillUi popup.
 */
internal object AutofillDropdownRemoteViews {

    fun createCredentialRow(
        context: Context,
        spec: AutofillDropdownRowSpec.Credential,
        position: AutofillRowGroupPosition = AutofillRowGroupPosition.SINGLE,
    ): RemoteViews {
        val account = spec.accountIdentifier.trim()
        val service = spec.serviceTitle.trim()
        val hasSeparateAccount = account.isNotEmpty()
        val primaryText = if (hasSeparateAccount) account else service
        val secondaryText = if (hasSeparateAccount && service.isNotEmpty() && service != account) {
            service
        } else {
            ""
        }
        val tagText = spec.optionalTagRes?.let { context.getString(it) }.orEmpty()
        val showSecondaryRow = secondaryText.isNotEmpty() || tagText.isNotEmpty()
        val tone = spec.tone

        return RemoteViews(context.packageName, R.layout.autofill_dd_row_credential).apply {
            setInt(R.id.autofill_dd_credential_card, "setBackgroundResource", position.credentialBgRes)
            setInt(R.id.autofill_dd_badge_frame, "setBackgroundResource", tone.badgeBgRes)
            setImageViewResource(R.id.autofill_dd_badge_icon, tone.keyIconRes)

            setTextViewText(R.id.autofill_dd_primary_label, primaryText)

            if (showSecondaryRow) {
                setViewVisibility(R.id.autofill_dd_secondary_row, View.VISIBLE)
                if (tagText.isNotEmpty()) {
                    setTextViewText(R.id.autofill_dd_tag_chip, tagText)
                    setViewVisibility(R.id.autofill_dd_tag_chip, View.VISIBLE)
                } else {
                    setViewVisibility(R.id.autofill_dd_tag_chip, View.GONE)
                }
                if (secondaryText.isNotEmpty()) {
                    setTextViewText(R.id.autofill_dd_secondary_label, secondaryText)
                    setViewVisibility(R.id.autofill_dd_secondary_label, View.VISIBLE)
                } else {
                    setViewVisibility(R.id.autofill_dd_secondary_label, View.GONE)
                }
            } else {
                setViewVisibility(R.id.autofill_dd_secondary_row, View.GONE)
            }

            val accessibilityLabel = context.getString(
                R.string.autofill_dd_credential_cd,
                primaryText,
                secondaryText.ifEmpty { primaryText },
            )
            setContentDescription(R.id.autofill_dd_credential_card, accessibilityLabel)
        }
    }

    fun createActionRow(
        context: Context,
        spec: AutofillDropdownRowSpec.ManualAction,
        position: AutofillRowGroupPosition = AutofillRowGroupPosition.SINGLE,
    ): RemoteViews {
        val titleRes = if (spec.isLockedPrompt) {
            R.string.autofill_dd_unlock_title
        } else {
            R.string.autofill_dd_manual_title
        }
        val subtitleRes = if (spec.isLockedPrompt) {
            R.string.autofill_dd_unlock_subtitle
        } else {
            R.string.autofill_dd_manual_subtitle
        }
        val emblemRes = if (spec.isLockedPrompt) {
            R.drawable.autofill_dd_ic_clover_lock
        } else {
            R.drawable.autofill_dd_ic_clover_vault
        }
        val contentDescRes = if (spec.isLockedPrompt) {
            R.string.autofill_dd_unlock_cd
        } else {
            R.string.autofill_dd_manual_cd
        }

        return RemoteViews(context.packageName, R.layout.autofill_dd_row_action).apply {
            setInt(R.id.autofill_dd_action_card, "setBackgroundResource", position.actionBgRes)
            setImageViewResource(R.id.autofill_dd_action_emblem, emblemRes)
            setTextViewText(R.id.autofill_dd_action_title, context.getString(titleRes))
            setTextViewText(R.id.autofill_dd_action_subtitle, context.getString(subtitleRes))
            setViewVisibility(R.id.autofill_dd_action_subtitle, View.VISIBLE)
            setContentDescription(R.id.autofill_dd_action_card, context.getString(contentDescRes))
        }
    }

    fun createPasswordSuggestionRow(
        context: Context,
        position: AutofillRowGroupPosition = AutofillRowGroupPosition.SINGLE,
    ): RemoteViews {
        return RemoteViews(context.packageName, R.layout.autofill_dd_row_action).apply {
            setInt(R.id.autofill_dd_action_card, "setBackgroundResource", position.credentialBgRes)
            setImageViewResource(R.id.autofill_dd_action_emblem, R.drawable.autofill_dd_ic_clover_suggest)
            setTextViewText(R.id.autofill_dd_action_title, context.getString(R.string.autofill_dd_suggest_row_title))
            setTextViewText(
                R.id.autofill_dd_action_subtitle,
                context.getString(R.string.autofill_dd_suggest_row_subtitle),
            )
            setViewVisibility(R.id.autofill_dd_action_subtitle, View.VISIBLE)
            setContentDescription(
                R.id.autofill_dd_action_card,
                context.getString(R.string.autofill_dd_suggest_row_cd),
            )
        }
    }

    fun createRow(
        context: Context,
        spec: AutofillDropdownRowSpec,
        position: AutofillRowGroupPosition = AutofillRowGroupPosition.SINGLE,
    ): RemoteViews = when (spec) {
        is AutofillDropdownRowSpec.Credential -> createCredentialRow(context, spec, position)
        is AutofillDropdownRowSpec.ManualAction -> createActionRow(context, spec, position)
        is AutofillDropdownRowSpec.PasswordSuggestion -> createPasswordSuggestionRow(context, position)
    }

    /**
     * Builds a faithful host FillUi context using platform Theme_DeviceDefault (no Material3
     * attributes) with explicit night mode, fontScale, and locale overrides.
     */
    fun createInflationContext(
        base: Context,
        dark: Boolean,
        fontScale: Float,
        locale: Locale,
    ): Context {
        val config = Configuration(base.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            this.fontScale = fontScale
            setLocale(locale)
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
        val themedBase = base.createConfigurationContext(config)
        val platformTheme = if (dark) {
            android.R.style.Theme_DeviceDefault
        } else {
            android.R.style.Theme_DeviceDefault_Light
        }
        return ContextThemeWrapper(themedBase, platformTheme)
    }
}
