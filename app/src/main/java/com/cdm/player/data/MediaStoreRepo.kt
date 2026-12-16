package com.cdm.player.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaStoreRepo {

    suspend fun scan(context: Context): List<VideoItem> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
        )
        if (Build.VERSION.SDK_INT >= 29) {
            projection += MediaStore.Video.Media.RELATIVE_PATH
        } else {
            @Suppress("DEPRECATION")
            projection += MediaStore.Video.Media.DATA
        }
        val items = mutableListOf<VideoItem>()
        runCatching {
            context.contentResolver.query(
                collection,
                projection.toTypedArray(),
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                fun idx(name: String) = cursor.getColumnIndex(name)
                val idCol = idx(MediaStore.Video.Media._ID)
                val nameCol = idx(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = idx(MediaStore.Video.Media.DURATION)
                val sizeCol = idx(MediaStore.Video.Media.SIZE)
                val wCol = idx(MediaStore.Video.Media.WIDTH)
                val hCol = idx(MediaStore.Video.Media.HEIGHT)
                val dateCol = idx(MediaStore.Video.Media.DATE_ADDED)
                val bucketCol = idx(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val pathCol = if (Build.VERSION.SDK_INT >= 29) {
                    idx(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    idx(MediaStore.Video.Media.DATA)
                }
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: continue else continue
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                    val rawPath = if (pathCol >= 0) cursor.getString(pathCol) else null
                    val path = when {
                        rawPath.isNullOrBlank() -> name
                        Build.VERSION.SDK_INT >= 29 -> rawPath.trimEnd('/') + "/" + name
                        else -> rawPath
                    }
                    items += VideoItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id).toString(),
                        title = name,
                        folder = bucket?.takeIf { it.isNotBlank() } ?: "حافظه داخلی",
                        path = path,
                        durationMs = if (durCol >= 0) cursor.getLong(durCol) else 0L,
                        sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                        width = if (wCol >= 0) cursor.getInt(wCol) else 0,
                        height = if (hCol >= 0) cursor.getInt(hCol) else 0,
                        dateAddedSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                    )
                }
            }
        }
        items
    }
}
