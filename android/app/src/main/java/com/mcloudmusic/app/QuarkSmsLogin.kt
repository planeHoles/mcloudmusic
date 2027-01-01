package com.mcloudmusic.app

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val QUARK_LOGIN_URL =
    "https://uop.quark.cn/cas/custom/login?custom_login_type=mobile&client_id=532&display=pc"

private val QUARK_COOKIE_ORIGINS = listOf(
    "https://pan.quark.cn",
    "https://drive.quark.cn",
    "https://drive-pc.quark.cn",
    "https://passport.quark.cn",
    "https://uop.quark.cn",
)

/**
 * Quark SMS login in an in-app WebView, ported from Tingyu's
 * QuarkWebViewLogin.kt. The desktop Electron UA is required (the default
 * WebView UA gets the "download the app" page), the CAS login page is the
 * mobile SMS page, and intents are kept inside the WebView so it never
 * hands off to the Play Store or an external browser.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun QuarkSmsLogin(onLoggedIn: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val latestOnLoggedIn by rememberUpdatedState(onLoggedIn)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var loading by remember { mutableStateOf(true) }
    var validating by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("正在加载夸克短信登录页…") }
    var messageIsError by remember { mutableStateOf(false) }
    var lastTried by remember { mutableStateOf("") }
    var pageError by remember { mutableStateOf<String?>(null) }

    fun readCookieHeader(): String {
        val manager = CookieManager.getInstance()
        runCatching { manager.flush() }
        val headers = QUARK_COOKIE_ORIGINS.map { origin ->
            runCatching { manager.getCookie(origin) }.getOrNull()
        }
        return mergeQuarkCookies(headers)
    }

    fun probe(auto: Boolean) {
        if (validating || completed) return
        val merged = readCookieHeader()
        if (merged.isEmpty()) {
            if (!auto) {
                message = "还没读取到登录凭证，请先在页面里完成短信登录"
                messageIsError = true
            }
            return
        }
        if (!hasQuarkSessionCookie(merged)) {
            if (!auto) {
                message = "尚未检测到登录态（__pus / __puus），请先完成短信验证码登录"
                messageIsError = true
            }
            return
        }
        if (auto && merged == lastTried) return
        lastTried = merged
        validating = true
        message = "已检测到登录信息，正在校验…"
        messageIsError = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                QuarkRuntime.client.validateCookieAndGetCookie(merged)
            }
            validating = false
            result.onSuccess { effectiveCookie ->
                if (!completed) {
                    completed = true
                    message = "登录成功，正在进入文件夹选择…"
                    messageIsError = false
                    latestOnLoggedIn(effectiveCookie)
                }
            }.onFailure { error ->
                if (!completed) {
                    message = error.message?.takeIf { it.isNotBlank() } ?: "登录校验失败，请重试或点击「我已登录，继续」"
                    messageIsError = true
                }
            }
        }
    }

    fun reloadLoginPage() {
        message = "正在加载夸克短信登录页…"
        messageIsError = false
        pageError = null
        lastTried = ""
        loading = true
        progress = 0f
        webView?.loadUrl(QUARK_LOGIN_URL)
    }

    fun clearCookiesAndReload() {
        val manager = CookieManager.getInstance()
        manager.removeAllCookies {
            runCatching { manager.flush() }
            reloadLoginPage()
        }
    }

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }

    LaunchedEffect(Unit) {
        while (isActive && !completed) {
            delay(2_000L)
            probe(true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "在下方登录夸克账号",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            IconButton(onClick = { message = "正在刷新登录页…"; webView?.reload() }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新登录页面", tint = Muted, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { clearCookiesAndReload() }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = "清除 Cookie 重新登录", tint = Muted, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(4.dp))
            OutlinedButton(
                onClick = { probe(false) },
                enabled = !validating && !completed,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Hairline),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(if (validating) "验证中…" else "我已登录，继续", color = Warm, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (loading && progress in 0f..0.999f) {
            Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Hairline)) {
                Box(modifier = Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(2.dp).background(Accent))
            }
        }
        if (message.isNotBlank()) {
            Text(
                message,
                color = if (messageIsError) Bad else Muted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    WebView(viewContext).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = false
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.userAgentString = QuarkClient.USER_AGENT
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress / 100f
                                loading = newProgress < 100
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                loading = true
                                pageError = null
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                                progress = 1f
                                if (isQuarkLoginDomain(url)) {
                                    view?.let { applyResponsiveViewport(it) }
                                    view?.let { rewriteIntentLinks(it) }
                                }
                                if (!messageIsError) message = "请输入手机号并完成短信验证，登录成功后会自动继续"
                                probe(true)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame != true) return
                                loading = false
                                val description = error?.description?.toString()?.takeIf { it.isNotBlank() } ?: "网络连接失败"
                                pageError = "登录页面加载失败：$description"
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?,
                            ) {
                                if (request?.isForMainFrame != true) return
                                val statusCode = errorResponse?.statusCode ?: return
                                if (statusCode < 400) return
                                loading = false
                                pageError = "登录页面加载失败（HTTP $statusCode），请检查网络后重试"
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url?.toString() ?: return true
                                return handleWebNavigation(view, target) { }
                            }
                        }
                        webView = this
                        loadUrl(QUARK_LOGIN_URL)
                    }
                },
            )
            val error = pageError
            if (error != null) {
                Column(
                    modifier = Modifier.fillMaxSize().background(InkSurface).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("无法加载登录页面", color = Warm, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = Bad, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { reloadLoginPage() },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                    ) { Text("重新加载", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.let { view ->
                runCatching { view.stopLoading() }
                runCatching { view.loadUrl("about:blank") }
                runCatching { (view.parent as? ViewGroup)?.removeView(view) }
                runCatching { view.destroy() }
            }
            webView = null
        }
    }
}

private fun isQuarkLoginDomain(rawUrl: String?): Boolean {
    val url = rawUrl?.trim().orEmpty().toHttpUrlOrNull() ?: return false
    if (url.scheme != "https" && url.scheme != "http") return false
    val host = url.host.lowercase()
    return host == "quark.cn" || host.endsWith(".quark.cn")
}

private fun handleWebNavigation(view: WebView?, rawUrl: String, onBlockedNonWeb: () -> Unit): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return true
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return true
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme == "http" || scheme == "https") {
        return uri.path?.lowercase().orEmpty().endsWith(".apk")
    }
    if (scheme == "intent") {
        val fallback = parseIntentFallbackUrl(trimmed)
        if (fallback != null && view != null) {
            view.loadUrl(fallback)
        } else if (fallback == null) {
            onBlockedNonWeb()
        }
        return true
    }
    onBlockedNonWeb()
    return true
}

private fun parseIntentFallbackUrl(url: String): String? {
    val fallbackMatch = Regex("""S\.browser_fallback_url=([^;]+)""").find(url)
    if (fallbackMatch != null) {
        val decoded = runCatching { Uri.decode(fallbackMatch.groupValues[1]) }.getOrNull()
        if (decoded != null && (decoded.startsWith("http://") || decoded.startsWith("https://"))) {
            return decoded
        }
    }
    val schemeMatch = Regex(""";scheme=([^;]+);""").find(url)?.groupValues?.get(1)?.lowercase()
    if ((schemeMatch == "http" || schemeMatch == "https") && url.startsWith("intent://")) {
        val path = url.removePrefix("intent://").substringBefore('#')
        return "$schemeMatch://$path"
    }
    return null
}

private fun applyResponsiveViewport(view: WebView) {
    view.evaluateJavascript(
        """(function () {
  var content = 'width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes';
  var metas = document.querySelectorAll('meta[name="viewport"]');
  if (!metas || metas.length === 0) {
    var meta = document.createElement('meta');
    meta.name = 'viewport';
    meta.content = content;
    document.head.appendChild(meta);
  } else {
    metas.forEach(function (node) { node.content = content; });
  }
})();""",
        null,
    )
}

private fun rewriteIntentLinks(view: WebView) {
    view.evaluateJavascript(
        """(function () {
  function fallback(href) {
    var match = href.match(/S\.browser_fallback_url=([^;]+)/);
    if (match) {
      try { return decodeURIComponent(match[1]); } catch (e) { return null; }
    }
    return null;
  }
  document.addEventListener('click', function (event) {
    var node = event.target;
    while (node && node.tagName !== 'A') {
      node = node.parentElement;
    }
    if (!node || !node.href || node.href.indexOf('intent:') !== 0) {
      return;
    }
    var next = fallback(node.href);
    if (next) {
      event.preventDefault();
      event.stopPropagation();
      window.location.href = next;
    }
  }, true);
})();""",
        null,
    )
}
