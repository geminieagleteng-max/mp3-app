package com.muji.mp3player.model

data class AudioTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val filePath: String,
    val coverPath: String? = null,
    val sizeBytes: Long,
    val addedAt: Long,
    val isFavorite: Boolean = false
)

data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<String> = emptyList()
)

data class VideoPreview(
    val id: String,
    val title: String,
    val uploader: String,
    val durationSeconds: Long,
    val thumbnailUrl: String
)
