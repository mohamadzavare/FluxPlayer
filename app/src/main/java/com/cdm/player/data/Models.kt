package com.cdm.player.data

data class VideoItem(
    val id: Long,
    val uri: String,
    val title: String,
    val folder: String,
    val path: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long,
)

data class PlayRequest(
    val uri: String,
    val title: String,
    val playlist: List<VideoItem> = emptyList(),
    val startIndex: Int = 0,
    val isNetwork: Boolean = false,
)

data class RecentItem(
    val uri: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedMs: Long,
)

data class Bookmark(
    val uri: String,
    val title: String,
    val positionMs: Long,
    val label: String,
    val createdMs: Long,
)

data class SavedServer(
    val id: String,
    val name: String,
    val protocol: String, // smb | ftp | webdav
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val path: String,
)

data class NetworkEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
)
