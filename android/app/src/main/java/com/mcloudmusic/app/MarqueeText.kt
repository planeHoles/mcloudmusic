package com.mcloudmusic.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * LED-sign style title for playback screens.
 *
 * A title that fits is rendered exactly where it would normally sit. A title
 * wider than the viewport waits briefly at its start, scrolls left smoothly to
 * reveal the complete ending, pauses, then scrolls back to the start and
 * repeats. The text is always a single line and never ellipsized.
 */
@Composable
internal fun LedMarqueeText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    lineHeight: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight = FontWeight.Normal,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    initialDelayMillis: Long = 1_000L,
    endDelayMillis: Long = 1_000L,
    velocity: Dp = 44.dp,
    scrolling: Boolean = true,
    onMarqueeStateChanged: ((overflowing: Boolean, revealMillis: Int) -> Unit)? = null,
) {
    val displayText = remember(text) { text.replace('\n', ' ').trim() }
    var viewportWidth by remember { mutableIntStateOf(0) }
    var textWidth by remember { mutableIntStateOf(0) }
    val scrollX = remember { Animatable(0f) }
    val density = LocalDensity.current
    val scrolls = scrolling && viewportWidth > 0 && textWidth > viewportWidth + 1

    LaunchedEffect(displayText, viewportWidth, textWidth, scrolls, scrolling) {
        scrollX.snapTo(0f)
        if (!scrolls) {
            onMarqueeStateChanged?.invoke(false, 0)
            return@LaunchedEffect
        }
        val distance = (textWidth - viewportWidth).toFloat()
        val speedPxPerSecond = with(density) { velocity.toPx() }
        val durationMs = ((distance / speedPxPerSecond) * 1000f)
            .toInt()
            .coerceIn(1_200, 9_000)
        onMarqueeStateChanged?.invoke(
            true,
            initialDelayMillis.toInt() + durationMs + endDelayMillis.toInt(),
        )
        while (true) {
            scrollX.snapTo(0f)
            delay(initialDelayMillis)
            scrollX.animateTo(-distance, tween(durationMs, easing = LinearEasing))
            delay(endDelayMillis)
            scrollX.animateTo(0f, tween(durationMs, easing = LinearEasing))
            delay(initialDelayMillis)
        }
    }

    if (!scrolling) {
        Text(
            text = displayText,
            color = color,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier
                .clipToBounds()
                .onSizeChanged { viewportWidth = it.width },
        ) {
            Text(
                text = displayText,
                color = color,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = fontWeight,
                letterSpacing = letterSpacing,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                onTextLayout = { result ->
                    val measuredWidth = result.size.width
                    if (measuredWidth != textWidth) textWidth = measuredWidth
                },
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .graphicsLayer { translationX = scrollX.value },
            )
        }
    }
}
