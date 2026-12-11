package design.monica.details.autofilldesign

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import design.monica.details.R
import java.util.Locale

internal enum class AutofillRowGroupPosition(
    @DrawableRes val credentialBgRes: Int,
    @DrawableRes val actionBgRes: Int,
) {
    SINGLE(
        credentialBgRes = R.drawable.autofill_dd_credential_bg,
        actionBgRes = R.drawable.autofill_dd_action_bg,
    ),
    TOP(
        credentialBgRes = R.drawable.autofill_dd_credential_bg_top,
        actionBgRes = R.drawable.autofill_dd_action_bg_top,
    ),
    MIDDLE(
        credentialBgRes = R.drawable.autofill_dd_credential_bg_middle,
        actionBgRes = R.drawable.autofill_dd_action_bg_middle,
    ),
    BOTTOM(
        credentialBgRes = R.drawable.autofill_dd_credential_bg_bottom,
        actionBgRes = R.drawable.autofill_dd_action_bg_bottom,
    );

    companion object {
        fun forIndex(index: Int, total: Int): AutofillRowGroupPosition = when {
            total <= 1 -> SINGLE
            index <= 0 -> TOP
            index >= total - 1 -> BOTTOM
            else -> MIDDLE
        }
    }
}

internal enum class AutofillBadgeTone(
    @DrawableRes val badgeBgRes: Int,
    @DrawableRes val keyIconRes: Int,
) {
    INDIGO(
        badgeBgRes = R.drawable.autofill_dd_badge_bg_indigo,
        keyIconRes = R.drawable.autofill_dd_ic_key_indigo,
    ),
    TEAL(
        badgeBgRes = R.drawable.autofill_dd_badge_bg_teal,
        keyIconRes = R.drawable.autofill_dd_ic_key_teal,
    ),
    TERRACOTTA(
        badgeBgRes = R.drawable.autofill_dd_badge_bg_terracotta,
        keyIconRes = R.drawable.autofill_dd_ic_key_terracotta,
    ),
    PLUM(
        badgeBgRes = R.drawable.autofill_dd_badge_bg_plum,
        keyIconRes = R.drawable.autofill_dd_ic_key_plum,
    );

    companion object {
        fun forAccount(accountKey: String): AutofillBadgeTone {
            val normalized = accountKey.trim().lowercase(Locale.ROOT)
            val index = Math.floorMod(normalized.hashCode(), entries.size)
            return entries[index]
        }
    }
}

internal sealed interface AutofillDropdownRowSpec {
    val stableId: String

    @Immutable
    data class Credential(
        override val stableId: String,
        val serviceTitle: String,
        val accountIdentifier: String,
        @StringRes val optionalTagRes: Int? = null,
    ) : AutofillDropdownRowSpec {
        val tone: AutofillBadgeTone
            get() = AutofillBadgeTone.forAccount(accountIdentifier.ifBlank { serviceTitle })
    }

    @Immutable
    data class ManualAction(
        override val stableId: String = "manual_action",
        val isLockedPrompt: Boolean = false,
    ) : AutofillDropdownRowSpec

    @Immutable
    data class PasswordSuggestion(
        override val stableId: String = "password_suggestion",
        val targetSite: String = "GitHub · github.com",
    ) : AutofillDropdownRowSpec
}

internal val SyntheticSuggestedPasswords: List<String> = listOf(
    "K9#mP2\$vL8@xQ4!n",
    "R4@wT7&bN3#zY9*e",
    "M6!fC8\$pK2@vW5#q",
)

internal enum class AutofillPreviewScenario(
    val wireKey: String,
    @StringRes val chipLabelRes: Int,
    val hostAppTitle: String,
    val hostAppHandle: String,
) {
    QQ_PAIR(
        wireKey = "qq_pair",
        chipLabelRes = R.string.autofill_dd_scenario_qq_pair,
        hostAppTitle = "QQ",
        hostAppHandle = "com.tencent.mobileqq · sample",
    ),
    NEW_PASSWORD(
        wireKey = "new_password",
        chipLabelRes = R.string.autofill_dd_scenario_new_password,
        hostAppTitle = "GitHub",
        hostAppHandle = "github.com · sample",
    ),
    SINGLE(
        wireKey = "single",
        chipLabelRes = R.string.autofill_dd_scenario_single,
        hostAppTitle = "QQ",
        hostAppHandle = "com.tencent.mobileqq · sample",
    ),
    SINGLE_ONLY(
        wireKey = "single_only",
        chipLabelRes = R.string.autofill_dd_scenario_single_only,
        hostAppTitle = "GitHub",
        hostAppHandle = "github.com · sample",
    ),
    ACTION_ONLY(
        wireKey = "action_only",
        chipLabelRes = R.string.autofill_dd_scenario_action_only,
        hostAppTitle = "QQ",
        hostAppHandle = "com.tencent.mobileqq · sample",
    ),
    LOCKED(
        wireKey = "locked",
        chipLabelRes = R.string.autofill_dd_scenario_locked,
        hostAppTitle = "QQ",
        hostAppHandle = "com.tencent.mobileqq · sample",
    ),
    DENSE_LONG(
        wireKey = "dense_long",
        chipLabelRes = R.string.autofill_dd_scenario_dense_long,
        hostAppTitle = "Workspace SSO",
        hostAppHandle = "sso.company-cloud.example · sample",
    ),
    GALLERY(
        wireKey = "gallery",
        chipLabelRes = R.string.autofill_dd_scenario_gallery,
        hostAppTitle = "QQ",
        hostAppHandle = "com.tencent.mobileqq · sample",
    );

    fun rows(): List<AutofillDropdownRowSpec> = when (this) {
        QQ_PAIR -> listOf(
            AutofillDropdownRowSpec.Credential(
                stableId = "qq_10000001",
                serviceTitle = "QQ",
                accountIdentifier = "10000001",
            ),
            AutofillDropdownRowSpec.Credential(
                stableId = "qq_10000002",
                serviceTitle = "QQ",
                accountIdentifier = "10000002",
            ),
            AutofillDropdownRowSpec.ManualAction(),
        )

        NEW_PASSWORD -> listOf(
            AutofillDropdownRowSpec.PasswordSuggestion(
                targetSite = "GitHub · github.com",
            ),
            AutofillDropdownRowSpec.ManualAction(),
        )

        SINGLE -> listOf(
            AutofillDropdownRowSpec.Credential(
                stableId = "qq_10000001",
                serviceTitle = "QQ",
                accountIdentifier = "10000001",
            ),
            AutofillDropdownRowSpec.ManualAction(),
        )

        SINGLE_ONLY -> listOf(
            AutofillDropdownRowSpec.Credential(
                stableId = "gh_alex",
                serviceTitle = "GitHub",
                accountIdentifier = "alex.chen@work.example",
            ),
        )

        ACTION_ONLY -> listOf(
            AutofillDropdownRowSpec.ManualAction(),
        )

        LOCKED -> listOf(
            AutofillDropdownRowSpec.ManualAction(
                stableId = "unlock_action",
                isLockedPrompt = true,
            ),
        )

        DENSE_LONG -> listOf(
            AutofillDropdownRowSpec.Credential(
                stableId = "sso_work",
                serviceTitle = "Workspace Cloud SSO",
                accountIdentifier = "chen.wei.work@company-cloud.example",
                optionalTagRes = R.string.autofill_dd_tag_work,
            ),
            AutofillDropdownRowSpec.Credential(
                stableId = "sso_personal",
                serviceTitle = "Workspace Cloud SSO",
                accountIdentifier = "chen.wei.personal@mail-service.example",
                optionalTagRes = R.string.autofill_dd_tag_personal,
            ),
            AutofillDropdownRowSpec.Credential(
                stableId = "qq_main",
                serviceTitle = "QQ",
                accountIdentifier = "10000001",
                optionalTagRes = R.string.autofill_dd_tag_main,
            ),
            AutofillDropdownRowSpec.Credential(
                stableId = "qq_alt",
                serviceTitle = "QQ",
                accountIdentifier = "10000002",
                optionalTagRes = R.string.autofill_dd_tag_alt,
            ),
            AutofillDropdownRowSpec.ManualAction(),
        )

        GALLERY -> QQ_PAIR.rows()
    }

    companion object {
        fun fromWireKey(raw: String?): AutofillPreviewScenario {
            val normalized = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.wireKey == normalized } ?: QQ_PAIR
        }
    }
}

internal enum class OemPopupSurfaceStyle {
    STANDARD,
    ALTERNATE,
}

@Immutable
internal data class AutofillPreviewLaunchConfig(
    val dark: Boolean = false,
    val widthDp: Int = DEFAULT_WIDTH_DP,
    val fontScale: Float = 1.0f,
    val language: String = DEFAULT_LANGUAGE,
    val scenario: AutofillPreviewScenario = AutofillPreviewScenario.QQ_PAIR,
    val rtl: Boolean = false,
    val reduceMotion: Boolean = false,
    val compactChrome: Boolean = false,
) {
    fun resolveLocale(): Locale =
        if (language.startsWith("en", ignoreCase = true)) {
            Locale.ENGLISH
        } else {
            Locale.SIMPLIFIED_CHINESE
        }

    companion object {
        const val DEFAULT_WIDTH_DP = 268
        const val MIN_WIDTH_DP = 176
        const val MAX_WIDTH_DP = 380
        const val DEFAULT_LANGUAGE = "zh"
    }
}
