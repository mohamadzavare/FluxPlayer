package com.cdm.player.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cdm.player.data.AppSettings
import com.cdm.player.data.Bookmark
import com.cdm.player.data.Prefs
import com.cdm.player.engine.AudioFx
import com.cdm.player.engine.OnlineSubtitle
import com.cdm.player.engine.SubtitleSearch
import com.cdm.player.engine.TrimGif
import com.cdm.player.ui.theme.CdmColors
import com.cdm.player.ui.theme.LocalAccent
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun OnlineSubtitleDialog(
    videoTitle: String,
    onSubtitleFile: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    var language by remember { mutableStateOf("fa") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<OnlineSubtitle>>(emptyList()) }
    var downloading by remember { mutableStateOf<String?>(null) }

    fun search() {
        loading = true
        error = null
        scope.launch {
            runCatching { SubtitleSearch.search(videoTitle, language) }
                .onSuccess {
                    results = it
                    if (it.isEmpty()) error = "زیرنویسی پیدا نشد؛ زبان دیگر را امتحان کنید."
                }
                .onFailure { error = it.message ?: "جستجوی زیرنویس ناموفق بود" }
            loading = false
        }
    }

    LaunchedEffect(Unit) { search() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("دانلود زیرنویس", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "جستجو برای: ${SubtitleSearch.cleanQuery(videoTitle)}",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("fa" to "فارسی", "en" to "انگلیسی").forEach { (code, label) ->
                        TextButton(onClick = {
                            language = code
                            search()
                        }) {
                            Text(
                                label,
                                color = if (language == code) accent.primary else CdmColors.TextSecondary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { search() }) { Text("جستجوی دوباره") }
                }
                if (loading) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) { CircularProgressIndicator(color = accent.primary) }
                }
                error?.let {
                    Text(it, color = CdmColors.Danger, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(SubtitleSearch.manualSearchUrl(videoTitle, language)),
                                )
                            )
                        }
                    }) { Text("جستجوی دستی در OpenSubtitles") }
                }
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    items(results, key = { it.downloadUrl }) { sub ->
                        Column(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = downloading == null) {
                                    downloading = sub.downloadUrl
                                    scope.launch {
                                        runCatching {
                                            SubtitleSearch.download(sub, context.cacheDir)
                                        }.onSuccess { file ->
                                            onSubtitleFile(file)
                                            onDismiss()
                                        }.onFailure { e ->
                                            Toast.makeText(
                                                context,
                                                e.message ?: "دانلود زیرنویس ناموفق بود",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                        downloading = null
                                    }
                                }
                                .padding(vertical = 10.dp),
                        ) {
                            Text(
                                sub.fileName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (downloading == sub.downloadUrl) "در حال دانلود…"
                                else "${faNum(sub.downloads)} دانلود",
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}

@Composable
fun AudioFxDialog(
    settings: AppSettings,
    prefs: Prefs,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    var boost by remember(settings.volumeBoostPercent) {
        mutableFloatStateOf(settings.volumeBoostPercent.toFloat())
    }
    var delay by remember(settings.audioDelayMs) {
        mutableFloatStateOf(settings.audioDelayMs.toFloat())
    }
    var eqEnabled by remember(settings.equalizerEnabled) {
        mutableStateOf(settings.equalizerEnabled)
    }
    val bandCount = remember { AudioFx.bandCount() }
    var levels by remember {
        mutableStateOf(List(bandCount) { AudioFx.getBandLevel(it) })
    }
    val (minLevel, maxLevel) = remember { AudioFx.bandRangeMb() }
    val presets = listOf(
        "flat" to "معمولی", "bass" to "باس", "treble" to "زیر",
        "vocal" to "صدای انسان", "cinema" to "سینمایی", "night" to "شب",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("صدا و اکولایزر", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تقویت صدا", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${faNum(boost.toInt())}٪", color = accent.primary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = boost,
                    onValueChange = {
                        boost = it
                        AudioFx.setBoostPercent(it.toInt())
                    },
                    onValueChangeFinished = {
                        scope.launch { prefs.setVolumeBoost(boost.toInt()) }
                    },
                    valueRange = 100f..200f,
                    colors = SliderDefaults.colors(
                        thumbColor = accent.primary,
                        activeTrackColor = accent.primary,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تأخیر صدا", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(
                        "${faNum(delay.toInt())} میلی‌ثانیه",
                        color = accent.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Slider(
                    value = delay,
                    onValueChange = { delay = it },
                    onValueChangeFinished = {
                        scope.launch { prefs.setAudioDelay(delay.toInt()) }
                    },
                    valueRange = -2000f..2000f,
                    steps = 79,
                    colors = SliderDefaults.colors(
                        thumbColor = accent.primary,
                        activeTrackColor = accent.primary,
                    ),
                )
                Text(
                    "مقدار مثبت صدا را عقب می‌اندازد (برای بلوتوث). مقدار منفی ذخیره می‌شود ولی صدا نمی‌تواند جلوتر از تصویر بیاید.",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("اکولایزر", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Switch(
                        checked = eqEnabled,
                        onCheckedChange = { value ->
                            eqEnabled = value
                            AudioFx.setEqualizerEnabled(value)
                            scope.launch { prefs.setEqualizerEnabled(value) }
                        },
                    )
                }
                if (bandCount == 0) {
                    Text(
                        "اکولایزر روی این گوشی در دسترس نیست.",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        presets.forEach { (key, label) ->
                            TextButton(onClick = {
                                levels = AudioFx.applyPreset(key)
                                scope.launch {
                                    prefs.setEqualizerPreset(key)
                                    prefs.setEqualizerBands(levels)
                                }
                            }) {
                                Text(
                                    label,
                                    color = if (settings.equalizerPreset == key) accent.primary
                                    else CdmColors.TextSecondary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    levels.forEachIndexed { band, level ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${faNum(AudioFx.bandFreqHz(band))}Hz",
                                style = MaterialTheme.typography.labelSmall,
                                color = CdmColors.TextSecondary,
                                modifier = Modifier.width(64.dp),
                            )
                            Slider(
                                value = level.toFloat(),
                                onValueChange = { value ->
                                    levels = levels.toMutableList().also {
                                        it[band] = value.toInt()
                                    }
                                    AudioFx.setBandLevel(band, value.toInt())
                                },
                                onValueChangeFinished = {
                                    scope.launch { prefs.setEqualizerBands(levels) }
                                },
                                valueRange = minLevel.toFloat()..maxLevel.toFloat(),
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = accent.primary,
                                    activeTrackColor = accent.primary,
                                ),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}

@Composable
fun BookmarksDialog(
    uri: String,
    title: String,
    currentPositionMs: Long,
    prefs: Prefs,
    onJump: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val all by prefs.bookmarks.collectAsState(initial = emptyList())
    val mine = all.filter { it.uri == uri }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("بوکمارک‌ها", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("یادداشت برای این صحنه (اختیاری)", color = CdmColors.TextSecondary) },
                    shape = RoundedCornerShape(13.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LocalAccent.current.primary,
                        unfocusedBorderColor = CdmColors.CardBorder,
                    ),
                )
                TextButton(onClick = {
                    val label = note.trim().ifBlank { "بوکمارک ${formatDuration(currentPositionMs)}" }
                    note = ""
                    scope.launch {
                        prefs.addBookmark(
                            Bookmark(
                                uri = uri,
                                title = title,
                                positionMs = currentPositionMs,
                                label = label,
                                createdMs = System.currentTimeMillis(),
                            )
                        )
                    }
                }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("افزودن بوکمارک در ${formatDuration(currentPositionMs)}")
                }
                if (mine.isEmpty()) {
                    Text(
                        "هنوز بوکمارکی برای این ویدیو ندارید.",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(mine, key = { it.createdMs }) { bookmark ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    onJump(bookmark.positionMs)
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(bookmark.label, fontWeight = FontWeight.Bold)
                                Text(
                                    formatDuration(bookmark.positionMs),
                                    color = CdmColors.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            IconButton(onClick = {
                                scope.launch { prefs.removeBookmark(bookmark) }
                            }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "حذف بوکمارک",
                                    tint = CdmColors.Danger,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}

@Composable
fun SleepTimerDialog(
    currentMinutes: Int?,
    onSet: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تایمر خواب", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    if (currentMinutes != null) {
                        "پخش بعد از ${faNum(currentMinutes)} دقیقه متوقف می‌شود."
                    } else {
                        "بعد از زمان انتخابی، پخش به‌آرامی متوقف می‌شود."
                    },
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                listOf(5, 10, 15, 30, 45, 60, 90).forEach { minutes ->
                    Text(
                        "${faNum(minutes)} دقیقه",
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                onSet(minutes)
                                onDismiss()
                            }
                            .padding(vertical = 11.dp),
                    )
                }
                if (currentMinutes != null) {
                    Text(
                        "خاموش کردن تایمر",
                        color = CdmColors.Danger,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                onSet(null)
                                onDismiss()
                            }
                            .padding(vertical = 11.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}

@Composable
fun TrimGifDialog(
    sourceUri: String,
    title: String,
    currentPositionMs: Long,
    durationMs: Long,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lengthSec by remember { mutableIntStateOf(15) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("برش ویدیو و ساخت GIF", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "از ${formatDuration(currentPositionMs)} به مدت ${faNum(lengthSec)} ثانیه",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = lengthSec.toFloat(),
                    onValueChange = { lengthSec = it.toInt() },
                    valueRange = 3f..120f,
                    colors = SliderDefaults.colors(
                        thumbColor = LocalAccent.current.primary,
                        activeTrackColor = LocalAccent.current.primary,
                    ),
                )
                if (busy) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) { CircularProgressIndicator(color = LocalAccent.current.primary) }
                }
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            val end = if (durationMs > 0) {
                                minOf(durationMs, currentPositionMs + lengthSec * 1000L)
                            } else currentPositionMs + lengthSec * 1000L
                            runCatching {
                                TrimGif.trim(context, sourceUri, title, currentPositionMs, end)
                            }.onSuccess {
                                Toast.makeText(
                                    context,
                                    "برش در پوشه Movies/FluxPlayer ذخیره شد",
                                    Toast.LENGTH_LONG,
                                ).show()
                                onDismiss()
                            }.onFailure { e ->
                                Toast.makeText(
                                    context,
                                    e.message ?: "برش ویدیو ناموفق بود",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                            busy = false
                        }
                    },
                ) { Text("برش و ذخیره ویدیو", fontWeight = FontWeight.Bold) }
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            runCatching {
                                TrimGif.makeGif(
                                    context,
                                    sourceUri,
                                    title,
                                    currentPositionMs,
                                    durationMs = minOf(lengthSec, 6) * 1000L,
                                )
                            }.onSuccess {
                                Toast.makeText(
                                    context,
                                    "GIF در پوشه Pictures/FluxPlayer ذخیره شد",
                                    Toast.LENGTH_LONG,
                                ).show()
                                onDismiss()
                            }.onFailure { e ->
                                Toast.makeText(
                                    context,
                                    e.message ?: "ساخت GIF ناموفق بود",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                            busy = false
                        }
                    },
                ) { Text("ساخت GIF از اینجا", fontWeight = FontWeight.Bold) }
                Text(
                    "برش بدون تبدیل دوباره انجام می‌شود و نقطه شروع روی نزدیک‌ترین فریم کلیدی می‌نشیند.",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("بستن") }
        },
    )
}

@Composable
fun PinEntryDialog(
    title: String,
    confirmLabel: String,
    onPin: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = pin,
                onValueChange = { value ->
                    pin = value.filter { it.isDigit() }.take(8)
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("رمز ۴ تا ۸ رقمی", color = CdmColors.TextSecondary) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LocalAccent.current.primary,
                    unfocusedBorderColor = CdmColors.CardBorder,
                ),
            )
        },
        confirmButton = {
            TextButton(
                enabled = pin.length in 4..8,
                onClick = { onPin(pin) },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}

fun hashPin(pin: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest("cdm-player-private:$pin".toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

@Composable
fun PrivateFolderDialog(
    videos: List<com.cdm.player.data.VideoItem>,
    prefs: Prefs,
    onPlay: (com.cdm.player.data.PlayRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val privateUris by prefs.privateUris.collectAsState(initial = emptySet())
    val favorites by prefs.favorites.collectAsState(initial = emptySet())
    var unlocked by remember { mutableStateOf(false) }
    var hasPin by remember { mutableStateOf<Boolean?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        hasPin = prefs.pinHash() != null
    }

    if (!unlocked) {
        PinEntryDialog(
            title = if (hasPin == true) "رمز پوشه خصوصی" else "ساخت رمز پوشه خصوصی",
            confirmLabel = if (hasPin == true) "باز کردن" else "ثبت رمز",
            onPin = { pin ->
                scope.launch {
                    val existing = prefs.pinHash()
                    if (existing == null) {
                        prefs.setPinHash(hashPin(pin))
                        unlocked = true
                    } else if (existing == hashPin(pin)) {
                        unlocked = true
                    } else {
                        Toast.makeText(context, "رمز اشتباه است", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = onDismiss,
        )
        return
    }

    val privateVideos = videos.filter { it.uri in privateUris }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پوشه خصوصی", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                if (privateVideos.isEmpty()) {
                    Text(
                        "ویدیویی در پوشه خصوصی نیست. از منوی ⋮ هر ویدیو، «انتقال به پوشه خصوصی» را بزنید.",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                error?.let { Text(it, color = CdmColors.Danger) }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(privateVideos, key = { it.id }) { video ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    onPlay(
                                        com.cdm.player.data.PlayRequest(
                                            uri = video.uri,
                                            title = video.title,
                                            playlist = privateVideos,
                                            startIndex = privateVideos.indexOf(video)
                                                .coerceAtLeast(0),
                                        )
                                    )
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(video.title, fontWeight = FontWeight.Bold)
                                Text(
                                    "${formatSize(video.sizeBytes)} • ${formatDuration(video.durationMs)}",
                                    color = CdmColors.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            TextButton(onClick = {
                                scope.launch { prefs.setPrivate(video.uri, false) }
                            }) { Text("خروج از خصوصی") }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "فایل‌ها جابه‌جا نمی‌شوند؛ فقط از لیست‌های برنامه پنهان می‌شوند.",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}
