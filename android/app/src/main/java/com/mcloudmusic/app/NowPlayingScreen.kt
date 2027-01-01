package com.mcloudmusic.app

import android.os.Build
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lyrics and video subtitles use the Android system font (no bundled font). */
internal val LyricsFontFamily = FontFamily.Default

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun NowPlayingScreen(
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
    var embeddedTags by remember(songId) { mutableStateOf<EmbeddedTags?>(null) }
    LaunchedEffect(songId, state.path) {
        embeddedTags = if (songId != null && QuarkEmbeddedAssets.isMp3Path(state.path)) {
            withContext(Dispatchers.IO) {
                runCatching { QuarkEmbeddedAssets.tags(context, songId) }.getOrNull()
            }
        } else null
    }
    val displayTitle = embeddedTags?.title?.takeIf { it.isNotBlank() } ?: state.title.orEmpty()
    val displayArtist = embeddedTags?.artist?.takeIf { it.isNotBlank() } ?: state.artist
    val displayAlbum = embeddedTags?.album?.takeIf { it.isNotBlank() } ?: state.album
    LaunchedEffect(songId, state.source, state.lyricsFid) {
        lyrics = null
        lyricsError = null
        if (songId == null) return@LaunchedEffect
        lyricsLoading = true
        try {
            lyrics = LyricsRepository.load(state, context)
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
    val light = isLightTheme
    val accentControls = light || isOceanTheme
    val primaryText = if (light) Color(0xFF111111) else Color.White
    val secondaryText = primaryText.copy(alpha = 0.66f)
    val glassForceDark = !light
    val playSurface = if (accentControls) Accent else Color.White.copy(alpha = 0.92f)
    val playIconTint = if (accentControls) OnAccent else Color(0xFF111111)
    val secondaryOrbSurface = if (light) Color.White.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.10f)
    val sliderActive = if (accentControls) Accent else Color.White.copy(alpha = 0.92f)
    val scrimColor = if (light) Color.White else Color(0xFF0A0A0C)
    Box(modifier = Modifier.fillMaxSize().background(if (light) Color.White else Color.Black)) {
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
                    if (light) {
                        Brush.radialGradient(listOf(Color(0xFFECECF0), Color.White))
                    } else {
                        Brush.radialGradient(listOf(Color(0xFF232326), Color(0xFF000000)))
                    },
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to scrimColor.copy(alpha = if (light) 0.62f else 0.34f),
                        0.35f to scrimColor.copy(alpha = if (light) 0.78f else 0.58f),
                        0.72f to scrimColor.copy(alpha = if (light) 0.92f else 0.88f),
                        1f to scrimColor.copy(alpha = 0.98f),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(if (light) Color.Transparent else Color.White.copy(alpha = 0.05f), Color.Transparent),
                    ),
                ),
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
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = primaryText)
                }
                Text("正在播放", color = secondaryText, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Box(modifier = Modifier.liquidGlassPill(glassBackdrop, forceDark = glassForceDark).clip(RoundedCornerShape(999.dp))) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(if (state.source == SOURCE_QUARK) Accent else Good))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "夸克网盘 · 直连",
                            color = primaryText.copy(alpha = 0.88f),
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
                    contentDescription = "$displayTitle 封面",
                    modifier = Modifier.size(70.dp).shadow(18.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black, spotColor = Color.Black),
                    shape = RoundedCornerShape(16.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        displayTitle,
                        color = primaryText,
                        fontSize = 22.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(displayArtist?.takeIf { it.isNotBlank() }, displayAlbum?.takeIf { it.isNotBlank() })
                            .joinToString(" · ").ifBlank { "未知艺术家" },
                        color = secondaryText,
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
                            color = if (light) Bad.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.40f),
                            border = BorderStroke(1.dp, if (light) Bad.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f)),
                        ) {
                            Text(
                                "歌词加载失败：$lyricsError",
                                color = if (light) Color(0xFF8E2F25) else Color(0xFFFFB4AB),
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
                            contentDescription = "$displayTitle 封面",
                            modifier = Modifier.size(220.dp).shadow(28.dp, RoundedCornerShape(30.dp), ambientColor = Color.Black, spotColor = Color.Black),
                            shape = RoundedCornerShape(30.dp),
                        )
                        Spacer(Modifier.height(22.dp))
                        Text("这首歌暂无歌词", color = primaryText.copy(alpha = 0.82f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        Text("这首歌暂时没有可用的歌词", color = secondaryText, fontSize = 12.sp)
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
                                color = if (active) primaryText else primaryText.copy(alpha = if (synced) (if (light) 0.52f else 0.40f) else 0.86f),
                                fontFamily = LyricsFontFamily,
                                fontSize = if (active) 24.sp else if (synced) 17.sp else 19.sp,
                                lineHeight = if (active) 33.sp else if (synced) 27.sp else 30.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                letterSpacing = if (active) 0.2.sp else 0.35.sp,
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
                    color = if (light) Bad.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, if (light) Bad.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f)),
                ) {
                    Text(
                        state.error,
                        color = if (light) Color(0xFF8E2F25) else Color(0xFFFFB4AB),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassDock(glassBackdrop, forceDark = glassForceDark)
                    .clip(RoundedCornerShape(30.dp)),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Slider(
                        value = (state.currentTime / 1000f).coerceIn(0f, durationSeconds),
                        onValueChange = { onSeek((it * 1000L).toLong()) },
                        valueRange = 0f..durationSeconds,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = if (accentControls) Accent else Color.White,
                            activeTrackColor = sliderActive,
                            inactiveTrackColor = if (light) Color.Black.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.16f),
                        ),
                        thumb = {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .liquidGlassOrb(
                                        glassBackdrop,
                                        surface = Color.White.copy(alpha = 0.90f),
                                        forceDark = glassForceDark,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (accentControls) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(Accent),
                                    )
                                }
                            }
                        },
                        track = { sliderState ->
                            val fraction = (sliderState.value / durationSeconds).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .liquidGlassTrack(glassBackdrop, forceDark = glassForceDark),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight(0.5f)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(sliderActive),
                                )
                            }
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(formatDuration((state.currentTime / 1000L).toInt()), color = primaryText.copy(alpha = 0.60f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text(formatDuration((state.duration / 1000L).toInt()), color = primaryText.copy(alpha = 0.60f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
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
                            surface = secondaryOrbSurface,
                            forceDark = glassForceDark,
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = primaryText, modifier = Modifier.size(32.dp))
                        }
                        Spacer(Modifier.width(22.dp))
                        LiquidGlassIconButton(
                            backdrop = glassBackdrop,
                            onClick = onToggle,
                            modifier = Modifier.size(64.dp),
                            surface = playSurface,
                            forceDark = glassForceDark,
                        ) {
                            if (state.buffering) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = playIconTint, strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                                    tint = playIconTint,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(22.dp))
                        LiquidGlassIconButton(
                            backdrop = glassBackdrop,
                            onClick = onNext,
                            modifier = Modifier.size(52.dp),
                            surface = secondaryOrbSurface,
                            forceDark = glassForceDark,
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = primaryText, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
