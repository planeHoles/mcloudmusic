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
import java.net.URLEncoder
import java.security.SecureRandom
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

/** Cookie container for the multi-hop Quark CAS login flow. */
private class QuarkLoginJar {
    private val values = LinkedHashMap<String, String>()

    fun header(): String = values.entries.joinToString("; ") { "${it.key}=${it.value}" }

    fun headerExcept(vararg excluded: String): String {
        val skip = excluded.toSet()
        return values.entries.filter { it.key !in skip }.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun has(name: String): Boolean = values.containsKey(name)

    fun names(): List<String> = values.keys.toList()

    fun mergeSetCookie(headers: List<String>) {
        for (header in headers) {
            val parts = header.split(';')
            val first = parts.firstOrNull()?.trim().orEmpty()
            val equals = first.indexOf('=')
            if (equals <= 0) continue
            val name = first.substring(0, equals).trim()
            val value = first.substring(equals + 1).trim()
            if (!QUARK_COOKIE_NAME.matches(name)) continue
            var delete = value.isEmpty()
            for (attribute in parts.drop(1)) {
                val trimmed = attribute.trim()
                if (trimmed.startsWith("Max-Age=", ignoreCase = true)) {
                    val seconds = trimmed.substringAfter('=').trim().toLongOrNull()
                    if (seconds != null && seconds <= 0L) delete = true
                }
            }
            if (delete) values.remove(name) else values[name] = value
        }
    }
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
    private val qrJars = ConcurrentHashMap<String, QuarkLoginJar>()
    private val noRedirectHttp: OkHttpClient by lazy {
        http.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }

    /** Invoked synchronously whenever Quark rotates `__puus` in a Set-Cookie. */
    @Volatile
    var onCookieRotated: ((String) -> Unit)? = null

    suspend fun validateCookie(cookie: String): Result<Unit> = validateCookieAndGetCookie(cookie).map { }

    // ---- QR login (port of Tingyu's QuarkClient / QuarkQrLogin flow) --------

    suspend fun startQrLogin(): Result<QuarkQrSession> = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = buildUrl(
                UOP_BASE,
                "getTokenForQrcodeLogin",
                listOf(
                    "client_id" to QR_CLIENT_ID,
                    "v" to QR_CLIENT_VERSION,
                    "request_id" to randomRequestId(),
                    "uc_param_str" to "",
                ),
            )
            val jar = QuarkLoginJar()
            val response = doFollow(endpoint, jar)
            val body = runCatching { JSONObject(response.body) }.getOrNull()
                ?: throw QuarkException("二维码响应无法解析")
            val status = body.optInt("status", 0)
            val token = body.optJSONObject("data")?.optJSONObject("members")
                ?.optString("token", "").orEmpty()
            if (response.code != 200 || status != QR_STATUS_CONFIRMED || token.isEmpty()) {
                val message = body.optString("message", "")
                throw QuarkException("申请二维码失败（HTTP ${response.code}，status=$status $message）")
            }
            qrJars[token] = jar
            val qrContent = "$SCAN_PAGE?token=${encodeQueryComponent(token)}&client_id=$QR_CLIENT_ID" +
                "&ssb=weblogin&uc_param_str=&uc_biz_str=${encodeQueryComponent(QR_BUSINESS_PARAMS)}"
            QuarkQrSession(token = token, qrContent = qrContent)
        }
    }

    suspend fun pollQrLogin(token: String): QuarkQrPollResult = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext QuarkQrPollResult.Error("登录会话已丢失，请刷新二维码")
        try {
            val jar = qrJars[token] ?: QuarkLoginJar()
            val endpoint = buildUrl(
                UOP_BASE,
                "getServiceTicketByQrcodeToken",
                listOf(
                    "client_id" to QR_CLIENT_ID,
                    "v" to QR_CLIENT_VERSION,
                    "token" to token,
                    "request_id" to randomRequestId(),
                    "uc_param_str" to "",
                ),
            )
            val response = doFollow(endpoint, jar)
            val body = runCatching { JSONObject(response.body) }.getOrNull()
            val status = body?.optInt("status", 0) ?: 0
            val ticket = body?.optJSONObject("data")?.optJSONObject("members")
                ?.optString("service_ticket", "").orEmpty()
            when (status) {
                QR_STATUS_CONFIRMED -> {
                    if (ticket.isEmpty()) return@withContext QuarkQrPollResult.Error("已扫码但未拿到登录票据，请重试")
                    val cookie = try {
                        exchangeTicket(ticket, jar)
                    } catch (error: Exception) {
                        return@withContext QuarkQrPollResult.Error(error.message?.takeIf { it.isNotBlank() } ?: "换取登录凭证失败，请重试")
                    }
                    if (cookie.isEmpty()) {
                        QuarkQrPollResult.Error("换取登录凭证失败，请重试")
                    } else {
                        qrJars.remove(token)
                        notifyCookieRotated(cookie)
                        QuarkQrPollResult.Confirmed(cookie = cookie)
                    }
                }
                QR_STATUS_EXPIRED -> QuarkQrPollResult.Expired
                QR_STATUS_FAILED -> QuarkQrPollResult.Error(
                    body?.optString("message", "").orEmpty().ifBlank { "扫码登录失败，请重试" },
                )
                QR_STATUS_CANCELLED -> QuarkQrPollResult.Error("已在夸克 App 中取消登录")
                else -> QuarkQrPollResult.Waiting
            }
        } catch (error: Throwable) {
            QuarkQrPollResult.Error(error.message?.takeIf { it.isNotBlank() } ?: "查询扫码状态失败")
        }
    }

    private fun exchangeTicket(ticket: String, jar: QuarkLoginJar): String {
        val infoUrl = buildUrl(
            PAN_BASE,
            "account/info",
            listOf("st" to ticket, "lw" to "scan", "fr" to "pc", "platform" to "pc"),
        )
        val info = doFollow(infoUrl, jar)
        try {
            doFollow(
                buildUrl(PAN_BASE, ""),
                jar,
                mapOf(
                    "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                    "Upgrade-Insecure-Requests" to "1",
                ),
            )
        } catch (_: Exception) {
            // Cookie bootstrap is best-effort, as in Tingyu.
        }
        try {
            val driveUrl = buildUrl(
                driveBase,
                "1/clouddrive/file/sort",
                listOf(
                    "pr" to "ucpro",
                    "fr" to "pc",
                    "pdir_fid" to "0",
                    "_page" to "1",
                    "_size" to "1",
                    "_fetch_total" to "1",
                ),
            )
            doFollow(driveUrl, jar, mapOf("Origin" to PAN_BASE, "Referer" to "$PAN_BASE/"))
        } catch (_: Exception) {
            // Best-effort bootstrap.
        }
        if (!jar.has("__pus")) {
            val names = jar.names().joinToString(",").ifEmpty { "none" }
            throw QuarkException("换取登录凭证失败：未收到 __pus（HTTP ${info.code}；cookies=$names）")
        }
        return jar.headerExcept("push_vurl", "logout_id")
    }

    private data class LoginResponse(val code: Int, val body: String)

    private fun doFollow(
        initialUrl: String,
        jar: QuarkLoginJar,
        extraHeaders: Map<String, String>? = null,
    ): LoginResponse {
        var current = initialUrl
        for (hop in 0 until MAX_REDIRECT_HOPS) {
            val builder = Request.Builder()
                .url(current)
                .header("User-Agent", QR_USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .header("Referer", "$PAN_BASE/")
            val cookie = jar.header()
            if (cookie.isNotEmpty()) builder.header("Cookie", cookie)
            extraHeaders?.forEach { (name, value) -> builder.header(name, value) }
            val response = try {
                noRedirectHttp.newCall(builder.build()).execute()
            } catch (error: IOException) {
                throw QuarkException("登录网络请求失败: ${error.message ?: "网络请求失败"}", error)
            }
            response.use { resp ->
                jar.mergeSetCookie(resp.headers.values("Set-Cookie"))
                val location = resp.header("Location")
                val code = resp.code
                if (code in 300..399 && !location.isNullOrBlank()) {
                    current = current.toHttpUrlOrNull()?.resolve(location)?.toString()
                        ?: throw QuarkException("登录跳转地址无效")
                } else {
                    return LoginResponse(code, resp.body?.string().orEmpty())
                }
            }
        }
        throw QuarkException("登录跳转次数过多，请重试")
    }

    private fun encodeQueryComponent(value: String): String = try {
        URLEncoder.encode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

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
     * Permanently deletes a file from Quark Drive (`action_type = 2`, i.e. not
     * a recycle-bin move). Used only after an explicit user confirmation.
     */
    suspend fun deleteFile(cookie: String, fid: String): Unit = withContext(Dispatchers.IO) {
        val normalized = normalizeQuarkCookie(cookie)
        if (normalized.isEmpty()) throw QuarkAuthException("夸克网盘登录凭据已失效，请重新登录")
        val endpoints = listOf(
            buildUrl(driveBase, "1/clouddrive/file/delete", listOf("pr" to "ucpro", "fr" to "pc")),
            buildUrl(cdnBase, "1/clouddrive/file/delete", listOf("pr" to "ucpro", "fr" to "pc")),
        )
        var lastError: Exception? = null
        var cookieHeader = normalized
        for (endpoint in endpoints) {
            try {
                val payload = JSONObject()
                    .put("action_type", 2)
                    .put("filelist", org.json.JSONArray().put(fid))
                    .put("exclude_fids", org.json.JSONArray())
                    .toString()
                val response = postApi(cookieHeader, endpoint, payload)
                cookieHeader = response.cookie
                val root = runCatching { JSONObject(response.body) }.getOrNull()
                val status = root?.optInt("status", 200) ?: 200
                val code = root?.optInt("code", 0) ?: 0
                if (status in 200..299 && code == 0) {
                    linkCache.remove(fid)
                    return@withContext
                }
                val message = root?.optString("message").orEmpty().ifBlank { root?.optString("msg").orEmpty() }
                lastError = QuarkException(
                    message.ifBlank { "夸克网盘删除失败（status $status, code $code）" },
                )
            } catch (error: QuarkAuthException) {
                throw error
            } catch (error: QuarkRateLimitException) {
                lastError = error
            } catch (error: Exception) {
                lastError = error
            }
        }
        if (lastError is QuarkRateLimitException) throw lastError
        throw QuarkException(lastError?.message ?: "夸克网盘删除失败", lastError)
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

    /**
     * Fetches Quark's server-side poster frame for a video (typically a
     * 640×360 WebP/PNG). The preview endpoint requires the most recently
     * rotated `__puus` cookie, so a 401/403/412 response triggers one link
     * refresh to pick up the rotated cookie and then retries.
     */
    suspend fun fetchVideoPoster(cookie: String, fid: String): ByteArray =
        withContext(Dispatchers.IO) {
            var currentCookie = normalizeQuarkCookie(cookie)
            if (currentCookie.isEmpty()) throw QuarkAuthException("夸克网盘登录凭据已失效，请重新登录")
            val url = buildUrl(
                driveBase,
                "1/clouddrive/file/video/preview",
                listOf("fid" to fid, "pr" to "ucpro", "fr" to "pc"),
            )
            var needsLinkRefresh = false
            var lastError: Exception? = null
            for (attempt in 0 until 2) {
                try {
                    if (needsLinkRefresh) {
                        currentCookie = resolveLink(currentCookie, fid, force = true).cookie
                        needsLinkRefresh = false
                    }
                    val request = Request.Builder()
                        .url(url)
                        .header("Cookie", currentCookie)
                        .header("User-Agent", USER_AGENT)
                        .header("Referer", REFERER)
                        .header("Origin", ORIGIN)
                        .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                        .get()
                        .build()
                    val outcome: PosterOutcome = http.newCall(request).execute().use { response ->
                        val merged = mergeQuarkSetCookie(currentCookie, response.headers.values("Set-Cookie"))
                        if (merged != currentCookie) notifyCookieRotated(merged)
                        val code = response.code
                        if (code in setOf(401, 403, 412)) {
                            if (attempt == 0) {
                                currentCookie = merged.ifBlank { currentCookie }
                                PosterRetry
                            } else {
                                throw QuarkAuthException("夸克视频封面鉴权失败（HTTP $code）")
                            }
                        } else {
                            if (!response.isSuccessful) throw QuarkException("夸克视频封面读取失败（HTTP $code）")
                            val contentType = response.header("Content-Type").orEmpty()
                            if (!contentType.startsWith("image/", ignoreCase = true)) {
                                throw QuarkException("夸克视频封面返回内容异常")
                            }
                            val bytes = response.body?.bytes() ?: throw QuarkException("夸克视频封面响应为空")
                            if (bytes.isEmpty() || bytes.size > 4 * 1024 * 1024) {
                                throw QuarkException("夸克视频封面大小异常")
                            }
                            PosterBytes(bytes)
                        }
                    }
                    when (outcome) {
                        is PosterBytes -> return@withContext outcome.bytes
                        PosterRetry -> needsLinkRefresh = true
                    }
                } catch (error: QuarkException) {
                    throw error
                } catch (error: IOException) {
                    lastError = error
                    if (attempt == 1) throw QuarkException("夸克视频封面网络错误：${error.message ?: "请求失败"}", error)
                }
            }
            throw QuarkException(lastError?.message ?: "夸克视频封面读取失败", lastError)
        }

    private sealed interface PosterOutcome
    private data class PosterBytes(val bytes: ByteArray) : PosterOutcome
    private data object PosterRetry : PosterOutcome

    /**
     * Fetches only the first [maxBytes] of an asset using a bounded Range
     * request (fast Quark CDN path). Used to read remote MP3 ID3 tags without
     * downloading the whole song.
     */
    suspend fun fetchPrefix(cookie: String, fid: String, maxBytes: Int): ByteArray =
        withContext(Dispatchers.IO) {
            val size = maxBytes.coerceIn(16, 16 * 1024 * 1024)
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
                    .header("Range", "bytes=0-${size - 1}")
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
                                throw QuarkAuthException("夸克媒体直链刷新失败（HTTP $code）")
                            }
                        } else {
                            if (!response.isSuccessful) throw QuarkException("夸克媒体读取失败（HTTP $code）")
                            val bytes = response.body?.bytes() ?: throw QuarkException("夸克媒体响应为空")
                            if (bytes.isEmpty() || bytes.size > size + 1) throw QuarkException("夸克媒体响应大小异常")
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
                    if (attempt == 1) throw QuarkException("夸克媒体网络错误：${error.message ?: "请求失败"}", error)
                }
                attempt++
            }
            throw QuarkException("夸克媒体读取失败")
        }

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
        private const val UOP_BASE = "https://uop.quark.cn/cas/ajax"
        private const val PAN_BASE = "https://pan.quark.cn"
        private const val SCAN_PAGE = "https://su.quark.cn/4_eMHBJ"
        private const val QR_CLIENT_ID = "532"
        private const val QR_CLIENT_VERSION = "1.2"
        private const val QR_BUSINESS_PARAMS = "S:custom|OPT:SAREA@0|OPT:IMMERSIVE@1|OPT:BACK_BTN_STYLE@0"
        private const val QR_STATUS_CONFIRMED = 2000000
        private const val QR_STATUS_WAITING = 50004001
        private const val QR_STATUS_EXPIRED = 50004002
        private const val QR_STATUS_FAILED = 50004003
        private const val QR_STATUS_CANCELLED = 50004004
        private const val MAX_REDIRECT_HOPS = 6
        private const val HEX_CHARS = "0123456789abcdef"

        private fun randomRequestId(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            val out = StringBuilder(32)
            for (byte in bytes) {
                val value = byte.toInt() and 0xFF
                out.append(HEX_CHARS[value shr 4])
                out.append(HEX_CHARS[value and 0x0F])
            }
            return out.toString()
        }

        const val DEFAULT_DRIVE_BASE = "https://drive-pc.quark.cn"
        const val DEFAULT_CDN_BASE = "https://drive.quark.cn"
        const val DEFAULT_PAGE_SIZE = 100
        const val DEFAULT_MAX_PAGES = 100
        const val LINK_TTL_MS = 50 * 60_000L
        const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "quark-cloud-drive/3.23.0 Chrome/112.0.5615.165 Electron/23.3.13 Safari/537.36 Channel/pckk_other_ch"
        const val QR_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/139.0.0.0 Safari/537.36"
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
