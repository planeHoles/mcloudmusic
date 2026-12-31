package com.mcloudmusic.app

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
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
)

/**
 * Activity-side controller for PlaybackService. The service owns the player;
 * this class only sends media items and mirrors state into Compose.
 */
class PlayerConnection(private val context: Context) {
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingPlay: Triple<List<Song>, Int, String>? = null
    var onUpdate: ((PlayerSnapshot) -> Unit)? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            onUpdate?.invoke(snapshotOf(player))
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
                    connected.addListener(listener)
                    onUpdate?.invoke(snapshotOf(connected))
                    pendingPlay?.let { pending ->
                        pendingPlay = null
                        play(pending.first, pending.second, pending.third)
                    }
                } catch (_: Exception) {
                    controller = null
                    onUpdate?.invoke(PlayerSnapshot())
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
        val active = controller
        if (active == null) {
            pendingPlay = Triple(songs, startIndex, baseUrl)
            connect()
            return
        }
        val items = songs.map { song ->
            val metadata = MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artist)
                .setAlbumTitle(song.album)
                .apply {
                    MCloudApi.coverUrl(baseUrl, song.coverArt, 600)?.let {
                        setArtworkUri(Uri.parse(it))
                    }
                }
                .build()
            MediaItem.Builder()
                .setMediaId(song.id)
                .setUri(MCloudApi.streamUrl(baseUrl, song.id))
                .setMediaMetadata(metadata)
                .build()
        }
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

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun snapshot(): PlayerSnapshot = controller?.let { snapshotOf(it) } ?: PlayerSnapshot()

    private fun snapshotOf(player: Player): PlayerSnapshot {
        val metadata = player.currentMediaItem?.mediaMetadata
        return PlayerSnapshot(
            connected = true,
            isPlaying = player.isPlaying,
            title = metadata?.title?.toString(),
            artist = metadata?.artist?.toString(),
            artworkUrl = metadata?.artworkUri?.toString(),
            currentTime = player.currentPosition.coerceAtLeast(0L),
            duration = player.duration.takeIf { it > 0L } ?: 0L,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            mediaId = player.currentMediaItem?.mediaId,
        )
    }
}
