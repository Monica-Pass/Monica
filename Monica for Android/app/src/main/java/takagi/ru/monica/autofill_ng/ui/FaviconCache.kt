package takagi.ru.monica.autofill_ng.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.ui.screens.primaryIconWebsite
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.SSLException

/**
 * Favicon cache for fetching and storing website icons.
 */
object FaviconCache {
    private const val TAG = "FaviconCache"
    private const val CACHE_DIR_NAME = "favicons"
    private const val CACHE_VERSION = "v2"
    private const val MAX_MEMORY_CACHE_SIZE = 50 // Keep up to 50 icons in memory

    private val memoryCache = LruCache<String, ImageBitmap>(MAX_MEMORY_CACHE_SIZE)

    /**
     * Get icon for domain.
     * This function should be called from a coroutine.
     */
    suspend fun getIcon(context: Context, url: String): ImageBitmap? {
        val domain = getDomainFromUrl(url) ?: return null
        val cacheKey = hashString("$CACHE_VERSION:$domain")

        // 1. Check memory cache
        memoryCache.get(cacheKey)?.let {
            return it
        }

        try {
            // Using Google S2 service for favicons
            // sz=64 requests 64x64 icon
            val faviconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=64"

            return withContext(Dispatchers.IO) {
                memoryCache.get(cacheKey)?.let { cached ->
                    return@withContext cached
                }

                // 2. Check disk cache (IO thread)
                val cacheDir = File(context.cacheDir, CACHE_DIR_NAME)
                if (!cacheDir.exists()) {
                    cacheDir.mkdirs()
                }
                val cacheFile = File(cacheDir, "$cacheKey.png")
                if (cacheFile.exists()) {
                    try {
                        val bitmap = BitmapFactory.decodeFile(cacheFile.absolutePath)
                        if (bitmap != null) {
                            val imageBitmap = bitmap.asImageBitmap()
                            memoryCache.put(cacheKey, imageBitmap)
                            return@withContext imageBitmap
                        }
                    } catch (e: Exception) {
                        takagi.ru.monica.autofill_ng.core.AutofillLogger.e(TAG, "Error reading favicon disk cache", e)
                    }
                }

                // 3. Fetch from network
                val connection = URL(faviconUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 5000
                connection.readTimeout = 5000

                try {
                    if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                        val inputStream = connection.inputStream
                        val bitmap = BitmapFactory.decodeStream(inputStream)
                        inputStream.close()

                        if (bitmap != null) {
                            // Save to disk
                            try {
                                val out = FileOutputStream(cacheFile)
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                                out.flush()
                                out.close()
                            } catch (e: Exception) {
                                takagi.ru.monica.autofill_ng.core.AutofillLogger.e(TAG, "Error saving favicon disk cache", e)
                            }

                            // Save to memory
                            val imageBitmap = bitmap.asImageBitmap()
                            memoryCache.put(cacheKey, imageBitmap)
                            imageBitmap
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                } finally {
                    connection.disconnect()
                }
            }
        } catch (e: CancellationException) {
            // Composable left composition; this is expected during fast list updates/navigation.
            return null
        } catch (e: Exception) {
            val commonNetworkIssue = e is UnknownHostException ||
                e is SocketTimeoutException ||
                e is SSLException ||
                e is IOException

            if (commonNetworkIssue) {
                // Non-fatal and common on unstable networks/captive portals; avoid noisy red logs.
                Log.w(TAG, "Favicon fetch skipped for $domain: ${e.javaClass.simpleName}")
            } else {
                takagi.ru.monica.autofill_ng.core.AutofillLogger.w(TAG, "Unexpected favicon fetch failure for $domain", e)
            }
            return null
        }
    }

    private fun getDomainFromUrl(url: String): String? {
        val raw = url.trim()
        if (raw.isBlank()) return null
        return try {
            val uri = java.net.URI(raw)
            val domain = uri.host
            if (domain != null) {
                return normalizeDomain(domain).takeIf { it.isNotBlank() }
            }
            // Fallback for URLs without scheme
            val simpleUrl = if (raw.startsWith("http", ignoreCase = true)) raw else "http://$raw"
            java.net.URI(simpleUrl).host?.let(::normalizeDomain)?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }

    private fun normalizeDomain(domain: String): String {
        return domain
            .trim()
            .trimEnd('.')
            .lowercase(Locale.ROOT)
            .removePrefix("www.")
    }

    private fun hashString(input: String): String {
        return MessageDigest.getInstance("MD5")
            .digest(input.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}

/**
 * Returns whether a stored address identifies a web origin.
 *
 * App URIs such as `android://com.example.app` may legitimately use an
 * installed application icon. A real web address should keep its favicon as
 * the only automatic website fallback, even when an app binding is present.
 */
fun isWebAddress(url: String): Boolean {
    val raw = primaryIconWebsite(url)
    if (raw.isBlank()) return false
    val parsedRaw = runCatching { java.net.URI(raw) }.getOrNull()
    val uri = if (parsedRaw?.scheme != null) {
        parsedRaw
    } else {
        runCatching { java.net.URI("https://$raw") }.getOrNull()
    } ?: return false
    val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
    return scheme in setOf("http", "https") && !uri.host.isNullOrBlank()
}

/**
 * Composable to load website favicon.
 *
 * @param url Website URL
 * @param enabled Whether icon fetching is enabled
 */
@Composable
fun rememberFavicon(url: String, enabled: Boolean): ImageBitmap? {
    val context = LocalContext.current
    val website = remember(url) { primaryIconWebsite(url) }
    var icon by remember(website) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(website, enabled) {
        if (!enabled || website.isBlank()) return@LaunchedEffect

        // 首次加载失败时自动做短重试，避免用户必须手动关开开关触发第二次请求。
        val maxAttempts = 3
        repeat(maxAttempts) { index ->
            val loadedIcon = FaviconCache.getIcon(context, website)
            if (loadedIcon != null) {
                icon = loadedIcon
                return@LaunchedEffect
            }
            if (index < maxAttempts - 1) {
                delay((index + 1) * 600L)
            }
        }
    }

    // If enabled is false, we should still return the cached icon if available?
    // User requested: "if icon switch is off, do not load icons anymore. if cached, keep it?"
    // Requirement: "if closed, do not load icon anymore"
    // Requirement 2: "get once and cache" - handled by Cache logic
    // Requirement 3: "if closed, won't clean cache for next time usage" - handled by persistent disk cache
    
    // If enabled is false, we simply don't trigger the fetch. 
    // However, if we already have it in state (from previous render when enabled was true), 
    // allow showing it? Or hide it?
    // "如果关闭了带图标的卡片开关将不会再加载图标" -> If switch is OFF, just don't load.
    // Use case implies: Switch OFF -> Do not show icons on UI.
    // So if !enabled, return null.
    
    if (!enabled) return null
    return icon
}



