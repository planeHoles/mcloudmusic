package com.mcloudmusic.app

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.sin

private const val DELETE_HOLD_MS = 700L

/**
 * Delete gesture for both song rows and video cards: press and hold for
 * [DELETE_HOLD_MS] to grow a swaying water-ripple overlay and show the delete
 * label; releasing after the hold completes calls [onTrigger]. A short press
 * still calls [onClick]. Moving the finger away cancels both. This is
 * intentionally separate from the player's hold-for-2x gesture.
 */
@Composable
internal fun HoldToDeleteRippleBox(
    holdKey: Any?,
    onClick: () -> Unit,
    onTrigger: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    holdMs: Long = DELETE_HOLD_MS,
    content: @Composable () -> Unit,
) {
    val currentClick by rememberUpdatedState(onClick)
    val currentTrigger by rememberUpdatedState(onTrigger)
    var pressing by remember { mutableStateOf(false) }
    var pressStartedAt by remember { mutableLongStateOf(0L) }
    var progress by remember { mutableFloatStateOf(0f) }
    var rippleTime by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pressing) {
        if (!pressing) {
            progress = 0f
            rippleTime = 0f
            return@LaunchedEffect
        }
        val start = SystemClock.uptimeMillis()
        while (true) {
            val elapsed = SystemClock.uptimeMillis() - start
            progress = (elapsed / holdMs.toFloat()).coerceIn(0f, 1f)
            rippleTime = elapsed / 900f
            withFrameNanos { }
        }
    }

    Box(
        modifier = modifier.pointerInput(holdKey) {
            detectTapGestures(
                onPress = {
                    pressStartedAt = SystemClock.uptimeMillis()
                    pressing = true
                    val released = tryAwaitRelease()
                    val heldFor = SystemClock.uptimeMillis() - pressStartedAt
                    pressing = false
                    progress = 0f
                    rippleTime = 0f
                    if (released) {
                        if (heldFor >= holdMs) currentTrigger() else currentClick()
                    }
                },
            )
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val scale = 1f - 0.015f * progress
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            content()
        }
        if (pressing) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape),
            ) {
                drawWaterRipple(
                    progress = progress,
                    rippleTime = rippleTime,
                    light = isLightTheme,
                )
            }
            if (progress > 0.35f) {
                val labelAlpha = ((progress - 0.35f) / 0.3f).coerceIn(0f, 1f)
                val pillShape = RoundedCornerShape(999.dp)
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer { alpha = labelAlpha }
                        .clip(pillShape)
                        .background(Color(0xCC0A141C))
                        .border(1.dp, Color.White.copy(alpha = 0.30f), pillShape)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "删除",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        if (progress >= 1f) "松手删除" else "继续按住",
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.45f),
                                offset = Offset(0f, 1f),
                                blurRadius = 4f,
                            ),
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawWaterRipple(
    progress: Float,
    rippleTime: Float,
    light: Boolean,
) {
    val center = Offset(size.width * 0.5f, size.height * 0.48f)
    val maxRadius = hypot(size.width, size.height) * 0.64f
    // Cool translucent water film, readable over both song rows and posters.
    drawRect(color = if (light) Color(0x335AC8E8) else Color(0x522C7FA6))
    val glowRadius = maxRadius * (0.30f + 0.55f * progress)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0x66E8FAFF),
                Color(0x338FD9FF),
                Color.Transparent,
            ),
            center = center,
            radius = glowRadius,
        ),
        radius = glowRadius,
        center = center,
    )
    val phase = rippleTime % 1f
    for (index in 0 until 3) {
        val ring = (phase + index / 3f) % 1f
        val radius = maxRadius * ring.coerceAtLeast(0.04f)
        val alpha = ((1f - ring) * (0.30f + 0.30f * progress)).coerceIn(0f, 0.62f)
        val stroke = (2.2.dp.toPx() * (1f - ring * 0.45f)).coerceAtLeast(1f)
        drawCircle(
            color = Color(0xFFE8FAFF).copy(alpha = alpha),
            radius = radius,
            center = center,
            style = Stroke(width = stroke),
        )
    }
    // Two gently moving wave lines give the water a swaying, liquid feel.
    for (line in 0 until 2) {
        val baseY = size.height * (0.36f + 0.30f * line)
        val amplitude = (size.height * 0.028f + 2.dp.toPx()) * (0.6f + 0.4f * progress)
        val path = Path()
        val steps = 28
        for (step in 0..steps) {
            val x = size.width * step / steps
            val phase = (step.toFloat() / steps) * 2f * PI.toFloat() * 1.5f +
                rippleTime * 2f * PI.toFloat() + line * 1.7f
            val y = baseY + sin(phase) * amplitude
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = Color(0xFFE8FAFF).copy(alpha = 0.16f + 0.12f * progress),
            style = Stroke(width = 1.4.dp.toPx()),
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x99FFFFFF), Color(0x33FFFFFF), Color.Transparent),
            center = center,
            radius = maxRadius * 0.20f,
        ),
        radius = maxRadius * 0.20f,
        center = center,
    )
}
