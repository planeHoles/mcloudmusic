package com.mcloudmusic.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Base64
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import tailnet.Tailnet
import java.io.File
import java.util.Locale

internal enum class AppThemeMode(val key: String, val label: String) {
    DARK("dark", "暮色"),
    LIGHT("light", "晨光"),
    OCEAN("ocean", "海雾"),
}

internal var AppThemeModeState by mutableStateOf(AppThemeMode.DARK)

internal fun parseAppTheme(value: String?): AppThemeMode = when (value?.trim()?.lowercase()) {
    "light" -> AppThemeMode.LIGHT
    "ocean" -> AppThemeMode.OCEAN
    else -> AppThemeMode.DARK
}

internal val isLightTheme: Boolean get() = AppThemeModeState == AppThemeMode.LIGHT
internal val isOceanTheme: Boolean get() = AppThemeModeState == AppThemeMode.OCEAN

// Theme palettes are state-backed getters so every existing color reference
// recomposes when the user switches appearance.
internal val Ink: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFFFFFF)
        AppThemeMode.OCEAN -> Color(0xFF061820)
        AppThemeMode.DARK -> Color(0xFF0A0A0C)
    }
internal val InkSurface: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFFFFFF)
        AppThemeMode.OCEAN -> Color(0xFF0B2630)
        AppThemeMode.DARK -> Color(0xFF15151A)
    }
internal val InkRaised: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFF2F2F7)
        AppThemeMode.OCEAN -> Color(0xFF123541)
        AppThemeMode.DARK -> Color(0xFF1E1E25)
    }
internal val Accent: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFA2B56)
        AppThemeMode.OCEAN -> Color(0xFF63D8D0)
        AppThemeMode.DARK -> Color(0xFFF2A65A)
    }
internal val OnAccent: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color.White
        AppThemeMode.OCEAN -> Color(0xFF04201F)
        AppThemeMode.DARK -> Color(0xFF1B1208)
    }
internal val AccentEnd: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFF375F)
        AppThemeMode.OCEAN -> Color(0xFF3FAEB2)
        AppThemeMode.DARK -> Color(0xFFE8674F)
    }
internal val Warm: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFF000000)
        AppThemeMode.OCEAN -> Color(0xFFEAF6F4)
        AppThemeMode.DARK -> Color(0xFFF5F1EB)
    }
internal val Muted: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFF6E6E73)
        AppThemeMode.OCEAN -> Color(0xFF8CA9AE)
        AppThemeMode.DARK -> Color(0xFFA9A39C)
    }
internal val Good: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFF34C759)
        AppThemeMode.OCEAN -> Color(0xFF8FE3B0)
        AppThemeMode.DARK -> Color(0xFF9EE6C4)
    }
internal val Bad: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFF3B30)
        AppThemeMode.OCEAN -> Color(0xFFF28B82)
        AppThemeMode.DARK -> Color(0xFFF08A7A)
    }
internal val FieldFill: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFF2F2F7)
        AppThemeMode.OCEAN -> Color(0xFF0F2E38)
        AppThemeMode.DARK -> Color(0xFF1C1C1E)
    }
internal val Hairline: Color
    get() = if (isLightTheme) Color(0xFF3C3C43).copy(alpha = 0.12f) else Color.White.copy(alpha = 0.09f)
internal val HeroStart: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFF7F7F9)
        AppThemeMode.OCEAN -> Color(0xFF0A303B)
        AppThemeMode.DARK -> Color(0xFF2B1C17)
    }
internal val HeroMid: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFAFAFC)
        AppThemeMode.OCEAN -> Color(0xFF0A2933)
        AppThemeMode.DARK -> Color(0xFF1C1518)
    }

class MainActivity : ComponentActivity() {
    private lateinit var settings: SettingsStore
    private lateinit var playerConnection: PlayerConnection

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        settings = SettingsStore(this)
        if (BuildConfig.DEBUG) {
            // Debug-only emulator harness: inject a real Quark cookie without
            // putting it in logs, source control or the release build.
            val devCookie = intent.getStringExtra("dev_quark_cookie") ?: intent.getStringExtra("dev_quark_cookie_b64")
                ?.let { encoded -> runCatching { String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8) }.getOrNull() }
            val devSource = intent.getStringExtra("dev_source")
            if (!devCookie.isNullOrBlank()) {
                settings.quarkCookie = devCookie
                intent.removeExtra("dev_quark_cookie")
                intent.removeExtra("dev_quark_cookie_b64")
            }
            if (devSource == SOURCE_QUARK || devSource == SOURCE_NAVIDROME) {
                settings.sourceMode = devSource
            }
            val devTheme = intent.getStringExtra("dev_theme")
            if (devTheme != null) {
                settings.themeMode = parseAppTheme(devTheme).key
                intent.removeExtra("dev_theme")
            }
            if (!devCookie.isNullOrBlank() || devSource != null) {
                QuarkLibraryController.reload(this)
            }
        }
        AppThemeModeState = parseAppTheme(settings.themeMode)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = isLightTheme
            isAppearanceLightNavigationBars = isLightTheme
        }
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
    val light = isLightTheme
    val scheme = if (light) {
        lightColorScheme(
            primary = Accent,
            onPrimary = OnAccent,
            background = Ink,
            onBackground = Warm,
            surface = InkSurface,
            onSurface = Warm,
            surfaceVariant = InkRaised,
            onSurfaceVariant = Muted,
            error = Bad,
        )
    } else {
        darkColorScheme(
            primary = Accent,
            onPrimary = OnAccent,
            background = Ink,
            onBackground = Warm,
            surface = InkSurface,
            onSurface = Warm,
            surfaceVariant = InkRaised,
            onSurfaceVariant = Muted,
            error = Bad,
        )
    }
    val view = LocalView.current
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
    MaterialTheme(
        colorScheme = scheme,
        content = content,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun MCloudRoot(settings: SettingsStore, playerConnection: PlayerConnection, context: Context, devLocalBff: Boolean = false) {
    var targetInput by remember { mutableStateOf(settings.target) }
    var controlInput by remember { mutableStateOf(settings.controlUrl) }
    var hostnameInput by remember { mutableStateOf(settings.hostname) }
    var authKeyInput by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(settings.hasAuthKey()) }
    var sourceMode by remember { mutableStateOf(settings.sourceMode.ifBlank { SOURCE_NAVIDROME }) }
    var showSourcePicker by remember { mutableStateOf(false) }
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
            settings.clearTailnet()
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
        }
        if (targetInput.isBlank()) targetInput = settings.target
    }

    LaunchedEffect(sourceMode) {
        if (devLocalBff || sourceMode != SOURCE_NAVIDROME) return@LaunchedEffect
        if (proxyBase == null && settings.hasAuthKey() && settings.target.isNotBlank()) {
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
        showSourcePicker -> SourcePickerScreen(
            current = sourceMode,
            onSelect = { mode ->
                sourceMode = mode
                settings.sourceMode = mode
                showSourcePicker = false
            },
            theme = AppThemeModeState,
            onTheme = { mode ->
                AppThemeModeState = mode
                settings.themeMode = mode.key
            },
            onBack = { showSourcePicker = false },
        )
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
        sourceMode == SOURCE_QUARK -> QuarkRoot(
            baseUrl = proxyBase.orEmpty(),
            playerState = playerState,
            onPlay = { songs, index -> playerConnection.play(songs, index, proxyBase.orEmpty()) },
            onTogglePlay = { playerConnection.toggle() },
            onOpenNowPlaying = { showNowPlaying = true },
            onOpenSourcePicker = { showSourcePicker = true },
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
            onOpenSourcePicker = { showSourcePicker = true },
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
                onOpenSourcePicker = { showSourcePicker = true },
            )
        }
    }
}

@Composable
internal fun MCloudTopBar(
    statusText: String,
    statusOk: Boolean,
    onSettings: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    sourceLabel: String? = null,
    onSource: (() -> Unit)? = null,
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
            Row(
                modifier = (if (onSource != null) Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onSource).padding(end = 6.dp) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandMark(modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(9.dp))
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("mcloud", color = Warm, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp)
                        Text(".music", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                    if (sourceLabel != null) {
                        Text(sourceLabel, color = Accent.copy(alpha = 0.92f), fontSize = 8.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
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
internal fun StatusPill(text: String, ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Hairline),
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
internal fun ErrorCard(message: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Bad.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, Bad.copy(alpha = 0.28f)),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Bad, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(message, color = if (isLightTheme) Color(0xFF8E2F25) else Color(0xFFF7B4A8), fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun SecurityCard() {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Hairline),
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
    onOpenSourcePicker: () -> Unit,
) {
    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MCloudTopBar(
                statusText = statusText,
                statusOk = statusOk,
                sourceLabel = "来源 · 私有库 ⇄",
                onSource = onOpenSourcePicker,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("EMBEDDED TAILNET", color = Accent, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                    Text("把 Tailscale 装进 App 里", color = Warm, fontFamily = FontFamily.SansSerif, fontSize = 31.sp, lineHeight = 39.sp)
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
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = OnAccent, strokeWidth = 2.dp)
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
            item {
                OutlinedButton(
                    onClick = onOpenSourcePicker,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Accent.copy(alpha = 0.35f)),
                ) {
                    Text("也可以：直接用夸克网盘听歌", color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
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
    onOpenSourcePicker: () -> Unit,
) {
    val glassBackdrop = rememberGlassBackdrop()
    // Now Playing is an immersive room in every theme: the cover stays the
    // dominant surface, with white type and dark glass controls (Apple Music
    // keeps the full-screen player dark even when the library is light).
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF000000))) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                MCloudTopBar(
                    statusText = statusText,
                    statusOk = statusOk,
                    onSettings = onSettings,
                    sourceLabel = "来源 · 私有库 ⇄",
                    onSource = onOpenSourcePicker,
                )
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
private fun EmbeddedStatusCard(status: TailnetStatus, health: HealthData?, onRefresh: () -> Unit, devLocalBff: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Hairline),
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
    Surface(modifier = modifier, shape = RoundedCornerShape(18.dp), color = InkSurface, border = BorderStroke(1.dp, Hairline)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value.toString(), color = Warm, fontFamily = FontFamily.SansSerif, fontSize = 28.sp, fontWeight = FontWeight.Medium)
            Text(label, color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
internal fun SectionTitle(eyebrow: String, title: String) {
    Text(
        title,
        color = Warm,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    )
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
            Text(album.name, color = Color.White, fontFamily = FontFamily.SansSerif, fontSize = 32.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${album.artist} · ${album.songCount} 首", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
            Text("点击封面查看曲目", color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp)
            Spacer(Modifier.height(4.dp))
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
private fun TrackRow(song: Song, baseUrl: String, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .background(if (active) Accent.copy(alpha = 0.08f) else Color.Transparent)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cover = MCloudApi.coverUrl(baseUrl, song.coverArt, 160)
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(InkRaised),
            )
        } else {
            Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(InkRaised))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(song.title, color = if (active) Accent else Warm, fontSize = 15.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Text(formatDuration(song.duration), color = Muted, fontSize = 11.sp)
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
internal fun LoadingScreen(message: String) {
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
    val glassBackdrop = rememberGlassBackdrop()
    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = { CleanBackBar("专辑", onBack) },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding().glassBackdropSource(glassBackdrop),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = if (playerState.title != null) 108.dp else 28.dp,
                ),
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
                            modifier = Modifier.size(224.dp).clip(RoundedCornerShape(16.dp)).background(InkRaised),
                        )
                    } else {
                        Box(modifier = Modifier.size(224.dp).clip(RoundedCornerShape(16.dp)).background(InkRaised))
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(album.name, color = Warm, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(album.artist, color = Accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    Text("${detail.songs.size} 首歌曲 · 私有曲库", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { onPlay(detail.songs, 0) },
                        enabled = detail.songs.isNotEmpty(),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("播放", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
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
@OptIn(ExperimentalMaterial3Api::class)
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
    val context = LocalContext.current
    var lyrics by remember { mutableStateOf<LyricsData?>(null) }
    var lyricsLoading by remember { mutableStateOf(false) }
    var lyricsError by remember { mutableStateOf<String?>(null) }
    val songId = state.mediaId
    LaunchedEffect(songId, state.source, state.lyricsFid) {
        lyrics = null
        lyricsError = null
        if (songId == null) return@LaunchedEffect
        lyricsLoading = true
        try {
            lyrics = LyricsRepository.load(state, baseUrl, context)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            lyricsError = error.message?.takeIf { it.isNotBlank() } ?: "歌词读取失败"
        } finally {
            lyricsLoading = false
        }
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
    LaunchedEffect(currentLine, lyrics?.synced, lines.size) {
        if (currentLine >= 0 && lyrics?.synced == true && lines.isNotEmpty()) {
            listState.animateScrollToItem(currentLine)
        }
    }
    val durationSeconds = maxOf(state.duration / 1000f, 1f)
    val hasLyrics = lines.isNotEmpty()
    val glassBackdrop = rememberGlassBackdrop()
    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        // When lyrics are shown, the cover becomes the room: blurred, scaled
        // and dimmed with a warm ink scrim so the current line stays readable.
        Box(modifier = Modifier.fillMaxSize().glassBackdropSource(glassBackdrop)) {
        if (state.artworkUrl != null) {
            Artwork(
                model = state.artworkUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.22f)
                    .blur(if (Build.VERSION.SDK_INT >= 31) 34.dp else 0.dp),
                shape = RoundedCornerShape(0.dp),
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.radialGradient(listOf(Color(0xFF232326), Color(0xFF000000))),
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xFF0A0A0C).copy(alpha = 0.34f),
                        0.35f to Color(0xFF0A0A0C).copy(alpha = 0.58f),
                        0.72f to Color(0xFF0A0A0C).copy(alpha = 0.88f),
                        1f to Color(0xFF0A0A0C).copy(alpha = 0.98f),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Transparent))),
        )
        }
        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.offset(x = (-8).dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = Color.White)
                }
                Text("正在播放", color = Color.White.copy(alpha = 0.74f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Box(modifier = Modifier.liquidGlassPill(glassBackdrop, forceDark = true).clip(RoundedCornerShape(999.dp))) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(if (state.source == SOURCE_QUARK) Accent else Good))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (state.source == SOURCE_QUARK) "夸克网盘 · 直连" else "私有曲库 · Navidrome",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Artwork(
                    model = state.artworkUrl,
                    contentDescription = "${state.title.orEmpty()} 封面",
                    modifier = Modifier.size(70.dp).shadow(18.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black, spotColor = Color.Black),
                    shape = RoundedCornerShape(16.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        state.title.orEmpty(),
                        color = Color.White,
                        fontSize = 22.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(state.artist?.takeIf { it.isNotBlank() }, state.album?.takeIf { it.isNotBlank() })
                            .joinToString(" · ").ifBlank { "未知艺术家" },
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when {
                    lyricsLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent, strokeWidth = 2.dp)
                    }
                    lyricsError != null -> Column(
                        modifier = Modifier.fillMaxSize().padding(top = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Artwork(
                            model = state.artworkUrl,
                            contentDescription = null,
                            modifier = Modifier.size(210.dp).shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black),
                            shape = RoundedCornerShape(28.dp),
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.40f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        ) {
                            Text(
                                "歌词加载失败：$lyricsError",
                                color = Color(0xFFFFB4AB),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    !hasLyrics -> Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Artwork(
                            model = state.artworkUrl,
                            contentDescription = "${state.title.orEmpty()} 封面",
                            modifier = Modifier.size(220.dp).shadow(28.dp, RoundedCornerShape(30.dp), ambientColor = Color.Black, spotColor = Color.Black),
                            shape = RoundedCornerShape(30.dp),
                        )
                        Spacer(Modifier.height(22.dp))
                        Text("这首歌暂无歌词", color = Color.White.copy(alpha = 0.82f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        Text("这首歌暂时没有可用的歌词", color = Color.White.copy(alpha = 0.48f), fontSize = 12.sp)
                    }
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 118.dp, bottom = 168.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        itemsIndexed(lines, key = { index, line -> "lyric-$index-${line.startMs}" }) { index, line ->
                            val synced = lyrics?.synced == true
                            val active = synced && index == currentLine
                            Text(
                                line.text,
                                color = if (active) Color.White else Color.White.copy(alpha = if (synced) 0.40f else 0.86f),
                                fontSize = if (active) 22.sp else if (synced) 16.sp else 17.sp,
                                lineHeight = if (active) 30.sp else 25.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = if (active) (-0.2).sp else 0.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = if (active) 8.dp else 6.dp),
                            )
                        }
                    }
                }
            }
            if (state.error != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                ) {
                    Text(
                        state.error,
                        color = Color(0xFFFFB4AB),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassDock(glassBackdrop, forceDark = true)
                    .clip(RoundedCornerShape(30.dp)),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Slider(
                        value = (state.currentTime / 1000f).coerceIn(0f, durationSeconds),
                        onValueChange = { onSeek((it * 1000L).toLong()) },
                        valueRange = 0f..durationSeconds,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                        ),
                        thumb = {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .liquidGlassOrb(
                                        glassBackdrop,
                                        surface = Color.White.copy(alpha = 0.90f),
                                        forceDark = true,
                                    ),
                            )
                        },
                        track = { sliderState ->
                            val fraction = (sliderState.value / durationSeconds).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .liquidGlassTrack(glassBackdrop, forceDark = true),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight(0.5f)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color.White.copy(alpha = 0.92f)),
                                )
                            }
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(formatDuration((state.currentTime / 1000L).toInt()), color = Color.White.copy(alpha = 0.60f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text(formatDuration((state.duration / 1000L).toInt()), color = Color.White.copy(alpha = 0.60f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        LiquidGlassIconButton(
                            backdrop = glassBackdrop,
                            onClick = onPrevious,
                            modifier = Modifier.size(52.dp),
                            surface = Color.White.copy(alpha = 0.10f),
                            forceDark = true,
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                        Spacer(Modifier.width(22.dp))
                        LiquidGlassIconButton(
                            backdrop = glassBackdrop,
                            onClick = onToggle,
                            modifier = Modifier.size(64.dp),
                            surface = Color.White.copy(alpha = 0.92f),
                            forceDark = true,
                        ) {
                            if (state.buffering) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color(0xFF111111), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                                    tint = Color(0xFF111111),
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(22.dp))
                        LiquidGlassIconButton(
                            backdrop = glassBackdrop,
                            onClick = onNext,
                            modifier = Modifier.size(52.dp),
                            surface = Color.White.copy(alpha = 0.10f),
                            forceDark = true,
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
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
                    Text("内嵌 Tailscale 设置", color = Warm, fontFamily = FontFamily.SansSerif, fontSize = 32.sp)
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
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = OnAccent, strokeWidth = 2.dp)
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

internal fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "0:00"
    val minutes = seconds / 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds % 60)
}
