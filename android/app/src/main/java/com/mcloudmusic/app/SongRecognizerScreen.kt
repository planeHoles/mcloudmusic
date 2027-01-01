package com.mcloudmusic.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

private enum class RecognizerPhase { IDLE, LISTENING, FOUND, NO_MATCH, ERROR }

private const val RECORD_SAMPLE_RATE = 16_000
private const val LISTEN_DURATION_MS = 10_000L
private const val EARLY_ATTEMPT_SECONDS = 4
private const val SECOND_ATTEMPT_SECONDS = 7

@Composable
internal fun SongRecognizerScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var session by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(RecognizerPhase.IDLE) }
    var level by remember { mutableFloatStateOf(0f) }
    var progress by remember { mutableFloatStateOf(0f) }
    var matchingNow by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<RecognizedTrack?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionGranted = granted
        permissionDenied = !granted
        if (granted) session++
    }

    // Resume after returning from the system settings page.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, permissionGranted) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !permissionGranted) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) {
                    permissionGranted = true
                    permissionDenied = false
                    session++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (permissionGranted) session++
        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(session) {
        if (session == 0 || !permissionGranted) return@LaunchedEffect
        phase = RecognizerPhase.LISTENING
        result = null
        errorMessage = null
        level = 0f
        progress = 0f
        matchingNow = false
        try {
            val recognized = recordAndRecognize(
                onLevel = { currentLevel, fraction ->
                    level = currentLevel
                    progress = fraction
                },
                onMatching = { matchingNow = it },
                recognize = { samples -> ShazamRecognizer().recognize(samples, RECORD_SAMPLE_RATE) },
            )
            matchingNow = false
            level = 0f
            progress = 1f
            if (recognized == null) {
                phase = RecognizerPhase.NO_MATCH
            } else {
                result = recognized
                phase = RecognizerPhase.FOUND
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: SecurityException) {
            permissionGranted = false
            permissionDenied = true
        } catch (error: Throwable) {
            matchingNow = false
            errorMessage = error.message?.takeIf { it.isNotBlank() } ?: "识别失败，请稍后再试"
            phase = RecognizerPhase.ERROR
        }
    }

    fun retry() {
        session++
    }

    val glassAccent = Brush.verticalGradient(
        listOf(
            Accent.copy(alpha = 0.14f),
            Color.Transparent,
            Color.Transparent,
        ),
    )

    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Box(modifier = Modifier.fillMaxWidth().height(360.dp).background(glassAccent))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "关闭", tint = Warm)
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("听歌识曲", color = Warm, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Text("按住附近的声音，帮你在音乐里找到它", color = Muted, fontSize = 12.sp)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Accent.copy(alpha = 0.25f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Accent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SHAZAM", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (permissionDenied) {
                    PermissionDeniedContent(
                        onRequest = {
                            permissionDenied = false
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onOpenSettings = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}"),
                            )
                            runCatching { context.startActivity(intent) }
                        },
                    )
                } else {
                    when (phase) {
                        RecognizerPhase.IDLE -> PreparingContent()
                        RecognizerPhase.LISTENING -> ListeningContent(
                            level = level,
                            progress = progress,
                            matchingNow = matchingNow,
                            onCancel = onClose,
                        )
                        RecognizerPhase.NO_MATCH -> NotFoundContent(
                            title = "没有听清",
                            message = "请靠近音源、调大音量，保持环境安静后再试一次。",
                            onRetry = { retry() },
                            onClose = onClose,
                        )
                        RecognizerPhase.ERROR -> NotFoundContent(
                            title = "识别失败",
                            message = errorMessage ?: "识别服务暂时不可用，请稍后再试。",
                            onRetry = { retry() },
                            onClose = onClose,
                        )
                        RecognizerPhase.FOUND -> FoundContent(
                            track = result,
                            onRetry = { retry() },
                            onClose = onClose,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreparingContent() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            modifier = Modifier.size(128.dp).clip(CircleShape).background(Accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
        Text("准备麦克风…", color = Warm, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ListeningContent(level: Float, progress: Float, matchingNow: Boolean, onCancel: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "listening-wave")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave-phase",
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            modifier = Modifier.size(176.dp).clip(CircleShape).background(Accent.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.size(132.dp).clip(CircleShape).background(Accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(96.dp).clip(CircleShape).background(Accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = OnAccent, modifier = Modifier.size(44.dp))
                }
            }
        }
        Row(
            modifier = Modifier.height(62.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(9) { index ->
                val oscillating = 0.35f + 0.65f * abs(sin(wavePhase + index * 0.78f))
                val energy = 0.28f + level.coerceIn(0f, 1f) * 1.15f
                val barHeight = (10f + 46f * oscillating * energy).coerceIn(10f, 58f)
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(barHeight.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (index == 4) Accent else Accent.copy(alpha = 0.78f)),
                )
            }
        }
        Text(
            if (matchingNow) "正在识别…" else "正在聆听…",
            color = Warm,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
        )
        Text(
            if (matchingNow) "已捕捉到声音，正在比对音频指纹，没命中会继续听" else "请把手机靠近正在播放的音乐；会边听边识别",
            color = Muted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Box(
            modifier = Modifier.width(210.dp).height(4.dp).clip(RoundedCornerShape(999.dp)).background(Hairline),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(AccentEnd, Accent))),
            )
        }
        Text(
            if (progress < 1f) "正在采集音频 ${(progress * 100).toInt()}%" else "采集完成，马上识别",
            color = Muted,
            fontSize = 11.sp,
        )
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, Hairline),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 9.dp),
        ) {
            Text("取消", color = Warm, fontSize = 13.sp)
        }
    }
}

@Composable
private fun PermissionDeniedContent(onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier.size(112.dp).clip(CircleShape).background(Accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = null, tint = Accent, modifier = Modifier.size(46.dp))
        }
        Text("需要麦克风权限", color = Warm, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(
            "听歌识曲只在你点击后录制约 10 秒的音频特征，不会保存录音，也不会把原始录音上传到任何服务器。",
            color = Muted,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = onRequest,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp),
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text("授权麦克风", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, Hairline),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        ) {
            Icon(Icons.Rounded.Settings, contentDescription = null, tint = Warm, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("打开系统设置", color = Warm, fontSize = 13.sp)
        }
    }
}

@Composable
private fun NotFoundContent(title: String, message: String, onRetry: () -> Unit, onClose: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier.size(112.dp).clip(CircleShape).background(Accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Accent, modifier = Modifier.size(46.dp))
        }
        Text(title, color = Warm, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(message, color = Muted, fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        RetryButtons(onRetry, onClose)
    }
}

@Composable
private fun FoundContent(track: RecognizedTrack?, onRetry: () -> Unit, onClose: () -> Unit) {
    if (track == null) return
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(CircleShape).background(Accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Accent, modifier = Modifier.size(32.dp))
        }
        Text("找到了", color = Warm, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        ResultCard(track)
        RetryButtons(label = "再听一首", onRetry = onRetry, onClose = onClose)
    }
}

@Composable
private fun RetryButtons(
    onRetry: () -> Unit,
    onClose: () -> Unit,
    label: String = "再试一次",
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 11.dp),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = onClose,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, Hairline),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 11.dp),
        ) {
            Text("完成", color = Warm, fontSize = 14.sp)
        }
    }
}

@Composable
private fun ResultCard(track: RecognizedTrack) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cover = track.coverUrl
            Box(
                modifier = Modifier.size(96.dp).clip(RoundedCornerShape(16.dp)).background(FieldFill),
                contentAlignment = Alignment.Center,
            ) {
                if (!cover.isNullOrBlank()) {
                    AsyncImage(
                        model = cover,
                        contentDescription = "${track.title} 封面",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Rounded.Album, contentDescription = null, tint = Muted, modifier = Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    track.title,
                    color = Warm,
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    track.artist.ifBlank { "未知艺人" },
                    color = Accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                track.album?.takeIf { it.isNotBlank() }?.let { album ->
                    Text(
                        album,
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Streams at most [LISTEN_DURATION_MS] of mono 16-bit PCM at 16 kHz from the
 * microphone and makes progressive Shazam attempts while listening:
 * first at ~4 s, again at ~7 s, and a final attempt with the full 10 s at the
 * end. The first match stops recording immediately. Audio stays in memory
 * only and is never written to disk.
 */
@SuppressLint("MissingPermission")
private suspend fun recordAndRecognize(
    onLevel: (level: Float, fraction: Float) -> Unit,
    onMatching: (Boolean) -> Unit,
    recognize: suspend (ShortArray) -> RecognizedTrack?,
): RecognizedTrack? = withContext(Dispatchers.IO) {
    val minBuffer = AudioRecord.getMinBufferSize(
        RECORD_SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
    )
    if (minBuffer <= 0) throw IllegalStateException("当前设备不支持麦克风录音")
    val bufferSize = maxOf(minBuffer, 4096 * 2)
    val recorder = AudioRecord(
        MediaRecorder.AudioSource.MIC,
        RECORD_SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        bufferSize,
    )
    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
        recorder.release()
        throw IllegalStateException("麦克风初始化失败")
    }
    val totalSamples = (RECORD_SAMPLE_RATE.toLong() * LISTEN_DURATION_MS / 1000L).toInt()
    val complete = ShortArray(totalSamples)
    // Fixed early checkpoints: try at ~4 s, ~7 s, then once with the full 10 s.
    val earlyCheckpoints = intArrayOf(
        RECORD_SAMPLE_RATE * EARLY_ATTEMPT_SECONDS,
        RECORD_SAMPLE_RATE * SECOND_ATTEMPT_SECONDS,
    )
    var checkpointIndex = 0
    var read = 0
    var lastLevelAt = 0L
    var matched: RecognizedTrack? = null
    try {
        recorder.startRecording()
        while (matched == null && read < totalSamples) {
            currentCoroutineContext().ensureActive()
            val chunk = minOf(2048, totalSamples - read)
            val count = recorder.read(complete, read, chunk, AudioRecord.READ_BLOCKING)
            if (count <= 0) break
            read += count
            val now = SystemClock.elapsedRealtime()
            if (now - lastLevelAt >= 60L || read >= totalSamples) {
                lastLevelAt = now
                var sumSquares = 0.0
                for (index in read - count until read) {
                    val value = complete[index].toDouble() / 32768.0
                    sumSquares += value * value
                }
                val rms = sqrt(sumSquares / count).toFloat()
                val levelValue = (rms * 4.5f).coerceIn(0f, 1f)
                val fraction = (read.toFloat() / totalSamples).coerceIn(0f, 1f)
                withContext(Dispatchers.Main.immediate) { onLevel(levelValue, fraction) }
            }
            while (matched == null && checkpointIndex < earlyCheckpoints.size && read >= earlyCheckpoints[checkpointIndex]) {
                checkpointIndex++
                matched = attemptRecognition(complete.copyOf(read), onMatching, recognize)
            }
        }
        if (matched == null && read > 0) {
            val fraction = (read.toFloat() / totalSamples).coerceIn(0f, 1f)
            withContext(Dispatchers.Main.immediate) { onLevel(0f, fraction) }
            matched = attemptRecognition(complete.copyOf(read), onMatching, recognize)
        }
        matched
    } finally {
        runCatching { recorder.stop() }
        recorder.release()
    }
}

private suspend fun attemptRecognition(
    pcm: ShortArray,
    onMatching: (Boolean) -> Unit,
    recognize: suspend (ShortArray) -> RecognizedTrack?,
): RecognizedTrack? {
    withContext(Dispatchers.Main.immediate) { onMatching(true) }
    return try {
        recognize(pcm)
    } finally {
        withContext(NonCancellable + Dispatchers.Main.immediate) { onMatching(false) }
    }
}
