package com.cdm.player.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Rational
import android.util.TypedValue
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.cdm.player.data.AppSettings
import com.cdm.player.data.PlayRequest
import com.cdm.player.data.Prefs
import com.cdm.player.service.PlaybackService
import com.cdm.player.engine.AudioFx
import com.cdm.player.engine.CastHelper
import com.cdm.player.engine.SubtitleSearch
import com.cdm.player.service.PlayerHolder
import com.cdm.player.ui.theme.CdmColors
import com.cdm.player.ui.theme.LocalAccent
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Bridge between MainActivity and the player: PiP entry, playing state and
 * PiP mode, without passing activity callbacks through composition.
 */
object PlayerState {
    @Volatile
    var isPlaying: Boolean = false

    @Volatile
    var enterPip: (() -> Unit)? = null

    @Volatile
    var videoWidth: Int = 0

    @Volatile
    var videoHeight: Int = 0

    /** True while the activity is in picture-in-picture (controls hidden). */
    var inPip by mutableStateOf(false)
}

private data class SubCue(val startMs: Long, val endMs: Long, val text: String)

private enum class AspectMode(val label: String) {
    Fit("برازش"),
    Crop("برش"),
    Ratio169("۱۶:۹"),
    Ratio43("۴:۳"),
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun parseSubtitleColor(value: String): Color = when (value.trim()) {
    "سفید" -> Color.White
    "زرد" -> Color(0xFFFFEB3B)
    "سبز" -> Color(0xFF69F0AE)
    else -> runCatching { Color(android.graphics.Color.parseColor(value.trim())) }
        .getOrDefault(Color.White)
}

private fun parseTimecode(raw: String): Long {
    // 00:01:23,456  or  00:01:23.456  or  01:23.456
    val cleaned = raw.trim().replace(',', '.')
    val parts = cleaned.split(':')
    return try {
        when (parts.size) {
            3 -> {
                val h = parts[0].toLong()
                val m = parts[1].toLong()
                val s = parts[2].toDouble()
                ((h * 3600 + m * 60) * 1000 + (s * 1000).toLong())
            }
            2 -> {
                val m = parts[0].toLong()
                val s = parts[1].toDouble()
                (m * 60 * 1000 + (s * 1000).toLong())
            }
            else -> 0L
        }
    } catch (e: Exception) {
        0L
    }
}

private fun stripSubtitleTags(text: String): String =
    text.replace(Regex("<[^>]+>"), "")
        .replace(Regex("\\{[^}]+}"), "")
        .trim()

/** Parse SRT or WebVTT content into cues for custom rendering + sync offset. */
private fun parseSrtVtt(content: String): List<SubCue> {
    val cues = mutableListOf<SubCue>()
    val blocks = content.replace("\r\n", "\n").split(Regex("\n\\s*\n"))
    for (block in blocks) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val timeIdx = lines.indexOfFirst { it.contains("-->") }
        if (timeIdx < 0) continue
        val times = lines[timeIdx].split("-->")
        if (times.size < 2) continue
        val start = parseTimecode(times[0])
        val end = parseTimecode(times[1].trim().split(' ').first())
        val text = stripSubtitleTags(lines.drop(timeIdx + 1).joinToString("\n"))
        if (text.isNotEmpty() && end > start) cues.add(SubCue(start, end, text))
    }
    return cues.sortedBy { it.startMs }
}

@OptIn(UnstableApi::class, ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    request: PlayRequest,
    settings: AppSettings,
    prefs: Prefs,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    val player = remember { PlayerHolder.getOrCreate(context) }

    var controlsVisible by remember { mutableStateOf(true) }
    var controlsTick by remember { mutableIntStateOf(0) }
    var locked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var currentIndex by remember { mutableIntStateOf(request.startIndex) }
    var currentTitle by remember { mutableStateOf(request.title) }
    var speed by remember { mutableFloatStateOf(1f) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var aspectMode by remember { mutableStateOf(AspectMode.Fit) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var scrubbing by remember { mutableStateOf<Long?>(null) }
    var seekSettleUntilMs by remember { mutableLongStateOf(0L) }

    var showSpeedMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showOnlineSubDialog by remember { mutableStateOf(false) }
    var showAudioFxDialog by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showTrimDialog by remember { mutableStateOf(false) }
    var nightMode by remember(settings.nightMode) { mutableStateOf(settings.nightMode) }
    var downloadingFaSub by remember { mutableStateOf(false) }
    var childLocked by remember { mutableStateOf(false) }
    var sleepMinutes by remember { mutableStateOf<Int?>(null) }
    var sleepDeadlineMs by remember { mutableLongStateOf(0L) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var zoomOffset by remember { mutableStateOf(Offset.Zero) }

    var abStartMs by remember { mutableLongStateOf(-1L) }
    var abEndMs by remember { mutableLongStateOf(-1L) }

    var externalCues by remember { mutableStateOf<List<SubCue>>(emptyList()) }
    var externalSubName by remember { mutableStateOf<String?>(null) }
    var subtitleOffsetMs by remember { mutableLongStateOf(0L) }

    var gestureText by remember { mutableStateOf<String?>(null) }
    var gestureIcon by remember { mutableStateOf<ImageVector?>(null) }
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var doubleTapSide by remember { mutableStateOf<Int?>(null) } // -1 back, +1 forward

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    val playlist = request.playlist
    fun uriAt(index: Int): String =
        playlist.getOrNull(index)?.uri ?: request.uri
    fun titleAt(index: Int): String =
        playlist.getOrNull(index)?.title ?: request.title

    // Smart auto-rotation: player follows the phone via sensor (even if the
    // system auto-rotate lock is on, like MX Player). Rotate button cycles
    // auto -> lock landscape -> lock portrait -> auto.
    var orientationMode by remember { mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR) }
    fun cycleOrientation() {
        orientationMode = when (orientationMode) {
            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR ->
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE ->
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
        activity?.requestedOrientation = orientationMode
        val label = when (orientationMode) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE -> "چرخش: قفل افقی"
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT -> "چرخش: قفل عمودی"
            else -> "چرخش: خودکار"
        }
        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    }

    fun savePositionNow() {
        val pos = player.currentPosition
        val dur = player.duration.takeIf { it > 0 } ?: durationMs
        val uri = uriAt(player.currentMediaItemIndex)
        val title = titleAt(player.currentMediaItemIndex)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            prefs.savePosition(uri, title, pos, dur)
            prefs.addRecent(uri, title, pos, dur)
        }
    }

    // ------------------------------------------------------------ setup
    LaunchedEffect(request) {
        errorMessage = null
        externalCues = emptyList()
        externalSubName = null
        subtitleOffsetMs = 0L
        abStartMs = -1L
        abEndMs = -1L
        speed = 1f
        player.setPlaybackSpeed(1f)
        player.repeatMode = Player.REPEAT_MODE_OFF
        repeatMode = Player.REPEAT_MODE_OFF

        val items = if (playlist.isNotEmpty()) {
            playlist.map { MediaItem.fromUri(it.uri) }
        } else {
            listOf(MediaItem.fromUri(request.uri))
        }
        val startIndex = request.startIndex.coerceIn(0, items.lastIndex)
        val started = runCatching {
            player.setMediaItems(items, startIndex, 0L)
            player.prepare()
        }
        if (started.isFailure) {
            errorMessage = "پخش این ویدیو شروع نشد؛ یک بار دیگر تلاش کنید."
            controlsVisible = true
            return@LaunchedEffect
        }

        if (settings.resumeEnabled) {
            val saved = runCatching { prefs.positionFor(uriAt(startIndex)) }.getOrDefault(0L)
            val knownDuration = playlist.getOrNull(startIndex)?.durationMs ?: 0L
            if (saved > 5_000L && (knownDuration <= 0L || saved < knownDuration - 10_000L)) {
                player.seekTo(startIndex, saved)
                positionMs = saved
            }
        }
        PlayerHolder.delayProcessor.delayMs = settings.audioDelayMs
        runCatching { AudioFx.attach(player.audioSessionId) }
        AudioFx.setBoostPercent(settings.volumeBoostPercent)
        AudioFx.setEqualizerEnabled(settings.equalizerEnabled)
        scope.launch {
            val bands = runCatching { prefs.equalizerBands() }.getOrDefault(emptyList())
            if (bands.isNotEmpty()) {
                bands.forEachIndexed { index, level -> AudioFx.setBandLevel(index, level) }
            } else if (settings.equalizerPreset != "flat") {
                AudioFx.applyPreset(settings.equalizerPreset)
            }
        }
        runCatching { player.play() }
        scope.launch {
            prefs.addRecent(uriAt(startIndex), titleAt(startIndex), player.currentPosition, 0L)
        }
        if (settings.backgroundPlay) PlaybackService.start(context)
    }

    // ------------------------------------------------------------ listener
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                PlayerState.isPlaying = playing
                if (!playing) savePositionNow()
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED) controlsVisible = true
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentIndex = player.currentMediaItemIndex
                currentTitle = titleAt(currentIndex)
                abStartMs = -1L
                abEndMs = -1L
                scope.launch {
                    prefs.addRecent(uriAt(currentIndex), currentTitle, 0L, 0L)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    PlayerState.videoWidth = videoSize.width
                    PlayerState.videoHeight = videoSize.height
                }
                // Auto frame-rate matching (Android TV / 120Hz panels):
                // ask the surface to switch to the video frame rate.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val fps = player.videoFormat?.frameRate ?: 0f
                    val surface = (playerViewRef?.videoSurfaceView as? SurfaceView)
                        ?.holder?.surface
                    if (fps > 0f && surface != null && surface.isValid) {
                        runCatching {
                            surface.setFrameRate(
                                fps,
                                android.view.Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                            )
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMessage = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                        "اتصال شبکه برقرار نشد؛ اینترنت را بررسی کنید."
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                        "فایل پیدا نشد؛ شاید حذف یا جابه‌جا شده باشد."
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FAILED ->
                        "رمزگشایی این ویدیو روی گوشی ممکن نشد (فرمت پشتیبانی نمی‌شود)."
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
                        "فایل یا لینک ویدیو معتبر نیست."
                    else -> "پخش ویدیو با خطا روبه‌رو شد."
                }
                controlsVisible = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // ------------------------------------------------- position ticker
    LaunchedEffect(player) {
        var ticks = 0
        while (true) {
            delay(250)
            if (scrubbing == null && System.currentTimeMillis() >= seekSettleUntilMs) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
            }
            durationMs = player.duration.takeIf { it > 0 } ?: durationMs
            bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
            currentIndex = player.currentMediaItemIndex
            isPlaying = player.isPlaying
            // A-B repeat
            if (abStartMs >= 0 && abEndMs > abStartMs && player.currentPosition >= abEndMs) {
                player.seekTo(abStartMs)
            }
            ticks++
            if (ticks % 20 == 0 && player.isPlaying) savePositionNow() // every ~5s
        }
    }

    // ------------------------------------------------------- auto-hide
    LaunchedEffect(controlsVisible, controlsTick, isPlaying, locked, scrubbing, showAudioDialog, showSubtitleDialog, showInfoDialog) {
        if (controlsVisible && isPlaying && !locked && scrubbing == null &&
            !showAudioDialog && !showSubtitleDialog && !showInfoDialog
        ) {
            delay(3_000)
            controlsVisible = false
        }
    }

    // Sleep timer with gentle fade-out in the last 10 seconds.
    LaunchedEffect(sleepDeadlineMs) {
        if (sleepDeadlineMs <= 0L) return@LaunchedEffect
        while (true) {
            val remaining = sleepDeadlineMs - System.currentTimeMillis()
            if (remaining <= 0L) {
                player.pause()
                player.volume = 1f
                sleepMinutes = null
                sleepDeadlineMs = 0L
                Toast.makeText(context, "تایمر خواب: پخش متوقف شد", Toast.LENGTH_LONG).show()
                break
            }
            if (remaining < 10_000L) {
                player.volume = (remaining / 10_000f).coerceIn(0.05f, 1f)
            }
            delay(500)
        }
    }

    LaunchedEffect(gestureText) {
        if (gestureText != null) {
            delay(900)
            gestureText = null
            gestureIcon = null
        }
    }
    LaunchedEffect(doubleTapSide) {
        if (doubleTapSide != null) {
            delay(650)
            doubleTapSide = null
        }
    }

    // ------------------------------------------- immersive / keep awake / PiP
    DisposableEffect(activity) {
        val window = activity?.window
        // Follow phone rotation while playing; restore previous on exit.
        val previousOrientation =
            activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        PlayerState.enterPip = {
            val act = activity
            if (act != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val w = PlayerState.videoWidth
                val h = PlayerState.videoHeight
                val ratio = if (w > 0 && h > 0) {
                    val r = w.toFloat() / h.toFloat()
                    if (r in 0.42f..2.39f) Rational((r * 100).toInt(), 100)
                    else Rational(16, 9)
                } else Rational(16, 9)
                runCatching {
                    act.enterPictureInPictureMode(
                        PictureInPictureParams.Builder().setAspectRatio(ratio).build()
                    )
                }
            }
        }

        onDispose {
            PlayerState.enterPip = null
            PlayerState.isPlaying = player.isPlaying && settings.backgroundPlay
            savePositionNow()
            if (!settings.backgroundPlay) {
                player.pause()
            }
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = previousOrientation
            // Restore window brightness if gestures changed it.
            window?.let {
                val attrs = it.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                it.attributes = attrs
            }
        }
    }

    // ------------------------------------------------ external subtitles
    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = withContext(Dispatchers.IO) {
                var display: String? = null
                runCatching {
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) display = cursor.getString(idx)
                    }
                }
                display ?: uri.lastPathSegment ?: "زیرنویس"
            }
            val ext = name.substringAfterLast('.', "").lowercase()
            when (ext) {
                "srt", "vtt" -> {
                    val content = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)
                                ?.bufferedReader(Charsets.UTF_8)?.readText()
                        }.getOrNull()
                    }
                    val cues = content?.let { parseSrtVtt(it) }.orEmpty()
                    if (cues.isEmpty()) {
                        Toast.makeText(context, "زیرنویس خوانده نشد", Toast.LENGTH_SHORT).show()
                    } else {
                        externalCues = cues
                        externalSubName = name
                        // Custom rendering replaces the embedded text track.
                        player.trackSelectionParameters = player.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .build()
                        Toast.makeText(context, "زیرنویس اضافه شد: $name", Toast.LENGTH_SHORT).show()
                    }
                }
                "ass", "ssa" -> {
                    // ASS styling is rendered natively by ExoPlayer.
                    externalCues = emptyList()
                    externalSubName = name
                    val index = player.currentMediaItemIndex
                    val pos = player.currentPosition
                    val wasPlaying = player.isPlaying
                    val subtitle = MediaItem.SubtitleConfiguration.Builder(uri)
                        .setMimeType(MimeTypes.TEXT_SSA)
                        .setLanguage("fa")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                    val newItem = MediaItem.Builder()
                        .setUri(uriAt(index))
                        .setSubtitleConfigurations(listOf(subtitle))
                        .build()
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .build()
                    player.replaceMediaItem(index, newItem)
                    player.seekTo(index, pos)
                    if (wasPlaying) player.play()
                    Toast.makeText(context, "زیرنویس اضافه شد: $name", Toast.LENGTH_SHORT).show()
                }
                else -> Toast.makeText(
                    context,
                    "فقط زیرنویس SRT، VTT یا ASS پشتیبانی می‌شود",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    // One-tap Persian subtitle: search OpenSubtitles (fa), download the
    // most-downloaded SRT and attach it; fall back to the manual dialog.
    fun downloadPersianSubtitle() {
        if (downloadingFaSub) return
        downloadingFaSub = true
        Toast.makeText(context, "در حال جستجوی زیرنویس فارسی…", Toast.LENGTH_SHORT).show()
        scope.launch {
            val result = runCatching {
                val results = SubtitleSearch.search(currentTitle, "fa")
                val best = results.firstOrNull()
                    ?: throw IllegalStateException("زیرنویس فارسی برای این ویدیو پیدا نشد")
                SubtitleSearch.download(best, context.cacheDir)
            }
            downloadingFaSub = false
            result.onSuccess { file ->
                val content = withContext(Dispatchers.IO) {
                    runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
                }
                val cues = content?.let { parseSrtVtt(it) }.orEmpty()
                if (cues.isEmpty()) {
                    Toast.makeText(context, "زیرنویس فارسی خوانده نشد", Toast.LENGTH_LONG).show()
                } else {
                    externalCues = cues
                    externalSubName = file.name
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                    Toast.makeText(context, "زیرنویس فارسی اضافه شد", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { e ->
                Toast.makeText(
                    context,
                    e.message ?: "دانلود زیرنویس فارسی ناموفق بود",
                    Toast.LENGTH_LONG,
                ).show()
                showOnlineSubDialog = true
            }
        }
    }

    fun toggleNightMode() {
        nightMode = !nightMode
        scope.launch { prefs.setNightMode(nightMode) }
        Toast.makeText(
            context,
            if (nightMode) "حالت شب روشن شد" else "حالت شب خاموش شد",
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun takeScreenshot() {
        val view = playerViewRef
        if (view == null) {
            Toast.makeText(context, "اسکرین‌شات ممکن نشد", Toast.LENGTH_SHORT).show()
            return
        }
        val surfaceView = view.videoSurfaceView as? SurfaceView
        val textureView = view.videoSurfaceView as? TextureView
        when {
            textureView != null -> {
                val bmp = textureView.bitmap
                if (bmp != null) saveScreenshot(context, bmp, scope)
                else Toast.makeText(context, "اسکرین‌شات ممکن نشد", Toast.LENGTH_SHORT).show()
            }
            surfaceView != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N -> {
                val w = surfaceView.width.coerceAtLeast(1)
                val h = surfaceView.height.coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                runCatching {
                    PixelCopy.request(
                        surfaceView.holder.surface,
                        bmp,
                        { result ->
                            if (result == PixelCopy.SUCCESS) {
                                saveScreenshot(context, bmp, scope)
                            } else {
                                Toast.makeText(context, "اسکرین‌شات ممکن نشد", Toast.LENGTH_SHORT).show()
                            }
                        },
                        Handler(Looper.getMainLooper()),
                    )
                }.onFailure {
                    Toast.makeText(context, "اسکرین‌شات ممکن نشد", Toast.LENGTH_SHORT).show()
                }
            }
            else -> Toast.makeText(context, "اسکرین‌شات روی این گوشی ممکن نشد", Toast.LENGTH_SHORT).show()
        }
    }

    // ------------------------------------------------------------------ UI
    val inPip = PlayerState.inPip
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Video surface
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = zoomOffset.x
                    translationY = zoomOffset.y
                },
            contentAlignment = Alignment.Center,
        ) {
            val videoModifier = when (aspectMode) {
                AspectMode.Fit, AspectMode.Crop -> Modifier.fillMaxSize()
                AspectMode.Ratio169 -> Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                AspectMode.Ratio43 -> Modifier.fillMaxWidth().aspectRatio(4f / 3f)
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        this.player = PlayerHolder.getOrCreate(ctx)
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        playerViewRef = this
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    view.resizeMode = when (aspectMode) {
                        AspectMode.Fit -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        AspectMode.Crop -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectMode.Ratio169, AspectMode.Ratio43 ->
                            AspectRatioFrameLayout.RESIZE_MODE_FILL
                    }
                    // Embedded-subtitle style from settings.
                    view.subtitleView?.let { subtitleView ->
                        val fg = runCatching {
                            android.graphics.Color.parseColor(
                                when (settings.subtitleColor.trim()) {
                                    "سفید" -> "#FFFFFF"
                                    "زرد" -> "#FFEB3B"
                                    "سبز" -> "#69F0AE"
                                    else -> settings.subtitleColor.trim().ifBlank { "#FFFFFF" }
                                }
                            )
                        }.getOrDefault(android.graphics.Color.WHITE)
                        val bg = if (settings.subtitleBackground) {
                            android.graphics.Color.argb(160, 0, 0, 0)
                        } else {
                            android.graphics.Color.TRANSPARENT
                        }
                        subtitleView.setStyle(
                            CaptionStyleCompat(
                                fg,
                                bg,
                                android.graphics.Color.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                android.graphics.Color.BLACK,
                                null,
                            )
                        )
                        subtitleView.setFixedTextSize(
                            TypedValue.COMPLEX_UNIT_SP,
                            settings.subtitleSizeSp.toFloat(),
                        )
                        subtitleView.setBottomPaddingFraction(
                            (settings.subtitleBottomPaddingDp / 600f).coerceIn(0f, 0.4f)
                        )
                    }
                },
                modifier = videoModifier,
            )
        }

        // Gesture layer (below controls)
        if (!inPip) {
            GestureLayer(
                gesturesEnabled = settings.gesturesEnabled && !locked && !childLocked,
                locked = locked || childLocked,
                activity = activity,
                durationMs = durationMs,
                currentPosition = { player.currentPosition },
                onTap = {
                    if (!locked) {
                        controlsVisible = !controlsVisible
                        controlsTick++
                    }
                },
                onPinch = { zoomChange, panChange ->
                    zoomScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                    zoomOffset = if (zoomScale > 1f) zoomOffset + panChange else Offset.Zero
                },
                onPinchEnd = {
                    if (zoomScale <= 1.01f) {
                        zoomScale = 1f
                        zoomOffset = Offset.Zero
                    }
                },
                onDoubleTapSeek = { forward ->
                    val delta = if (forward) 10_000L else -10_000L
                    val target = (player.currentPosition + delta)
                        .coerceIn(0L, durationMs.takeIf { it > 1_000L }?.minus(500L) ?: Long.MAX_VALUE)
                    player.seekTo(target)
                    positionMs = target
                    doubleTapSide = if (forward) 1 else -1
                    controlsVisible = true
                    controlsTick++
                },
                onSeekPreview = { preview -> seekPreviewMs = preview },
                onSeekCommit = { rawTarget ->
                    val target = if (durationMs > 1_000L) {
                        rawTarget.coerceIn(0L, durationMs - 500L)
                    } else rawTarget.coerceAtLeast(0L)
                    player.seekTo(target)
                    positionMs = target
                    seekSettleUntilMs = System.currentTimeMillis() + 1_200L
                    seekPreviewMs = null
                    controlsTick++
                },
                onIndicator = { text, icon ->
                    gestureText = text
                    gestureIcon = icon
                },
            )
        }

        // Night eye-care: warm filter over the video (below controls).
        if (nightMode) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color(0xFFFF8C1A).copy(alpha = 0.13f)),
            )
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.07f)),
            )
        }

        // Child lock: blocks every control; unlock needs a 3-second hold.
        if (childLocked && !inPip) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Transparent)
                    .pointerInput(Unit) {
                        detectTapGestures { /* swallow touches */ }
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                var holding by remember { mutableStateOf(false) }
                LaunchedEffect(holding) {
                    if (holding) {
                        delay(3_000)
                        if (holding) {
                            childLocked = false
                            controlsVisible = true
                            Toast.makeText(context, "قفل کودک باز شد", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                Box(
                    Modifier.padding(bottom = 36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    holding = true
                                    tryAwaitRelease()
                                    holding = false
                                }
                            )
                        }
                        .padding(horizontal = 22.dp, vertical = 13.dp),
                ) {
                    Text(
                        "قفل کودک — برای باز کردن نگه دارید",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        // Custom external subtitle (SRT/VTT) with sync offset
        if (externalCues.isNotEmpty()) {
            val t = positionMs - subtitleOffsetMs
            val cue = externalCues.firstOrNull { t in it.startMs..it.endMs }
            if (cue != null) {
                Box(
                    Modifier.fillMaxSize()
                        .padding(
                            start = 24.dp,
                            end = 24.dp,
                            bottom = (settings.subtitleBottomPaddingDp + 28).dp,
                        ),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Text(
                        cue.text,
                        color = parseSubtitleColor(settings.subtitleColor),
                        fontSize = settings.subtitleSizeSp.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            shadow = Shadow(Color.Black, Offset(1.5f, 1.5f), 4f)
                        ),
                        modifier = if (settings.subtitleBackground) {
                            Modifier.clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        } else Modifier,
                    )
                }
            }
        }

        // Buffering spinner
        if (buffering && errorMessage == null) {
            CircularProgressIndicator(
                color = accent.primary,
                modifier = Modifier.align(Alignment.Center).size(54.dp),
            )
        }

        // Double-tap seek indicator
        doubleTapSide?.let { side ->
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = if (side > 0) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Column(
                    Modifier.padding(horizontal = 44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        if (side > 0) Icons.Filled.Forward10 else Icons.Filled.Replay10,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                    Text(faNum("10"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Gesture indicator (brightness / volume / seek preview)
        val indicatorText = seekPreviewMs?.let { preview ->
            "${formatDuration(preview)} / ${formatDuration(durationMs)}"
        } ?: gestureText
        if (indicatorText != null && !inPip) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    gestureIcon?.let { icon ->
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(9.dp))
                    }
                    Text(indicatorText, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Error state
        errorMessage?.let { message ->
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = CdmColors.Danger, modifier = Modifier.size(46.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(message, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = onBack) { Text("بازگشت", color = Color.White) }
                        TextButton(onClick = {
                            errorMessage = null
                            player.prepare()
                            player.play()
                        }) { Text("تلاش دوباره", color = accent.primary, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // Locked: only an unlock button
        if (locked && !inPip) {
            Box(Modifier.fillMaxSize().padding(18.dp), contentAlignment = Alignment.BottomStart) {
                CircleControl(Icons.Filled.Lock, "باز کردن قفل") { locked = false }
            }
        }

        // Controls overlay
        if (controlsVisible && !locked && !childLocked && !inPip && errorMessage == null) {
            Column(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                // Top bar
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircleControl(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت") {
                        savePositionNow()
                        onBack()
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            currentTitle,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                        )
                        if (playlist.size > 1) {
                            Text(
                                "${faNum((currentIndex + 1).toString())} از ${faNum(playlist.size.toString())}",
                                color = Color.White.copy(alpha = 0.75f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            // MediaRouteButton extends AppCompatImageButton and
                            // CRASHES under a non-AppCompat theme ("You need to
                            // use a Theme.AppCompat theme..."). Our activity theme
                            // is plain Material, so wrap with an AppCompat theme
                            // and never let Cast setup kill playback.
                            runCatching {
                                val themed = android.view.ContextThemeWrapper(
                                    ctx,
                                    androidx.appcompat.R.style.Theme_AppCompat_NoActionBar,
                                )
                                androidx.mediarouter.app.MediaRouteButton(themed).apply {
                                    runCatching {
                                        com.google.android.gms.cast.framework.CastButtonFactory
                                            .setUpMediaRouteButton(ctx, this)
                                    }
                                }
                            }.getOrElse { android.view.View(ctx) }
                        },
                        modifier = Modifier.size(46.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    CircleControl(Icons.Filled.PictureInPictureAlt, "تصویر در تصویر") {
                        PlayerState.enterPip?.invoke()
                    }
                    Spacer(Modifier.width(8.dp))
                    CircleControl(Icons.Filled.LockOpen, "قفل کنترل‌ها") {
                        locked = true
                        controlsVisible = false
                    }
                    Spacer(Modifier.width(8.dp))
                    Box {
                        CircleControl(Icons.Filled.MoreVert, "بیشتر") { showMoreMenu = true }
                        DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("اسکرین‌شات") },
                                leadingIcon = { Icon(Icons.Filled.Screenshot, contentDescription = null) },
                                onClick = { showMoreMenu = false; takeScreenshot() },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when {
                                            abStartMs < 0 -> "تکرار A-B: نقطه شروع (A)"
                                            abEndMs < 0 -> "تکرار A-B: نقطه پایان (B)"
                                            else -> "حذف تکرار A-B"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Filled.Repeat, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    when {
                                        abStartMs < 0 -> {
                                            abStartMs = player.currentPosition
                                            Toast.makeText(context, "نقطه A ثبت شد: ${formatDuration(abStartMs)}", Toast.LENGTH_SHORT).show()
                                        }
                                        abEndMs < 0 -> {
                                            abEndMs = player.currentPosition
                                            if (abEndMs <= abStartMs) {
                                                abEndMs = -1L
                                                Toast.makeText(context, "نقطه B باید بعد از A باشد", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "تکرار A-B فعال شد", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        else -> {
                                            abStartMs = -1L
                                            abEndMs = -1L
                                            Toast.makeText(context, "تکرار A-B حذف شد", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("چرخش صفحه") },
                                leadingIcon = { Icon(Icons.Filled.ScreenRotation, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    cycleOrientation()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("زیرنویس فارسی با یک لمس") },
                                leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                onClick = { showMoreMenu = false; downloadPersianSubtitle() },
                            )
                            DropdownMenuItem(
                                text = { Text("جستجوی دستی زیرنویس") },
                                leadingIcon = { Icon(Icons.Filled.Subtitles, contentDescription = null) },
                                onClick = { showMoreMenu = false; showOnlineSubDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text(if (nightMode) "خاموش کردن حالت شب" else "حالت شب محافظ چشم") },
                                leadingIcon = { Icon(Icons.Filled.DarkMode, contentDescription = null) },
                                onClick = { showMoreMenu = false; toggleNightMode() },
                            )
                            DropdownMenuItem(
                                text = { Text("اکولایزر و تقویت صدا") },
                                leadingIcon = { Icon(Icons.Filled.VolumeUp, contentDescription = null) },
                                onClick = { showMoreMenu = false; showAudioFxDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text("بوکمارک‌ها") },
                                leadingIcon = { Icon(Icons.Filled.Check, contentDescription = null) },
                                onClick = { showMoreMenu = false; showBookmarksDialog = true },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (sleepMinutes != null) {
                                            "تایمر خواب (${faNum(sleepMinutes ?: 0)} دقیقه)"
                                        } else "تایمر خواب"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                onClick = { showMoreMenu = false; showSleepDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text("برش ویدیو و ساخت GIF") },
                                leadingIcon = { Icon(Icons.Filled.Screenshot, contentDescription = null) },
                                onClick = { showMoreMenu = false; showTrimDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text("قفل کودک") },
                                leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    childLocked = true
                                    controlsVisible = false
                                    Toast.makeText(
                                        context,
                                        "قفل کودک فعال شد؛ برای باز کردن دکمه پایین را نگه دارید",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("بازنشانی زوم") },
                                leadingIcon = { Icon(Icons.Filled.AspectRatio, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    zoomScale = 1f
                                    zoomOffset = Offset.Zero
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("پخش روی تلویزیون (Chromecast)") },
                                leadingIcon = { Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    val uri = uriAt(currentIndex)
                                    when {
                                        !CastHelper.hasSession(context) -> Toast.makeText(
                                            context,
                                            "اول از دکمه Cast در نوار بالای صفحه به تلویزیون وصل شوید",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        CastHelper.castUrl(
                                            context, uri, currentTitle, player.currentPosition
                                        ) -> Toast.makeText(
                                            context,
                                            "پخش روی تلویزیون شروع شد",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        else -> Toast.makeText(
                                            context,
                                            "فایل محلی مستقیم روی تلویزیون پخش نمی‌شود؛ لینک شبکه لازم است",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("اطلاعات رمزگشا") },
                                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                onClick = { showMoreMenu = false; showInfoDialog = true },
                            )
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                // Center controls, nudged below screen center per user request.
                Row(
                    Modifier.fillMaxWidth().offset(y = 56.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleControl(Icons.Filled.SkipPrevious, "قبلی", size = 52) {
                        if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                        else player.seekTo(0)
                    }
                    Spacer(Modifier.width(16.dp))
                    CircleControl(Icons.Filled.Replay10, "۱۰ ثانیه عقب", size = 52) {
                        player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L))
                    }
                    Spacer(Modifier.width(20.dp))
                    Box(
                        Modifier.size(78.dp).clip(CircleShape).background(accent.gradient)
                            .clickable {
                                if (player.isPlaying) player.pause() else player.play()
                                controlsVisible = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "توقف" else "پخش",
                            tint = accent.onPrimary,
                            modifier = Modifier.size(42.dp),
                        )
                    }
                    Spacer(Modifier.width(20.dp))
                    CircleControl(Icons.Filled.Forward10, "۱۰ ثانیه جلو", size = 52) {
                        val target = player.currentPosition + 10_000L
                        player.seekTo(
                            if (durationMs > 0) target.coerceAtMost(durationMs) else target
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    CircleControl(Icons.Filled.SkipNext, "بعدی", size = 52) {
                        if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                    }
                }

                Spacer(Modifier.weight(1f))

                // A-B indicator
                if (abStartMs >= 0) {
                    Text(
                        "تکرار A-B: ${formatDuration(abStartMs)} ← " +
                            if (abEndMs >= 0) formatDuration(abEndMs) else "…",
                        color = accent.primary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                }

                // Seek bar + times. Forced LTR: in RTL the Material slider
                // mirrors its track but touch mapping fights the thumb, so
                // dragging jumped (often to the end). LTR = drag right is
                // forward, current time left, remaining right, like MX/VLC.
                val shownPosition = (scrubbing ?: positionMs)
                    .coerceIn(0L, if (durationMs > 0) durationMs else Long.MAX_VALUE)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDuration(shownPosition), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Slider(
                            value = if (durationMs > 0) {
                                (shownPosition.toDouble() / durationMs.toDouble())
                                    .toFloat().coerceIn(0f, 1f)
                            } else 0f,
                            onValueChange = { fraction ->
                                if (durationMs > 0) {
                                    scrubbing = (fraction.coerceIn(0f, 1f).toDouble() *
                                        durationMs.toDouble()).toLong()
                                        .coerceIn(0L, durationMs)
                                    controlsVisible = true
                                }
                            },
                            onValueChangeFinished = {
                                scrubbing?.let { rawTarget ->
                                    // Never seek to the exact end (ENDED jump).
                                    val target = if (durationMs > 1_000L) {
                                        rawTarget.coerceIn(0L, durationMs - 500L)
                                    } else rawTarget.coerceAtLeast(0L)
                                    player.seekTo(target)
                                    positionMs = target
                                    // Let the async seek land before the
                                    // ticker may overwrite the thumb.
                                    seekSettleUntilMs = System.currentTimeMillis() + 1_200L
                                }
                                scrubbing = null
                                controlsVisible = true
                                controlsTick++
                            },
                            valueRange = 0f..1f,
                            enabled = durationMs > 0,
                            colors = SliderDefaults.colors(
                                thumbColor = accent.primary,
                                activeTrackColor = accent.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                            ),
                        )
                        if (durationMs > 0 && bufferedMs > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth().height(3.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = Color.White.copy(alpha = 0.55f),
                                trackColor = Color.White.copy(alpha = 0.18f),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (durationMs > 0) {
                            "-${formatDuration((durationMs - shownPosition).coerceAtLeast(0L))}"
                        } else formatDuration(durationMs),
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                }

                // Bottom action row
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        LabeledControl("${faNum(trimSpeed(speed))}×", "سرعت") { showSpeedMenu = true }
                        DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                            listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f).forEach { s ->
                                DropdownMenuItem(
                                    text = { Text("${faNum(trimSpeed(s))}×") },
                                    leadingIcon = {
                                        if (s == speed) Icon(Icons.Filled.Check, contentDescription = null)
                                    },
                                    onClick = {
                                        speed = s
                                        player.setPlaybackSpeed(s)
                                        showSpeedMenu = false
                                    },
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = {
                            repeatMode = when (repeatMode) {
                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                                else -> Player.REPEAT_MODE_OFF
                            }
                            player.repeatMode = repeatMode
                            Toast.makeText(
                                context,
                                when (repeatMode) {
                                    Player.REPEAT_MODE_ONE -> "تکرار همین ویدیو"
                                    Player.REPEAT_MODE_ALL -> "تکرار همه"
                                    else -> "تکرار خاموش"
                                },
                                Toast.LENGTH_SHORT,
                            ).show()
                        }) {
                            Icon(
                                if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne
                                else Icons.Filled.Repeat,
                                contentDescription = "تکرار",
                                tint = if (repeatMode == Player.REPEAT_MODE_OFF) {
                                    Color.White.copy(alpha = 0.75f)
                                } else accent.primary,
                            )
                        }
                        Text("تکرار", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { showAudioDialog = true }) {
                            Icon(Icons.Filled.Audiotrack, contentDescription = "صدا", tint = Color.White)
                        }
                        Text("صدا", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { showSubtitleDialog = true }) {
                            Icon(
                                Icons.Filled.Subtitles,
                                contentDescription = "زیرنویس",
                                tint = if (externalSubName != null) accent.primary else Color.White,
                            )
                        }
                        Text("زیرنویس", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { downloadPersianSubtitle() }, enabled = !downloadingFaSub) {
                            if (downloadingFaSub) {
                                CircularProgressIndicator(color = accent.primary, modifier = Modifier.size(22.dp))
                            } else {
                                Icon(Icons.Filled.Download, contentDescription = "زیرنویس فارسی", tint = accent.primary)
                            }
                        }
                        Text("زیرنویس فارسی", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { toggleNightMode() }) {
                            Icon(
                                Icons.Filled.DarkMode,
                                contentDescription = "حالت شب",
                                tint = if (nightMode) accent.primary else Color.White,
                            )
                        }
                        Text("حالت شب", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = {
                            val modes = AspectMode.entries
                            aspectMode = modes[(modes.indexOf(aspectMode) + 1) % modes.size]
                            Toast.makeText(context, "نسبت تصویر: ${aspectMode.label}", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Filled.AspectRatio, contentDescription = "نسبت تصویر", tint = Color.White)
                        }
                        Text(aspectMode.label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { cycleOrientation() }) {
                            Icon(Icons.Filled.ScreenRotation, contentDescription = "چرخش", tint = Color.White)
                        }
                        Text("چرخش", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------- dialogs
    if (showAudioDialog) {
        TrackDialog(
            title = "ترک صدا",
            player = player,
            trackType = C.TRACK_TYPE_AUDIO,
            allowOff = false,
            onDismiss = { showAudioDialog = false },
        )
    }
    if (showSubtitleDialog) {
        SubtitleDialog(
            player = player,
            externalSubName = externalSubName,
            offsetMs = subtitleOffsetMs,
            onOffsetChange = { subtitleOffsetMs = it },
            onPickExternal = {
                showSubtitleDialog = false
                subtitlePicker.launch(arrayOf("*/*"))
            },
            onExternalCleared = {
                externalCues = emptyList()
                externalSubName = null
            },
            onDismiss = { showSubtitleDialog = false },
        )
    }
    if (showOnlineSubDialog) {
        OnlineSubtitleDialog(
            videoTitle = currentTitle,
            onSubtitleFile = { file ->
                scope.launch {
                    val content = kotlinx.coroutines.withContext(Dispatchers.IO) {
                        runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
                    }
                    val cues = content?.let { parseSrtVtt(it) }.orEmpty()
                    if (cues.isEmpty()) {
                        Toast.makeText(context, "زیرنویس دانلودشده خوانده نشد", Toast.LENGTH_LONG).show()
                    } else {
                        externalCues = cues
                        externalSubName = file.name
                        player.trackSelectionParameters = player.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .build()
                        Toast.makeText(context, "زیرنویس اضافه شد", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showOnlineSubDialog = false },
        )
    }
    if (showAudioFxDialog) {
        AudioFxDialog(
            settings = settings,
            prefs = prefs,
            onDismiss = {
                showAudioFxDialog = false
                scope.launch {
                    PlayerHolder.delayProcessor.delayMs =
                        prefs.settings.firstOrNull()?.audioDelayMs
                            ?: settings.audioDelayMs
                }
            },
        )
    }
    if (showBookmarksDialog) {
        BookmarksDialog(
            uri = uriAt(currentIndex),
            title = currentTitle,
            currentPositionMs = player.currentPosition,
            prefs = prefs,
            onJump = { target ->
                player.seekTo(target)
                positionMs = target
            },
            onDismiss = { showBookmarksDialog = false },
        )
    }
    if (showSleepDialog) {
        SleepTimerDialog(
            currentMinutes = sleepMinutes,
            onSet = { minutes ->
                sleepMinutes = minutes
                sleepDeadlineMs = if (minutes != null) {
                    System.currentTimeMillis() + minutes * 60_000L
                } else 0L
                player.volume = 1f
            },
            onDismiss = { showSleepDialog = false },
        )
    }
    if (showTrimDialog) {
        TrimGifDialog(
            sourceUri = uriAt(currentIndex),
            title = currentTitle,
            currentPositionMs = player.currentPosition,
            durationMs = durationMs,
            onDismiss = { showTrimDialog = false },
        )
    }
    if (showInfoDialog) {
        DecoderInfoDialog(
            player = player,
            title = currentTitle,
            uri = uriAt(currentIndex),
            onDismiss = { showInfoDialog = false },
        )
    }
}

// --------------------------------------------------------------- helpers

private fun trimSpeed(speed: Float): String =
    if (speed == speed.toInt().toFloat()) speed.toInt().toString()
    else speed.toString().trimEnd('0').trimEnd('.')

@Composable
private fun CircleControl(
    icon: ImageVector,
    desc: String,
    size: Int = 46,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(size.dp).clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size((size * 0.52f).dp))
    }
}

@Composable
private fun LabeledControl(text: String, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.height(48.dp).clickable { onClick() }.padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun GestureLayer(
    gesturesEnabled: Boolean,
    locked: Boolean,
    activity: Activity?,
    durationMs: Long,
    currentPosition: () -> Long,
    onTap: () -> Unit,
    onPinch: (zoomChange: Float, panChange: Offset) -> Unit,
    onPinchEnd: () -> Unit,
    onDoubleTapSeek: (forward: Boolean) -> Unit,
    onSeekPreview: (Long?) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onIndicator: (String, ImageVector) -> Unit,
) {
    val context = LocalContext.current
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val durationState = rememberUpdatedState(durationMs)
    val positionState = rememberUpdatedState(currentPosition)

    Box(
        Modifier.fillMaxSize()
            // Pinch zoom observer: Initial pass, only consumes when 2+ fingers
            // are down, so single-tap / double-tap / drag below still work.
            .pointerInput(locked) {
                if (locked) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var transformStarted = false
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            transformStarted = true
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                onPinch(zoomChange, panChange)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (transformStarted) onPinchEnd()
                }
            }
            .pointerInput(locked) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { offset ->
                        if (!locked) onDoubleTapSeek(offset.x > size.width / 2f)
                    },
                )
            }
            .pointerInput(gesturesEnabled) {
                if (!gesturesEnabled) return@pointerInput
                var mode = 0 // 0 undecided, 1 horizontal seek, 2 vertical
                var startPos = 0L
                var startX = 0f
                var totalX = 0f
                var totalY = 0f
                var startBrightness = 0.5f
                var startVolume = 0
                var maxVolume = 15
                detectDragGestures(
                    onDragStart = { offset ->
                        mode = 0
                        totalX = 0f
                        totalY = 0f
                        startX = offset.x
                        startPos = positionState.value()
                        startBrightness = activity?.window?.attributes?.screenBrightness
                            ?.takeIf { it > 0f } ?: 0.5f
                        maxVolume = audioManager
                            ?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                        startVolume = audioManager
                            ?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        totalX += dragAmount.x
                        totalY += dragAmount.y
                        if (mode == 0 &&
                            (kotlin.math.abs(totalX) > 28f || kotlin.math.abs(totalY) > 28f)
                        ) {
                            mode = if (kotlin.math.abs(totalX) > kotlin.math.abs(totalY)) 1 else 2
                        }
                        when (mode) {
                            1 -> {
                                val dur = durationState.value
                                if (dur > 0) {
                                    val delta = (totalX / size.width * minOf(dur, 180_000L)).toLong()
                                    onSeekPreview((startPos + delta).coerceIn(0L, dur))
                                }
                            }
                            2 -> {
                                val fraction = (-totalY / size.height).coerceIn(-1f, 1f)
                                if (startX < size.width / 2f) {
                                    // Left side: brightness
                                    val brightness = (startBrightness + fraction)
                                        .coerceIn(0.02f, 1f)
                                    activity?.window?.let { window ->
                                        val attrs = window.attributes
                                        attrs.screenBrightness = brightness
                                        window.attributes = attrs
                                    }
                                    onIndicator(
                                        "روشنایی ${faNum((brightness * 100).toInt().toString())}٪",
                                        Icons.Filled.BrightnessHigh,
                                    )
                                } else {
                                    // Right side: volume
                                    val volume = (startVolume + fraction * maxVolume)
                                        .toInt().coerceIn(0, maxVolume)
                                    audioManager?.setStreamVolume(
                                        AudioManager.STREAM_MUSIC,
                                        volume,
                                        0,
                                    )
                                    val pct = if (maxVolume > 0) volume * 100 / maxVolume else 0
                                    onIndicator(
                                        "صدا ${faNum(pct.toString())}٪",
                                        Icons.Filled.VolumeUp,
                                    )
                                }
                            }
                        }
                    },
                    onDragEnd = {
                        val dur = durationState.value
                        if (mode == 1 && dur > 0) {
                            val delta = (totalX / size.width * minOf(dur, 180_000L)).toLong()
                            onSeekCommit((startPos + delta).coerceIn(0L, dur))
                        } else {
                            onSeekPreview(null)
                        }
                        mode = 0
                    },
                    onDragCancel = {
                        onSeekPreview(null)
                        mode = 0
                    },
                )
            }
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun TrackDialog(
    title: String,
    player: ExoPlayer,
    trackType: Int,
    allowOff: Boolean,
    onDismiss: () -> Unit,
) {
    val groups = remember { player.currentTracks.groups.filter { it.type == trackType } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (groups.isEmpty()) {
                    Text(
                        "ترکی در این ویدیو وجود ندارد.",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (allowOff) {
                    TrackRow(label = "خاموش", selected = false) {
                        player.trackSelectionParameters = player.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(trackType, true)
                            .build()
                        onDismiss()
                    }
                }
                groups.forEach { group ->
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val label = format.label
                            ?: format.language?.let { "زبان: $it" }
                            ?: format.codecs
                            ?: "ترک ${faNum((i + 1).toString())}"
                        val detail = listOfNotNull(
                            format.language,
                            format.codecs,
                            if (format.channelCount > 0) {
                                "${faNum(format.channelCount.toString())} کانال"
                            } else null,
                        ).distinct().joinToString(" • ")
                        TrackRow(
                            label = if (detail.isBlank()) label else "$label  ($detail)",
                            selected = group.isTrackSelected(i),
                        ) {
                            player.trackSelectionParameters = player.trackSelectionParameters
                                .buildUpon()
                                .setTrackTypeDisabled(trackType, false)
                                .setOverrideForType(
                                    TrackSelectionOverride(group.mediaTrackGroup, i)
                                )
                                .build()
                            onDismiss()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن") }
        },
    )
}

@Composable
private fun TrackRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) accent.primary else CdmColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = accent.primary)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun SubtitleDialog(
    player: ExoPlayer,
    externalSubName: String?,
    offsetMs: Long,
    onOffsetChange: (Long) -> Unit,
    onPickExternal: () -> Unit,
    onExternalCleared: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = LocalAccent.current
    val groups = remember {
        player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("زیرنویس", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TrackRow(label = "خاموش", selected = externalSubName == null && groups.none { it.isSelected }) {
                    onExternalCleared()
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                    onDismiss()
                }
                groups.forEach { group ->
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val label = format.label
                            ?: format.language?.let { "زیرنویس داخلی: $it" }
                            ?: "زیرنویس داخلی"
                        TrackRow(
                            label = label,
                            selected = externalSubName == null && group.isTrackSelected(i),
                        ) {
                            onExternalCleared()
                            player.trackSelectionParameters = player.trackSelectionParameters
                                .buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(
                                    TrackSelectionOverride(group.mediaTrackGroup, i)
                                )
                                .build()
                            onDismiss()
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CdmColors.SurfaceRaised)
                        .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(12.dp))
                        .clickable { onPickExternal() }
                        .padding(horizontal = 12.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Subtitles, contentDescription = null, tint = accent.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            externalSubName ?: "افزودن زیرنویس خارجی…",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "فایل SRT یا VTT یا ASS",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (externalSubName != null) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = accent.primary)
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("همگام‌سازی زیرنویس خارجی", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "اگر زیرنویس جلو یا عقب است، با این دکمه‌ها تنظیمش کنید (برای SRT/VTT).",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { onOffsetChange(offsetMs - 100L) }) {
                        Text("−${faNum("100")}ms")
                    }
                    Text(
                        "${if (offsetMs > 0) "+" else ""}${faNum(offsetMs.toString())}ms",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent.primary,
                    )
                    TextButton(onClick = { onOffsetChange(offsetMs + 100L) }) {
                        Text("+${faNum("100")}ms")
                    }
                }
                if (offsetMs != 0L) {
                    TextButton(onClick = { onOffsetChange(0L) }) { Text("بازنشانی همگام‌سازی") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن") }
        },
    )
}

@Composable
private fun DecoderInfoDialog(
    player: ExoPlayer,
    title: String,
    uri: String,
    onDismiss: () -> Unit,
) {
    val video = player.videoFormat
    val audio = player.audioFormat
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اطلاعات رمزگشا", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text("ویدیو", style = MaterialTheme.typography.labelLarge, color = LocalAccent.current.primary, fontWeight = FontWeight.Bold)
                if (video == null) {
                    InfoLinePlayer("وضعیت", "در حال بارگذاری…")
                } else {
                    InfoLinePlayer("کدک", video.codecs ?: video.sampleMimeType ?: "—")
                    InfoLinePlayer(
                        "رزولوشن",
                        if (video.width > 0) {
                            "${faNum(video.width.toString())}×${faNum(video.height.toString())}"
                        } else "—",
                    )
                    if (video.frameRate > 0) {
                        InfoLinePlayer("فریم‌ریت", "${faNum(video.frameRate.toInt().toString())} fps")
                    }
                    if (video.bitrate > 0) {
                        InfoLinePlayer("بیت‌ریت", "${faNum((video.bitrate / 1000).toString())} kbps")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("صدا", style = MaterialTheme.typography.labelLarge, color = LocalAccent.current.primary, fontWeight = FontWeight.Bold)
                if (audio == null) {
                    InfoLinePlayer("وضعیت", "بدون صدا یا در حال بارگذاری")
                } else {
                    InfoLinePlayer("کدک", audio.codecs ?: audio.sampleMimeType ?: "—")
                    if (audio.channelCount > 0) {
                        InfoLinePlayer("کانال", faNum(audio.channelCount.toString()))
                    }
                    if (audio.sampleRate > 0) {
                        InfoLinePlayer("نرخ نمونه", "${faNum(audio.sampleRate.toString())} Hz")
                    }
                    audio.language?.let { InfoLinePlayer("زبان", it) }
                }
                Spacer(Modifier.height(10.dp))
                val mime = video?.sampleMimeType ?: ""
                val colorInfo = video?.colorInfo
                InfoLinePlayer(
                    "HDR",
                    when {
                        mime.contains("dolby-vision", ignoreCase = true) ->
                            "Dolby Vision (عبور مستقیم، وابسته به نمایشگر)"
                        colorInfo != null && colorInfo.colorTransfer == 7 ->
                            "HDR10 (ST2084)"
                        colorInfo != null && colorInfo.colorTransfer == 6 ->
                            "HLG"
                        else -> "SDR"
                    },
                )
                InfoLinePlayer(
                    "تطبیق فریم‌ریت",
                    "خودکار روی نمایشگرهای پشتیبانی‌کننده (اندروید TV و پنل‌های سریع)",
                )
                InfoLinePlayer("مسیر", uri)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن") }
        },
    )
}

@Composable
private fun InfoLinePlayer(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(96.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    }
}

private fun saveScreenshot(context: Context, bitmap: Bitmap, scope: CoroutineScope) {
    scope.launch {
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                val name = "FluxPlayer-${System.currentTimeMillis()}.jpg"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            Environment.DIRECTORY_PICTURES + "/FluxPlayer",
                        )
                    }
                    val uri = context.contentResolver.insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        values,
                    ) ?: error("insert failed")
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    } ?: error("stream failed")
                } else {
                    val dir = File(
                        context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                        "FluxPlayer",
                    ).apply { mkdirs() }
                    FileOutputStream(File(dir, name)).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                }
                true
            }.getOrDefault(false)
        }
        Toast.makeText(
            context,
            if (saved) "اسکرین‌شات در Pictures/FluxPlayer ذخیره شد" else "ذخیره اسکرین‌شات ناموفق بود",
            Toast.LENGTH_SHORT,
        ).show()
    }
}
