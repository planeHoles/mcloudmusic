package com.mcloudmusic.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import tailnet.Tailnet
import java.io.File
import java.util.Locale

private val Ink = Color(0xFF0A0A0C)
private val InkSurface = Color(0xFF15151A)
private val InkRaised = Color(0xFF1E1E25)
private val Accent = Color(0xFFF2A65A)
private val Warm = Color(0xFFF5F1EB)
private val Muted = Color(0xFFA9A39C)
private val Good = Color(0xFF9EE6C4)
private val Bad = Color(0xFFF08A7A)

class MainActivity : ComponentActivity() {
    private lateinit var settings: SettingsStore
    private lateinit var playerConnection: PlayerConnection

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        settings = SettingsStore(this)
        playerConnection = PlayerConnection(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        setContent {
            MCloudTheme {
                val devLocalBff = BuildConfig.DEBUG && intent.getBooleanExtra("dev_local_bff", false)
                MCloudRoot(settings, playerConnection, applicationContext, devLocalBff)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        playerConnection.connect()
    }

    override fun onStop() {
        super.onStop()
        playerConnection.disconnect()
    }
}

@Composable
private fun MCloudTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color(0xFF1B1208),
            background = Ink,
            onBackground = Warm,
            surface = InkSurface,
            onSurface = Warm,
            surfaceVariant = InkRaised,
            onSurfaceVariant = Muted,
            error = Bad,
        ),
        content = content,
    )
}

@Composable
private fun MCloudRoot(settings: SettingsStore, playerConnection: PlayerConnection, context: Context, devLocalBff: Boolean = false) {
    var targetInput by remember { mutableStateOf(settings.target) }
    var controlInput by remember { mutableStateOf(settings.controlUrl) }
    var hostnameInput by remember { mutableStateOf(settings.hostname) }
    var authKeyInput by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(settings.hasAuthKey()) }
    var proxyBase by remember { mutableStateOf<String?>(if (devLocalBff) "http://127.0.0.1:4580" else null) }
    var tailnetStatus by remember { mutableStateOf(parseTailnetStatus(Tailnet.status())) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var health by remember { mutableStateOf<HealthData?>(null) }
    var home by remember { mutableStateOf<HomeData?>(null) }
    var loadingHome by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<SearchData?>(null) }
    var searching by remember { mutableStateOf(false) }
    var albumDetail by remember { mutableStateOf<AlbumPayload?>(null) }
    var albumLoading by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var playerState by remember { mutableStateOf(playerConnection.snapshot()) }
    val scope = rememberCoroutineScope()

    DisposableEffect(playerConnection) {
        playerConnection.onUpdate = { playerState = it }
        onDispose { playerConnection.onUpdate = null }
    }
    LaunchedEffect(playerConnection) {
        while (true) {
            playerState = playerConnection.snapshot()
            delay(500)
        }
    }

    val refreshLibrary: (String) -> Unit = { base ->
        scope.launch {
            loadingHome = true
            error = null
            var nextHealth: HealthData? = null
            var healthFailure: Throwable? = null
            for (attempt in 1..3) {
                val result = withContext(Dispatchers.IO) { runCatching { MCloudApi.health(base) } }
                nextHealth = result.getOrNull()
                healthFailure = result.exceptionOrNull()
                if (nextHealth?.ok == true) break
                if (attempt < 3) delay(1200)
            }
            health = nextHealth
            if (nextHealth?.ok == true) {
                val nextHome = withContext(Dispatchers.IO) { runCatching { MCloudApi.home(base) }.getOrNull() }
                home = nextHome
                if (nextHome == null) error = "曲库读取失败，请确认 mcloudmusic 服务在线。"
            } else {
                home = null
                val detail = healthFailure?.message ?: if (nextHealth?.navidromeOk == false) "Navidrome 未就绪" else null
                error = buildString {
                    append("内嵌 Tailscale 已启动，但 Mac mini 的 mcloudmusic 尚未响应。")
                    if (!detail.isNullOrBlank()) append(" 详情：").append(detail.take(220)).append("。")
                    append(" 请确认目标是 Mac mini 的 MagicDNS 地址（.ts.net:4580），并确认 tailnet ACL 允许访问 4580。")
                }
            }
            loadingHome = false
        }
    }

    val startTailnet: (String?) -> Unit = { overrideKey ->
        if (!busy) {
            val key = (overrideKey ?: authKeyInput.ifBlank { settings.loadAuthKey() ?: "" }).trim()
            val target = targetInput.trim()
            when {
                key.isBlank() -> error = "请输入 Tailscale Auth Key（tskey-auth-…）"
                target.isBlank() -> error = "请输入 Mac mini 的 mcloudmusic 地址（host:port）"
                else -> {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            settings.saveAuthKey(key)
                            settings.target = target
                            settings.controlUrl = controlInput
                            settings.hostname = hostnameInput.ifBlank { SettingsStore.DEFAULT_HOSTNAME }
                            hasKey = true
                            authKeyInput = ""
                            val host = settings.hostname
                            val control = settings.controlUrl
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    Tailnet.start(
                                        File(context.filesDir, "tailnet").absolutePath,
                                        key,
                                        host,
                                        control,
                                        target,
                                    )
                                }
                            }
                            tailnetStatus = parseTailnetStatus(Tailnet.status())
                            if (result.isSuccess) {
                                val base = "http://${result.getOrThrow()}"
                                proxyBase = base
                                showSettings = false
                                refreshLibrary(base)
                            } else {
                                proxyBase = null
                                error = result.exceptionOrNull()?.message ?: "内嵌 Tailscale 启动失败"
                            }
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        }
    }

    val stopTailnet: () -> Unit = {
        scope.launch {
            playerConnection.pause()
            withContext(Dispatchers.IO) { runCatching { Tailnet.stop() } }
            proxyBase = null
            health = null
            home = null
            searchResults = null
            albumDetail = null
            showNowPlaying = false
            tailnetStatus = parseTailnetStatus(Tailnet.status())
        }
    }

    val clearEverything: () -> Unit = {
        playerConnection.pause()
        context.stopService(Intent(context, PlaybackService::class.java))
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { Tailnet.stop() }
                File(context.filesDir, "tailnet").deleteRecursively()
            }
            settings.clearSecrets()
            targetInput = ""
            controlInput = ""
            hostnameInput = SettingsStore.DEFAULT_HOSTNAME
            authKeyInput = ""
            hasKey = false
            proxyBase = null
            health = null
            home = null
            searchResults = null
            error = null
            showSettings = false
            albumDetail = null
            albumLoading = false
            showNowPlaying = false
            tailnetStatus = parseTailnetStatus(Tailnet.status())
        }
    }

    val openAlbum: (Album) -> Unit = { album ->
        val base = proxyBase
        if (base != null && !albumLoading) {
            albumLoading = true
            error = null
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { MCloudApi.album(base, album.id) } }
                albumLoading = false
                val detail = result.getOrNull()
                if (detail != null) {
                    albumDetail = detail
                } else {
                    error = "专辑加载失败：${result.exceptionOrNull()?.message ?: "未知错误"}"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (devLocalBff) {
            refreshLibrary("http://127.0.0.1:4580")
            return@LaunchedEffect
        }
        if (targetInput.isBlank()) targetInput = settings.target
        if (settings.hasAuthKey() && settings.target.isNotBlank()) {
            startTailnet(null)
        }
    }

    val statusText = when {
        devLocalBff && health?.ok == true -> "开发直连 · 已连接"
        devLocalBff -> "开发直连 · 等待 BFF"
        busy -> "正在加入 tailnet"
        proxyBase != null && health?.ok == true -> "已内嵌 Tailscale"
        proxyBase != null -> "内嵌节点已启动"
        tailnetStatus.state == "error" -> "启动失败"
        else -> "未启动"
    }
    val statusOk = (proxyBase != null || devLocalBff) && health?.ok == true

    when {
        showSettings -> SettingsScreen(
            status = tailnetStatus,
            health = health,
            statusText = statusText,
            statusOk = statusOk,
            targetInput = targetInput,
            onTargetChange = { targetInput = it },
            controlInput = controlInput,
            onControlChange = { controlInput = it },
            hostnameInput = hostnameInput,
            onHostnameChange = { hostnameInput = it },
            authKeyInput = authKeyInput,
            onAuthKeyChange = { authKeyInput = it },
            hasKey = hasKey,
            busy = busy,
            error = error,
            onBack = { showSettings = false },
            onRefresh = { proxyBase?.let(refreshLibrary) },
            onSaveAndStart = { startTailnet(null) },
            onStop = stopTailnet,
            onClear = clearEverything,
        )
        showNowPlaying && playerState.title != null -> NowPlayingScreen(
            baseUrl = proxyBase.orEmpty(),
            state = playerState,
            onClose = { showNowPlaying = false },
            onToggle = { playerConnection.toggle() },
            onNext = { playerConnection.next() },
            onPrevious = { playerConnection.previous() },
            onSeek = { playerConnection.seekTo(it) },
        )
        albumLoading -> LoadingScreen("正在打开专辑…")
        albumDetail != null -> {
            val base = proxyBase.orEmpty()
            AlbumDetailScreen(
                detail = albumDetail!!,
                baseUrl = base,
                playerState = playerState,
                onBack = { albumDetail = null },
                onPlay = { songs, index -> playerConnection.play(songs, index, base) },
                onTogglePlay = { playerConnection.toggle() },
                onOpenNowPlaying = { showNowPlaying = true },
            )
        }
        proxyBase == null -> SetupScreen(
            statusText = statusText,
            statusOk = statusOk,
            targetInput = targetInput,
            onTargetChange = { targetInput = it },
            controlInput = controlInput,
            onControlChange = { controlInput = it },
            hostnameInput = hostnameInput,
            onHostnameChange = { hostnameInput = it },
            authKeyInput = authKeyInput,
            onAuthKeyChange = { authKeyInput = it },
            hasKey = hasKey,
            busy = busy,
            error = error,
            onStart = { startTailnet(null) },
        )
        else -> {
            val base = proxyBase ?: return
            LibraryScreen(
                baseUrl = base,
                status = tailnetStatus,
                health = health,
                home = home,
                loadingHome = loadingHome,
                error = error,
                statusText = statusText,
                statusOk = statusOk,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                searchResults = searchResults,
                searching = searching,
                onSearch = {
                    val query = searchQuery.trim()
                    if (query.isNotEmpty()) {
                        scope.launch {
                            searching = true
                            searchResults = withContext(Dispatchers.IO) { runCatching { MCloudApi.search(base, query) }.getOrNull() }
                            searching = false
                        }
                    }
                },
                playerState = playerState,
                onPlay = { songs, index -> playerConnection.play(songs, index, base) },
                onTogglePlay = { playerConnection.toggle() },
                onRefresh = { refreshLibrary(base) },
                onSettings = { showSettings = true },
                devLocalBff = devLocalBff,
                onOpenAlbum = openAlbum,
                onOpenNowPlaying = { showNowPlaying = true },
            )
        }
    }
}

@Composable
private fun MCloudTopBar(
    statusText: String,
    statusOk: Boolean,
    onSettings: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = Warm)
            }
        } else {
            Icon(Icons.Rounded.Cloud, contentDescription = null, tint = Accent, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            Text("mcloud", color = Warm, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp)
            Text(".music", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.weight(1f))
        StatusPill(statusText, statusOk)
        if (onSettings != null) {
            IconButton(onClick = onSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = Muted)
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (ok) Good else Accent),
            )
            Spacer(Modifier.width(7.dp))
            Text(text, color = Warm, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ErrorCard(message: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Bad.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, Bad.copy(alpha = 0.28f)),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Bad, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(message, color = Color(0xFFF7B4A8), fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun SecurityCard() {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("密钥只留在本机", color = Warm, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Auth Key 使用 Android Keystore 的 AES-256-GCM 密钥加密保存，不写日志、不进 Intent、不上传。App 不申请 VpnService，也不创建系统 VPN 配置；Tailscale 以用户态网络栈运行在进程内。",
                color = Muted,
                fontSize = 12.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun AuthFields(
    authKeyInput: String,
    onAuthKeyChange: (String) -> Unit,
    hasKey: Boolean,
    targetInput: String,
    onTargetChange: (String) -> Unit,
    controlInput: String,
    onControlChange: (String) -> Unit,
    hostnameInput: String,
    onHostnameChange: (String) -> Unit,
    showAdvanced: Boolean = true,
) {
    OutlinedTextField(
        value = authKeyInput,
        onValueChange = onAuthKeyChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Tailscale Auth Key") },
        placeholder = { Text(if (hasKey) "已保存，输入新 key 可替换" else "tskey-auth-…") },
        supportingText = { Text(if (hasKey) "已保存 · Android Keystore AES-256-GCM 加密" else "在 Tailscale 管理台生成，仅保存在本机") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        shape = RoundedCornerShape(16.dp),
    )
    OutlinedTextField(
        value = targetInput,
        onValueChange = onTargetChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Mac mini mcloudmusic 地址") },
        placeholder = { Text("mac-mini.<tailnet>.ts.net:4580") },
        supportingText = { Text("host:port；通过 Tailscale Serve 时请使用 Mac mini 的 MagicDNS 域名:4580") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        shape = RoundedCornerShape(16.dp),
    )
    if (showAdvanced) {
        OutlinedTextField(
            value = controlInput,
            onValueChange = onControlChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Control URL（可选）") },
            placeholder = { Text("https://controlplane.tailscale.com") },
            supportingText = { Text("Headscale / 自建控制面可覆盖") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            shape = RoundedCornerShape(16.dp),
        )
        OutlinedTextField(
            value = hostnameInput,
            onValueChange = onHostnameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("节点名称") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
        )
    }
}

@Composable
private fun SetupScreen(
    statusText: String,
    statusOk: Boolean,
    targetInput: String,
    onTargetChange: (String) -> Unit,
    controlInput: String,
    onControlChange: (String) -> Unit,
    hostnameInput: String,
    onHostnameChange: (String) -> Unit,
    authKeyInput: String,
    onAuthKeyChange: (String) -> Unit,
    hasKey: Boolean,
    busy: Boolean,
    error: String?,
    onStart: () -> Unit,
) {
    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { MCloudTopBar(statusText, statusOk) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("EMBEDDED TAILNET", color = Accent, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                    Text("把 Tailscale 装进 App 里", color = Warm, fontFamily = FontFamily.Serif, fontSize = 31.sp, lineHeight = 39.sp)
                    Text("mcloudmusic 在进程内启动用户态 Tailscale 节点，经本机回环代理访问 Mac mini。不需要安装或打开另一个 VPN App。", color = Muted, fontSize = 13.sp, lineHeight = 21.sp)
                }
            }
            item { SecurityCard() }
            item {
                AuthFields(
                    authKeyInput = authKeyInput,
                    onAuthKeyChange = onAuthKeyChange,
                    hasKey = hasKey,
                    targetInput = targetInput,
                    onTargetChange = onTargetChange,
                    controlInput = controlInput,
                    onControlChange = onControlChange,
                    hostnameInput = hostnameInput,
                    onHostnameChange = onHostnameChange,
                )
            }
            if (error != null) item { ErrorCard(error) }
            item {
                Button(
                    onClick = onStart,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF1B1208)),
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color(0xFF1B1208), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("正在加入 tailnet…", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("启动内嵌 Tailscale", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            item {
                Text("首次加入会在 Tailscale 管理台注册一个名为节点名称的设备。建议使用短期 auth key，并在不需要时撤销该设备。", color = Muted, fontSize = 11.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    baseUrl: String,
    status: TailnetStatus,
    health: HealthData?,
    home: HomeData?,
    loadingHome: Boolean,
    error: String?,
    statusText: String,
    statusOk: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchResults: SearchData?,
    searching: Boolean,
    onSearch: () -> Unit,
    playerState: PlayerSnapshot,
    onPlay: (List<Song>, Int) -> Unit,
    onTogglePlay: () -> Unit,
    onRefresh: () -> Unit,
    onSettings: () -> Unit,
    devLocalBff: Boolean,
    onOpenAlbum: (Album) -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { MCloudTopBar(statusText, statusOk, onSettings = onSettings) },
        bottomBar = {
            if (playerState.title != null) {
                MiniPlayer(state = playerState, onToggle = onTogglePlay, onOpen = onOpenNowPlaying)
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                EmbeddedStatusCard(status = status, health = health, onRefresh = onRefresh, devLocalBff = devLocalBff)
            }
            if (playerState.connectionError != null) item { ErrorCard(playerState.connectionError) }
            if (playerState.error != null) item { ErrorCard(playerState.error) }
            if (error != null) item { ErrorCard(error) }
            if (loadingHome && home == null) {
                item {
                    Row(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = Accent, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
            if (health?.ok == true) {
                item { StatsRow(health) }
            }
            val currentHome = home
            if (currentHome != null) {
                val featured = currentHome.featuredAlbum
                if (featured != null) {
                    item {
                        FeaturedCard(
                            album = featured,
                            baseUrl = baseUrl,
                            onPlay = { onPlay(currentHome.featuredSongs, 0) },
                            onOpenAlbum = { onOpenAlbum(featured) },
                        )
                    }
                }
                if (currentHome.recent.isNotEmpty()) {
                    item { SectionTitle("JUST LANDED", "最近入云") }
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(end = 8.dp),
                        ) {
                            items(currentHome.recent.take(14), key = { "recent-${it.id}" }) { album ->
                                AlbumCard(album = album, baseUrl = baseUrl, onClick = { onOpenAlbum(album) })
                            }
                        }
                    }
                }
                if (currentHome.randomTracks.isNotEmpty()) {
                    item { SectionTitle("SHUFFLE RADIO", "为你流动") }
                    val tracks = currentHome.randomTracks.take(12)
                    itemsIndexed(tracks, key = { index, song -> "flow-${song.id}-$index" }) { index, song ->
                        TrackRow(
                            song = song,
                            baseUrl = baseUrl,
                            active = playerState.mediaId == song.id,
                            onClick = { onPlay(currentHome.randomTracks, index) },
                        )
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("搜索歌曲、专辑、艺术家") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = onSearch, enabled = !searching) {
                                if (searching) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Accent, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = Accent)
                                }
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                    )
                    if (searchResults != null) {
                        Text(
                            "搜索结果 · ${searchResults.songs.size} 首歌曲 · ${searchResults.albums.size} 张专辑 · ${searchResults.artists.size} 位艺术家",
                            color = Muted,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
            val results = searchResults
            if (results != null) {
                if (results.albums.isNotEmpty()) {
                    item { SectionTitle("ALBUMS", "相关专辑") }
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(end = 8.dp),
                        ) {
                            items(results.albums.take(14), key = { "search-album-${it.id}" }) { album ->
                                AlbumCard(album = album, baseUrl = baseUrl, onClick = { onOpenAlbum(album) })
                            }
                        }
                    }
                }
                if (results.songs.isEmpty()) {
                    item { Text("没有找到匹配的歌曲，换一个关键词试试。", color = Muted, fontSize = 12.sp) }
                } else {
                    itemsIndexed(results.songs.take(16), key = { index, song -> "search-${song.id}-$index" }) { index, song ->
                        TrackRow(
                            song = song,
                            baseUrl = baseUrl,
                            active = playerState.mediaId == song.id,
                            onClick = { onPlay(results.songs, index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmbeddedStatusCard(status: TailnetStatus, health: HealthData?, onRefresh: () -> Unit, devLocalBff: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Good, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (devLocalBff) "开发者直连模式" else "内嵌 Tailscale 节点", color = Warm, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (devLocalBff) "跳过 tsnet · 经 adb reverse 访问 Mac BFF" else "用户态 tsnet · 无需系统 VPN App", color = Muted, fontSize = 11.sp)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "刷新曲库", tint = Muted)
                }
            }
            if (devLocalBff) {
                StatusLine("运行模式", "Debug · ADB reverse")
                StatusLine("本机 BFF", "127.0.0.1:4580")
            } else {
                StatusLine("节点地址", if (status.nodeIP.isBlank()) "等待分配" else status.nodeIP)
                StatusLine("目标 Mac mini", status.target.ifBlank { "—" })
                StatusLine("本机代理", status.proxyAddress.ifBlank { "—" })
            }
            StatusLine(
                "Navidrome",
                if (health?.navidromeOk == true) "在线 · Subsonic ${health.navidromeVersion ?: ""}" else "等待 mcloudmusic 响应",
            )
            if (!devLocalBff) StatusLine("当前连接", "${status.activeConnections} 条")
            if (status.lastDialError.isNotBlank()) {
                StatusLine("最近拨号错误", status.lastDialError.take(80))
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Muted, fontSize = 11.sp)
        Text(value, color = Warm, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun StatsRow(health: HealthData) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("歌曲", health.songs, Modifier.weight(1f))
        StatCard("专辑", health.albums, Modifier.weight(1f))
        StatCard("艺术家", health.artists, Modifier.weight(1f))
    }
}

@Composable
private fun StatCard(label: String, value: Int, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(18.dp), color = InkSurface, border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value.toString(), color = Warm, fontFamily = FontFamily.Serif, fontSize = 28.sp, fontWeight = FontWeight.Medium)
            Text(label, color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SectionTitle(eyebrow: String, title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(eyebrow, color = Accent, fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold)
        Text(title, color = Warm, fontFamily = FontFamily.Serif, fontSize = 28.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FeaturedCard(album: Album, baseUrl: String, onPlay: () -> Unit, onOpenAlbum: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onOpenAlbum),
    ) {
        val cover = MCloudApi.coverUrl(baseUrl, album.coverArt, 900)
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = "${album.name} 封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(modifier = Modifier.fillMaxSize().background(InkRaised))
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE60A0A0C)))),
        )
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("TODAY'S PICK · ALBUM", color = Color.White.copy(alpha = 0.65f), fontSize = 9.sp, letterSpacing = 1.6.sp)
            Text(album.name, color = Color.White, fontFamily = FontFamily.Serif, fontSize = 32.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${album.artist} · ${album.songCount} 首", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
            Text("点击封面查看曲目", color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onPlay,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF1B1208)),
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
private fun TrackRow(song: Song, baseUrl: String, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(if (active) Accent.copy(alpha = 0.1f) else Color.Transparent)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cover = MCloudApi.coverUrl(baseUrl, song.coverArt, 160)
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(50.dp).clip(RoundedCornerShape(12.dp)).background(InkRaised),
            )
        } else {
            Box(modifier = Modifier.size(50.dp).clip(RoundedCornerShape(12.dp)).background(InkRaised))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(song.title, color = if (active) Accent else Warm, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Text(formatDuration(song.duration), color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun MiniPlayer(state: PlayerSnapshot, onToggle: () -> Unit, onOpen: () -> Unit) {
    val fraction = if (state.duration > 0L) (state.currentTime.toFloat() / state.duration.toFloat()).coerceIn(0f, 1f) else 0f
    Surface(
        color = Color(0xF015151A),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.clickable(onClick = onOpen),
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.08f))) {
                Box(modifier = Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Accent))
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.artworkUrl != null) {
                    AsyncImage(
                        model = state.artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(InkRaised),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(state.title.orEmpty(), color = Warm, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(state.artist.orEmpty(), color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.size(42.dp).clip(CircleShape).background(Accent),
                ) {
                    if (state.buffering) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color(0xFF1B1208), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "暂停" else "播放",
                            tint = Color(0xFF1B1208),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumCard(album: Album, baseUrl: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        val cover = MCloudApi.coverUrl(baseUrl, album.coverArt, 360)
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = "${album.name} 封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(InkRaised),
            )
        } else {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(InkRaised))
        }
        Spacer(Modifier.height(6.dp))
        Text(album.name, color = Warm, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(album.artist, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LoadingScreen(message: String) {
    Box(
        modifier = Modifier.fillMaxSize().background(Ink).statusBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(color = Accent, strokeWidth = 2.dp)
            Text(message, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun AlbumDetailScreen(
    detail: AlbumPayload,
    baseUrl: String,
    playerState: PlayerSnapshot,
    onBack: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val album = detail.album
    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { MCloudTopBar("专辑", true, onBack = onBack) },
        bottomBar = {
            if (playerState.title != null) MiniPlayer(state = playerState, onToggle = onTogglePlay, onOpen = onOpenNowPlaying)
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val cover = MCloudApi.coverUrl(baseUrl, album.coverArt, 800)
                    if (cover != null) {
                        AsyncImage(
                            model = cover,
                            contentDescription = "${album.name} 封面",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(190.dp).clip(RoundedCornerShape(24.dp)).background(InkRaised),
                        )
                    } else {
                        Box(modifier = Modifier.size(190.dp).clip(RoundedCornerShape(24.dp)).background(InkRaised))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(album.name, color = Warm, fontFamily = FontFamily.Serif, fontSize = 30.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(album.artist, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    Text("${detail.songs.size} 首歌曲", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onPlay(detail.songs, 0) },
                        enabled = detail.songs.isNotEmpty(),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF1B1208)),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("播放整张", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
            itemsIndexed(detail.songs, key = { index, song -> "album-${song.id}-$index" }) { index, song ->
                TrackRow(
                    song = song,
                    baseUrl = baseUrl,
                    active = playerState.mediaId == song.id,
                    onClick = { onPlay(detail.songs, index) },
                )
            }
        }
    }
}

@Composable
private fun NowPlayingScreen(
    baseUrl: String,
    state: PlayerSnapshot,
    onClose: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    BackHandler(onBack = onClose)
    var lyrics by remember { mutableStateOf<LyricsData?>(null) }
    var lyricsLoading by remember { mutableStateOf(false) }
    var lyricsError by remember { mutableStateOf<String?>(null) }
    val songId = state.mediaId
    LaunchedEffect(songId) {
        lyrics = null
        lyricsError = null
        if (songId == null) return@LaunchedEffect
        lyricsLoading = true
        val result = withContext(Dispatchers.IO) { runCatching { MCloudApi.lyrics(baseUrl, songId) } }
        lyrics = result.getOrNull()
        lyricsError = result.exceptionOrNull()?.message
        lyricsLoading = false
    }
    val lines = lyrics?.lines.orEmpty()
    var currentLine = -1
    if (lyrics?.synced == true) {
        for (index in lines.indices) {
            val start = lines[index].startMs ?: continue
            if (start <= state.currentTime) currentLine = index
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(currentLine, lyrics?.synced) {
        if (currentLine >= 0 && lyrics?.synced == true && lines.isNotEmpty()) {
            listState.animateScrollToItem(maxOf(0, currentLine - 2))
        }
    }
    val durationSeconds = maxOf(state.duration / 1000f, 1f)
    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { MCloudTopBar("正在播放", true, onBack = onClose) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.artworkUrl != null) {
                AsyncImage(
                    model = state.artworkUrl,
                    contentDescription = "${state.title.orEmpty()} 封面",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(190.dp).clip(RoundedCornerShape(24.dp)).background(InkRaised),
                )
            } else {
                Box(modifier = Modifier.size(190.dp).clip(RoundedCornerShape(24.dp)).background(InkRaised))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                state.title.orEmpty(),
                color = Warm,
                fontFamily = FontFamily.Serif,
                fontSize = 28.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(state.artist.orEmpty(), color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Slider(
                value = (state.currentTime / 1000f).coerceIn(0f, durationSeconds),
                onValueChange = { onSeek((it * 1000L).toLong()) },
                valueRange = 0f..durationSeconds,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatDuration((state.currentTime / 1000L).toInt()), color = Muted, fontSize = 10.sp)
                Text(formatDuration((state.duration / 1000L).toInt()), color = Muted, fontSize = 10.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                IconButton(onClick = onPrevious) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = Warm, modifier = Modifier.size(32.dp))
                }
                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.size(58.dp).clip(CircleShape).background(Accent),
                ) {
                    if (state.buffering) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color(0xFF1B1208), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "暂停" else "播放",
                            tint = Color(0xFF1B1208),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = Warm, modifier = Modifier.size(32.dp))
                }
            }
            if (state.error != null) ErrorCard(state.error)
            Spacer(Modifier.height(8.dp))
            Text("LYRICS · 歌词", color = Accent, fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold)
            when {
                lyricsLoading -> Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Accent, strokeWidth = 2.dp)
                }
                lyricsError != null -> Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp)) {
                    ErrorCard("歌词加载失败：$lyricsError")
                }
                lines.isEmpty() -> Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("这首歌暂无歌词", color = Muted, fontSize = 13.sp)
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    itemsIndexed(lines, key = { index, line -> "lyric-$index-${line.startMs}" }) { index, line ->
                        val active = index == currentLine
                        Text(
                            line.text,
                            color = if (active) Accent else Warm.copy(alpha = if (lyrics?.synced == true) 0.58f else 0.88f),
                            fontSize = if (active) 18.sp else 15.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            lineHeight = 22.sp,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    status: TailnetStatus,
    health: HealthData?,
    statusText: String,
    statusOk: Boolean,
    targetInput: String,
    onTargetChange: (String) -> Unit,
    controlInput: String,
    onControlChange: (String) -> Unit,
    hostnameInput: String,
    onHostnameChange: (String) -> Unit,
    authKeyInput: String,
    onAuthKeyChange: (String) -> Unit,
    hasKey: Boolean,
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSaveAndStart: () -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
) {
    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { MCloudTopBar(statusText, statusOk, onBack = onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("EMBEDDED NODE", color = Accent, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                    Text("内嵌 Tailscale 设置", color = Warm, fontFamily = FontFamily.Serif, fontSize = 32.sp)
                    Text("节点在 App 进程内运行；所有曲库请求先到 127.0.0.1 的回环代理，再由 tsnet 私网拨号到 Mac mini。", color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
            item { EmbeddedStatusCard(status = status, health = health, onRefresh = onRefresh) }
            item { SecurityCard() }
            item {
                AuthFields(
                    authKeyInput = authKeyInput,
                    onAuthKeyChange = onAuthKeyChange,
                    hasKey = hasKey,
                    targetInput = targetInput,
                    onTargetChange = onTargetChange,
                    controlInput = controlInput,
                    onControlChange = onControlChange,
                    hostnameInput = hostnameInput,
                    onHostnameChange = onHostnameChange,
                )
            }
            if (error != null) item { ErrorCard(error) }
            item {
                Button(
                    onClick = onSaveAndStart,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF1B1208)),
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color(0xFF1B1208), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("正在重启节点…", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("保存并重启内嵌节点", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onStop,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("停止节点", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onClear,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("清除密钥", fontSize = 12.sp)
                    }
                }
            }
            item {
                Text("清除密钥会删除 Android Keystore 加密密钥、本地配置与 tsnet 节点状态，并停止播放服务；已加入 tailnet 的设备仍可在 Tailscale 管理台撤销。", color = Muted, fontSize = 11.sp, lineHeight = 18.sp)
            }
        }
    }
}

private fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "0:00"
    val minutes = seconds / 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds % 60)
}
