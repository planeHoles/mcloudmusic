package com.mcloudmusic.app

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val QUARK_LOGIN_URL =
    "https://uop.quark.cn/cas/custom/login?custom_login_type=mobile&client_id=532&display=pc"

private val QUARK_COOKIE_ORIGINS = listOf(
    "https://pan.quark.cn",
    "https://drive.quark.cn",
    "https://drive-pc.quark.cn",
    "https://passport.quark.cn",
    "https://uop.quark.cn",
)

@Composable
internal fun QuarkRoot(
    baseUrl: String,
    playerState: PlayerSnapshot,
    onPlay: (List<Song>, Int) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSourcePicker: () -> Unit,
) {
    val state by QuarkLibraryController.state.collectAsState()
    var showLogin by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var selectedAlbumId by remember { mutableStateOf<String?>(null) }

    if (state.cookie.isBlank() || showLogin) {
        QuarkLoginScreen(
            canGoBack = state.cookie.isNotBlank() && showLogin,
            onBack = { showLogin = false },
            onLoggedIn = { cookie ->
                QuarkLibraryController.saveCookie(cookie)
                showLogin = false
            },
        )
        return
    }

    if (state.rootFid.isBlank() || picking) {
        QuarkFolderPickerScreen(
            cookie = state.cookie,
            currentRootFid = state.rootFid,
            currentRootName = state.rootName,
            onSelect = { fid, name ->
                QuarkLibraryController.selectFolder(fid, name)
                picking = false
            },
            onBack = if (state.rootFid.isNotBlank()) ({ picking = false }) else null,
            onRelogin = { showLogin = true },
        )
        return
    }

    val index = state.index
    if (index == null) {
        QuarkScanningScreen(
            state = state,
            onRetry = { QuarkLibraryController.refresh() },
            onChangeFolder = { picking = true },
            onRelogin = { showLogin = true },
            onOpenSourcePicker = onOpenSourcePicker,
        )
        return
    }

    val albums = remember(index) { index.albums() }
    val selectedAlbum = selectedAlbumId?.let { id -> albums.firstOrNull { it.id == id } }
    if (selectedAlbum != null) {
        QuarkAlbumDetailScreen(
            album = selectedAlbum,
            playerState = playerState,
            onBack = { selectedAlbumId = null },
            onPlay = onPlay,
            onTogglePlay = onTogglePlay,
            onOpenNowPlaying = onOpenNowPlaying,
        )
        return
    }

    QuarkLibraryScreen(
        baseUrl = baseUrl,
        state = state,
        index = index,
        albums = albums,
        playerState = playerState,
        onPlay = onPlay,
        onTogglePlay = onTogglePlay,
        onOpenNowPlaying = onOpenNowPlaying,
        onOpenAlbum = { selectedAlbumId = it.id },
        onRefresh = { QuarkLibraryController.refresh() },
        onChangeFolder = { picking = true },
        onRelogin = { showLogin = true },
        onOpenSourcePicker = onOpenSourcePicker,
        onLogout = { QuarkLibraryController.logout() },
    )
}

@Composable
internal fun SourcePickerScreen(
    current: String,
    onSelect: (String) -> Unit,
    theme: AppThemeMode,
    onTheme: (AppThemeMode) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        containerColor = Ink,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = { MCloudTopBar("曲库来源", true, onBack = onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SOURCES", color = Accent, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                    Text("你的音乐在哪里？", color = Warm, fontFamily = FontFamily.Serif, fontSize = 31.sp, lineHeight = 38.sp)
                    Text("两套曲库可以随时切换：一边是 Mac mini 上的私有 Navidrome，一边是夸克网盘本身。", color = Muted, fontSize = 13.sp, lineHeight = 21.sp)
                }
            }
            item {
                SourceOptionCard(
                    eyebrow = "CLOUD DRIVE · DIRECT",
                    title = "夸克网盘 · 直连",
                    description = "不用经过 Mac mini。App 登录夸克，读取你选的文件夹，FLAC 音频经夸克直链流式播放。",
                    bullets = listOf(
                        "网页登录 / Cookie，Cookie 用 Android Keystore AES-256-GCM 加密",
                        "目录分页取全 + 搜索，本地索引缓存，重开秒进曲库",
                        "专辑目录里的 cover.jpg 和同名 .lrc 直接成为封面与同步歌词",
                        "播放直链过期自动刷新；封面、歌词按需下载并缓存",
                    ),
                    active = current == SOURCE_QUARK,
                    accent = Accent,
                    onClick = { onSelect(SOURCE_QUARK) },
                )
            }
            item {
                SourceOptionCard(
                    eyebrow = "PRIVATE LIBRARY · TAILNET",
                    title = "私有曲库 · 内嵌 Tailscale",
                    description = "保留原有的唱片室编辑风格，经内嵌 tsnet 访问 Mac mini 上的 Navidrome；无需系统 VPN App。",
                    bullets = listOf(
                        "连接 Mac mini 上的真实 Navidrome 曲库",
                        "继续使用专辑详情、同步歌词与搜索",
                        "需要 Tailscale Auth Key 与 Mac mini 地址",
                    ),
                    active = current == SOURCE_NAVIDROME,
                    accent = Good,
                    onClick = { onSelect(SOURCE_NAVIDROME) },
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("APPEARANCE", color = Accent, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                    Text("玻璃配色", color = Warm, fontFamily = FontFamily.Serif, fontSize = 28.sp, lineHeight = 34.sp)
                    Text(
                        "暮色是暖琥珀与深墨；晨光把背景换成纯白，让玻璃像磨砂白瓷；海雾用深海蓝绿托出青色折射。点一下即可实时切换。",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 18.sp,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            ThemeChip(mode = mode, selected = theme == mode, onClick = { onTheme(mode) }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                Text(
                    "切换来源不会删除另一边的登录、索引或缓存；正在播放的队列也不会被打断。",
                    color = Muted,
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun ThemeChip(mode: AppThemeMode, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val previewBg = when (mode) {
        AppThemeMode.DARK -> Color(0xFF0A0A0C)
        AppThemeMode.LIGHT -> Color(0xFFFFFFFF)
        AppThemeMode.OCEAN -> Color(0xFF061820)
    }
    val previewSurface = when (mode) {
        AppThemeMode.DARK -> Color(0xFF2C2528)
        AppThemeMode.LIGHT -> Color(0xFFF1F1F1)
        AppThemeMode.OCEAN -> Color(0xFF123B46)
    }
    val previewAccent = when (mode) {
        AppThemeMode.DARK -> Color(0xFFF2A65A)
        AppThemeMode.LIGHT -> Color(0xFFB9572F)
        AppThemeMode.OCEAN -> Color(0xFF63D8D0)
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, if (selected) Accent.copy(alpha = 0.75f) else Hairline),
        modifier = modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(previewBg, previewSurface)))
                    .border(1.dp, Hairline, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.width(24.dp).height(8.dp).clip(RoundedCornerShape(999.dp)).background(previewAccent))
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(previewAccent.copy(alpha = 0.72f)))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (selected) {
                    Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(Accent))
                }
                Text(mode.label, color = if (selected) Accent else Warm, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun SourceOptionCard(
    eyebrow: String,
    title: String,
    description: String,
    bullets: List<String>,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, if (active) accent.copy(alpha = 0.65f) else Hairline),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(eyebrow, color = accent, fontSize = 9.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (active) {
                    Surface(shape = RoundedCornerShape(999.dp), color = accent.copy(alpha = 0.14f)) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("当前使用", color = accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Text(title, color = Warm, fontFamily = FontFamily.Serif, fontSize = 26.sp, lineHeight = 32.sp)
            Text(description, color = Muted, fontSize = 12.sp, lineHeight = 20.sp)
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                for (bullet in bullets) {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.9f)),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(bullet, color = Warm.copy(alpha = 0.76f), fontSize = 11.sp, lineHeight = 18.sp)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (active) "当前来源" else "切换到此来源", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Icon(
                    if (active) Icons.Rounded.CheckCircle else Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun QuarkLoginScreen(
    canGoBack: Boolean,
    onBack: () -> Unit,
    onLoggedIn: (String) -> Unit,
) {
    BackHandler(enabled = canGoBack, onBack = onBack)
    var tab by remember { mutableStateOf(0) }
    var cookieInput by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun submitCookie() {
        val normalized = normalizeQuarkCookie(cookieInput)
        if (normalized.isBlank()) {
            error = "请先粘贴完整的夸克 Cookie"
            return
        }
        if (!hasQuarkSessionCookie(normalized)) {
            error = "未检测到登录态 Cookie（__pus / __puus），请从已登录的 pan.quark.cn 复制完整 Cookie"
            return
        }
        if (checking) return
        checking = true
        error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { QuarkRuntime.client.validateCookieAndGetCookie(normalized) }
            checking = false
            result.onSuccess { effectiveCookie -> onLoggedIn(effectiveCookie) }.onFailure {
                error = it.message?.takeIf { message -> message.isNotBlank() } ?: "Cookie 校验失败，请重新登录"
            }
        }
    }

    Scaffold(
        containerColor = Ink,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = { MCloudTopBar("夸克网盘", true, onBack = if (canGoBack) onBack else null) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
        ) {
            Text("QUARK DRIVE · DIRECT", color = Accent, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text("登录夸克网盘", color = Warm, fontFamily = FontFamily.Serif, fontSize = 31.sp, lineHeight = 38.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "登录后选择 music 或任意音乐目录。音频直链播放，不经过 Mac mini；Cookie 只保存在本机，使用 Android Keystore 加密。",
                color = Muted,
                fontSize = 12.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LoginTab("网页登录", selected = tab == 0, onClick = { tab = 0; error = null })
                LoginTab("粘贴 Cookie", selected = tab == 1, onClick = { tab = 1; error = null })
            }
            Spacer(Modifier.height(14.dp))
            if (tab == 0) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = InkSurface,
                    border = BorderStroke(1.dp, Hairline),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    QuarkWebLogin(onLoggedIn = onLoggedIn)
                }
                Text(
                    "网页登录使用桌面浏览器 UA；登录成功后自动读取夸克的登录态并校验。若页面提示下载 App，请改用右侧的「粘贴 Cookie」。",
                    color = Muted,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 10.dp, bottom = 16.dp),
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(shape = RoundedCornerShape(22.dp), color = InkSurface, border = BorderStroke(1.dp, Hairline)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("如何获取 Cookie", color = Warm, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text("在电脑浏览器打开 pan.quark.cn 并登录，从开发者工具复制任意请求的完整 Cookie 请求头，粘贴到下方。", color = Muted, fontSize = 11.sp, lineHeight = 18.sp)
                        }
                    }
                    OutlinedTextField(
                        value = cookieInput,
                        onValueChange = { cookieInput = it; error = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("夸克 Cookie") },
                        placeholder = { Text("粘贴完整 Cookie（需包含 __pus / __puus）") },
                        minLines = 5,
                        maxLines = 8,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(18.dp),
                    )
                    if (error != null) ErrorCard(error!!)
                    Button(
                        onClick = { submitCookie() },
                        enabled = !checking,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                    ) {
                        if (checking) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = OnAccent, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("正在校验登录态…", fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("验证并保存", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text("验证通过后会立刻进入文件夹选择；Cookie 不会写入日志，也不会发送到其他服务器。", color = Muted, fontSize = 10.sp, lineHeight = 16.sp)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun LoginTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) Accent.copy(alpha = 0.18f) else InkSurface,
        border = BorderStroke(1.dp, if (selected) Accent.copy(alpha = 0.55f) else Hairline),
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
    ) {
        Text(
            label,
            color = if (selected) Accent else Muted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun QuarkWebLogin(onLoggedIn: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("正在加载夸克登录页…") }
    var messageIsError by remember { mutableStateOf(false) }
    var validating by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }
    var lastTried by remember { mutableStateOf("") }
    var reloadKey by remember { mutableIntStateOf(0) }

    fun readCookieHeader(): String {
        val manager = CookieManager.getInstance()
        runCatching { manager.flush() }
        return mergeQuarkCookies(
            QUARK_COOKIE_ORIGINS.map { origin -> runCatching { manager.getCookie(origin) }.getOrNull() },
        )
    }

    fun probe(auto: Boolean) {
        if (validating || completed) return
        val merged = readCookieHeader()
        if (!hasQuarkSessionCookie(merged)) {
            if (!auto) {
                message = "还没有检测到登录态，请先完成登录"
                messageIsError = true
            }
            return
        }
        if (merged == lastTried) return
        lastTried = merged
        validating = true
        message = "已检测到登录信息，正在校验…"
        messageIsError = false
        scope.launch {
            val result = withContext(Dispatchers.IO) { QuarkRuntime.client.validateCookieAndGetCookie(merged) }
            validating = false
            result.onSuccess { effectiveCookie ->
                completed = true
                message = "登录成功，正在进入文件夹选择…"
                messageIsError = false
                onLoggedIn(effectiveCookie)
            }.onFailure {
                message = it.message?.takeIf { text -> text.isNotBlank() } ?: "登录校验失败，请重试"
                messageIsError = true
            }
        }
    }

    LaunchedEffect(reloadKey) {
        while (isActive && !completed) {
            delay(2_000L)
            probe(true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(7.dp).clip(CircleShape).background(if (messageIsError) Bad else Accent),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                message,
                color = if (messageIsError) Bad else Muted,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { reloadKey++; lastTried = "" }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新登录页", tint = Muted)
            }
        }
        key(reloadKey) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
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
                                if (newProgress in 1..99 && !messageIsError) message = "正在加载夸克登录页… $newProgress%"
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                message = "请使用夸克 App 扫码登录"
                                messageIsError = false
                                probe(true)
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                                val target = request?.url ?: return true
                                val scheme = target.scheme?.lowercase(Locale.ROOT).orEmpty()
                                if (scheme != "http" && scheme != "https") return true
                                return target.path?.lowercase(Locale.ROOT)?.endsWith(".apk") == true
                            }
                        }
                        loadUrl(QUARK_LOGIN_URL)
                    }
                },
            )
        }
    }
}

@Composable
private fun QuarkFolderPickerScreen(
    cookie: String,
    currentRootFid: String,
    currentRootName: String,
    onSelect: (String, String) -> Unit,
    onBack: (() -> Unit)?,
    onRelogin: () -> Unit,
) {
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
    var stack by remember { mutableStateOf(listOf("0" to "根目录")) }
    var folders by remember { mutableStateOf<List<QuarkItem>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var incomplete by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var reloadKey by remember { mutableIntStateOf(0) }
    val current = stack.last()

    LaunchedEffect(current.first, reloadKey, cookie) {
        loading = true
        error = null
        incomplete = ""
        val result = withContext(Dispatchers.IO) {
            runCatching { QuarkRuntime.client.listFolder(QuarkRuntime.cookie.ifBlank { cookie }, current.first) }
        }
        val listing = result.getOrNull()
        folders = listing?.items
        incomplete = listing?.takeIf { !it.complete }?.incompleteReason.orEmpty()
        error = result.exceptionOrNull()?.let { it.message?.takeIf { text -> text.isNotBlank() } ?: "无法读取夸克目录" }
        loading = false
    }
    val visible = remember(folders, query) { filterQuarkFolders(folders.orEmpty(), query) }
    val pathText = if (stack.size <= 1) "/" else "/" + stack.drop(1).joinToString("/") { it.second }

    Scaffold(
        containerColor = Ink,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = { MCloudTopBar("选择文件夹", true, onBack = onBack) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            Text("QUARK DRIVE", color = Accent, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(7.dp))
            Text("选择音乐文件夹", color = Warm, fontFamily = FontFamily.Serif, fontSize = 30.sp, lineHeight = 37.sp)
            Spacer(Modifier.height(5.dp))
            Text(
                "分页读取整个目录，支持中文、英文和 emoji 名称；点开文件夹后按底部按钮同步。",
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("筛选当前目录（如 music）") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Accent) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清除筛选", tint = Muted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (stack.size > 1) {
                    TextButton(onClick = { stack = stack.dropLast(1); query = "" }) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("上一级", color = Accent, fontSize = 12.sp)
                    }
                }
                Text(
                    "当前 $pathText",
                    color = Warm.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = if (stack.size > 1) 0.dp else 2.dp),
                )
                if (loading) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Accent, strokeWidth = 2.dp)
            }
            if (incomplete.isNotBlank()) {
                Text("目录未取全：$incomplete", color = Bad, fontSize = 10.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
            val currentError = error
            if (currentError != null) {
                Column(modifier = Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ErrorCard(currentError)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { reloadKey++ }, shape = RoundedCornerShape(14.dp)) { Text("重试", fontSize = 12.sp) }
                        OutlinedButton(onClick = onRelogin, shape = RoundedCornerShape(14.dp)) { Text("重新登录", fontSize = 12.sp) }
                    }
                }
            }
            when {
                loading && folders == null -> Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Accent, strokeWidth = 2.dp)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                ) {
                    if (visible.isEmpty() && !loading) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                if (query.isNotBlank()) "没有匹配「${query.trim()}」的子文件夹" else "当前目录没有子文件夹",
                                color = Muted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 28.dp, horizontal = 4.dp),
                            )
                        }
                    }
                    gridItems(visible, key = { it.fid }) { folder ->
                        FolderCard(folder = folder, onClick = {
                            stack = stack + (folder.fid to folder.name)
                            query = ""
                            folders = null
                        })
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = InkSurface,
                border = BorderStroke(1.dp, Hairline),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("将同步此文件夹", color = Muted, fontSize = 10.sp)
                        Text(
                            if (currentRootFid.isNotBlank() && current.first == currentRootFid) "/$currentRootName" else pathText,
                            color = Warm,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { onSelect(current.first, if (current.first == "0") "夸克网盘" else current.second) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text("开始扫描", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderCard(folder: QuarkItem, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Hairline),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    folder.name,
                    color = Warm,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("文件夹", color = Muted, fontSize = 9.sp)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Muted.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun QuarkScanningScreen(
    state: QuarkUiState,
    onRetry: () -> Unit,
    onChangeFolder: () -> Unit,
    onRelogin: () -> Unit,
    onOpenSourcePicker: () -> Unit,
) {
    val progress = state.progress
    Scaffold(
        containerColor = Ink,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            MCloudTopBar("夸克直连", true, sourceLabel = "来源 · 夸克网盘 ⇄", onSource = onOpenSourcePicker)
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(58.dp))
            Box(modifier = Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.fillMaxSize(), color = Accent.copy(alpha = 0.75f), strokeWidth = 1.5.dp)
                BrandMark(modifier = Modifier.size(62.dp))
            }
            Spacer(Modifier.height(24.dp))
            Text("正在整理夸克曲库", color = Warm, fontFamily = FontFamily.Serif, fontSize = 29.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                "首次同步会遍历所选目录并写入本机索引；以后打开 App 直接显示缓存，再在后台检查更新。",
                color = Muted,
                fontSize = 12.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = InkSurface,
                border = BorderStroke(1.dp, Hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("扫描进度", color = Muted, fontSize = 11.sp)
                        Text("${progress.foldersScanned} / ${progress.foldersQueued} 个目录", color = Warm, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)).background(Hairline)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.fraction.coerceAtLeast(0.04f))
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Brush.horizontalGradient(listOf(Accent, AccentEnd))),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("已发现 ${progress.tracks} 首歌曲", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        if (progress.failedFolders > 0) {
                            Text("${progress.failedFolders} 个目录待重试", color = Bad, fontSize = 11.sp)
                        }
                    }
                    if (progress.currentFolder.isNotBlank()) {
                        Text("正在读取 · ${progress.currentFolder}", color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("根目录 /${state.rootName.ifBlank { "夸克网盘" }} · 只读取目录与元数据，不下载音频文件", color = Muted, fontSize = 10.sp, lineHeight = 16.sp)
                }
            }
            val currentError = state.error
            if (currentError != null) {
                Spacer(Modifier.height(14.dp))
                ErrorCard(currentError)
            }
            Spacer(Modifier.height(22.dp))
            if (currentError != null) {
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                ) { Text("重试同步", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onChangeFolder, shape = RoundedCornerShape(16.dp)) { Text("更换文件夹", fontSize = 12.sp) }
                    OutlinedButton(onClick = onRelogin, shape = RoundedCornerShape(16.dp)) { Text("重新登录", fontSize = 12.sp) }
                }
            } else {
                OutlinedButton(onClick = onChangeFolder, shape = RoundedCornerShape(16.dp)) { Text("改用其他文件夹", fontSize = 12.sp) }
                Spacer(Modifier.height(12.dp))
                Text("扫描在后台进行，可以先去其他页面，回来后进度仍在。", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun QuarkLibraryScreen(
    baseUrl: String,
    state: QuarkUiState,
    index: QuarkIndex,
    albums: List<QuarkAlbum>,
    playerState: PlayerSnapshot,
    onPlay: (List<Song>, Int) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenAlbum: (QuarkAlbum) -> Unit,
    onRefresh: () -> Unit,
    onChangeFolder: () -> Unit,
    onRelogin: () -> Unit,
    onOpenSourcePicker: () -> Unit,
    onLogout: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val needle = query.trim()
    val filteredTracks = remember(index.tracks, needle) {
        if (needle.isEmpty()) index.tracks else index.tracks.filter { song ->
            song.title.contains(needle, ignoreCase = true) ||
                song.artist.contains(needle, ignoreCase = true) ||
                song.album.contains(needle, ignoreCase = true)
        }
    }
    val filteredAlbums = remember(albums, needle) {
        if (needle.isEmpty()) albums else albums.filter { album ->
            album.name.contains(needle, ignoreCase = true) ||
                album.artist.contains(needle, ignoreCase = true) ||
                album.tracks.any { it.title.contains(needle, ignoreCase = true) }
        }
    }
    val glassBackdrop = rememberGlassBackdrop()
    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            topBar = {
                MCloudTopBar("夸克直连", true, sourceLabel = "来源 · 夸克网盘 ⇄", onSource = onOpenSourcePicker)
            },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding().glassBackdropSource(glassBackdrop),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 10.dp,
                    bottom = if (playerState.title != null) 108.dp else 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
            if (needle.isEmpty()) {
                item {
                    QuarkHeroCard(
                        state = state,
                        index = index,
                        albumCount = albums.size,
                        onRefresh = onRefresh,
                        onChangeFolder = onChangeFolder,
                        onLogout = onLogout,
                    )
                }
                if (state.scanning) {
                    item { QuarkBackgroundSyncCard(progress = state.progress, index = index) }
                }
                if (state.error != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ErrorCard(state.error)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(14.dp)) { Text("重试同步", fontSize = 12.sp) }
                                OutlinedButton(onClick = onRelogin, shape = RoundedCornerShape(14.dp)) { Text("重新登录夸克", fontSize = 12.sp) }
                            }
                        }
                    }
                }
                if (!index.complete && !state.scanning) {
                    item {
                        Surface(shape = RoundedCornerShape(18.dp), color = Accent.copy(alpha = 0.08f), border = BorderStroke(1.dp, Accent.copy(alpha = 0.20f))) {
                            Text(
                                "这次扫描有 ${index.failedFolders} 个目录未读到，曲库可能不完整；点「重新同步」会补齐。",
                                color = Warm.copy(alpha = 0.82f),
                                fontSize = 11.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("搜索夸克曲库") },
                    placeholder = { Text("歌曲、专辑、艺术家") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Accent) },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清除搜索", tint = Muted)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                )
            }
            if (needle.isNotEmpty()) {
                item {
                    Text(
                        "在夸克曲库中找到 ${filteredTracks.size} 首歌曲 · ${filteredAlbums.size} 张专辑",
                        color = Muted,
                        fontSize = 11.sp,
                    )
                }
                if (filteredAlbums.isNotEmpty()) {
                    item { SectionTitle("ALBUMS ON DRIVE", "相关专辑") }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 8.dp)) {
                            items(filteredAlbums.take(20), key = { "q-album-${it.id}" }) { album ->
                                QuarkAlbumCard(album = album, onClick = { onOpenAlbum(album) })
                            }
                        }
                    }
                }
                if (filteredTracks.isEmpty()) {
                    item {
                        Text("没有找到「$needle」相关的歌曲，换一个关键词试试。", color = Muted, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 10.dp))
                    }
                } else {
                    itemsIndexed(filteredTracks.take(120), key = { i, song -> "q-search-${song.id}-$i" }) { i, song ->
                        QuarkTrackRow(
                            song = song,
                            active = playerState.mediaId == song.id,
                            onClick = { onPlay(filteredTracks, i) },
                        )
                    }
                    if (filteredTracks.size > 120) {
                        item { Text("仅显示前 120 条结果，输入更完整的关键词可缩小范围。", color = Muted, fontSize = 10.sp) }
                    }
                }
            } else if (index.tracks.isEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(24.dp), color = InkSurface, border = BorderStroke(1.dp, Hairline)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("这个目录里没有找到音频", color = Warm, fontFamily = FontFamily.Serif, fontSize = 24.sp)
                            Text("请确认所选目录包含 mp3、flac、m4a、wav 等音频文件；也可以换一个上级目录再试。", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = onChangeFolder, shape = RoundedCornerShape(999.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent)) { Text("更换文件夹", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(999.dp)) { Text("重新同步", fontSize = 12.sp) }
                            }
                        }
                    }
                }
            } else {
                val featured = albums.firstOrNull {
                    it.coverFid != null && it.artist != "未知艺术家" && it.artist != "未知歌手"
                } ?: albums.firstOrNull { it.coverFid != null } ?: albums.firstOrNull()
                if (featured != null) {
                    item {
                        QuarkFeaturedCard(
                            album = featured,
                            onPlay = { onPlay(featured.tracks, 0) },
                            onOpenAlbum = { onOpenAlbum(featured) },
                        )
                    }
                }
                if (albums.isNotEmpty()) {
                    item { SectionTitle("ALBUMS ON DRIVE", "网盘专辑") }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 8.dp)) {
                            items(albums, key = { "album-${it.id}" }) { album ->
                                QuarkAlbumCard(album = album, onClick = { onOpenAlbum(album) })
                            }
                        }
                    }
                }
                item { SectionTitle("ALL TRACKS", "全部歌曲") }
                itemsIndexed(index.tracks, key = { i, song -> "track-${song.id}-$i" }) { i, song ->
                    QuarkTrackRow(
                        song = song,
                        active = playerState.mediaId == song.id,
                        onClick = { onPlay(index.tracks, i) },
                    )
                }
            }
            }
        }
        if (playerState.title != null) {
            LiquidGlassMiniPlayer(
                state = playerState,
                backdrop = glassBackdrop,
                onToggle = onTogglePlay,
                onOpen = onOpenNowPlaying,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun QuarkHeroCard(
    state: QuarkUiState,
    index: QuarkIndex,
    albumCount: Int,
    onRefresh: () -> Unit,
    onChangeFolder: () -> Unit,
    onLogout: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(HeroStart, HeroMid, InkSurface),
                ),
            )
            .border(1.dp, Hairline, RoundedCornerShape(28.dp)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("QUARK DRIVE · DIRECT", color = Accent, fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isLightTheme) Color.White.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, Hairline),
                ) {
                    Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (state.scanning) Accent else Good))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.scanning) "后台同步中" else "直链已就绪", color = Warm.copy(alpha = 0.86f), fontSize = 10.sp)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(index.rootName.ifBlank { "夸克曲库" }, color = Warm, fontFamily = FontFamily.Serif, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium)
                Text("来自夸克网盘 /${index.rootName.ifBlank { "music" }} · 音频不落盘，封面与 .lrc 按需读取", color = Warm.copy(alpha = 0.58f), fontSize = 11.sp, lineHeight = 17.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                QuarkStat(index.tracks.size.toString(), "首歌曲")
                QuarkStat(albumCount.toString(), "张专辑")
                QuarkStat(index.foldersScanned.toString(), "个目录")
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRefresh,
                    enabled = !state.scanning,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent, disabledContainerColor = Accent.copy(alpha = 0.45f), disabledContentColor = OnAccent.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 9.dp),
                ) {
                    if (state.scanning) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), color = OnAccent, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.scanning) "同步中" else "重新同步", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onChangeFolder,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, Hairline),
                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 9.dp),
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = Warm.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("更换文件夹", color = Warm.copy(alpha = 0.86f), fontSize = 12.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Muted, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(5.dp))
                Text("Cookie 已用 Keystore 加密 · 上次同步 ${formatSyncTime(index.scannedAt)}", color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onLogout, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                    Text("退出登录", color = Muted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun QuarkStat(value: String, label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, color = Warm, fontFamily = FontFamily.Serif, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 31.sp)
        Text(label, color = Warm.copy(alpha = 0.52f), fontSize = 10.sp)
    }
}

@Composable
private fun QuarkBackgroundSyncCard(progress: QuarkScanProgress, index: QuarkIndex) {
    Surface(shape = RoundedCornerShape(20.dp), color = InkSurface, border = BorderStroke(1.dp, Hairline)) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("正在后台同步", color = Warm, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("${progress.foldersScanned} / ${progress.foldersQueued} 个目录", color = Muted, fontSize = 10.sp)
            }
            Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)).background(Hairline)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.fraction.coerceAtLeast(0.04f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(Accent, AccentEnd))),
                )
            }
            Text(
                "已发现 ${progress.tracks} 首歌曲${if (progress.currentFolder.isNotBlank()) " · 正在读取 ${progress.currentFolder}" else ""}",
                color = Muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("当前显示的是本地索引（${index.tracks.size} 首），同步完成后自动替换。", color = Muted.copy(alpha = 0.8f), fontSize = 10.sp)
        }
    }
}

private fun quarkCoverModel(fid: String?): String? =
    fid?.takeIf { it.isNotBlank() }?.let { QUARK_COVER_PREFIX + it }

@Composable
private fun QuarkFeaturedCard(album: QuarkAlbum, onPlay: () -> Unit, onOpenAlbum: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(310.dp)
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onOpenAlbum),
    ) {
        Artwork(
            model = quarkCoverModel(album.coverFid),
            contentDescription = "${album.name} 封面",
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(28.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0x990A0A0C), Color(0xF20A0A0C)),
                    ),
                ),
        )
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("ALBUM · QUARK DRIVE", color = Color.White.copy(alpha = 0.66f), fontSize = 9.sp, letterSpacing = 1.6.sp)
            Text(album.name, color = Color.White, fontFamily = FontFamily.Serif, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${album.artist} · ${album.tracks.size} 首 · 封面来自网盘目录", color = Color.White.copy(alpha = 0.76f), fontSize = 11.sp)
            Spacer(Modifier.height(3.dp))
            Button(
                onClick = onPlay,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("播放整张", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun QuarkAlbumCard(album: QuarkAlbum, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        Artwork(
            model = quarkCoverModel(album.coverFid),
            contentDescription = "${album.name} 封面",
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
        )
        Spacer(Modifier.height(7.dp))
        Text(album.name, color = Warm, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${album.artist} · ${album.tracks.size} 首", color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuarkTrackRow(song: Song, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(if (active) Accent.copy(alpha = 0.10f) else Color.Transparent)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            model = quarkCoverModel(song.coverFid),
            contentDescription = null,
            modifier = Modifier.size(50.dp),
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(song.title, color = if (active) Accent else Warm, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${song.artist} · ${song.album}", color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (active) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = "正在播放", tint = Accent, modifier = Modifier.size(18.dp))
        } else {
            val meta = song.suffix?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                ?: formatFileSize(song.sizeBytes).takeIf { it.isNotBlank() }
                ?: ""
            if (meta.isNotBlank()) {
                Text(meta, color = Muted, fontSize = 9.sp, letterSpacing = 0.5.sp)
            }
        }
    }
}

@Composable
private fun QuarkAlbumDetailScreen(
    album: QuarkAlbum,
    playerState: PlayerSnapshot,
    onBack: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val glassBackdrop = rememberGlassBackdrop()
    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            topBar = { MCloudTopBar("专辑", true, onBack = onBack) },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding().glassBackdropSource(glassBackdrop),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 10.dp,
                    bottom = if (playerState.title != null) 108.dp else 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
            item {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Artwork(
                        model = quarkCoverModel(album.coverFid),
                        contentDescription = "${album.name} 封面",
                        modifier = Modifier.size(196.dp),
                        shape = RoundedCornerShape(26.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(album.name, color = Warm, fontFamily = FontFamily.Serif, fontSize = 30.sp, lineHeight = 36.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(album.artist, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    Text("${album.tracks.size} 首歌曲 · 夸克网盘直连", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(13.dp))
                    Button(
                        onClick = { onPlay(album.tracks, 0) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("播放整张", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(2.dp)) }
            itemsIndexed(album.tracks, key = { index, song -> "album-${song.id}-$index" }) { index, song ->
                QuarkAlbumTrackRow(song = song, number = index + 1, active = playerState.mediaId == song.id, onClick = { onPlay(album.tracks, index) })
            }
            }
        }
        if (playerState.title != null) {
            LiquidGlassMiniPlayer(
                state = playerState,
                backdrop = glassBackdrop,
                onToggle = onTogglePlay,
                onOpen = onOpenNowPlaying,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun QuarkAlbumTrackRow(song: Song, number: Int, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(if (active) Accent.copy(alpha = 0.10f) else Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            number.toString().padStart(2, '0'),
            color = if (active) Accent else Muted.copy(alpha = 0.8f),
            fontFamily = FontFamily.Serif,
            fontSize = 15.sp,
            modifier = Modifier.width(30.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(song.title, color = if (active) Accent else Warm, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${song.artist} · ${song.album}", color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (active) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = "正在播放", tint = Accent, modifier = Modifier.size(18.dp))
        } else {
            val meta = song.suffix?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: formatFileSize(song.sizeBytes)
            if (meta.isNotBlank()) Text(meta, color = Muted, fontSize = 9.sp, letterSpacing = 0.5.sp)
        }
    }
}
