package com.ktvibes.android.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.ktvibes.android.model.KtvSong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.pow

class KtvPlayerEngine(context: Context) {

    val instrumentalPlayer: ExoPlayer = ExoPlayer.Builder(context).build()
    private val vocalGuidePlayer: ExoPlayer = ExoPlayer.Builder(context).build()

    private val _vocalGuideEnabled = MutableStateFlow(false)
    val vocalGuideEnabled: StateFlow<Boolean> = _vocalGuideEnabled

    private val _pitchSemitones = MutableStateFlow(0)
    val pitchSemitones: StateFlow<Int> = _pitchSemitones

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    var onSongEnded: (() -> Unit)? = null

    init {
        instrumentalPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onSongEnded?.invoke()
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                _isPlaying.value = playing
            }
        })
    }

    fun loadAndPlay(song: KtvSong) {
        instrumentalPlayer.setMediaItem(MediaItem.fromUri(song.instrumentalUrl))
        vocalGuidePlayer.setMediaItem(MediaItem.fromUri(song.vocalUrl))
        vocalGuidePlayer.volume = if (_vocalGuideEnabled.value) 0.9f else 0f

        instrumentalPlayer.prepare()
        vocalGuidePlayer.prepare()
        play()
    }

    fun play() {
        vocalGuidePlayer.seekTo(instrumentalPlayer.currentPosition)
        instrumentalPlayer.play()
        vocalGuidePlayer.play()
    }

    fun pause() {
        instrumentalPlayer.pause()
        vocalGuidePlayer.pause()
    }

    fun togglePlayPause() {
        if (instrumentalPlayer.isPlaying) pause() else play()
    }

    fun toggleVocalGuide() {
        val next = !_vocalGuideEnabled.value
        _vocalGuideEnabled.value = next
        vocalGuidePlayer.volume = if (next) 0.9f else 0f
    }

    fun changePitch(deltaSemitones: Int) {
        val updated = (_pitchSemitones.value + deltaSemitones).coerceIn(-6, 6)
        _pitchSemitones.value = updated
        val factor = 2.0.pow(updated / 12.0).toFloat()
        val params = PlaybackParameters(1.0f, factor)
        instrumentalPlayer.playbackParameters = params
        vocalGuidePlayer.playbackParameters = params
    }

    fun release() {
        instrumentalPlayer.release()
        vocalGuidePlayer.release()
    }
}
