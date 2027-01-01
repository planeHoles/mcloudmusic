package com.mcloudmusic.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Presentation data for one row in the Music / Video folder list. */
data class LibraryFolderCardData(
    val fid: String,
    val name: String,
    val status: String,
    val scanning: Boolean = false,
    val error: String? = null,
)

private fun MainTab.isMusic(): Boolean = this == MainTab.MUSIC

private fun MainTab.tabTitle(): String = if (isMusic()) "音乐" else "视频"

private fun MainTab.addLabel(): String = if (isMusic()) "添加音乐文件夹" else "添加视频文件夹"

private fun MainTab.emptyTitle(): String = if (isMusic()) "还没有音乐文件夹" else "还没有视频文件夹"

private fun MainTab.emptyBody(): String =
    if (isMusic()) {
        "添加夸克网盘中的音乐文件夹，可连续添加多个。每个文件夹会单独扫描并保存在本机，点进去即可查看里面的专辑和歌曲。音乐和视频的文件夹互不依赖，也可以直接切到「视频」页签先添加视频。"
    } else {
        "添加夸克网盘中的视频文件夹，可连续添加多个。每个文件夹会单独扫描并保存在本机，点进去即可查看里面的视频。无需先添加音乐，直接在这里开始即可。"
    }

/**
 * Top-level folder list for either tab. Both tabs keep the bottom glass tab bar
 * visible even when empty, so neither Music nor Video has to be configured first.
 */
@Composable
internal fun LibraryFoldersScreen(
    kind: MainTab,
    folders: List<LibraryFolderCardData>,
    playerState: PlayerSnapshot,
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onAddFolder: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onRefreshFolder: (String) -> Unit,
    onRemoveFolder: (String) -> Unit,
    onRelogin: () -> Unit,
    onLogout: () -> Unit,
) {
    val glassBackdrop = rememberGlassBackdrop()
    var menuOpen by remember { mutableStateOf(false) }
    var pendingRemove by remember { mutableStateOf<LibraryFolderCardData?>(null) }
    var stylePickerOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(
                    modifier = Modifier.fillMaxWidth().background(Ink).statusBarsPadding().padding(horizontal = 20.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                kind.tabTitle(),
                                color = Warm,
                                fontSize = 34.sp,
                                lineHeight = 40.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.8).sp,
                            )
                            Text(
                                "夸克网盘 · ${folders.size} 个文件夹",
                                color = Muted,
                                fontSize = 14.sp,
                            )
                        }
                        CircleActionButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = kind.addLabel(),
                            onClick = onAddFolder,
                        )
                        Spacer(Modifier.width(10.dp))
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
                                    text = { Text("歌曲删除动效…") },
                                    onClick = { menuOpen = false; stylePickerOpen = true },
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (folders.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 86.dp, start = 8.dp, end = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(68.dp).clip(CircleShape).background(Accent.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (kind.isMusic()) Icons.Rounded.MusicNote else Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = Accent,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                            Text(kind.emptyTitle(), color = Warm, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text(
                                kind.emptyBody(),
                                color = Muted,
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onAddFolder,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(kind.addLabel(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                } else {
                    item {
                        Text(
                            "点开文件夹查看里面的${if (kind.isMusic()) "专辑和歌曲" else "视频"}；可继续添加多个文件夹，互不影响。",
                            color = Muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    items(folders, key = { it.fid }) { folder ->
                        LibraryFolderCard(
                            folder = folder,
                            onOpen = { onOpenFolder(folder.fid) },
                            onRefresh = { onRefreshFolder(folder.fid) },
                            onRemove = { pendingRemove = folder },
                        )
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

    val removing = pendingRemove
    if (removing != null) {
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            containerColor = InkSurface,
            title = {
                Text(
                    "从列表移除「${removing.name}」？",
                    color = Warm,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    "只会移除列表项和本机缓存索引，不会删除夸克网盘里的文件。",
                    color = Muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { pendingRemove = null; onRemoveFolder(removing.fid) }) {
                    Text("移除", color = Bad, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) {
                    Text("取消", color = Accent)
                }
            },
        )
    }
    if (stylePickerOpen) {
        AlertDialog(
            onDismissRequest = { stylePickerOpen = false },
            containerColor = InkSurface,
            title = {
                Text(
                    "歌曲滑动删除效果",
                    color = Warm,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "仅作用于歌曲列表的左右滑动删除；视频库使用长按水波纹。",
                        color = Muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    SwipeGlassStyle.entries.forEach { style ->
                        val selected = SwipeGlassStyleState == style
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) Accent.copy(alpha = 0.14f) else FieldFill,
                            border = BorderStroke(
                                1.dp,
                                if (selected) Accent.copy(alpha = 0.55f) else Hairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    SwipeGlassStyleState = style
                                    SettingsStore(context).deleteGlassStyle = style.key
                                    stylePickerOpen = false
                                },
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    if (selected) "✓ ${style.label}" else style.label,
                                    color = if (selected) Accent else Warm,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    style.description,
                                    color = Muted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { stylePickerOpen = false }) {
                    Text("关闭", color = Accent)
                }
            },
        )
    }
}

@Composable
private fun LibraryFolderCard(
    folder: LibraryFolderCardData,
    onOpen: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Hairline),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = Accent, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    folder.name,
                    color = Warm,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (folder.scanning) {
                        CircularProgressIndicator(modifier = Modifier.size(12.dp), color = Accent, strokeWidth = 1.5.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        folder.status,
                        color = if (folder.scanning) Accent else Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!folder.error.isNullOrBlank()) {
                    Text(
                        folder.error,
                        color = Bad,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "文件夹操作", tint = Muted)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("重新同步") },
                        onClick = { menuOpen = false; onRefresh() },
                    )
                    DropdownMenuItem(
                        text = { Text("从列表移除", color = Bad) },
                        onClick = { menuOpen = false; onRemove() },
                    )
                }
            }
        }
    }
}

/** Folder detail fallback shown while a newly added folder has no cached index yet. */
@Composable
internal fun FolderScanningScreen(
    kind: MainTab,
    folderName: String,
    foldersScanned: Int,
    foldersQueued: Int,
    fraction: Float,
    foundCount: Int,
    failedFolders: Int,
    currentFolder: String,
    error: String?,
    playerState: PlayerSnapshot,
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRelogin: () -> Unit,
) {
    val glassBackdrop = rememberGlassBackdrop()
    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = { MCloudTopBar(kind.tabTitle(), true, onBack = onBack) },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
                    .glassBackdropSource(glassBackdrop)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = if (playerState.title != null) 176.dp else 104.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(32.dp))
                Box(modifier = Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.fillMaxSize(), color = Accent.copy(alpha = 0.75f), strokeWidth = 1.5.dp)
                    Icon(
                        if (kind.isMusic()) Icons.Rounded.MusicNote else Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(38.dp),
                    )
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    if (kind.isMusic()) "正在整理音乐文件夹" else "正在整理视频文件夹",
                    color = Warm,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "首次扫描会遍历该文件夹并缓存索引。扫描在后台进行，可以返回列表或随时切到另一个页签。",
                    color = Muted,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = InkSurface,
                    border = BorderStroke(1.dp, Hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("扫描进度", color = Muted, fontSize = 13.sp)
                            Text("$foldersScanned / $foldersQueued 个目录", color = Warm, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)).background(Hairline)) {
                            Box(
                                modifier = Modifier.fillMaxWidth(fraction.coerceAtLeast(0.04f)).height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Brush.horizontalGradient(listOf(Accent, AccentEnd))),
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (kind.isMusic()) "已发现 $foundCount 首歌曲" else "已发现 $foundCount 个视频",
                                color = Accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (failedFolders > 0) Text("$failedFolders 个目录待重试", color = Bad, fontSize = 12.sp)
                        }
                        if (currentFolder.isNotBlank()) {
                            Text("正在读取 · $currentFolder", color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            "文件夹 /$folderName · 只读取目录与元数据，不下载${if (kind.isMusic()) "音频" else "视频"}文件",
                            color = Muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
                if (!error.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    ErrorCard(error)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                    ) { Text("重试同步", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp)) { Text("返回列表", fontSize = 13.sp) }
                        OutlinedButton(onClick = onRelogin, shape = RoundedCornerShape(999.dp)) { Text("重新登录", fontSize = 13.sp) }
                    }
                } else {
                    Spacer(Modifier.height(18.dp))
                    OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp)) { Text("返回文件夹列表", fontSize = 13.sp) }
                }
                Spacer(Modifier.height(14.dp))
                Text("每个文件夹独立扫描、独立缓存；添加新的文件夹不会替换已有文件夹。", color = Muted, fontSize = 11.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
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
