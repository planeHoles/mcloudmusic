package com.mcloudmusic.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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

@Composable
internal fun QuarkRoot(
    playerState: PlayerSnapshot,
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    nav: MusicNavigationState,
) {
    val state by QuarkLibraryController.state.collectAsState()
    var showLogin by remember { mutableStateOf(false) }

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

    if (nav.picking) {
        QuarkFolderPickerScreen(
            cookie = state.cookie,
            existingFids = remember(state.folders) { state.folders.map { it.folder.fid }.toSet() },
            onSelect = { fid, name ->
                QuarkLibraryController.addFolder(fid, name)
                nav.picking = false
                nav.selectedFolderFid = null
                nav.selectedAlbumId = null
            },
            onBack = { nav.picking = false },
            onRelogin = { showLogin = true },
        )
        return
    }

    val selectedFolder = nav.selectedFolderFid?.let { fid ->
        state.folders.firstOrNull { it.folder.fid == fid }
    }
    if (selectedFolder != null) {
        val index = selectedFolder.index
        if (index == null) {
            val progress = selectedFolder.progress
            BackHandler {
                nav.selectedFolderFid = null
                nav.selectedAlbumId = null
            }
            FolderScanningScreen(
                kind = MainTab.MUSIC,
                folderName = selectedFolder.folder.name,
                foldersScanned = progress.foldersScanned,
                foldersQueued = progress.foldersQueued,
                fraction = progress.fraction,
                foundCount = progress.tracks,
                failedFolders = progress.failedFolders,
                currentFolder = progress.currentFolder,
                error = selectedFolder.error,
                playerState = playerState,
                selectedTab = selectedTab,
                onTabSelected = onTabSelected,
                onTogglePlay = onTogglePlay,
                onOpenNowPlaying = onOpenNowPlaying,
                onBack = { nav.selectedFolderFid = null; nav.selectedAlbumId = null },
                onRetry = { QuarkLibraryController.refresh(selectedFolder.folder.fid) },
                onRelogin = { showLogin = true },
            )
            return
        }
        val albums = remember(index) { index.albums() }
        val selectedAlbum = nav.selectedAlbumId?.let { id -> albums.firstOrNull { it.id == id } }
        if (selectedAlbum != null) {
            QuarkAlbumDetailScreen(
                album = selectedAlbum,
                folderFid = selectedFolder.folder.fid,
                playerState = playerState,
                onBack = { nav.selectedAlbumId = null },
                onPlay = onPlay,
                onTogglePlay = onTogglePlay,
                onOpenNowPlaying = onOpenNowPlaying,
            )
            return
        }
        BackHandler {
            nav.selectedFolderFid = null
            nav.selectedAlbumId = null
        }
        QuarkLibraryScreen(
            folder = selectedFolder,
            index = index,
            albums = albums,
            playerState = playerState,
            selectedTab = selectedTab,
            onTabSelected = onTabSelected,
            onPlay = onPlay,
            onTogglePlay = onTogglePlay,
            onOpenNowPlaying = onOpenNowPlaying,
            onOpenAlbum = { nav.selectedAlbumId = it.id },
            onBack = { nav.selectedFolderFid = null; nav.selectedAlbumId = null },
            onRefresh = { QuarkLibraryController.refresh(selectedFolder.folder.fid) },
            onAddFolder = { nav.picking = true },
            onRelogin = { showLogin = true },
            onLogout = { nav.backToFolderList(); QuarkLibraryController.logout() },
        )
        return
    }

    val cards = remember(state.folders) {
        state.folders.map { folderState ->
            val index = folderState.index
            val status = when {
                folderState.scanning && index == null -> "正在同步 · 已发现 ${folderState.progress.tracks} 首歌曲"
                folderState.scanning -> "正在后台同步 · ${index?.tracks?.size ?: 0} 首歌曲"
                index == null -> "尚未同步"
                index.tracks.isEmpty() -> "没有找到音频 · ${index.foldersScanned} 个目录"
                else -> "${index.tracks.size} 首歌曲 · ${index.albums().size} 张专辑"
            }
            LibraryFolderCardData(
                fid = folderState.folder.fid,
                name = folderState.folder.name,
                status = status,
                scanning = folderState.scanning,
                error = folderState.error,
            )
        }
    }
    LibraryFoldersScreen(
        kind = MainTab.MUSIC,
        folders = cards,
        playerState = playerState,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
        onTogglePlay = onTogglePlay,
        onOpenNowPlaying = onOpenNowPlaying,
        onAddFolder = { nav.picking = true },
        onOpenFolder = { fid ->
            nav.selectedFolderFid = fid
            nav.selectedAlbumId = null
        },
        onRefreshFolder = { QuarkLibraryController.refresh(it) },
        onRemoveFolder = { QuarkLibraryController.removeFolder(it) },
        onRelogin = { showLogin = true },
        onLogout = { nav.backToFolderList(); QuarkLibraryController.logout() },
    )
}

@Composable
internal fun QuarkLoginScreen(
    canGoBack: Boolean,
    onBack: () -> Unit,
    onLoggedIn: (String) -> Unit,
) {
    BackHandler(enabled = canGoBack, onBack = onBack)
    var method by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize().background(Ink)) {
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().height(52.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canGoBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = Warm)
                }
            } else {
                Spacer(Modifier.width(44.dp))
            }
            Text(
                "登录夸克网盘",
                color = Warm,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(44.dp))
        }
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(6.dp))
            Text(
                "连接夸克网盘",
                color = Warm,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "扫码、短信或 Cookie 登录。二维码由夸克登录接口实时生成，音乐直接从网盘流式播放。",
                color = Muted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(14.dp))
            SegmentedTabs(
                tabs = listOf("夸克 App 登录", "短信登录", "Cookie"),
                selectedIndex = method,
                onSelected = { method = it },
            )
            Spacer(Modifier.height(12.dp))
            Box(modifier = Modifier.fillMaxWidth().weight(1f).navigationBarsPadding()) {
                when (method) {
                    0 -> QuarkAppLogin(onLoggedIn = onLoggedIn)
                    1 -> QuarkSmsLogin(onLoggedIn = onLoggedIn)
                    else -> QuarkCookieLogin(onLoggedIn = onLoggedIn)
                }
            }
        }
    }
}

private sealed interface QrLoginStatus {
    data object Waiting : QrLoginStatus
    data object Confirmed : QrLoginStatus
    data object Expired : QrLoginStatus
    data class Error(val message: String) : QrLoginStatus
}

@Composable
private fun QuarkAppLogin(onLoggedIn: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableIntStateOf(0) }
    var starting by remember { mutableStateOf(true) }
    var session by remember { mutableStateOf<QuarkQrSession?>(null) }
    var startError by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<QrLoginStatus>(QrLoginStatus.Waiting) }
    var saving by remember { mutableStateOf(false) }
    var saveNotice by remember { mutableStateOf<String?>(null) }
    var saveNoticeError by remember { mutableStateOf(false) }
    var openError by remember { mutableStateOf<String?>(null) }
    val quarkPackage = remember { runCatching { findInstalledQuarkPackage(context) }.getOrNull() }

    LaunchedEffect(refreshKey) {
        starting = true
        session = null
        startError = null
        status = QrLoginStatus.Waiting
        saveNotice = null
        saveNoticeError = false
        openError = null
        val result = withContext(Dispatchers.IO) { QuarkRuntime.client.startQrLogin() }
        result.onSuccess { session = it }.onFailure {
            startError = it.message?.takeIf { message -> message.isNotBlank() } ?: "无法获取登录二维码"
        }
        starting = false
    }

    LaunchedEffect(session?.token) {
        val token = session?.token ?: return@LaunchedEffect
        while (isActive) {
            val result = withContext(Dispatchers.IO) { QuarkRuntime.client.pollQrLogin(token) }
            when (result) {
                QuarkQrPollResult.Waiting -> {
                    status = QrLoginStatus.Waiting
                    delay(2_000L)
                }
                QuarkQrPollResult.Expired -> {
                    status = QrLoginStatus.Expired
                    break
                }
                is QuarkQrPollResult.Confirmed -> {
                    status = QrLoginStatus.Confirmed
                    onLoggedIn(result.cookie)
                    break
                }
                is QuarkQrPollResult.Error -> {
                    status = QrLoginStatus.Error(result.message)
                    break
                }
            }
        }
    }

    val qrSize = 220.dp
    val qrPx = with(LocalDensity.current) { qrSize.roundToPx() }
    val qrImage = remember(session?.qrContent, qrPx) {
        session?.qrContent?.let { content -> generateQuarkQrBitmap(content, qrPx)?.asImageBitmap() }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val error = startError
        when {
            starting -> {
                Spacer(Modifier.height(36.dp))
                CircularProgressIndicator(color = Accent, strokeWidth = 2.dp)
                Spacer(Modifier.height(14.dp))
                Text("正在获取登录二维码…", color = Muted, fontSize = 14.sp)
            }
            error != null -> {
                Spacer(Modifier.height(28.dp))
                Text("获取二维码失败", color = Warm, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(error, color = Bad, fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { refreshKey++ },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                ) { Text("重试", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            }
            else -> {
                if (quarkPackage != null) {
                    Button(
                        onClick = {
                            val content = session?.qrContent ?: return@Button
                            openError = null
                            val opened = openQuarkAppLogin(context, content, quarkPackage)
                            if (!opened) openError = "未能打开夸克 App，请使用下方二维码扫码登录"
                        },
                        enabled = session != null && status !is QrLoginStatus.Confirmed,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("打开夸克 App 确认登录", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "点击后在夸克内点「确认登录」，再切回 QuarkMedia 即可自动完成",
                        color = Muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text(
                        "未检测到夸克 App，可使用下方二维码，或切到「短信登录」",
                        color = Muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                val openFailure = openError
                if (!openFailure.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(openFailure, color = Bad, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(16.dp))
                if (qrImage != null) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.08f)),
                        shadowElevation = 8.dp,
                    ) {
                        Box(modifier = Modifier.padding(14.dp), contentAlignment = Alignment.Center) {
                            Image(
                                bitmap = qrImage,
                                contentDescription = "夸克网盘登录二维码",
                                modifier = Modifier.size(qrSize),
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val statusText = when (val current = status) {
                        QrLoginStatus.Waiting -> "请使用夸克 App 扫码登录"
                        QrLoginStatus.Confirmed -> "登录成功，正在进入文件夹选择…"
                        QrLoginStatus.Expired -> "二维码已过期，请刷新后重试"
                        is QrLoginStatus.Error -> current.message
                    }
                    val needsRetry = status is QrLoginStatus.Expired || status is QrLoginStatus.Error
                    Text(
                        statusText,
                        color = if (needsRetry) Bad else Muted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                    if (status !is QrLoginStatus.Confirmed) {
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { refreshKey++ },
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Hairline),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Warm, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("刷新二维码", color = Warm, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            OutlinedButton(
                                onClick = {
                                    val content = session?.qrContent ?: return@OutlinedButton
                                    saving = true
                                    saveNotice = null
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) { saveQuarkQrToGallery(context, content) }
                                        saving = false
                                        result.onSuccess {
                                            saveNoticeError = false
                                            saveNotice = it
                                        }.onFailure {
                                            saveNoticeError = true
                                            saveNotice = it.message?.takeIf { m -> m.isNotBlank() } ?: "保存失败，请重试"
                                        }
                                    }
                                },
                                enabled = !saving,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Hairline),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = Warm, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (saving) "保存中…" else "保存到相册", color = Warm, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        val notice = saveNotice
                        if (!notice.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(notice, color = if (saveNoticeError) Bad else Good, fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    Text("未获取到二维码，请重试。", color = Muted, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { refreshKey++ },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                    ) { Text("刷新二维码", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.height(14.dp))
                Text("登录后可在下一步选择网盘里的音乐文件夹。", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun QuarkCookieLogin(onLoggedIn: (String) -> Unit) {
    var cookieInput by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun submit() {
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

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "从已登录的夸克网页版复制完整 Cookie 请求头，粘贴到下方；App 会校验登录态后再保存。",
            color = Muted,
            fontSize = 13.sp,
            lineHeight = 20.sp,
        )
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
            shape = RoundedCornerShape(16.dp),
        )
        val currentError = error
        if (currentError != null) Text(currentError, color = Bad, fontSize = 13.sp, lineHeight = 19.sp)
        Button(
            onClick = { submit() },
            enabled = !checking && cookieInput.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
        ) {
            if (checking) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = OnAccent, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("验证中…", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Text("验证并保存", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(
            "Cookie 只保存在本机，使用 Android Keystore AES-256-GCM 加密，不会写入日志或上传。",
            color = Muted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
    }
}

private fun generateQuarkQrBitmap(content: String, sizePx: Int): Bitmap? = runCatching {
    val hints = mapOf<com.google.zxing.EncodeHintType, Any>(
        com.google.zxing.EncodeHintType.MARGIN to 1,
        com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
        content,
        com.google.zxing.BarcodeFormat.QR_CODE,
        sizePx,
        sizePx,
        hints,
    )
    val pixels = IntArray(sizePx * sizePx)
    for (y in 0 until sizePx) {
        val rowOffset = y * sizePx
        for (x in 0 until sizePx) {
            pixels[rowOffset + x] = if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
        }
    }
    Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
}.getOrNull()

private fun saveQuarkQrToGallery(context: Context, content: String): Result<String> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        return Result.failure(
            IllegalStateException("Android 9 及以下系统暂不支持直接保存到相册，请截图保存二维码后到夸克 App 相册识别"),
        )
    }
    val bitmap = generateQuarkQrBitmap(content, 720)
        ?: return Result.failure(IllegalStateException("无法生成二维码图片，请刷新后重试"))
    return runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "QuarkMedia_quark_login_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QuarkMedia")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = resolver.insert(collection, values) ?: throw IllegalStateException("无法在相册中创建图片")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IllegalStateException("无法打开相册输出流")
            output.use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    throw IllegalStateException("写入二维码图片失败")
                }
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
        "二维码已保存到相册 Pictures/QuarkMedia，可打开夸克 App 扫一扫 → 相册识别"
    }
}

@Composable
private fun QuarkFolderPickerScreen(
    cookie: String,
    existingFids: Set<String>,
    onSelect: (String, String) -> Unit,
    onBack: () -> Unit,
    onRelogin: () -> Unit,
) {
    BackHandler(onBack = onBack)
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
        topBar = { MCloudTopBar("添加音乐文件夹", true, onBack = onBack) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            Text("QUARK DRIVE", color = Accent, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(7.dp))
            Text("添加音乐文件夹", color = Warm, fontFamily = FontFamily.SansSerif, fontSize = 30.sp, lineHeight = 37.sp)
            Spacer(Modifier.height(5.dp))
            Text(
                "可连续添加多个文件夹。点开文件夹后按底部按钮加入列表并开始同步；不会移动或修改网盘文件。",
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
                        Text("将添加此文件夹", color = Muted, fontSize = 10.sp)
                        Text(
                            pathText,
                            color = Warm,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    val alreadyAdded = current.first in existingFids
                    Button(
                        onClick = { onSelect(current.first, if (current.first == "0") "夸克网盘" else current.second) },
                        enabled = !alreadyAdded,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(if (alreadyAdded) "已在列表中" else "添加并同步", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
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
private fun QuarkLibraryScreen(
    folder: QuarkFolderState,
    index: QuarkIndex,
    albums: List<QuarkAlbum>,
    playerState: PlayerSnapshot,
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenAlbum: (QuarkAlbum) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onAddFolder: () -> Unit,
    onRelogin: () -> Unit,
    onLogout: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedTrackId by remember { mutableStateOf<String?>(null) }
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
    val deleteState = rememberDeleteState()
    DeleteDialogHost(
        state = deleteState,
        onDelete = { QuarkLibraryController.deleteTrackFromCloud(folder.folder.fid, it) },
    )
    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            topBar = {
                QuarkLibraryTopBar(
                    folderName = folder.folder.name,
                    scanning = folder.scanning,
                    trackCount = index.tracks.size,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onAddFolder = onAddFolder,
                    onRelogin = onRelogin,
                    onLogout = onLogout,
                )
            },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding().glassBackdropSource(glassBackdrop),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 4.dp,
                    bottom = if (playerState.title != null) 176.dp else 104.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (folder.scanning) {
                    item { QuarkBackgroundSyncCard(progress = folder.progress, index = index) }
                }
                if (folder.error != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ErrorCard(folder.error)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onRefresh,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                                ) { Text("重试同步", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                                OutlinedButton(onClick = onRelogin, shape = RoundedCornerShape(999.dp)) { Text("重新登录", fontSize = 13.sp) }
                            }
                        }
                    }
                }
                if (!index.complete && !folder.scanning) {
                    item {
                        Text(
                            "有 ${index.failedFolders} 个目录未读到，曲库可能不完整；点右上角刷新可补齐。",
                            color = Muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
                item {
                    CleanSearchField(
                        value = query,
                        onValueChange = { query = it; selectedTrackId = null },
                        placeholder = "搜索歌曲、专辑、艺人",
                    )
                }
                if (needle.isNotEmpty()) {
                    item {
                        Text(
                            "找到 ${filteredTracks.size} 首歌曲 · ${filteredAlbums.size} 张专辑",
                            color = Muted,
                            fontSize = 13.sp,
                        )
                    }
                    if (filteredAlbums.isNotEmpty()) {
                        item { SectionTitle("", "专辑") }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 8.dp)) {
                                items(filteredAlbums.take(20), key = { "q-album-${it.id}" }) { album ->
                                    QuarkAlbumCard(album = album, onClick = { onOpenAlbum(album) })
                                }
                            }
                        }
                    }
                    if (filteredTracks.isEmpty()) {
                        item {
                            Text("没有找到「$needle」相关的内容", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(vertical = 18.dp))
                        }
                    } else {
                        itemsIndexed(filteredTracks.take(120), key = { i, song -> "q-search-${song.id}-$i" }) { i, song ->
                            val selected = selectedTrackId == song.id
                            HoldToDeleteRippleBox(
                                holdKey = song.id,
                                onClick = {
                                    if (selected) onPlay(filteredTracks, i) else selectedTrackId = song.id
                                },
                                onTrigger = { deleteState.request(song.id, song.title) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                QuarkTrackRow(
                                    song = song,
                                    active = playerState.mediaId == song.id,
                                    selected = selected,
                                )
                            }
                        }
                        if (filteredTracks.size > 120) {
                            item { Text("仅显示前 120 条结果，输入更完整的关键词可缩小范围。", color = Muted, fontSize = 11.sp) }
                        }
                    }
                } else if (index.tracks.isEmpty()) {
                    item {
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("这个目录里没有音频", color = Warm, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text("请确认所选目录包含 mp3、flac、m4a、wav 等音频文件；也可以换一个上级目录再试。", color = Muted, fontSize = 14.sp, lineHeight = 21.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = onAddFolder, shape = RoundedCornerShape(999.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent)) { Text("添加文件夹", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                                OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(999.dp)) { Text("重新同步", fontSize = 13.sp) }
                            }
                        }
                    }
                } else {
                    if (albums.isNotEmpty()) {
                        item { SectionTitle("", "专辑") }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 8.dp)) {
                                items(albums, key = { "album-${it.id}" }) { album ->
                                    QuarkAlbumCard(album = album, onClick = { onOpenAlbum(album) })
                                }
                            }
                        }
                    }
                    item { SectionTitle("", "歌曲") }
                    itemsIndexed(index.tracks, key = { i, song -> "track-${song.id}-$i" }) { i, song ->
                        val selected = selectedTrackId == song.id
                        HoldToDeleteRippleBox(
                            holdKey = song.id,
                            onClick = {
                                if (selected) onPlay(index.tracks, i) else selectedTrackId = song.id
                            },
                            onTrigger = { deleteState.request(song.id, song.title) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            QuarkTrackRow(
                                song = song,
                                active = playerState.mediaId == song.id,
                                selected = selected,
                            )
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (playerState.title != null) {
                LiquidGlassMiniPlayer(
                    state = playerState,
                    backdrop = glassBackdrop,
                    onToggle = onTogglePlay,
                    onOpen = onOpenNowPlaying,
                )
            }
            LiquidGlassTabBar(
                backdrop = glassBackdrop,
                selected = selectedTab,
                onSelected = onTabSelected,
            )
        }
    }
}

@Composable
private fun QuarkLibraryTopBar(
    folderName: String,
    scanning: Boolean,
    trackCount: Int,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAddFolder: () -> Unit,
    onRelogin: () -> Unit,
    onLogout: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var titleSelected by remember(folderName) { mutableStateOf(false) }
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Ink)
            .statusBarsPadding()
            .padding(horizontal = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回文件夹列表", tint = Warm)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LedMarqueeText(
                    text = folderName,
                    color = if (titleSelected) Accent else Warm,
                    fontSize = 26.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { titleSelected = !titleSelected },
                    scrolling = titleSelected,
                    velocity = 36.dp,
                )
                Text(
                    if (scanning) "夸克网盘 · 正在同步…" else "夸克网盘 · $trackCount 首歌曲",
                    color = Muted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CircleActionButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "重新同步",
                onClick = onRefresh,
                enabled = !scanning,
                loading = scanning,
            )
            Spacer(Modifier.width(8.dp))
            Box {
                CircleActionButton(
                    icon = Icons.Rounded.MoreHoriz,
                    contentDescription = "更多操作",
                    onClick = { menuOpen = true },
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    AppThemeMenuModes.forEach { mode ->
                        val selected = AppThemeModeState == mode
                        DropdownMenuItem(
                            text = { Text(if (selected) "✓ ${mode.label}外观" else "　${mode.label}外观") },
                            onClick = {
                                AppThemeModeState = mode
                                SettingsStore(context).themeMode = mode.key
                                menuOpen = false
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("添加其他音乐文件夹…") },
                        onClick = { menuOpen = false; onAddFolder() },
                    )
                    DropdownMenuItem(
                        text = { Text("重新登录夸克…") },
                        onClick = { menuOpen = false; onRelogin() },
                    )
                    DropdownMenuItem(
                        text = { Text("退出夸克登录", color = Bad) },
                        onClick = { menuOpen = false; onLogout() },
                    )
                }
            }
        }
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
private fun QuarkAlbumCard(album: QuarkAlbum, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 2.dp),
    ) {
        Artwork(
            model = QuarkEmbeddedAssets.albumCoverModel(album),
            contentDescription = "${album.name} 封面",
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            album.name,
            color = Warm,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            album.artist,
            color = Muted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuarkTrackRow(song: Song, active: Boolean, selected: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    selected -> Accent.copy(alpha = 0.13f)
                    active -> Accent.copy(alpha = 0.08f)
                    else -> Color.Transparent
                },
            )
            .then(
                if (selected) {
                    Modifier.border(1.dp, Accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            model = QuarkEmbeddedAssets.trackCoverModel(song),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(8.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LedMarqueeText(
                text = song.title,
                color = if (selected || active) Accent else Warm,
                fontSize = 15.sp,
                fontWeight = if (selected || active) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier.fillMaxWidth(),
                initialDelayMillis = 900L,
                endDelayMillis = 800L,
                velocity = 32.dp,
                scrolling = selected,
            )
            Text(
                song.artist,
                color = if (selected) Accent.copy(alpha = 0.78f) else Muted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (active) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = "正在播放", tint = Accent, modifier = Modifier.size(18.dp))
        } else if (selected) {
            Text("再点播放", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        } else {
            val meta = song.suffix?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                ?: formatFileSize(song.sizeBytes).takeIf { it.isNotBlank() }
                ?: ""
            if (meta.isNotBlank()) {
                Text(meta, color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun QuarkAlbumDetailScreen(
    album: QuarkAlbum,
    folderFid: String,
    playerState: PlayerSnapshot,
    onBack: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var selectedTrackId by remember { mutableStateOf<String?>(null) }
    val glassBackdrop = rememberGlassBackdrop()
    val deleteState = rememberDeleteState()
    DeleteDialogHost(
        state = deleteState,
        onDelete = { QuarkLibraryController.deleteTrackFromCloud(folderFid, it) },
    )
    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            topBar = { CleanBackBar("专辑", onBack) },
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
                        model = QuarkEmbeddedAssets.albumCoverModel(album),
                        contentDescription = "${album.name} 封面",
                        modifier = Modifier
                            .size(230.dp)
                            .shadow(
                                14.dp,
                                RoundedCornerShape(16.dp),
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = 0.10f),
                                spotColor = Color.Black.copy(alpha = 0.14f),
                            ),
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(album.name, color = Warm, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(album.artist, color = Accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    Text("${album.tracks.size} 首歌曲 · 夸克网盘", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { onPlay(album.tracks, 0) },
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
            item { Spacer(Modifier.height(2.dp)) }
            itemsIndexed(album.tracks, key = { index, song -> "album-${song.id}-$index" }) { index, song ->
                val selected = selectedTrackId == song.id
                HoldToDeleteRippleBox(
                    holdKey = song.id,
                    onClick = {
                        if (selected) onPlay(album.tracks, index) else selectedTrackId = song.id
                    },
                    onTrigger = { deleteState.request(song.id, song.title) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    QuarkAlbumTrackRow(
                        song = song,
                        number = index + 1,
                        active = playerState.mediaId == song.id,
                        selected = selected,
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
private fun QuarkAlbumTrackRow(song: Song, number: Int, active: Boolean, selected: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                when {
                    selected -> Accent.copy(alpha = 0.14f)
                    active -> Accent.copy(alpha = 0.10f)
                    else -> Color.Transparent
                },
            )
            .then(
                if (selected) {
                    Modifier.border(1.dp, Accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 4.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            number.toString().padStart(2, '0'),
            color = if (selected || active) Accent else Muted,
            fontSize = 15.sp,
            modifier = Modifier.width(32.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LedMarqueeText(
                text = song.title,
                color = if (selected || active) Accent else Warm,
                fontSize = 16.sp,
                fontWeight = if (selected || active) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier.fillMaxWidth(),
                initialDelayMillis = 900L,
                endDelayMillis = 800L,
                velocity = 32.dp,
                scrolling = selected,
            )
            Text(song.artist, color = if (selected) Accent.copy(alpha = 0.78f) else Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (active) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = "正在播放", tint = Accent, modifier = Modifier.size(18.dp))
        } else if (selected) {
            Text("再点播放", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        } else {
            val meta = song.suffix?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: formatFileSize(song.sizeBytes)
            if (meta.isNotBlank()) Text(meta, color = Muted, fontSize = 11.sp)
        }
    }
}
