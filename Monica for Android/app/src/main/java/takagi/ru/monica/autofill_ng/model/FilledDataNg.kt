package takagi.ru.monica.autofill_ng.model

import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.inline.InlinePresentationSpec

data class FilledData(
    val filledPartitions: List<FilledPartition>,
    val ignoreAutofillIds: List<AutofillId>,
    val originalPartition: AutofillPartition,
    val uri: String?,
    val vaultItemInlinePresentationSpec: InlinePresentationSpec?,
    val isVaultLocked: Boolean,
)

data class FilledPartition(
    val autofillCipher: AutofillCipher.Login,
    val filledItems: List<FilledItem>,
    val inlinePresentationSpec: InlinePresentationSpec?,
    val requiresAuthentication: Boolean = false,
    val codeOnSelection: Boolean = false,
)

data class FilledItem(
    val autofillId: AutofillId,
    val value: AutofillValue?,
)
