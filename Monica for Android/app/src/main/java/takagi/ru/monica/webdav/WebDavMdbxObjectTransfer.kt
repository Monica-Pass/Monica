package takagi.ru.monica.webdav

import com.thegrizzlylabs.sardineandroid.impl.SardineException
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.asRequestBody
import takagi.ru.monica.utils.MdbxRemoteWriteMode

/** File transfers can outlive a metadata probe. Keep the gateway's authentication, TLS and backoff. */
internal class WebDavMdbxObjectTransfer(metadataClient: OkHttpClient) {
    private val client = metadataClient.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.MINUTES)
        .retryOnConnectionFailure(false)
        .build()

    /** [temporary] is owned by the caller and only published after this returns successfully. */
    suspend fun download(targetUrl: String, temporary: File) {
        execute(Request.Builder().url(targetUrl).get().build()) { response ->
            if (response.code != 200) throw SardineException("MDBX download failed", response.code, response.message)
            val body = response.body ?: throw IOException("Missing MDBX response body")
            val expected = body.contentLength()
            val copied = temporary.outputStream().use { output -> body.byteStream().copyTo(output) }
            if (expected >= 0 && copied != expected) throw IOException("Incomplete MDBX download")
        }
    }

    suspend fun write(
        targetUrl: String,
        source: File,
        mode: MdbxRemoteWriteMode,
        expectedVersion: String?
    ): String? {
        val request = Request.Builder()
            .url(targetUrl)
            .put(source.asRequestBody(OCTET_STREAM))
            .apply {
                when (mode) {
                    MdbxRemoteWriteMode.CREATE_ONLY -> header("If-None-Match", "*")
                    MdbxRemoteWriteMode.IF_MATCH -> header(
                        "If-Match",
                        expectedVersion?.takeIf(String::isNotBlank)
                            ?: throw IllegalArgumentException(
                                "WebDAV conditional replacement requires an ETag"
                            )
                    )
                    MdbxRemoteWriteMode.REPLACE -> Unit
                }
            }
            .build()

        return execute(request) { response ->
            if (response.code in SUCCESS_CODES) return@execute response.header("ETag")?.takeIf(String::isNotBlank)
            when (response.code) {
                409, 412 -> throw WebDavPreconditionException(response.code, response.body?.string().orEmpty())
                429, 503 -> throw RateLimitedIOException(
                    "WebDAV write throttled: HTTP ${response.code}",
                    RateLimitInterceptor.parseRetryAfterMillis(response.header("Retry-After"), System.currentTimeMillis())
                        ?: 30_000L
                )
                408, 500, 502, 504 -> {
                    if (response.header("Retry-After") != null) {
                        throw IOException("WebDAV write deferred: HTTP ${response.code}")
                    }
                    throw MdbxTransientUploadException(response.code)
                }
                else -> throw IOException(
                    response.body?.string().orEmpty().ifBlank { "WebDAV write failed: HTTP ${response.code}" }
                )
            }
        }
    }

    private suspend fun <T> execute(request: Request, consume: (Response) -> T): T = coroutineScope {
        val call = client.newCall(request)
        val transfer = async(Dispatchers.IO) {
            try {
                call.execute().use(consume)
            } catch (failure: IOException) {
                // A canceled socket also throws IOException. Keep coroutine cancellation as
                // the result in that case; an actual transport error must still propagate.
                currentCoroutineContext().ensureActive()
                throw failure
            }
        }
        try {
            transfer.await()
        } catch (cancelled: CancellationException) {
            // Interrupt only this socket. The scope joins the writer before its temporary file is removed.
            call.cancel()
            throw cancelled
        }
    }

    private companion object {
        val OCTET_STREAM = "application/octet-stream".toMediaType()
        val SUCCESS_CODES = setOf(200, 201, 204)
    }
}

internal class WebDavPreconditionException(
    val statusCode: Int,
    responseBody: String
) : IOException(
    "HTTP $statusCode: " + responseBody.ifBlank { "WebDAV precondition failed" }
)
