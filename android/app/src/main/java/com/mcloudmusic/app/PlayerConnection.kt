package com.mcloudmusic.app

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

data class PlayerSnapshot(
    val connected: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String? = null,
    val artist: String? = null,
    val artworkUrl: String? = null,
    val currentTime: Long = 0,
    val duration: Long = 0,
    val buffering: Boolean = false,
    val mediaId: String? = null,
    val error: String? = null,
    val connectionError: String? = null,
    val source: String = SOURCE_NAVIDROME,
    val album: String? = null,
    val coverFid: String? = null,
    val lyricsFid: String? = null,
)

/**
 * Activity-side controller for PlaybackService. The service owns the player;
 * this class only sends media items and mirrors state into Compose.
 */
class PlayerConnection(private val context: Context) {
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingPlay: Triple<List<Song>, Int, String>? = null
    private var knownSongs: Map<String, Song> = emptyMap()
    private var lastError: String? = null
    private var lastConnectionError: String? = null
    var onUpdate: ((PlayerSnapshot) -> Unit)? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            onUpdate?.invoke(snapshotOf(player))
        }

        override fun onPlayerError(error: PlaybackException) {
            lastError = buildString {
                append("播放失败：").append(error.errorCodeName)
                error.message?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
            }.take(260)
            controller?.let { onUpdate?.invoke(snapshotOf(it)) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) lastError = null
            controller?.let { onUpdate?.invoke(snapshotOf(it)) }
        }
    }

    fun connect() {
        if (controller != null || future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val pending = MediaController.Builder(context, token).buildAsync()
        future = pending
        pending.addListener(
            {
                if (future !== pending) return@addListener
                try {
                    val connected = pending.get()
                    controller = connected
                    lastConnectionError = null
                    connected.addListener(listener)
                    onUpdate?.invoke(snapshotOf(connected))
                    pendingPlay?.let { pending ->
                        pendingPlay = null
                        play(pending.first, pending.second, pending.third)
                    }
                } catch (e: Exception) {
                    controller = null
                    future = null
                    lastConnectionError = "播放器服务连接失败：${e.message ?: e.javaClass.simpleName}"
                    onUpdate?.invoke(PlayerSnapshot(connectionError = lastConnectionError))
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun disconnect() {
        future?.cancel(true)
        future = null
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        pendingPlay = null
        onUpdate?.invoke(PlayerSnapshot())
    }

    fun play(songs: List<Song>, startIndex: Int, baseUrl: String) {
        if (songs.isEmpty()) return
        lastError = null
        lastConnectionError = null
        val active = controller
        if (active == null) {
            pendingPlay = Triple(songs, startIndex, baseUrl)
            connect()
            return
        }
        val items = songs.map { song ->
            val isQuark = song.source == SOURCE_QUARK
            val metadata = MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artist)
                .setAlbumTitle(song.album)
                .apply {
                    val artwork = if (isQuark) {
                        QuarkAssets.cachedCoverFile(context, song.coverFid)?.let { Uri.fromFile(it).toString() }
                    } else {
                        MCloudApi.coverUrl(baseUrl, song.coverArt, 600)
                    }
                    artwork?.let {
                        setArtworkUri(Uri.parse(it))
                    }
                }
                .build()
            MediaItem.Builder()
                .setMediaId(song.id)
                .setUri(
                    if (isQuark) "quark:///${Uri.encode(song.id)}" else MCloudApi.streamUrl(baseUrl, song.id),
                )
                .setMediaMetadata(metadata)
                .build()
        }
        knownSongs = songs.associateBy { it.id }
        active.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex), 0L)
        active.prepare()
        active.play()
    }

    fun toggle() {
        val active = controller ?: return
        if (active.isPlaying) active.pause() else active.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        val active = controller ?: return
        if (active.currentPosition > 3000L) active.seekTo(0L) else active.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun snapshot(): PlayerSnapshot = controller?.let { snapshotOf(it) } ?: PlayerSnapshot(connectionError = lastConnectionError)

    private fun snapshotOf(player: Player): PlayerSnapshot {
        val metadata = player.currentMediaItem?.mediaMetadata
        val song = knownSongs[player.currentMediaItem?.mediaId]
        val artwork = metadata?.artworkUri?.toString()?.takeIf { it.isNotBlank() }
            ?: song?.takeIf { it.source == SOURCE_QUARK }
                ?.coverFid?.takeIf { it.isNotBlank() }?.let { "quark-cover://$it" }
        return PlayerSnapshot(
            connected = true,
            isPlaying = player.isPlaying,
            title = metadata?.title?.toString(),
            artist = metadata?.artist?.toString(),
            artworkUrl = artwork,
            currentTime = player.currentPosition.coerceAtLeast(0L),
            duration = player.duration.takeIf { it > 0L } ?: 0L,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            mediaId = player.currentMediaItem?.mediaId,
            error = lastError,
            connectionError = lastConnectionError,
            source = song?.source ?: SOURCE_NAVIDROME,
            album = metadata?.albumTitle?.toString() ?: song?.album,
            coverFid = song?.coverFid,
            lyricsFid = song?.lyricsFid,
        )
    }
}
