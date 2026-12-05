package com.galaxyvision.os.cinema

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.abs

/**
 * Shared ExoPlayer for windowed cinema, fullscreen cinema and VR. A second muted player for the
 * right eye is created only while VR mode is active (memory!).
 */
class CinemaPlayer(private val ctx: Context) {
    var player: ExoPlayer? = null
        private set
    var rightEye: ExoPlayer? = null
        private set
    var hasMedia by mutableStateOf(false)
    var isPlaying by mutableStateOf(false)
    var positionMs by mutableStateOf(0L)
    var durationMs by mutableStateOf(0L)
    var volume by mutableFloatStateOf(1f)
    var title by mutableStateOf("")
    private var current: Uri? = null
    private var maxHeight = 1080

    private fun make(): ExoPlayer = ExoPlayer.Builder(ctx).build().also { p ->
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSize(Int.MAX_VALUE, maxHeight).build()
    }

    fun ensure(maxVideoHeight: Int): ExoPlayer {
        maxHeight = maxVideoHeight
        player?.let { return it }
        return make().also { p ->
            p.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { this@CinemaPlayer.isPlaying = isPlaying }
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) durationMs = p.duration.takeIf { it != C.TIME_UNSET } ?: 0L
                }
            })
            p.volume = volume
            player = p
            current?.let { p.setMediaItem(MediaItem.fromUri(it)); p.prepare() }
        }
    }

    fun load(uri: Uri, label: String, maxVideoHeight: Int) {
        current = uri; title = label; hasMedia = true
        val p = ensure(maxVideoHeight)
        p.setMediaItem(MediaItem.fromUri(uri)); p.prepare(); p.playWhenReady = true
        rightEye?.let { it.setMediaItem(MediaItem.fromUri(uri)); it.prepare(); it.playWhenReady = true }
    }

    fun togglePlay() { player?.let { it.playWhenReady = !it.isPlaying } }
    fun seekTo(ms: Long) { player?.seekTo(ms) }
    fun seekBy(ms: Long) { player?.let { it.seekTo((it.currentPosition + ms).coerceIn(0L, durationMs.coerceAtLeast(0L))) } }
    fun setVol(v: Float) { volume = v.coerceIn(0f, 1f); player?.volume = volume }

    /** Call periodically (e.g. 4×/s) from UI to refresh position and keep the VR eye in sync. */
    fun poll() {
        val p = player ?: return
        positionMs = p.currentPosition
        durationMs = p.duration.takeIf { it != C.TIME_UNSET } ?: durationMs
        rightEye?.let { r ->
            r.playWhenReady = p.playWhenReady
            if (abs(r.currentPosition - p.currentPosition) > 120) r.seekTo(p.currentPosition)
        }
    }

    fun enableRightEye() {
        if (rightEye != null) return
        rightEye = make().also { r ->
            r.volume = 0f
            current?.let { r.setMediaItem(MediaItem.fromUri(it)); r.prepare() }
            player?.let { r.seekTo(it.currentPosition); r.playWhenReady = it.playWhenReady }
        }
    }
    fun disableRightEye() { rightEye?.release(); rightEye = null }

    fun pause() { player?.playWhenReady = false }
    fun release() { disableRightEye(); player?.release(); player = null; isPlaying = false }
}
