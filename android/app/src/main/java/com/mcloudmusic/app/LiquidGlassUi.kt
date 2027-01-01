package com.mcloudmusic.app

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.max

/**
 * Liquid Glass surfaces powered by Kyant0/AndroidLiquidGlass (Backdrop).
 * Every modifier samples a recorded [LayerBackdrop] behind it, so the blur and
 * lens refraction are driven by the real cover / scrolling content underneath
 * instead of a fake translucent fill.
 */

@Composable
internal fun rememberGlassBackdrop(): LayerBackdrop = rememberLayerBackdrop()

/** Records the content that glass surfaces on top of it should refract. */
internal fun Modifier.glassBackdropSource(backdrop: LayerBackdrop): Modifier = layerBackdrop(backdrop)

private fun BackdropEffectScope.lensIfSupported(
    height: Dp,
    amount: Dp,
    dispersion: Boolean = false,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        lens(height.toPx(), amount.toPx(), chromaticAberration = dispersion)
    }
}

/** Frosted, refractive panel used by the Now Playing dock. */
internal fun Modifier.liquidGlassDock(
    backdrop: Backdrop,
    shape: Shape = RoundedCornerShape(30.dp),
    forceDark: Boolean = false,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(2.5f.dp.toPx())
        lensIfSupported(18.dp, 34.dp)
    },
    highlight = { Highlight(width = 0.8f.dp, alpha = 0.82f) },
    shadow = {
        Shadow(
            radius = 26.dp,
            offset = DpOffset(0.dp, 9.dp),
            color = Color.Black.copy(alpha = if (isLightTheme && !forceDark) 0.16f else 0.38f),
        )
    },
    onDrawSurface = {
        drawRect(
            when {
                isLightTheme && !forceDark -> Color(0x80FFFFFF)
                forceDark -> Color(0x80121418)
                isOceanTheme -> Color(0x52051A24)
                else -> Color(0x73121418)
            },
        )
    },
)

/** Floating glass capsule used by the mini player. */
internal fun Modifier.liquidGlassBar(
    backdrop: Backdrop,
    shape: Shape = RoundedCornerShape(30.dp),
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(18f.dp.toPx())
        lensIfSupported(16.dp, 30.dp, dispersion = true)
    },
    highlight = { Highlight(width = 0.9f.dp, alpha = 0.88f) },
    shadow = {
        Shadow(
            radius = 24.dp,
            offset = DpOffset(0.dp, 8.dp),
            color = Color.Black.copy(alpha = if (isLightTheme) 0.16f else 0.42f),
        )
    },
    // Text rows scroll right behind this bar, so use a denser ink tint than
    // the Now Playing dock; it keeps the glass rim/refraction while avoiding
    // ghosted titles underneath the mini player.
    onDrawSurface = {
        drawRect(
            when {
                isLightTheme -> Color(0xFAFFFFFF)
                isOceanTheme -> Color(0xF5081A22)
                else -> Color(0xF5121118)
            },
        )
    },
)

/** Small glass chip, e.g. the source pill in Now Playing. */
internal fun Modifier.liquidGlassPill(
    backdrop: Backdrop,
    shape: Shape = RoundedCornerShape(999.dp),
    surface: Color? = null,
    forceDark: Boolean = false,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(1.5f.dp.toPx())
        lensIfSupported(10.dp, 18.dp)
    },
    highlight = { Highlight(width = 0.6f.dp, alpha = 0.68f) },
    shadow = {
        Shadow(
            radius = 12.dp,
            offset = DpOffset(0.dp, 4.dp),
            color = Color.Black.copy(alpha = if (isLightTheme && !forceDark) 0.14f else 0.28f),
        )
    },
    onDrawSurface = {
        drawRect(
            surface ?: when {
                isLightTheme && !forceDark -> Color(0x99FFFFFF)
                forceDark -> Color(0x8C121216)
                isOceanTheme -> Color(0x8C08212B)
                else -> Color.Black.copy(alpha = 0.18f)
            },
        )
    },
)

/** Round glass button / slider thumb with a slight dispersion lens. */
internal fun Modifier.liquidGlassOrb(
    backdrop: Backdrop,
    surface: Color? = null,
    shape: Shape = CircleShape,
    dispersion: Boolean = true,
    forceDark: Boolean = false,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(1.5f.dp.toPx())
        lensIfSupported(10.dp, 22.dp, dispersion = dispersion)
    },
    highlight = { Highlight(width = 0.8f.dp, alpha = 0.86f) },
    shadow = {
        Shadow(
            radius = 14.dp,
            offset = DpOffset(0.dp, 5.dp),
            color = Color.Black.copy(alpha = if (isLightTheme && !forceDark) 0.16f else 0.34f),
        )
    },
    onDrawSurface = {
        drawRect(
            surface ?: if (isLightTheme && !forceDark) Color.White.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.10f),
        )
    },
)

/** Thin glass slider track. */
internal fun Modifier.liquidGlassTrack(
    backdrop: Backdrop,
    surface: Color? = null,
    forceDark: Boolean = false,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { RoundedCornerShape(999.dp) },
    effects = {
        vibrancy()
        blur(2f.dp.toPx())
        lensIfSupported(5.dp, 14.dp)
    },
    highlight = { Highlight(width = 0.5f.dp, alpha = 0.55f) },
    shadow = {
        Shadow(
            radius = 8.dp,
            offset = DpOffset(0.dp, 3.dp),
            color = Color.Black.copy(alpha = if (isLightTheme && !forceDark) 0.12f else 0.25f),
        )
    },
    onDrawSurface = {
        drawRect(
            surface ?: if (isLightTheme && !forceDark) Color.White.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.14f),
        )
    },
)

@Composable
internal fun LiquidGlassIconButton(
    backdrop: Backdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    surface: Color? = null,
    forceDark: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .liquidGlassOrb(backdrop = backdrop, surface = surface, forceDark = forceDark)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Floating bottom mini player with real backdrop blur + refraction over the
 * scrolling library, album list or cover/lyrics layer behind it.
 */
@Composable
internal fun LiquidGlassMiniPlayer(
    state: PlayerSnapshot,
    backdrop: Backdrop,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction = if (state.duration > 0L) {
        (state.currentTime.toFloat() / state.duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassBar(backdrop = backdrop)
            .clip(RoundedCornerShape(30.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Hairline),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(max(fraction, 0.015f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(Accent, AccentEnd))),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(
                model = state.artworkUrl,
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(13.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    state.title.orEmpty(),
                    color = Warm,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    state.artist.orEmpty(),
                    color = Warm.copy(alpha = 0.64f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .liquidGlassOrb(backdrop = backdrop, surface = Accent.copy(alpha = 0.90f))
                    .clip(CircleShape)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                if (state.buffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(19.dp),
                        color = OnAccent,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        tint = OnAccent,
                        modifier = Modifier.size(25.dp),
                    )
                }
            }
        }
    }
}
