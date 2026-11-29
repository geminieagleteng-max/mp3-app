package com.muji.mp3player.model

data class AudioTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val filePath: String,
    val sizeBytes: Long,
    val addedAt: Long
)

data class VideoPreview(
    val id: String,
    val title: String,
    val uploader: String,
    val durationSeconds: Long,
    val thumbnailUrl: String
)
