package com.cdm.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.cdm.player.data.AppSettings
import com.cdm.player.data.MediaStoreRepo
import com.cdm.player.data.PlayRequest
import com.cdm.player.data.VideoItem
import com.cdm.player.engine.UpdateChecker
import com.cdm.player.engine.UpdateInfo
import com.cdm.player.ui.HomeRoot
import com.cdm.player.ui.PlayerScreen
import com.cdm.player.ui.PlayerState
import com.cdm.player.ui.UpdateDialog
import com.cdm.player.ui.theme.AppTheme
import com.cdm.player.ui.theme.CdmColors

class MainActivity : ComponentActivity() {

    /** Video handed to us via VIEW/SEND intent, consumed by the UI. */
    private val pendingRequest = mutableStateOf<PlayRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        setContent {
            val app = application as App
            val prefs = app.prefs
            val settingsOrNull by prefs.settings.collectAsState(initial = null)
            val settings = settingsOrNull ?: AppSettings()

            var videos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
            var loading by remember { mutableStateOf(false) }
            var refreshCounter by remember { mutableIntStateOf(0) }

            val videoPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_VIDEO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
            var hasPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(this, videoPermission) ==
                        PackageManager.PERMISSION_GRANTED
                )
            }
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasPermission = granted
                if (granted) refreshCounter++
            }

            // Ask once on first launch; the UI also has a button to retry.
            LaunchedEffect(Unit) {
                if (!hasPermission) permissionLauncher.launch(videoPermission)
            }

            LaunchedEffect(hasPermission, refreshCounter) {
                if (hasPermission) {
                    loading = true
                    videos = runCatching { MediaStoreRepo.scan(this@MainActivity) }
                        .getOrDefault(emptyList())
                    loading = false
                }
            }

            // Auto update check, once per launch, only if enabled in settings.
            var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
            var autoChecked by remember { mutableStateOf(false) }
            LaunchedEffect(settingsOrNull) {
                val s = settingsOrNull ?: return@LaunchedEffect
                if (autoChecked) return@LaunchedEffect
                autoChecked = true
                if (s.autoUpdateCheck && s.updateRepo.isNotBlank()) {
                    runCatching { UpdateChecker.check(s.updateRepo) }
                        .onSuccess { info -> if (info.isNewer) updateInfo = info }
                }
            }

            var playRequest by remember { mutableStateOf<PlayRequest?>(null) }
            var playSession by remember { mutableIntStateOf(0) }

            // Intent-delivered video (onCreate / onNewIntent).
            val pending by pendingRequest
            LaunchedEffect(pending) {
                pending?.let { req ->
                    playRequest = req
                    playSession++
                    pendingRequest.value = null
                }
            }

            AppTheme(settings) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val current = playRequest
                    if (current != null) {
                        BackHandler { playRequest = null }
                        key(playSession) {
                            PlayerScreen(
                                request = current,
                                settings = settings,
                                prefs = prefs,
                                onBack = { playRequest = null },
                            )
                        }
                    } else {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(CdmColors.Background)
                                .statusBarsPadding()
                                .navigationBarsPadding(),
                        ) {
                            HomeRoot(
                                videos = videos,
                                loading = loading,
                                hasPermission = hasPermission,
                                settings = settings,
                                prefs = prefs,
                                onPlay = { req ->
                                    playRequest = req
                                    playSession++
                                },
                                onRefresh = { refreshCounter++ },
                                onRequestPermission = {
                                    permissionLauncher.launch(videoPermission)
                                },
                            )
                        }
                    }
                }

                // Show the previous crash (if any) instead of silent exits.
                var crashText by remember {
                    mutableStateOf(
                        runCatching {
                            val f = java.io.File(filesDir, App.CRASH_FILE)
                            if (f.exists()) f.readText().take(1500) else null
                        }.getOrNull()
                    )
                }
                crashText?.let { crash ->
                    AlertDialog(
                        onDismissRequest = {
                            runCatching { java.io.File(filesDir, App.CRASH_FILE).delete() }
                            crashText = null
                        },
                        title = { Text("برنامه دفعه قبل بسته شد") },
                        text = { Text("علت خطا:\n$crash") },
                        confirmButton = {
                            TextButton(onClick = {
                                runCatching { java.io.File(filesDir, App.CRASH_FILE).delete() }
                                crashText = null
                            }) { Text("باشه") }
                        },
                    )
                }

                updateInfo?.let { info ->
                    if (playRequest == null) {
                        UpdateDialog(info = info, onDismiss = { updateInfo = null })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Going home while a video is playing: shrink into PiP.
        if (PlayerState.isPlaying) {
            PlayerState.enterPip?.invoke()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PlayerState.inPip = isInPictureInPictureMode
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
            }
            else -> null
        } ?: return

        // Grant ourselves read access for content URIs handed over by other apps.
        runCatching {
            val flags = intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            if (flags != 0) {
                grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        pendingRequest.value = PlayRequest(
            uri = uri.toString(),
            title = displayName(uri),
            isNetwork = uri.scheme == "http" || uri.scheme == "https",
        )
    }

    private fun displayName(uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) {
                        cursor.getString(idx)?.let { return it }
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "ویدیو"
    }
}
