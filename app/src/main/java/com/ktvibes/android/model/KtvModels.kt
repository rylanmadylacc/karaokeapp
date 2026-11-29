package com.ktvibes.android.model

import kotlinx.serialization.Serializable

@Serializable
data class KtvSong(
    val id: String,
    val title: String,
    val artist: String,
    val instrumentalUrl: String,
    val vocalUrl: String,
    val videoUrl: String? = null,
    val lyrics: List<LyricLine> = emptyList()
)

@Serializable
data class LyricLine(
    val startTimeMs: Long,
    val endTimeMs: Long,
    val tokens: List<LyricToken>
)

@Serializable
data class LyricToken(
    val text: String,
    val phonetic: String? = null,
    val startTimeMs: Long,
    val endTimeMs: Long
)

@Serializable
data class QueueRequest(
    val query: String,
    val requestedBy: String = "Guest"
)

@Serializable
data class PlayerStateDto(
    val currentSongTitle: String,
    val isPlaying: Boolean,
    val vocalGuideOn: Boolean,
    val pitchSemitones: Int,
    val queueSize: Int
)
