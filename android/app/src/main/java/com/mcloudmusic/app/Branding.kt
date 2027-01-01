package com.mcloudmusic.app

import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File
import java.net.URLDecoder

internal const val QUARK_COVER_PREFIX = "quark-cover://"

/**
 * App-owned brand mark: "Soft Capsules" in the Dusk palette — warm
 * ivory-to-amber rounded sound bars on a charcoal/espresso gradient.
 */
@Composable
internal fun BrandMark(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.app_mark),
        contentDescription = null,
        modifier = modifier,
    )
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
 * Renders either a normal remote artwork URL or a `quark-cover://<fid>`
 * reference whose bytes are fetched with Quark headers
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
    if (model.startsWith(QUARK_TAG_COVER_PREFIX)) {
        val parts = model.removePrefix(QUARK_TAG_COVER_PREFIX).split('|', limit = 2)
        val albumKey = parts.getOrNull(0)?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        val songId = parts.getOrNull(1)?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        if (albumKey.isNullOrBlank() || songId.isNullOrBlank()) {
            ArtworkFallback(modifier, shape)
            return
        }
        val file by produceState<File?>(
            initialValue = QuarkEmbeddedAssets.cachedAlbumCover(context, albumKey),
            key1 = albumKey,
            key2 = songId,
        ) {
            value = QuarkEmbeddedAssets.albumCoverFile(context, albumKey, songId)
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
