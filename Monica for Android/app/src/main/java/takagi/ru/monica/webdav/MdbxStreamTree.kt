package takagi.ru.monica.webdav

import android.util.Xml
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import com.thegrizzlylabs.sardineandroid.impl.SardineException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import takagi.ru.monica.utils.MdbxRemoteSyncPaths

/** An optional, single-request directory snapshot. Never fetch an href supplied by a server. */
internal data class MdbxStreamTree(val directories: Set<String>, val files: List<String>) {
    companion object {
        private const val DAV = "DAV:"
        private const val MAX_BYTES = 8L * 1024 * 1024
        private val body = """<propfind xmlns="DAV:"><prop><resourcetype/></prop></propfind>"""
            .toRequestBody("application/xml; charset=utf-8".toMediaType())

        suspend fun read(client: OkHttpClient, url: String): MdbxStreamTree? = coroutineScope {
            val request = Request.Builder().url(url.trimEnd('/') + "/").method("PROPFIND", body)
                .header("Depth", "infinity").build()
            // Depth: infinity is optional. Some servers stall instead of rejecting it.
            // Bound this probe only; the ordinary directory walk retains its full timeout.
            val call = client.newCall(request)
            val probeTimeout = TimeUnit.SECONDS.toNanos(2)
            val clientTimeout = call.timeout().timeoutNanos()
            if (clientTimeout == 0L || clientTimeout > probeTimeout) {
                call.timeout().timeout(probeTimeout, TimeUnit.NANOSECONDS)
            }
            val task = async(Dispatchers.IO) {
                try {
                    call.execute().use { response ->
                        when (response.code) {
                            400, 403, 404, 405, 409, 413, 501, 507 -> return@use null
                            207 -> Unit
                            else -> throw SardineException("MDBX stream discovery failed", response.code, response.message)
                        }
                        val source = response.body?.source() ?: return@use null
                        if (source.request(MAX_BYTES + 1)) return@use null
                        currentCoroutineContext().ensureActive()
                        try {
                            parse(request.url, source.readUtf8())
                        } catch (_: XmlPullParserException) {
                            null
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                    }
                } catch (_: InterruptedIOException) {
                    currentCoroutineContext().ensureActive()
                    null
                }
            }
            try {
                task.await()
            } catch (cancelled: CancellationException) {
                call.cancel()
                throw cancelled
            }
        }

        // A server may accept Depth: infinity but return only direct children. Require
        // the root and the full device/generation/segments hierarchy in the same response.
        internal fun parse(root: HttpUrl, xml: String): MdbxStreamTree? {
            if (xml.contains("<!DOCTYPE", ignoreCase = true) || '\uFFFD' in xml) return null
            // Some Android pull parsers tolerate EOF after the last complete response
            // even when the server truncated the multistatus document.
            val close = xml.trimEnd().substringAfterLast("</", "").substringAfterLast(':')
            if (close != "multistatus>") return null
            val reader = Xml.newPullParser()
            reader.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            reader.setInput(xml.reader())
            val paths = linkedSetOf<String>()
            val files = arrayListOf<String>()
            val parents = hashSetOf<String>()
            val prefix = root.pathSegments.dropLastWhile { it.isEmpty() }
            var href: String? = null
            var directory = false
            var hasType = false
            var ok = false
            var inResponse = false
            var inType = false
            var rootSeen = false
            var event = reader.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                if (reader.depth > 16) return null
                if (event == XmlPullParser.START_TAG) {
                    if (reader.depth == 1 && (reader.namespace != DAV || reader.name != "multistatus")) return null
                    if (reader.namespace == DAV) when (reader.name) {
                        "response" -> {
                            if (reader.depth != 2 || inResponse) return null
                            inResponse = true
                            href = null
                            directory = false
                            ok = false
                            hasType = false
                        }
                        "href" -> if (inResponse && reader.depth == 3) {
                            if (href != null) return null
                            href = reader.nextText().trim()
                        }
                        "status" -> {
                            if (!inResponse || reader.nextText().trim().split(' ').getOrNull(1) != "200") return null
                            ok = true
                        }
                        "resourcetype" -> {
                            if (!inResponse || hasType) return null
                            hasType = true
                            inType = true
                        }
                        "collection" -> if (inType) directory = true
                        "error", "responsedescription" -> return null
                    }
                } else if (event == XmlPullParser.END_TAG && reader.namespace == DAV) {
                    if (reader.name == "resourcetype") inType = false
                    if (reader.name == "response") {
                        if (!inResponse || !ok || !hasType) return null
                        inResponse = false
                        val raw = href?.takeIf { it.isNotEmpty() } ?: return null
                        val target = root.resolve(raw) ?: return null
                        if (target.scheme != root.scheme || target.host != root.host || target.port != root.port ||
                            target.query != null || target.fragment != null) return null
                        val parts = target.pathSegments.dropLastWhile { it.isEmpty() }
                        if (parts.take(prefix.size) != prefix) return null
                        val relative = parts.drop(prefix.size)
                        if (relative.any { part ->
                                part != MdbxRemoteSyncPaths.component(part) || part.any { it in "%?#" }
                            }) return null
                        val path = relative.joinToString("/")
                        if (relative.isEmpty()) {
                            if (rootSeen || !directory) return null
                            rootSeen = true
                        } else if (directory) {
                            if (relative.size > 3 || (relative.size == 3 && relative.last() != "segments")) return null
                            if (!paths.add(path)) return null
                            parents += path.substringBeforeLast('/', "")
                        } else if (relative.size == 4 && relative[2] == "segments") {
                            files += path
                        } else {
                            return null
                        }
                    }
                }
                event = reader.next()
            }
            if (!rootSeen || inResponse) return null
            if (paths.any { path ->
                    ('/' in path && path.substringBeforeLast('/') !in paths) ||
                        (path.count { it == '/' } < 2 && path !in parents)
                } || files.any { it.substringBeforeLast('/') !in paths }) return null
            return MdbxStreamTree(paths, files)
        }
    }
}
