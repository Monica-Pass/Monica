package takagi.ru.monica.autofill_ng

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import takagi.ru.monica.data.PasswordEntry

/** Empty matches are conclusive only when every requested source was read successfully. */
internal data class AutofillSaveCandidateScan(
    val candidates: List<AutofillSaveCandidate> = emptyList(),
    val nativeEntries: Map<Long, PasswordEntry> = emptyMap(),
    val unavailableSources: List<String> = emptyList(),
    val failed: Boolean = false,
    val loading: Boolean = false,
    val checkedSources: Int = 0,
    val totalSources: Int = 0,
) {
    val incomplete: Boolean get() = failed || unavailableSources.isNotEmpty()
    val requiresReview: Boolean get() = loading || incomplete || candidates.isNotEmpty()
}

/** Cancellation and revoked requests must never turn into an empty or failed UI result. */
internal suspend fun scanAutofillSaveCandidates(
    isAuthorized: () -> Boolean,
    load: suspend () -> AutofillSaveCandidateScan,
): AutofillSaveCandidateScan {
    suspend fun checkRequest() {
        coroutineContext.ensureActive()
        if (!isAuthorized()) throw CancellationException("Autofill save request revoked")
    }
    checkRequest()
    val result = try { load() }
    catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) { AutofillSaveCandidateScan(failed = true) }
    checkRequest()
    return result
}
