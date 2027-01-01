package com.mcloudmusic.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File

internal const val QUARK_COVER_PREFIX = "quark-cover://"

/** The in-app brand mark: a small amber vinyl record with a soft glow. */
@Composable
internal fun BrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2f
        val c = center
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Accent.copy(alpha = 0.28f), Color.Transparent),
                center = c,
                radius = radius * 1.18f,
            ),
            radius = radius * 1.18f,
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFE2B4), Accent, Color(0xFFE8674F)),
                start = Offset(c.x - radius * 0.75f, c.y - radius * 0.8f),
                end = Offset(c.x + radius * 0.8f, c.y + radius * 0.8f),
            ),
            radius = radius * 0.86f,
        )
        drawCircle(
            color = Color(0xFF1A0E0A).copy(alpha = 0.20f),
            radius = radius * 0.62f,
            style = Stroke(width = radius * 0.055f),
        )
        drawCircle(
            color = Color(0xFF1A0E0A).copy(alpha = 0.28f),
            radius = radius * 0.44f,
            style = Stroke(width = radius * 0.055f),
        )
        drawCircle(color = Color(0xFF160E10), radius = radius * 0.28f)
        drawCircle(color = Color(0xFFFFE0A8), radius = radius * 0.09f)
        drawArc(
            color = Color.White.copy(alpha = 0.58f),
            startAngle = 205f,
            sweepAngle = 62f,
            useCenter = false,
            topLeft = Offset(c.x - radius * 0.78f, c.y - radius * 0.78f),
            size = Size(radius * 1.56f, radius * 1.56f),
            style = Stroke(width = radius * 0.095f, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun ArtworkFallback(modifier: Modifier, shape: RoundedCornerShape) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF3A2A25), Color(0xFF201A1E), Color(0xFF121116)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Album,
            contentDescription = null,
            tint = Accent.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxSize(0.42f),
        )
    }
}

/**
 * Renders either a normal remote artwork URL (Navidrome via BFF) or a
 * `quark-cover://<fid>` reference whose bytes are fetched with Quark headers
 * and cached under filesDir. Only visible artwork triggers a download.
 */
@Composable
internal fun Artwork(
    model: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(18.dp),
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    if (model.isNullOrBlank()) {
        ArtworkFallback(modifier, shape)
        return
    }
    if (model.startsWith(QUARK_COVER_PREFIX)) {
        val fid = model.removePrefix(QUARK_COVER_PREFIX).trim().trim('/')
        val file by produceState<File?>(
            initialValue = QuarkAssets.cachedCoverFile(context, fid),
            key1 = fid,
        ) {
            value = QuarkAssets.coverFile(context, fid)
        }
        val loaded = file
        if (loaded != null) {
            AsyncImage(
                model = loaded,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier.clip(shape),
            )
        } else {
            ArtworkFallback(modifier, shape)
        }
        return
    }
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier.clip(shape),
    )
}
