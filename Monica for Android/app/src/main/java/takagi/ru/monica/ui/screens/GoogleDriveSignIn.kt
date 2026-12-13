package takagi.ru.monica.ui.screens

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.utils.GoogleDriveAccountSession
import takagi.ru.monica.utils.GoogleDriveAuthManager
import takagi.ru.monica.utils.GoogleDriveAuthorizationStep

/** The account chosen here is checked again against userinfo after consent, including on recreation. */
@Composable
internal fun rememberGoogleDriveSignIn(onAccount: (GoogleDriveAccountSession) -> Unit, onError: (Throwable) -> Unit): () -> Unit {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val auth = remember(context) { GoogleDriveAuthManager(context) }
    val scope = rememberCoroutineScope()
    val success by rememberUpdatedState(onAccount)
    val failure by rememberUpdatedState(onError)
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun fail(e: Throwable) {
        busy = false; pending = null
        failure(when ((e as? ApiException)?.statusCode) {
            CommonStatusCodes.DEVELOPER_ERROR -> IllegalStateException(resources.getString(R.string.drive_oauth_setup))
            CommonStatusCodes.CANCELED -> CancellationException(resources.getString(R.string.cloud_message_google_cancelled))
            else -> e
        })
    }
    fun finish(session: GoogleDriveAccountSession) {
        busy = false; pending = null; success(session.copy(accessToken = null))
    }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val email = pending
        if (email == null || result.resultCode != Activity.RESULT_OK) fail(CancellationException(resources.getString(R.string.cloud_message_google_cancelled)))
        else scope.launch {
            try { finish(auth.completeAuthorization(result.data,email)) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (e: Exception) { fail(e) }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val account = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.trim()
        if (result.resultCode != Activity.RESULT_OK || account.isNullOrEmpty() ||
            result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE) != "com.google") {
            fail(CancellationException(resources.getString(R.string.cloud_message_google_cancelled)))
        } else scope.launch {
            pending = account
            try {
                when (val step = auth.beginAuthorization(account)) {
                    is GoogleDriveAuthorizationStep.Authorized -> finish(step.session)
                    is GoogleDriveAuthorizationStep.ResolutionRequired -> consent.launch(IntentSenderRequest.Builder(step.pendingIntent).build())
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (e: Exception) { fail(e) }
        }
    }
    return {
        if (!busy) {
            busy = true
            try { picker.launch(AccountManager.newChooseAccountIntent(null,null,arrayOf("com.google"),null,null,null,null)) }
            catch (e: Exception) { fail(e) }
        }
    }
}
