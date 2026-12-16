package com.cdm.player.engine

import android.content.Context
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.google.android.gms.common.images.WebImage
import android.net.Uri

/** Chromecast options provider (referenced from AndroidManifest meta-data). */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions {
        val mediaOptions = CastMediaOptions.Builder()
            .setNotificationOptions(null)
            .build()
        return CastOptions.Builder()
            .setReceiverApplicationId(com.google.android.gms.cast.CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .setCastMediaOptions(mediaOptions)
            .build()
    }

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

object CastHelper {

    fun hasSession(context: Context): Boolean = runCatching {
        CastContext.getSharedInstance(context).sessionManager.currentCastSession != null
    }.getOrDefault(false)

    /**
     * Send an http(s) stream to the connected Chromecast. Local files cannot
     * be cast directly (the TV cannot read the phone storage); the UI tells
     * the user that instead of pretending.
     */
    fun castUrl(context: Context, url: String, title: String, positionMs: Long): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        if (url.contains("127.0.0.1")) return false
        return runCatching {
            val session = CastContext.getSharedInstance(context)
                .sessionManager.currentCastSession ?: return false
            val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
                putString(MediaMetadata.KEY_TITLE, title)
            }
            val mime = when {
                url.contains(".m3u8", ignoreCase = true) -> "application/x-mpegURL"
                url.contains(".mpd", ignoreCase = true) -> "application/dash+xml"
                url.contains(".mkv", ignoreCase = true) -> "video/x-matroska"
                url.contains(".webm", ignoreCase = true) -> "video/webm"
                else -> "video/mp4"
            }
            val mediaInfo = MediaInfo.Builder(url)
                .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                .setContentType(mime)
                .setMetadata(metadata)
                .build()
            val request = MediaLoadRequestData.Builder()
                .setMediaInfo(mediaInfo)
                .setAutoplay(true)
                .setCurrentTime(positionMs)
                .build()
            session.remoteMediaClient?.load(request)
            true
        }.getOrDefault(false)
    }
}
