
package com.aether.player.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

class AudioPlayer(context: Context) {

    private val player = ExoPlayer.Builder(
        context.applicationContext
    ).build()

    val exoPlayer: ExoPlayer
        get() = player

    fun play(uri: Uri) {
        player.setMediaItem(
            MediaItem.fromUri(uri)
        )
        player.prepare()
        player.play()
    }

    fun playPlaylist(
        uris: List<Uri>,
        startIndex: Int = 0
    ) {
        if (uris.isEmpty()) return

        player.setMediaItems(
            uris.map { MediaItem.fromUri(it) },
            startIndex,
            0L
        )

        player.prepare()
        player.play()
    }

    fun pause() {
        player.pause()
    }

    fun resume() {
        player.play()
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun next() {
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        }
    }

    fun previous() {
        if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else {
            player.seekTo(0)
        }
    }

    fun seekTo(position: Long) {
        player.seekTo(position)
    }

    fun setShuffle(enabled: Boolean) {
        player.shuffleModeEnabled = enabled
    }

    fun setRepeatMode(mode: Int) {
        player.repeatMode = mode
    }

    fun getCurrentPosition(): Long {
        return player.currentPosition
    }

    fun getDuration(): Long {
        return player.duration.coerceAtLeast(0L)
    }

    fun isPlaying(): Boolean {
        return player.isPlaying
    }

    fun addListener(listener: Player.Listener) {
        player.addListener(listener)
    }

    fun removeListener(listener: Player.Listener) {
        player.removeListener(listener)
    }

    fun release() {
        player.release()
    }
}
