package takagi.ru.monica.bitwarden.service

import java.io.IOException
import java.io.InterruptedIOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okhttp3.ResponseBody
import retrofit2.Response

// Retrofit buffers this non-streaming GET, so a broken body fails before fetch returns.
// Retry only the download, never the preceding writes or local snapshot publication.
internal suspend fun downloadBitwardenSync(
    requireCurrent: () -> Unit,
    fetch: suspend () -> Response<ResponseBody>
): Response<ResponseBody> {
    currentCoroutineContext().ensureActive()
    requireCurrent()
    return try {
        fetch()
    } catch (error: IOException) {
        currentCoroutineContext().ensureActive()
        if (error is InterruptedIOException ||
            classifyBitwardenLoginError(error) != BitwardenLoginError.NetworkIo
        ) throw error
        delay(350)
        requireCurrent()
        currentCoroutineContext().ensureActive()
        fetch()
    }
}
