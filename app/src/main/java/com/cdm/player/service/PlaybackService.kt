package com.cdm.player.service

import android.content.Context
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.cdm.player.engine.DelayAudioProcessor
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Holds the single ExoPlayer shared between the player UI and the
 * background-playback service, so audio keeps playing (with a media
 * notification) when the user leaves the app or goes back home while
 * "پخش در پس‌زمینه" is enabled.
 */
object PlayerHolder {
    @Volatile
    var player: ExoPlayer? = null

    /** Shared audio-delay processor (Bluetooth sync), set from player UI. */
    val delayProcessor = DelayAudioProcessor()

    /**
     * Get the shared player, creating it on first use. Extension renderers
     * are ON so the FFmpeg audio decoder handles AC3/EAC3/DTS/TrueHD tracks
     * that many phones cannot decode natively.
     */
    @androidx.media3.common.util.UnstableApi
    fun getOrCreate(context: Context): ExoPlayer =
        player ?: synchronized(this) {
            player ?: run {
                val appContext = context.applicationContext
                val renderersFactory = object : DefaultRenderersFactory(appContext) {
                    override fun buildAudioSink(
                        context: Context,
                        enableFloatOutput: Boolean,
                        enableAudioTrackPlaybackParams: Boolean,
                    ): AudioSink {
                        return DefaultAudioSink.Builder(context)
                            .setEnableFloatOutput(enableFloatOutput)
                            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                            .setAudioProcessors(arrayOf(delayProcessor, androidx.media3.common.audio.SonicAudioProcessor()))
                            .build()
                    }
                }
                // FFmpeg extension renderers first (AC3/DTS...); if the native
                // decoder fails to load on this device, fall back to the
                // built-in renderers instead of crashing on tap-to-play.
                runCatching {
                    renderersFactory.setExtensionRendererMode(
                        DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                    )
                    ExoPlayer.Builder(appContext, renderersFactory).build()
                }.getOrElse {
                    runCatching {
                        renderersFactory.setExtensionRendererMode(
                            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                        )
                        ExoPlayer.Builder(appContext, renderersFactory).build()
                    }.getOrElse { ExoPlayer.Builder(appContext).build() }
                }
            }.also { player = it }
        }
}

/**
 * MediaSessionService for background audio + media notification.
 *
 * The player itself lives in [PlayerHolder] and is also used by the Compose
 * player screen; this service only attaches a MediaSession to it so the
 * system shows playback controls and keeps the process alive in background.
 * MediaSessionService promotes itself to foreground (with the media
 * notification) while playback is active.
 *
 * Manifest requirements (scaffold): service declared with
 * android:foregroundServiceType="mediaPlayback", exported=true, intent-filter
 * for androidx.media3.session.MediaSessionService, plus permissions
 * FOREGROUND_SERVICE and FOREGROUND_SERVICE_MEDIA_PLAYBACK (API 34+).
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        mediaSession = runCatching {
            MediaSession.Builder(this, PlayerHolder.getOrCreate(this)).build()
        }.getOrNull()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = PlayerHolder.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        // Release only the session; the shared player may still be in use by
        // the UI, so it is intentionally kept in PlayerHolder for reuse.
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        /** Start the service (call while the app is in foreground). */
        fun start(context: Context) {
            runCatching {
                context.startService(Intent(context, PlaybackService::class.java))
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, PlaybackService::class.java))
            }
        }
    }
}
