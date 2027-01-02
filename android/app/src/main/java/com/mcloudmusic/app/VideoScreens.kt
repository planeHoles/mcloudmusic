package com.mcloudmusic.app

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.kyant.backdrop.backdrops.LayerBackdrop
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab(val label: String, val icon: ImageVector) {
    MUSIC("音乐", Icons.Rounded.MusicNote),
    VIDEO("视频", Icons.Rounded.VideoLibrary),
}

@Composable
internal fun LiquidGlassTabBar(
    backdrop: LayerBackdrop,
    selected: MainTab,
    onSelected: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .liquidGlassBar(backdrop = backdrop, shape = RoundedCornerShape(29.dp))
            .clip(RoundedCornerShape(29.dp))
            .padding(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainTab.entries.forEach { tab ->
            val active = tab == selected
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (active) Accent.copy(alpha = 0.13f) else Color.Transparent)
                    .clickable { onSelected(tab) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(tab.icon, contentDescription = null, tint = if (active) Accent else Muted, modifier = Modifier.size(21.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    tab.label,
                    color = if (active) Accent else Muted,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
internal fun QuarkVideoRoot(
    playerState: PlayerSnapshot,
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    nav: VideoNavigationState,
) {
    val state by QuarkVideoController.state.collectAsState()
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
        VideoFolderPickerScreen(
            cookie = state.cookie,
            existingFids = remember(state.folders) { state.folders.map { it.folder.fid }.toSet() },
            onSelect = { fid, name ->
                QuarkVideoController.addFolder(fid, name)
                nav.picking = false
                nav.selectedFolderFid = null
                nav.selectedVideoId = null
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
        val selectedVideo = nav.selectedVideoId?.let { id -> index?.videos?.firstOrNull { it.id == id } }
        if (index != null && selectedVideo != null) {
            VideoPlayerScreen(
                video = selectedVideo,
                playlist = index.videos,
                onBack = { nav.selectedVideoId = null },
                onSelectVideo = { nav.selectedVideoId = it.id },
            )
            return
        }
        if (index == null) {
            val progress = selectedFolder.progress
            BackHandler {
                nav.selectedFolderFid = null
                nav.selectedVideoId = null
            }
            FolderScanningScreen(
                kind = MainTab.VIDEO,
                folderName = selectedFolder.folder.name,
                foldersScanned = progress.foldersScanned,
                foldersQueued = progress.foldersQueued,
                fraction = progress.fraction,
                foundCount = progress.videos,
                failedFolders = progress.failedFolders,
                currentFolder = progress.currentFolder,
                error = selectedFolder.error,
                playerState = playerState,
                selectedTab = selectedTab,
                onTabSelected = onTabSelected,
                onTogglePlay = onTogglePlay,
                onOpenNowPlaying = onOpenNowPlaying,
                onBack = { nav.selectedFolderFid = null; nav.selectedVideoId = null },
                onRetry = { QuarkVideoController.refresh(selectedFolder.folder.fid) },
                onRelogin = { showLogin = true },
            )
            return
        }
        BackHandler {
            nav.selectedFolderFid = null
            nav.selectedVideoId = null
        }
        VideoLibraryScreen(
            folder = selectedFolder,
            index = index,
            playerState = playerState,
            selectedTab = selectedTab,
            onTabSelected = onTabSelected,
            onTogglePlay = onTogglePlay,
            onOpenNowPlaying = onOpenNowPlaying,
            onPlayVideo = { nav.selectedVideoId = it.id },
            onBack = { nav.selectedFolderFid = null; nav.selectedVideoId = null },
            onRefresh = { QuarkVideoController.refresh(selectedFolder.folder.fid) },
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
                folderState.scanning && index == null -> "正在同步 · 已发现 ${folderState.progress.videos} 个视频"
                folderState.scanning -> "正在后台同步 · ${index?.videos?.size ?: 0} 个视频"
                index == null -> "尚未同步"
                index.videos.isEmpty() -> "没有找到视频 · ${index.foldersScanned} 个目录"
                else -> "${index.videos.size} 个视频"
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
        kind = MainTab.VIDEO,
        folders = cards,
        playerState = playerState,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
        onTogglePlay = onTogglePlay,
        onOpenNowPlaying = onOpenNowPlaying,
        onAddFolder = { nav.picking = true },
        onOpenFolder = { fid ->
            nav.selectedFolderFid = fid
            nav.selectedVideoId = null
        },
        onRefreshFolder = { QuarkVideoController.refresh(it) },
        onRemoveFolder = { QuarkVideoController.removeFolder(it) },
        onRelogin = { showLogin = true },
        onLogout = { nav.backToFolderList(); QuarkLibraryController.logout() },
    )
}

@Composable
private fun VideoFolderPickerScreen(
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
    var query by remember { mutableStateOf("") }
    var reloadKey by remember { mutableIntStateOf(0) }
    val current = stack.last()

    LaunchedEffect(current.first, reloadKey, cookie) {
        loading = true
        error = null
        val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { QuarkRuntime.client.listFolder(QuarkRuntime.cookie.ifBlank { cookie }, current.first) }
        }
        folders = result.getOrNull()?.items
        error = result.exceptionOrNull()?.let { it.message?.takeIf { m -> m.isNotBlank() } ?: "无法读取夸克目录" }
        loading = false
    }
    val visible = remember(folders, query) { filterQuarkFolders(folders.orEmpty(), query) }
    val pathText = if (stack.size <= 1) "/" else "/" + stack.drop(1).joinToString("/") { it.second }

    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { CleanBackBar("添加视频文件夹", onBack) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            Text("VIDEO LIBRARY", color = Accent, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("添加视频文件夹", color = Warm, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "可连续添加多个文件夹。点开文件夹后按底部按钮加入列表并开始同步；自动扫描 mp4、mkv、mov、webm 等视频及同目录字幕。",
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(12.dp))
            CleanSearchField(value = query, onValueChange = { query = it }, placeholder = "筛选当前目录")
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (stack.size > 1) {
                    OutlinedButton(
                        onClick = { stack = stack.dropLast(1); query = "" },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, Hairline),
                    ) { Text("上一级", color = Accent, fontSize = 12.sp) }
                    Spacer(Modifier.width(8.dp))
                }
                Text("当前 $pathText", color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (loading) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Accent, strokeWidth = 2.dp)
            }
            val currentError = error
            if (currentError != null) {
                ErrorCard(currentError)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { reloadKey++ }, shape = RoundedCornerShape(999.dp)) { Text("重试", fontSize = 13.sp) }
                    OutlinedButton(onClick = onRelogin, shape = RoundedCornerShape(999.dp)) { Text("重新登录", fontSize = 13.sp) }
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
                    contentPadding = PaddingValues(top = 6.dp, bottom = 10.dp),
                ) {
                    if (visible.isEmpty() && !loading) {
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            Text("当前目录没有子文件夹", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 26.dp))
                        }
                    }
                    gridItems(visible, key = { it.fid }) { folder ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = InkSurface,
                            border = BorderStroke(1.dp, Hairline),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable {
                                stack = stack + (folder.fid to folder.name)
                                query = ""
                                folders = null
                            },
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Accent.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.Folder, contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp)) }
                                Spacer(Modifier.width(10.dp))
                                Text(folder.name, color = Warm, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = InkSurface,
                border = BorderStroke(1.dp, Hairline),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("将添加此文件夹", color = Muted, fontSize = 11.sp)
                        Text(pathText, color = Warm, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(10.dp))
                    val alreadyAdded = current.first in existingFids
                    Button(
                        onClick = { onSelect(current.first, if (current.first == "0") "夸克网盘" else current.second) },
                        enabled = !alreadyAdded,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) { Text(if (alreadyAdded) "已在列表中" else "添加并同步", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
private fun VideoLibraryScreen(
    folder: VideoFolderState,
    index: VideoIndex,
    playerState: PlayerSnapshot,
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAddFolder: () -> Unit,
    onRelogin: () -> Unit,
    onLogout: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedVideoId by remember { mutableStateOf<String?>(null) }
    val needle = query.trim()
    val filtered = remember(index.videos, needle) {
        if (needle.isEmpty()) index.videos else index.videos.filter {
            it.title.contains(needle, ignoreCase = true) || it.collection.contains(needle, ignoreCase = true)
        }
    }
    val glassBackdrop = rememberGlassBackdrop()
    val deleteState = rememberDeleteState()
    DeleteDialogHost(
        state = deleteState,
        onDelete = { QuarkVideoController.deleteVideoFromCloud(folder.folder.fid, it) },
    )
    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                VideoLibraryTopBar(
                    folderName = folder.folder.name,
                    scanning = folder.scanning,
                    videoCount = index.videos.size,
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (folder.scanning) {
                    item {
                        Surface(shape = RoundedCornerShape(18.dp), color = InkSurface, border = BorderStroke(1.dp, Hairline)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Accent, strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("正在后台同步 · 已发现 ${folder.progress.videos} 个视频", color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
                if (folder.error != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ErrorCard(folder.error)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onRefresh, shape = RoundedCornerShape(999.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent)) { Text("重试", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                                OutlinedButton(onClick = onRelogin, shape = RoundedCornerShape(999.dp)) { Text("重新登录", fontSize = 13.sp) }
                            }
                        }
                    }
                }
                if (!index.complete && !folder.scanning && folder.error == null) {
                    item { Text("有 ${index.failedFolders} 个目录未读到，视频库可能不完整；点右上角刷新可补齐。", color = Muted, fontSize = 13.sp) }
                }
                item {
                    CleanSearchField(
                        value = query,
                        onValueChange = { query = it; selectedVideoId = null },
                        placeholder = "搜索视频或文件夹",
                    )
                }
                if (index.videos.isEmpty()) {
                    item {
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 50.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = Muted, modifier = Modifier.size(48.dp))
                            Text("这个目录里没有视频", color = Warm, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Text("选择包含 mp4、mkv、mov、webm 等视频的目录；字幕会自动匹配同目录的 srt / vtt / ass 文件。", color = Muted, fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
                            Button(onClick = onAddFolder, shape = RoundedCornerShape(999.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent)) { Text("添加视频文件夹", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                } else {
                    item {
                        Text(
                            when {
                                selectedVideoId != null -> "已选中 · 再点一次播放"
                                needle.isEmpty() -> "共 ${index.videos.size} 个视频"
                                else -> "找到 ${filtered.size} 个视频"
                            },
                            color = if (selectedVideoId != null) Accent else Muted,
                            fontSize = 13.sp,
                        )
                    }
                    val rows = filtered.chunked(2)
                    items(rows.size, key = { "video-row-${query}-$it" }) { rowIndex ->
                        val row = rows[rowIndex]
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { video ->
                                val selected = selectedVideoId == video.id
                                HoldToDeleteRippleBox(
                                    holdKey = video.id,
                                    onClick = {
                                        if (selected) {
                                            onPlayVideo(video)
                                        } else {
                                            selectedVideoId = video.id
                                        }
                                    },
                                    onTrigger = { deleteState.request(video.id, video.title) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    VideoCard(video = video, selected = selected, modifier = Modifier.fillMaxWidth())
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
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
private fun VideoLibraryTopBar(
    folderName: String,
    scanning: Boolean,
    videoCount: Int,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAddFolder: () -> Unit,
    onRelogin: () -> Unit,
    onLogout: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var titleSelected by remember(folderName) { mutableStateOf(false) }
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth().background(Ink).statusBarsPadding().padding(horizontal = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    if (scanning) "夸克网盘 · 正在同步…" else "夸克网盘 · $videoCount 个视频",
                    color = Muted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CircleActionButton(icon = Icons.Rounded.Refresh, contentDescription = "重新同步视频", onClick = onRefresh, enabled = !scanning, loading = scanning)
            Spacer(Modifier.width(8.dp))
            Box {
                CircleActionButton(icon = Icons.Rounded.MoreHoriz, contentDescription = "更多操作", onClick = { menuOpen = true })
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
                    DropdownMenuItem(text = { Text("添加其他视频文件夹…") }, onClick = { menuOpen = false; onAddFolder() })
                    DropdownMenuItem(text = { Text("重新登录夸克…") }, onClick = { menuOpen = false; onRelogin() })
                    DropdownMenuItem(text = { Text("退出夸克登录", color = Bad) }, onClick = { menuOpen = false; onLogout() })
                }
            }
        }
    }
}

@Composable
private fun VideoCard(video: VideoItem, selected: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var poster by remember(video.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(video.id, video.coverFid) {
        if (video.coverFid.isNullOrBlank()) {
            poster = VideoThumbnails.cachedFile(context, video.id)
            if (poster == null) poster = VideoThumbnails.posterFile(context, video.id)
        }
    }
    Column(modifier = modifier.clip(RoundedCornerShape(16.dp)).padding(bottom = 2.dp)) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2A2A2E), Color(0xFF111113))))
                .then(
                    if (selected) {
                        Modifier.border(2.dp, Accent, RoundedCornerShape(16.dp))
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val cover = video.coverFid?.takeIf { it.isNotBlank() }
            if (cover != null) {
                Artwork(
                    model = QUARK_COVER_PREFIX + cover,
                    contentDescription = "${video.title} 封面",
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(16.dp),
                )
            } else if (poster != null) {
                AsyncImage(
                    model = poster,
                    contentDescription = "${video.title} 封面帧",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
                )
            } else {
                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(34.dp))
            }
            Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))))
            Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.50f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "播放视频", tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Row(modifier = Modifier.align(Alignment.BottomStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                VideoBadge(video.suffix)
                if (!video.subtitleFid.isNullOrBlank()) VideoBadge("字幕")
                if (selected) VideoBadge("再点播放")
            }
        }
        Spacer(Modifier.height(8.dp))
        LedMarqueeText(
            text = video.title,
            color = if (selected) Accent else Warm,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth(),
            initialDelayMillis = 800L,
            endDelayMillis = 800L,
            velocity = 28.dp,
            scrolling = selected,
        )
        Spacer(Modifier.height(2.dp))
        LedMarqueeText(
            text = video.collection,
            color = if (selected) Accent.copy(alpha = 0.85f) else Muted,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(),
            initialDelayMillis = 800L,
            endDelayMillis = 800L,
            velocity = 28.dp,
            scrolling = selected,
        )
    }
}

@Composable
private fun VideoBadge(text: String) {
    Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 3.dp)) {
        Text(text, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
    }
}

private val VIDEO_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private const val VIDEO_CONTROLS_AUTO_HIDE_MS = 3_000L

private fun videoMediaItem(video: VideoItem): MediaItem =
    MediaItem.Builder()
        .setMediaId(video.id)
        .setUri("quark:///${Uri.encode(video.id)}")
        .setMediaMetadata(MediaMetadata.Builder().setTitle(video.title).setArtist(video.collection).build())
        .build()

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()

private fun formatSpeed(speed: Float): String = when (speed) {
    0.5f -> "0.5×"
    0.75f -> "0.75×"
    1.0f -> "1×"
    1.25f -> "1.25×"
    1.5f -> "1.5×"
    2.0f -> "2×"
    else -> "${speed}×"
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerScreen(
    video: VideoItem,
    playlist: List<VideoItem>,
    onBack: () -> Unit,
    onSelectVideo: (VideoItem) -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val activity = context.findActivity()
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var speed by remember(video.id) { mutableStateOf(1.0f) }
    var holdingFast by remember(video.id) { mutableStateOf(false) }
    var subtitlesOn by remember(video.id) { mutableStateOf(true) }
    var subtitleCues by remember(video.id) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var localSubtitleUri by remember(video.id) { mutableStateOf<Uri?>(null) }
    var localSubtitleName by remember(video.id) { mutableStateOf<String?>(null) }
    var position by remember(video.id) { mutableLongStateOf(0L) }
    var duration by remember(video.id) { mutableLongStateOf(0L) }
    var playing by remember(video.id) { mutableStateOf(false) }
    var buffering by remember(video.id) { mutableStateOf(true) }
    var ended by remember(video.id) { mutableStateOf(false) }
    var error by remember(video.id) { mutableStateOf<String?>(null) }
    var controlsVisible by remember(video.id) { mutableStateOf(true) }
    var controlsInteraction by remember(video.id) { mutableIntStateOf(0) }
    var speedMenuOpen by remember(video.id) { mutableStateOf(false) }
    var titleMarqueeRevealMs by remember(video.id) { mutableIntStateOf(0) }
    var playerPortraitVideo by remember(video.id) { mutableStateOf<Boolean?>(null) }
    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            localSubtitleName = queryDisplayName(context, uri) ?: "本地字幕"
            localSubtitleUri = uri
            subtitlesOn = true
            controlsVisible = true
            controlsInteraction++
        }
    }
    val subtitleName = localSubtitleName ?: video.subtitleName
    val hasSubtitle = localSubtitleUri != null || !video.subtitleFid.isNullOrBlank()

    val exoPlayer = remember(video.id) {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setRenderersFactory(QuarkRenderersFactory(context))
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(30_000, 120_000, 3_000, 8_000)
                    .setTargetBufferBytes(128 * 1024 * 1024)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build(),
            )
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(QuarkPlaybackFactory()))
            .build()
    }

    DisposableEffect(exoPlayer, video.id) {
        exoPlayer.setMediaItem(videoMediaItem(video))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(video.id, localSubtitleUri) {
        subtitleCues = emptyList()
        val text = loadVideoSubtitleText(context, video, localSubtitleUri)
        subtitleCues = if (text.isNullOrBlank()) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                VideoSubtitleParser.parse(text, localSubtitleName ?: video.subtitleName)
            }
        }
    }

    LaunchedEffect(exoPlayer, video.id) {
        while (true) {
            position = exoPlayer.currentPosition.coerceAtLeast(0L)
            val rawDuration = exoPlayer.duration
            duration = if (rawDuration > 0L && rawDuration != C.TIME_UNSET) rawDuration else 0L
            playing = exoPlayer.isPlaying
            buffering = exoPlayer.playbackState == Player.STATE_BUFFERING
            ended = exoPlayer.playbackState == Player.STATE_ENDED
            error = exoPlayer.playerError?.let { err ->
                listOfNotNull(err.errorCodeName, err.message?.takeIf { it.isNotBlank() }).joinToString(" · ").take(240)
            }
            val videoSize = exoPlayer.videoSize
            if (videoSize.width > 0 && videoSize.height > 0) {
                val portrait = isPortraitVideoSize(
                    videoSize.width,
                    videoSize.height,
                    videoSize.unappliedRotationDegrees,
                )
                if (playerPortraitVideo != portrait) playerPortraitVideo = portrait
            }
            delay(250L)
        }
    }
    LaunchedEffect(exoPlayer, speed, holdingFast) {
        exoPlayer.setPlaybackSpeed(if (holdingFast) 2.0f else speed)
    }
    // Keep controls on screen whenever playback is not actively running.
    LaunchedEffect(playing, ended, error) {
        if (!playing || ended || error != null) {
            controlsVisible = true
            controlsInteraction++
        }
    }
    // Auto-hide the timeline, title bar and info panels after a short pause in playback.
    LaunchedEffect(
        video.id,
        playing,
        ended,
        buffering,
        error,
        controlsVisible,
        controlsInteraction,
        speedMenuOpen,
        holdingFast,
        titleMarqueeRevealMs,
    ) {
        if (!controlsVisible || !playing || ended || buffering || error != null || speedMenuOpen || holdingFast) {
            return@LaunchedEffect
        }
        // Give an overflowing filename enough time to scroll into view before
        // the title/controls fade away; normal titles keep the 3 second delay.
        val hideDelay = if (titleMarqueeRevealMs > 0) {
            titleMarqueeRevealMs.toLong().coerceAtLeast(VIDEO_CONTROLS_AUTO_HIDE_MS)
        } else {
            VIDEO_CONTROLS_AUTO_HIDE_MS
        }
        delay(hideDelay)
        if (controlsVisible && exoPlayer.isPlaying && !holdingFast && !speedMenuOpen) {
            controlsVisible = false
        }
    }
    DisposableEffect(Unit) {
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    fun toggleOrientation() {
        activity?.requestedOrientation = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    fun togglePlay() {
        if (ended) {
            exoPlayer.seekTo(0L)
            exoPlayer.play()
        } else if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    fun showControls() {
        controlsVisible = true
        controlsInteraction++
    }

    fun onVideoTap() {
        if (controlsVisible && exoPlayer.isPlaying) {
            controlsVisible = false
        } else {
            showControls()
        }
    }

    val landscapeSubtitleBottom by animateDpAsState(
        targetValue = if (controlsVisible) 148.dp else 32.dp,
        label = "subtitle-bottom",
    )

    val activeCue = if (subtitlesOn) {
        subtitleCues.lastOrNull { position >= it.startMs && position < it.endMs }
    } else null

    // Prefer the player's decoded dimensions; fall back to the Quark index
    // metadata so a freshly opened portrait clip is laid out correctly at once.
    val portraitVideo = playerPortraitVideo ?: video.isPortraitVideo
    val fullscreenVideo = landscape || portraitVideo

    if (fullscreenVideo) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            PlayerSurface(exoPlayer, Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (landscape) 60.dp else 84.dp, bottom = 150.dp)
                    .holdForDoubleSpeed(
                        videoId = video.id,
                        onHoldChanged = { holdingFast = it },
                        onTap = { onVideoTap() },
                    ),
            )
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.82f)))))
            }
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Row(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = Color.White) }
                    Column(modifier = Modifier.weight(1f)) {
                        LedMarqueeText(
                            text = video.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth(),
                            onMarqueeStateChanged = { overflowing, revealMillis ->
                                titleMarqueeRevealMs = if (overflowing) revealMillis else 0
                            },
                        )
                        Text(video.collection, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            activeCue?.let { cue ->
                VideoSubtitleOverlay(
                    text = cue.text,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(
                            start = if (landscape) 120.dp else 18.dp,
                            end = if (landscape) 120.dp else 18.dp,
                            bottom = landscapeSubtitleBottom,
                        ),
                )
            }
            if (holdingFast) {
                HoldSpeedHint(
                    speed = speed,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 54.dp),
                )
            }
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                VideoControlPanel(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
                    onDark = true,
                    position = position,
                    duration = duration,
                    playing = playing,
                    ended = ended,
                    buffering = buffering,
                    subtitlesOn = subtitlesOn,
                    hasSubtitle = hasSubtitle,
                    speed = speed,
                    landscape = landscape,
                    onSeek = { showControls(); exoPlayer.seekTo(it) },
                    onTogglePlay = { showControls(); togglePlay() },
                    onToggleSubtitle = { showControls(); subtitlesOn = !subtitlesOn },
                    onSpeed = { showControls(); speed = it },
                    onRotate = { showControls(); toggleOrientation() },
                    onSpeedMenuExpanded = { speedMenuOpen = it },
                )
            }
            if (buffering && error == null) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.align(Alignment.Center).size(30.dp),
                )
            }
            if (error != null) {
                Text(error!!, color = Color(0xFFFFB4AB), fontSize = 13.sp, modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.65f)).padding(12.dp))
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().background(Ink)) {
            CleanBackBar("视频", onBack)
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                PlayerSurface(exoPlayer, Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .holdForDoubleSpeed(
                            videoId = video.id,
                            onHoldChanged = { holdingFast = it },
                            onTap = { onVideoTap() },
                        ),
                )
                activeCue?.let { cue ->
                    VideoSubtitleOverlay(
                        text = cue.text,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
                if (holdingFast) {
                    HoldSpeedHint(
                        speed = speed,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
                    )
                }
                if (buffering && error == null) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.align(Alignment.Center).size(30.dp))
                }
                if (error != null) {
                    Text(error!!, color = Color(0xFFFFB4AB), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(20.dp).background(Color.Black.copy(alpha = 0.65f)).padding(10.dp))
                }
            }
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LedMarqueeText(
                    text = video.title,
                    color = Warm,
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    modifier = Modifier.fillMaxWidth(),
                    onMarqueeStateChanged = { overflowing, revealMillis ->
                        titleMarqueeRevealMs = if (overflowing) revealMillis else 0
                    },
                )
                Text(
                    listOf(video.collection, video.suffix, formatFileSize(video.sizeBytes).takeIf { it.isNotBlank() }).filterNotNull().joinToString(" · "),
                    color = Muted,
                    fontSize = 14.sp,
                )
                Surface(shape = RoundedCornerShape(14.dp), color = InkSurface, border = BorderStroke(1.dp, Hairline)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = if (hasSubtitle) Accent else Muted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(if (hasSubtitle) "已匹配字幕" else "未找到同目录字幕", color = Warm, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(subtitleName ?: "支持 srt / vtt / ass / ssa", color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(
                            onClick = { showControls(); subtitlePicker.launch(arrayOf("*/*")) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(if (localSubtitleUri != null) "更换" else "选择字幕", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(24.dp), color = InkSurface, border = BorderStroke(1.dp, Hairline), modifier = Modifier.fillMaxWidth()) {
                    VideoControlPanel(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        onDark = false,
                        position = position,
                        duration = duration,
                        playing = playing,
                        ended = ended,
                        buffering = buffering,
                        subtitlesOn = subtitlesOn,
                        hasSubtitle = hasSubtitle,
                        speed = speed,
                        landscape = false,
                        onSeek = { showControls(); exoPlayer.seekTo(it) },
                        onTogglePlay = { showControls(); togglePlay() },
                        onToggleSubtitle = { showControls(); subtitlesOn = !subtitlesOn },
                        onSpeed = { showControls(); speed = it },
                        onRotate = { showControls(); toggleOrientation() },
                        onSpeedMenuExpanded = { speedMenuOpen = it },
                    )
                }
                if (playlist.size > 1) {
                    val currentIndex = playlist.indexOfFirst { it.id == video.id }
                    if (currentIndex in 0 until playlist.lastIndex) {
                        val next = playlist[currentIndex + 1]
                        Text("下一个视频", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(FieldFill).clickable { showControls(); onSelectVideo(next) }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = Accent, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(next.title, color = Warm, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(next.collection, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerSurface(player: ExoPlayer, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(AndroidColor.BLACK)
                keepScreenOn = true
                this.player = player
            }
        },
        update = { view -> view.player = player },
    )
}

@Composable
private fun Modifier.holdForDoubleSpeed(
    videoId: String,
    onHoldChanged: (Boolean) -> Unit,
    onTap: () -> Unit,
): Modifier {
    val holdChanged by rememberUpdatedState(onHoldChanged)
    val tap by rememberUpdatedState(onTap)
    return pointerInput(videoId) {
        detectTapGestures(
            onPress = {
                val downAt = SystemClock.uptimeMillis()
                holdChanged(true)
                val released = try {
                    tryAwaitRelease()
                } finally {
                    holdChanged(false)
                }
                if (released && SystemClock.uptimeMillis() - downAt < 300L) {
                    tap()
                }
            },
        )
    }
}

@Composable
private fun HoldSpeedHint(speed: Float, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("2× 快进中", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Text("松开恢复 ${formatSpeed(speed)}", color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
        }
    }
}

@Composable
private fun VideoSubtitleOverlay(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = 0.64f),
    ) {
        Text(
            text = text,
            color = Color.White,
            fontFamily = LyricsFontFamily,
            fontSize = 17.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoControlPanel(
    modifier: Modifier,
    onDark: Boolean,
    position: Long,
    duration: Long,
    playing: Boolean,
    ended: Boolean,
    buffering: Boolean,
    subtitlesOn: Boolean,
    hasSubtitle: Boolean,
    speed: Float,
    landscape: Boolean,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onToggleSubtitle: () -> Unit,
    onSpeed: (Float) -> Unit,
    onRotate: () -> Unit,
    onSpeedMenuExpanded: (Boolean) -> Unit = {},
) {
    val primary = if (onDark) Color.White else Warm
    val secondary = if (onDark) Color.White.copy(alpha = 0.62f) else Muted
    val trackColor = if (onDark) Color.White.copy(alpha = 0.20f) else Hairline
    val durationSeconds = maxOf(duration / 1000f, 1f)
    var speedMenu by remember { mutableStateOf(false) }
    fun chipColors(active: Boolean): androidx.compose.ui.graphics.Color =
        if (active) Accent.copy(alpha = 0.14f) else if (onDark) Color.White.copy(alpha = 0.10f) else FieldFill
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Slider(
            value = (position / 1000f).coerceIn(0f, durationSeconds),
            onValueChange = { onSeek((it * 1000L).toLong()) },
            valueRange = 0f..durationSeconds,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = Accent,
                activeTrackColor = Accent,
                inactiveTrackColor = trackColor,
            ),
            thumb = {
                Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(Accent))
            },
            track = { sliderState ->
                val fraction = (sliderState.value / durationSeconds).coerceIn(0f, 1f)
                Box(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)).background(trackColor)) {
                    Box(modifier = Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(Accent))
                }
            },
        )
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration((position / 1000L).toInt()), color = secondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(formatDuration((duration / 1000L).toInt()), color = secondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier.size(50.dp).clip(CircleShape).background(Accent).clickable { onTogglePlay() },
                contentAlignment = Alignment.Center,
            ) {
                if (buffering) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = OnAccent, strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = when {
                            ended -> Icons.Rounded.Replay
                            playing -> Icons.Rounded.Pause
                            else -> Icons.Rounded.PlayArrow
                        },
                        contentDescription = when {
                            ended -> "重播"
                            playing -> "暂停"
                            else -> "播放"
                        },
                        tint = OnAccent,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            VideoChip(
                label = when {
                    !hasSubtitle -> "无字幕"
                    subtitlesOn -> "字幕 开"
                    else -> "字幕 关"
                },
                icon = Icons.Rounded.Subtitles,
                active = hasSubtitle && subtitlesOn,
                enabled = hasSubtitle,
                onDark = onDark,
                onClick = onToggleSubtitle,
            )
            Box {
                VideoChip(
                    label = formatSpeed(speed),
                    icon = Icons.Rounded.Speed,
                    active = speed != 1.0f,
                    enabled = true,
                    onDark = onDark,
                    onClick = {
                        onSpeedMenuExpanded(true)
                        speedMenu = true
                    },
                )
                DropdownMenu(
                    expanded = speedMenu,
                    onDismissRequest = {
                        speedMenu = false
                        onSpeedMenuExpanded(false)
                    },
                ) {
                    VIDEO_SPEEDS.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(if (option == speed) "✓ ${formatSpeed(option)}" else formatSpeed(option)) },
                            onClick = {
                                speedMenu = false
                                onSpeedMenuExpanded(false)
                                onSpeed(option)
                            },
                        )
                    }
                }
            }
            VideoChip(
                label = if (landscape) "竖屏" else "横屏",
                icon = Icons.Rounded.ScreenRotation,
                active = false,
                enabled = true,
                onDark = onDark,
                onClick = onRotate,
            )
        }
    }
}

@Composable
private fun VideoChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    enabled: Boolean,
    onDark: Boolean,
    onClick: () -> Unit,
) {
    val textColor = if (active) Accent else if (onDark) Color.White.copy(alpha = 0.88f) else Warm
    val bg = if (active) Accent.copy(alpha = 0.14f) else if (onDark) Color.White.copy(alpha = 0.10f) else FieldFill
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) textColor else textColor.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = if (enabled) textColor else textColor.copy(alpha = 0.35f), fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
