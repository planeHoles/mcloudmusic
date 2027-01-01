package com.mcloudmusic.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Process-wide Quark runtime. The cookie lives only in memory here and in the
 * Android Keystore-encrypted SharedPreferences; it is never logged.
 */
object QuarkRuntime {
    @Volatile
    var cookie: String = ""

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()
    }

    val client: QuarkClient by lazy { QuarkClient(http) }
}

private val QUARK_COOKIE_NAME = Regex("""^[!#$%&'*+.^_`|~0-9A-Za-z-]+$""")
private val QUARK_COOKIE_ATTRIBUTES = setOf(
    "domain", "expires", "httponly", "max-age", "partitioned", "path", "samesite", "secure",
)

/** Normalises a pasted or WebView-read Cookie request header. */
fun normalizeQuarkCookie(raw: String): String {
    var value = raw.trim()
    if (value.startsWith("cookie:", ignoreCase = true)) {
        value = value.substringAfter(':').trim()
    }
    value = value.replace("\r\n", ";").replace('\n', ';').replace('\r', ';')
    val pairs = LinkedHashMap<String, String>()
    for (part in value.split(';')) {
        val segment = part.trim()
        val equals = segment.indexOf('=')
        if (equals <= 0) continue
        val name = segment.substring(0, equals).trim()
        val cookieValue = segment.substring(equals + 1).trim()
        if (!QUARK_COOKIE_NAME.matches(name)) continue
        if (name.lowercase(Locale.ROOT) in QUARK_COOKIE_ATTRIBUTES) continue
        if (cookieValue.isEmpty()) continue
        pairs[name] = cookieValue
    }
    return pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

fun hasQuarkSessionCookie(cookie: String): Boolean {
    val normalized = normalizeQuarkCookie(cookie)
    if (normalized.isEmpty()) return false
    val names = normalized.split(';').mapNotNull { part ->
        part.trim().substringBefore('=', "").trim().takeIf { it.isNotEmpty() }
    }.toSet()
    return "__pus" in names || "__puus" in names
}

/** Merges Cookie headers read from several Quark WebView origins; later wins. */
fun mergeQuarkCookies(headers: List<String?>): String {
    val pairs = LinkedHashMap<String, String>()
    for (header in headers) {
        val normalized = normalizeQuarkCookie(header ?: continue)
        if (normalized.isEmpty()) continue
        for (part in normalized.split(';')) {
            val equals = part.indexOf('=')
            if (equals <= 0) continue
            pairs[part.substring(0, equals).trim()] = part.substring(equals + 1).trim()
        }
    }
    return pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

/** Applies Quark's Set-Cookie headers (notably the rotating `__puus`). */
internal fun mergeQuarkSetCookie(cookie: String, setCookies: List<String>): String {
    if (setCookies.isEmpty()) return cookie
    val pairs = LinkedHashMap<String, String>()
    for (part in cookie.split(';')) {
        val equals = part.indexOf('=')
        if (equals <= 0) continue
        val name = part.substring(0, equals).trim()
        val value = part.substring(equals + 1).trim()
        if (name.isEmpty() || value.isEmpty()) continue
        pairs[name] = value
    }
    var changed = false
    for (header in setCookies) {
        val first = header.substringBefore(';').trim()
        val equals = first.indexOf('=')
        if (equals <= 0) continue
        val name = first.substring(0, equals).trim()
        val value = first.substring(equals + 1).trim()
        if (!QUARK_COOKIE_NAME.matches(name)) continue
        if (name.lowercase(Locale.ROOT) in QUARK_COOKIE_ATTRIBUTES) continue
        if (value.isEmpty()) continue
        if (pairs[name] != value) changed = true
        pairs[name] = value
    }
    if (!changed) return cookie
    return pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

/**
 * Quark Drive API client adapted from Tingyu (MIT, halunhaku/tingyu).
 * The cloud-drive API is undocumented; the endpoint, headers, download
 * response shapes and rotating-cookie behaviour follow Tingyu's QuarkClient.kt
 * and its desktop Go client.
 */
class QuarkClient(
    private val http: OkHttpClient,
    private val driveBase: String = DEFAULT_DRIVE_BASE,
    private val cdnBase: String = DEFAULT_CDN_BASE,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val linkCache = ConcurrentHashMap<String, CachedLink>()

    /** Invoked synchronously whenever Quark rotates `__puus` in a Set-Cookie. */
    @Volatile
    var onCookieRotated: ((String) -> Unit)? = null

    suspend fun validateCookie(cookie: String): Result<Unit> = validateCookieAndGetCookie(cookie).map { }

    /**
     * Validates a cookie and returns the effective cookie after any Set-Cookie
     * rotation triggered by the validation request.
     */
    suspend fun validateCookieAndGetCookie(cookie: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = normalizeQuarkCookie(cookie)
            if (normalized.isEmpty() || !normalized.contains('=')) {
                throw QuarkAuthException("Cookie 为空或格式不正确，请粘贴完整的 Cookie 请求头")
            }
            val url = buildUrl(
                driveBase,
                "1/clouddrive/file/sort",
                listOf(
                    "pr" to "ucpro",
                    "fr" to "pc",
                    "uc_param_str" to "",
                    "pdir_fid" to "0",
                    "_page" to "1",
                    "_size" to "1",
                    "_fetch_total" to "1",
                    "_sort" to "file_type:asc,file_name:asc",
                ),
            )
            val response = getApiText(normalized, url)
            parseQuarkFolderPage(response.body)
            response.cookie
        }
    }

    /** Lists every page of one folder. A short or malformed page never looks "empty". */
    suspend fun listFolder(
        cookie: String,
        parentFid: String,
        pageSize: Int = DEFAULT_PAGE_SIZE,
        maxPages: Int = DEFAULT_MAX_PAGES,
    ): QuarkFolderListing = withContext(Dispatchers.IO) {
        listFolderBlocking(cookie, parentFid, pageSize, maxPages)
    }

    internal fun listFolderBlocking(
        cookie: String,
        parentFid: String,
        pageSize: Int = DEFAULT_PAGE_SIZE,
        maxPages: Int = DEFAULT_MAX_PAGES,
    ): QuarkFolderListing {
        val items = mutableListOf<QuarkItem>()
        var complete = true
        var reason = ""
        var knownTotal: Long? = null
        var cookieHeader = normalizeQuarkCookie(cookie)
        var page = 1
        while (page <= maxPages) {
            val url = buildUrl(
                driveBase,
                "1/clouddrive/file/sort",
                listOf(
                    "pr" to "ucpro",
                    "fr" to "pc",
                    "uc_param_str" to "",
                    "pdir_fid" to parentFid.ifBlank { "0" },
                    "_page" to page.toString(),
                    "_size" to pageSize.toString(),
                    "_fetch_total" to "1",
                    "_sort" to "file_type:asc,file_name:asc",
                ),
            )
            val response = getApiText(cookieHeader, url)
            cookieHeader = response.cookie
            val parsed = parseQuarkFolderPage(response.body)
            items.addAll(parsed.items)
            if (knownTotal == null) knownTotal = parsed.total
            if (parsed.items.size < pageSize) {
                val total = knownTotal
                if (total != null && items.size.toLong() < total) {
                    complete = false
                    reason = "目录未取全（${items.size}/$total 项）"
                }
                break
            }
            page++
            if (page > maxPages) {
                complete = false
                reason = "目录超过 $maxPages 页未取全"
            }
        }
        return QuarkFolderListing(items = items, complete = complete, incompleteReason = reason)
    }

    suspend fun getDownloadUrl(cookie: String, fid: String, force: Boolean = false): String =
        getDownloadUrlAndCookie(cookie, fid, force).first

    /**
     * Resolves a direct URL and also returns the effective rotated cookie.
     * The CDN rejects a freshly minted link with HTTP 412 unless the caller
     * sends the rotated `__puus` cookie from the same download response.
     */
    internal fun getDownloadUrlAndCookie(cookie: String, fid: String, force: Boolean = false): Pair<String, String> {
        val result = resolveLink(cookie, fid, force)
        return result.url to result.cookie
    }

    internal fun getDownloadUrlBlocking(cookie: String, fid: String, force: Boolean = false): String =
        resolveLink(cookie, fid, force).url

    private data class LinkResult(val url: String, val cookie: String)

    private fun resolveLink(cookie: String, fid: String, force: Boolean): LinkResult {
        val normalized = normalizeQuarkCookie(cookie)
        if (normalized.isEmpty()) throw QuarkAuthException("夸克网盘登录凭据已失效，请重新登录")
        val key = fid
        val now = clock()
        if (!force) {
            val cached = linkCache[key]
            if (cached != null && cached.expiresAt > now) return LinkResult(cached.url, normalized)
        }
        val endpoints = listOf(
            buildUrl(driveBase, "1/clouddrive/file/download", listOf("pr" to "ucpro", "fr" to "pc")),
            buildUrl(cdnBase, "1/clouddrive/file/download", listOf("pr" to "ucpro", "fr" to "pc")),
        )
        var lastError: Exception? = null
        var cookieHeader = normalized
        for (endpoint in endpoints) {
            try {
                val payload = JSONObject().put("fids", org.json.JSONArray().put(fid)).toString()
                val response = postApi(cookieHeader, endpoint, payload)
                cookieHeader = response.cookie
                val link = extractQuarkDownloadUrl(response.body)
                if (!link.isNullOrBlank()) {
                    linkCache[key] = CachedLink(link, now + LINK_TTL_MS)
                    return LinkResult(link, cookieHeader)
                }
                lastError = QuarkException("夸克直链响应中没有 download_url")
            } catch (error: QuarkAuthException) {
                throw error
            } catch (error: QuarkRateLimitException) {
                lastError = error
            } catch (error: Exception) {
                lastError = error
            }
        }
        if (lastError is QuarkRateLimitException) throw lastError
        throw QuarkException(lastError?.message ?: "夸克直链解析失败", lastError)
    }

    fun invalidate(fid: String) {
        linkCache.remove(fid)
    }

    fun invalidateAll() {
        linkCache.clear()
    }

    /**
     * Fetches a small asset (cover image or `.lrc` text). Audio itself is
     * streamed by Media3 through [QuarkPlaybackFactory], not through this.
     */
    suspend fun fetchAsset(cookie: String, fid: String, maxBytes: Int = 24 * 1024 * 1024): ByteArray =
        withContext(Dispatchers.IO) {
            var attempt = 0
            while (attempt <= 1) {
                val link = resolveLink(cookie, fid, attempt == 1)
                val request = Request.Builder()
                    .url(link.url)
                    .header("Cookie", link.cookie)
                    .header("User-Agent", QuarkClient.USER_AGENT)
                    .header("Referer", QuarkClient.REFERER)
                    .header("Origin", QuarkClient.ORIGIN)
                    .header("Accept", "*/*")
                    .get()
                    .build()
                try {
                    val outcome: AssetOutcome = http.newCall(request).execute().use { response ->
                        val merged = mergeQuarkSetCookie(link.cookie, response.headers.values("Set-Cookie"))
                        if (merged != link.cookie) notifyCookieRotated(merged)
                        val code = response.code
                        if (code in setOf(401, 403, 412)) {
                            if (attempt == 0) {
                                invalidate(fid)
                                AssetRetry
                            } else {
                                throw QuarkAuthException("夸克资源直链刷新失败（HTTP $code）")
                            }
                        } else {
                            if (!response.isSuccessful) throw QuarkException("夸克资源读取失败（HTTP $code）")
                            val body = response.body ?: throw QuarkException("夸克资源响应为空")
                            val bytes = body.bytes()
                            if (bytes.size > maxBytes) throw QuarkException("夸克资源过大")
                            AssetBytes(bytes)
                        }
                    }
                    when (outcome) {
                        is AssetBytes -> return@withContext outcome.bytes
                        AssetRetry -> {
                            attempt++
                            continue
                        }
                    }
                } catch (error: QuarkException) {
                    throw error
                } catch (error: IOException) {
                    if (attempt == 1) throw QuarkException("夸克资源网络错误：${error.message ?: "请求失败"}", error)
                }
                attempt++
            }
            throw QuarkException("夸克资源读取失败")
        }

    private sealed interface AssetOutcome
    private data class AssetBytes(val bytes: ByteArray) : AssetOutcome
    private data object AssetRetry : AssetOutcome

    private data class ApiResponse(val body: String, val cookie: String)

    private fun getApiText(cookie: String, url: String): ApiResponse = executeApi(cookie) { current ->
        Request.Builder()
            .url(url)
            .header("Cookie", current)
            .header("User-Agent", USER_AGENT)
            .header("Referer", REFERER)
            .header("Origin", ORIGIN)
            .header("Accept", ACCEPT)
            .get()
            .build()
    }

    private fun postApi(cookie: String, url: String, body: String): ApiResponse = executeApi(cookie) { current ->
        Request.Builder()
            .url(url)
            .header("Cookie", current)
            .header("User-Agent", USER_AGENT)
            .header("Referer", REFERER)
            .header("Origin", ORIGIN)
            .header("Accept", ACCEPT)
            .post(body.toRequestBody("application/json;charset=UTF-8".toMediaType()))
            .build()
    }

    private fun executeApi(initialCookie: String, requestFor: (String) -> Request): ApiResponse {
        var cookieHeader = normalizeQuarkCookie(initialCookie)
        var lastError: IOException? = null
        for (attempt in 0 until 3) {
            try {
                val request = requestFor(cookieHeader)
                http.newCall(request).execute().use { response ->
                    val merged = mergeQuarkSetCookie(cookieHeader, response.headers.values("Set-Cookie"))
                    if (merged != cookieHeader) {
                        cookieHeader = merged
                        notifyCookieRotated(merged)
                    }
                    val code = response.code
                    if (code == 401 || code == 403) throw QuarkAuthException()
                    if (code == 429) {
                        if (attempt < 2) {
                            Thread.sleep(900L * (attempt + 1))
                            throw RetryableRateLimit()
                        }
                        throw QuarkRateLimitException()
                    }
                    if (!response.isSuccessful) throw QuarkException("夸克网络连接异常（HTTP $code）")
                    val raw = response.body?.string().orEmpty()
                    val root = runCatching { JSONObject(raw) }.getOrNull()
                    val status = root?.optInt("status", 200) ?: 200
                    if (status == 429) {
                        if (attempt < 2) {
                            Thread.sleep(900L * (attempt + 1))
                            throw RetryableRateLimit()
                        }
                        throw QuarkRateLimitException()
                    }
                    return ApiResponse(raw, cookieHeader)
                }
            } catch (error: RetryableRateLimit) {
                lastError = null
            } catch (error: QuarkException) {
                throw error
            } catch (error: IOException) {
                lastError = error
                if (attempt < 2) {
                    try {
                        Thread.sleep(350L * (attempt + 1))
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
            }
        }
        throw QuarkException("夸克网络连接异常：${lastError?.message ?: "请求失败"}", lastError)
    }

    private fun notifyCookieRotated(cookie: String) {
        val normalized = normalizeQuarkCookie(cookie)
        if (normalized.isNotBlank()) onCookieRotated?.invoke(normalized)
    }

    private fun buildUrl(base: String, relative: String, params: List<Pair<String, String>> = emptyList()): String {
        val text = base.trimEnd('/') + "/" + relative.trimStart('/')
        val builder = text.toHttpUrlOrNull()?.newBuilder() ?: throw QuarkException("夸克接口地址无效")
        for ((name, value) in params) builder.addQueryParameter(name, value)
        return builder.build().toString()
    }

    private data class CachedLink(val url: String, val expiresAt: Long)
    private class RetryableRateLimit : Exception()

    companion object {
        const val DEFAULT_DRIVE_BASE = "https://drive-pc.quark.cn"
        const val DEFAULT_CDN_BASE = "https://drive.quark.cn"
        const val DEFAULT_PAGE_SIZE = 100
        const val DEFAULT_MAX_PAGES = 100
        const val LINK_TTL_MS = 50 * 60_000L
        const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "quark-cloud-drive/3.23.0 Chrome/112.0.5615.165 Electron/23.3.13 Safari/537.36 Channel/pckk_other_ch"
        const val REFERER = "https://pan.quark.cn/"
        const val ORIGIN = "https://pan.quark.cn"
        const val ACCEPT = "application/json, text/plain, */*"

        fun playbackHeaders(cookie: String): Map<String, String> = mapOf(
            "Cookie" to normalizeQuarkCookie(cookie),
            "User-Agent" to USER_AGENT,
            "Referer" to REFERER,
            "Origin" to ORIGIN,
            "Accept" to "*/*",
        )
    }
}
