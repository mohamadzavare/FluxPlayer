package com.cdm.player.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cdm.player.data.AppSettings
import com.cdm.player.data.PlayRequest
import com.cdm.player.data.RecentItem
import com.cdm.player.data.SeriesGroup
import com.cdm.player.data.SeriesParser
import com.cdm.player.data.Prefs
import com.cdm.player.data.VideoItem
import com.cdm.player.engine.UpdateChecker
import com.cdm.player.engine.UpdateInfo
import com.cdm.player.ui.theme.ACCENTS
import com.cdm.player.ui.theme.CdmColors
import com.cdm.player.ui.theme.LocalAccent
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class HomeTab(val label: String, val icon: ImageVector) {
    Videos("ویدیوها", Icons.Filled.Home),
    Folders("پوشه‌ها", Icons.Filled.Folder),
    Recent("اخیر", Icons.Filled.History),
    Network("شبکه", Icons.Filled.Wifi),
    Settings("تنظیمات", Icons.Filled.Settings),
}

private enum class SortMode(val label: String) {
    Newest("جدیدترین"),
    Name("نام"),
    Size("حجم"),
    Duration("مدت"),
}

@Composable
fun HomeRoot(
    videos: List<VideoItem>,
    loading: Boolean,
    hasPermission: Boolean,
    settings: AppSettings,
    prefs: Prefs,
    onPlay: (PlayRequest) -> Unit,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
) {
    var tab by remember { mutableStateOf(HomeTab.Videos) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    val privateUris by prefs.privateUris.collectAsState(initial = emptySet())
    val visibleVideos = remember(videos, privateUris) {
        videos.filterNot { it.uri in privateUris }
    }

    Column(Modifier.fillMaxSize().background(CdmColors.Background)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 12 }) togetherWith
                        (fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 12 })
                },
                label = "homeTabs",
            ) { currentTab ->
            when (currentTab) {
                HomeTab.Videos -> VideosTab(
                    settings = settings,
                    videos = visibleVideos,
                    loading = loading,
                    hasPermission = hasPermission,
                    prefs = prefs,
                    onPlay = onPlay,
                    onRefresh = onRefresh,
                    onRequestPermission = onRequestPermission,
                    onOpenNetwork = { tab = HomeTab.Network },
                    onOpenFolder = { folder ->
                        openFolder = folder
                        tab = HomeTab.Folders
                    },
                    onShowAllFolders = { tab = HomeTab.Folders },
                )
                HomeTab.Folders -> FoldersTab(
                    videos = visibleVideos,
                    loading = loading,
                    hasPermission = hasPermission,
                    prefs = prefs,
                    openFolder = openFolder,
                    onOpenFolder = { openFolder = it },
                    onPlay = onPlay,
                    onRequestPermission = onRequestPermission,
                )
                HomeTab.Recent -> RecentTab(videos = visibleVideos, prefs = prefs, onPlay = onPlay)
                HomeTab.Network -> NetworkScreen(prefs = prefs, onPlay = onPlay)
                HomeTab.Settings -> SettingsTab(settings = settings, prefs = prefs, videos = videos, onPlay = onPlay)
            }
            }
        }
        BottomNav(tab) { tab = it }
    }
}

@Composable
private fun BottomNav(current: HomeTab, onSelect: (HomeTab) -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(CdmColors.Surface)
            .border(1.dp, CdmColors.CardBorder)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeTab.entries.forEach { tab ->
            val selected = tab == current
            Column(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .then(
                        if (selected) Modifier.background(accent.gradient)
                        else Modifier
                    )
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    tab.icon,
                    contentDescription = tab.label,
                    tint = if (selected) accent.onPrimary else CdmColors.TextSecondary,
                    modifier = Modifier.size(23.dp),
                )
                Text(
                    tab.label,
                    color = if (selected) accent.onPrimary else CdmColors.TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Videos tab

@Composable
private fun VideosTab(
    settings: AppSettings,
    videos: List<VideoItem>,
    loading: Boolean,
    hasPermission: Boolean,
    prefs: Prefs,
    onPlay: (PlayRequest) -> Unit,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenNetwork: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onShowAllFolders: () -> Unit,
) {
    val accent = LocalAccent.current
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortMode.Newest) }
    var sortMenu by remember { mutableStateOf(false) }
    var infoVideo by remember { mutableStateOf<VideoItem?>(null) }
    val favorites by prefs.favorites.collectAsState(initial = emptySet())
    val recents by prefs.recents.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    val filtered = remember(videos, query, sort) {
        val base = if (query.isBlank()) videos
        else videos.filter { it.title.contains(query.trim(), ignoreCase = true) }
        when (sort) {
            SortMode.Newest -> base.sortedByDescending { it.dateAddedSec }
            SortMode.Name -> base.sortedBy { it.title.lowercase() }
            SortMode.Size -> base.sortedByDescending { it.sizeBytes }
            SortMode.Duration -> base.sortedByDescending { it.durationMs }
        }
    }
    val folders = remember(videos) { groupFolders(videos) }
    val series = remember(videos) { SeriesParser.group(videos) }
    var openSeries by remember { mutableStateOf<SeriesGroup?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(accent.gradient),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = accent.onPrimary, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Flux Player", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    Text("پخش‌کننده فلوکس • ویدیوهای گوشی شما", color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "بازخوانی", tint = CdmColors.TextPrimary)
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("جستجوی ویدیو…", color = CdmColors.TextSecondary) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = CdmColors.TextSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CdmColors.Surface,
                    unfocusedContainerColor = CdmColors.Surface,
                    focusedBorderColor = accent.primary,
                    unfocusedBorderColor = CdmColors.CardBorder,
                    focusedTextColor = CdmColors.TextPrimary,
                    unfocusedTextColor = CdmColors.TextPrimary,
                ),
            )
        }
        item {
            // Silver «پخش لینک» card, like the concept.
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(accent.gradient)
                    .clickable { onOpenNetwork() }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(CircleShape)
                            .border(1.5.dp, accent.onPrimary.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Link, contentDescription = null, tint = accent.onPrimary, modifier = Modifier.size(23.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("پخش لینک", color = accent.onPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        Text("پخش ویدیو از طریق URL", color = accent.onPrimary.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = accent.onPrimary)
                }
            }
        }

        if (hasPermission && !loading && query.isBlank()) {
            val hero = recents.firstOrNull { r ->
                r.positionMs > 5_000L && (r.durationMs <= 0L || r.positionMs < r.durationMs - 10_000L)
            }
            if (hero != null) {
                item {
                    ContinueWatchingHero(
                        recent = hero,
                        video = videos.firstOrNull { it.uri == hero.uri },
                        onPlay = {
                            val v = videos.firstOrNull { it.uri == hero.uri }
                            if (v != null) {
                                onPlay(PlayRequest(uri = v.uri, title = v.title, playlist = listOf(v), startIndex = 0))
                            } else {
                                onPlay(PlayRequest(uri = hero.uri, title = hero.title, isNetwork = hero.uri.startsWith("http")))
                            }
                        },
                    )
                }
            }
        }

        if (!hasPermission) {
            item {
                PermissionCard(onRequestPermission)
            }
        } else if (loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = accent.primary)
                        Spacer(Modifier.height(12.dp))
                        Text("در حال اسکن ویدیوها…", color = CdmColors.TextSecondary)
                    }
                }
            }
        } else if (videos.isEmpty()) {
            item {
                EmptyCard(
                    icon = Icons.Filled.Movie,
                    title = "ویدیویی پیدا نشد",
                    subtitle = "روی گوشی ویدیویی برای پخش وجود ندارد؛ می‌توانید از «پخش لینک» استفاده کنید.",
                )
            }
        } else {
            if (query.isBlank() && series.isNotEmpty()) {
                item {
                    Text("سریال‌ها", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(series, key = { it.name }) { group ->
                            SeriesCard(group = group, recents = recents) { openSeries = group }
                        }
                    }
                }
            }
            if (query.isBlank() && folders.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("پوشه‌ها", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        Text(
                            "مشاهده همه",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.clickable { onShowAllFolders() }.padding(6.dp),
                        )
                    }
                }
                items(folders.take(4), key = { "folder-" + it.name }) { folder ->
                    FolderRow(folder) { onOpenFolder(folder.name) }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("فایل‌های ویدیویی", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(CdmColors.Surface)
                            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(12.dp))
                            .clickable { scope.launch { prefs.setGridView(!settings.gridView) } }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            if (settings.gridView) Icons.Filled.ViewList else Icons.Filled.GridView,
                            contentDescription = if (settings.gridView) "نمای لیستی" else "نمای گرید",
                            tint = CdmColors.TextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(CdmColors.Surface)
                                .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(12.dp))
                                .clickable { sortMenu = true }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Sort, contentDescription = null, tint = CdmColors.TextSecondary, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("مرتب‌سازی: ${sort.label}", style = MaterialTheme.typography.labelMedium)
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(mode.label) },
                                    onClick = { sort = mode; sortMenu = false },
                                )
                            }
                        }
                    }
                }
                Text(
                    "${faNum(filtered.size.toString())} ویدیو • ${formatSize(filtered.sumOf { it.sizeBytes })}",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyCard(
                        icon = Icons.Filled.Search,
                        title = "نتیجه‌ای نیست",
                        subtitle = "برای «$query» ویدیویی پیدا نشد.",
                    )
                }
            }
            if (settings.gridView) {
                items(filtered.chunked(2), key = { row -> row.joinToString("-") { it.id.toString() } }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { video ->
                            Box(Modifier.weight(1f)) {
                                PosterCard(
                                    video = video,
                                    isFavorite = video.uri in favorites,
                                    onPlay = {
                                        onPlay(
                                            PlayRequest(
                                                uri = video.uri,
                                                title = video.title,
                                                playlist = filtered,
                                                startIndex = filtered.indexOf(video).coerceAtLeast(0),
                                            )
                                        )
                                    },
                                    onToggleFavorite = { scope.launch { prefs.toggleFavorite(video.uri) } },
                                    onInfo = { infoVideo = video },
                                )
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(filtered, key = { it.id }) { video ->
                    VideoRow(
                        video = video,
                        isFavorite = video.uri in favorites,
                        onPlay = {
                            onPlay(
                                PlayRequest(
                                    uri = video.uri,
                                    title = video.title,
                                    playlist = filtered,
                                    startIndex = filtered.indexOf(video).coerceAtLeast(0),
                                )
                            )
                        },
                        onToggleFavorite = { scope.launch { prefs.toggleFavorite(video.uri) } },
                        onInfo = { infoVideo = video },
                        onTogglePrivate = { scope.launch { prefs.setPrivate(video.uri, true) } },
                    )
                }
            }
        }
        item { Spacer(Modifier.height(6.dp)) }
    }

    infoVideo?.let { video ->
        VideoInfoDialog(video) { infoVideo = null }
    }
    openSeries?.let { group ->
        SeriesEpisodesDialog(
            group = group,
            recents = recents,
            onPlayEpisode = { index ->
                openSeries = null
                val eps = group.episodes.map { it.video }
                onPlay(
                    PlayRequest(
                        uri = eps[index].uri,
                        title = eps[index].title,
                        playlist = eps,
                        startIndex = index,
                    )
                )
            },
            onDismiss = { openSeries = null },
        )
    }
}

private fun watchedFraction(recent: RecentItem?): Float {
    if (recent == null || recent.durationMs <= 0) return 0f
    return (recent.positionMs.toFloat() / recent.durationMs.toFloat()).coerceIn(0f, 1f)
}

@Composable
private fun SeriesCard(group: SeriesGroup, recents: List<RecentItem>, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val byUri = remember(recents) { recents.associateBy { it.uri } }
    val finished = group.episodes.count { watchedFraction(byUri[it.video.uri]) >= 0.9f }
    val next = group.episodes.firstOrNull { watchedFraction(byUri[it.video.uri]) < 0.9f }
    Column(
        Modifier.width(168.dp).clip(RoundedCornerShape(20.dp))
            .background(CdmColors.Surface)
            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(10.dp),
    ) {
        Box {
            VideoThumbnail(group.poster, Modifier.fillMaxWidth().height(96.dp))
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LiveTv, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${faNum(group.episodes.size)} قسمت", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        MarqueeTitle(group.name)
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                next == null -> "همه قسمت‌ها دیده شده"
                finished > 0 -> "قسمت بعدی: فصل ${faNum(next.season)} قسمت ${faNum(next.episode)}"
                else -> "از فصل ${faNum(group.episodes.first().season)} قسمت ${faNum(group.episodes.first().episode)} شروع کنید"
            },
            color = CdmColors.TextSecondary,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
        )
        Spacer(Modifier.height(7.dp))
        LinearProgressIndicator(
            progress = { if (group.episodes.isEmpty()) 0f else finished.toFloat() / group.episodes.size },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = accent.primary,
            trackColor = CdmColors.SurfaceRaised,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "${faNum(finished)} از ${faNum(group.episodes.size)} قسمت دیده شده",
            color = CdmColors.TextSecondary,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun SeriesEpisodesDialog(
    group: SeriesGroup,
    recents: List<RecentItem>,
    onPlayEpisode: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = LocalAccent.current
    val byUri = remember(recents) { recents.associateBy { it.uri } }
    val nextIndex = group.episodes.indexOfFirst { watchedFraction(byUri[it.video.uri]) < 0.9f }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(group.name, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                Text(
                    "${faNum(group.episodes.size)} قسمت",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(group.episodes.withIndex().toList(), key = { it.value.video.id }) { (index, ep) ->
                    val fraction = watchedFraction(byUri[ep.video.uri])
                    val isNext = index == nextIndex
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (isNext) accent.primary.copy(alpha = 0.16f) else CdmColors.SurfaceRaised)
                            .border(
                                1.dp,
                                if (isNext) accent.primary else CdmColors.CardBorder,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { onPlayEpisode(index) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VideoThumbnail(ep.video, Modifier.size(width = 84.dp, height = 52.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "فصل ${faNum(ep.season)} • قسمت ${faNum(ep.episode)}" +
                                    if (isNext) "  ← قسمت بعدی" else "",
                                fontWeight = FontWeight.Bold,
                                color = if (isNext) accent.primary else CdmColors.TextPrimary,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                ep.video.title,
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (fraction > 0f) {
                                Spacer(Modifier.height(5.dp))
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                    color = accent.primary,
                                    trackColor = CdmColors.Surface,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Filled.PlayArrow, contentDescription = "پخش قسمت", tint = accent.primary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MarqueeTitle(title: String) {
    // Long file names scroll instead of being cut off.
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueWatchingHero(recent: RecentItem, video: VideoItem?, onPlay: () -> Unit) {
    val accent = LocalAccent.current
    Column {
        Text("ادامه تماشا", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(22.dp))
                .clickable { onPlay() },
        ) {
            if (video != null) {
                VideoThumbnail(video, Modifier.fillMaxWidth().height(190.dp))
            } else {
                Box(
                    Modifier.fillMaxWidth().height(190.dp).background(CdmColors.SurfaceRaised),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Movie, contentDescription = null, tint = CdmColors.TextSecondary, modifier = Modifier.size(54.dp))
                }
            }
            Box(Modifier.fillMaxWidth().height(190.dp).background(Color.Black.copy(alpha = 0.35f)))
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp),
            ) {
                Text(
                    recent.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (recent.durationMs > 0) {
                        "${formatDuration(recent.positionMs)} از ${formatDuration(recent.durationMs)} • ${formatDuration((recent.durationMs - recent.positionMs).coerceAtLeast(0L))} مانده"
                    } else formatDuration(recent.positionMs),
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (recent.durationMs > 0) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (recent.positionMs.toFloat() / recent.durationMs.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = accent.primary,
                        trackColor = Color.White.copy(alpha = 0.3f),
                    )
                }
            }
            Box(
                Modifier.align(Alignment.Center).size(62.dp).clip(CircleShape).background(accent.gradient),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "ادامه پخش", tint = accent.onPrimary, modifier = Modifier.size(34.dp))
            }
        }
    }
}

@Composable
private fun PosterCard(
    video: VideoItem,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onInfo: () -> Unit,
) {
    val accent = LocalAccent.current
    GlassCard(Modifier.fillMaxWidth().clickable { onPlay() }) {
        Column {
            Box {
                VideoThumbnail(video, Modifier.fillMaxWidth().height(118.dp))
                Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { onToggleFavorite() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = "علاقه‌مندی",
                        tint = if (isFavorite) accent.primary else Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            MarqueeTitle(video.title)
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOf(formatSize(video.sizeBytes), formatResolution(video.width, video.height))
                        .filter { it.isNotBlank() }.joinToString(" • "),
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.Filled.Info,
                    contentDescription = "اطلاعات",
                    tint = CdmColors.TextSecondary,
                    modifier = Modifier.size(18.dp).clickable { onInfo() }.padding(1.dp),
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(onRequestPermission: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Movie, contentDescription = null, tint = LocalAccent.current.primary, modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(10.dp))
            Text("دسترسی به ویدیوها لازم است", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "برای نمایش ویدیوهای گوشی، اجازه دسترسی به فایل‌های ویدیویی را بدهید.",
                color = CdmColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(14.dp))
            PrimaryButton("دادن اجازه", true) { onRequestPermission() }
        }
    }
}

@Composable
private fun EmptyCard(icon: ImageVector, title: String, subtitle: String) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, contentDescription = null, tint = CdmColors.TextSecondary, modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ------------------------------------------------------------------ Rows

private data class FolderInfo(val name: String, val videos: List<VideoItem>) {
    val count: Int get() = videos.size
    val totalSize: Long get() = videos.sumOf { it.sizeBytes }
}

private fun groupFolders(videos: List<VideoItem>): List<FolderInfo> =
    videos.groupBy { it.folder.ifBlank { "حافظه داخلی" } }
        .map { (name, list) -> FolderInfo(name, list.sortedByDescending { it.dateAddedSec }) }
        .sortedByDescending { it.videos.maxOfOrNull { v -> v.dateAddedSec } ?: 0L }

@Composable
private fun FolderRow(folder: FolderInfo, onClick: () -> Unit) {
    val accent = LocalAccent.current
    GlassCard(Modifier.fillMaxWidth().clickable { onClick() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(50.dp).clip(RoundedCornerShape(15.dp)).background(accent.gradient),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Folder, contentDescription = null, tint = accent.onPrimary, modifier = Modifier.size(27.dp))
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    folder.name.substringAfterLast('/').ifBlank { folder.name },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    folder.name,
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                "${faNum(folder.count.toString())} فایل • ${formatSize(folder.totalSize)}",
                color = CdmColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = CdmColors.TextSecondary)
        }
    }
}

@Composable
private fun VideoThumbnail(video: VideoItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, video.uri) {
        value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.loadThumbnail(Uri.parse(video.uri), Size(360, 220), null)
                }.getOrNull()
            }
        } else null
    }
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(CdmColors.SurfaceRaised),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Filled.Movie, contentDescription = null, tint = CdmColors.TextSecondary, modifier = Modifier.size(30.dp))
        }
        if (video.durationMs > 0) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    formatDuration(video.durationMs),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun VideoRow(
    video: VideoItem,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onInfo: () -> Unit,
    onTogglePrivate: (() -> Unit)? = null,
    isPrivate: Boolean = false,
) {
    val context = LocalContext.current
    val accent = LocalAccent.current
    var menu by remember { mutableStateOf(false) }

    GlassCard(Modifier.fillMaxWidth().clickable { onPlay() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VideoThumbnail(video, Modifier.size(width = 118.dp, height = 72.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                MarqueeTitle(video.title)
                Spacer(Modifier.height(4.dp))
                Text(
                    listOf(
                        formatSize(video.sizeBytes),
                        formatDuration(video.durationMs),
                        formatResolution(video.width, video.height),
                    ).filter { it.isNotBlank() }.joinToString(" • "),
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
                if (video.folder.isNotBlank()) {
                    Text(
                        video.folder.substringAfterLast('/'),
                        color = CdmColors.TextSecondary.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = "علاقه‌مندی",
                    tint = if (isFavorite) accent.primary else CdmColors.TextSecondary,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "بیشتر", tint = CdmColors.TextSecondary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("پخش") },
                        leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                        onClick = { menu = false; onPlay() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (isFavorite) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها") },
                        leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null) },
                        onClick = { menu = false; onToggleFavorite() },
                    )
                    DropdownMenuItem(
                        text = { Text("اشتراک‌گذاری") },
                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                        onClick = {
                            menu = false
                            shareVideo(context, video)
                        },
                    )
                    if (onTogglePrivate != null) {
                        DropdownMenuItem(
                            text = { Text(if (isPrivate) "خروج از پوشه خصوصی" else "انتقال به پوشه خصوصی") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            onClick = { menu = false; onTogglePrivate() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("اطلاعات") },
                        leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                        onClick = { menu = false; onInfo() },
                    )
                }
            }
        }
    }
}

private fun shareVideo(context: android.content.Context, video: VideoItem) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, Uri.parse(video.uri))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری ویدیو"))
    }.onFailure {
        Toast.makeText(context, "اشتراک‌گذاری ممکن نشد", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun VideoInfoDialog(video: VideoItem, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اطلاعات ویدیو", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                InfoLine("نام", video.title)
                InfoLine("مدت", formatDuration(video.durationMs))
                InfoLine("حجم", formatSize(video.sizeBytes))
                InfoLine("رزولوشن", formatResolution(video.width, video.height))
                InfoLine("پوشه", video.folder.ifBlank { "—" })
                InfoLine("مسیر", video.path.ifBlank { video.uri })
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن") }
        },
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(84.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    }
}

// --------------------------------------------------------------- Folders tab

@Composable
private fun FoldersTab(
    videos: List<VideoItem>,
    loading: Boolean,
    hasPermission: Boolean,
    prefs: Prefs,
    openFolder: String?,
    onOpenFolder: (String?) -> Unit,
    onPlay: (PlayRequest) -> Unit,
    onRequestPermission: () -> Unit,
) {
    val favorites by prefs.favorites.collectAsState(initial = emptySet())
    val scope = rememberCoroutineScope()
    var infoVideo by remember { mutableStateOf<VideoItem?>(null) }
    val folders = remember(videos) { groupFolders(videos) }
    val current = folders.firstOrNull { it.name == openFolder }

    BackHandler(enabled = current != null) { onOpenFolder(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            if (current == null) {
                Column {
                    Text("پوشه‌ها", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    Text("حافظه داخلی دستگاه", color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onOpenFolder(null) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت", tint = CdmColors.TextPrimary)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            current.name.substringAfterLast('/').ifBlank { current.name },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${faNum(current.count.toString())} ویدیو • ${formatSize(current.totalSize)}",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        when {
            !hasPermission -> item { PermissionCard(onRequestPermission) }
            loading -> item {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = LocalAccent.current.primary)
                }
            }
            current == null && folders.isEmpty() -> item {
                EmptyCard(Icons.Filled.Folder, "پوشه‌ای نیست", "ویدیویی روی گوشی پیدا نشد.")
            }
            current == null -> items(folders, key = { it.name }) { folder ->
                FolderRow(folder) { onOpenFolder(folder.name) }
            }
            else -> items(current.videos, key = { it.id }) { video ->
                VideoRow(
                    video = video,
                    isFavorite = video.uri in favorites,
                    onPlay = {
                        onPlay(
                            PlayRequest(
                                uri = video.uri,
                                title = video.title,
                                playlist = current.videos,
                                startIndex = current.videos.indexOf(video).coerceAtLeast(0),
                            )
                        )
                    },
                    onToggleFavorite = { scope.launch { prefs.toggleFavorite(video.uri) } },
                    onInfo = { infoVideo = video },
                    onTogglePrivate = { scope.launch { prefs.setPrivate(video.uri, true) } },
                )
            }
        }
        item { Spacer(Modifier.height(6.dp)) }
    }

    infoVideo?.let { video -> VideoInfoDialog(video) { infoVideo = null } }
}

// ---------------------------------------------------------------- Recent tab

@Composable
private fun RecentTab(videos: List<VideoItem>, prefs: Prefs, onPlay: (PlayRequest) -> Unit) {
    val recents by prefs.recents.collectAsState(initial = emptyList())
    val favorites by prefs.favorites.collectAsState(initial = emptySet())
    val scope = rememberCoroutineScope()
    var infoVideo by remember { mutableStateOf<VideoItem?>(null) }
    val accent = LocalAccent.current
    val favoriteVideos = remember(videos, favorites) { videos.filter { it.uri in favorites } }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
                Text("اخیر", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Text("ادامه تماشا از جایی که رها کردید", color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (recents.isEmpty()) {
            item {
                EmptyCard(
                    Icons.Filled.History,
                    "هنوز چیزی پخش نشده",
                    "ویدیوهایی که پخش کنید اینجا می‌آیند تا ادامه‌شان را ببینید.",
                )
            }
        } else {
            items(recents, key = { it.uri + it.lastPlayedMs }) { recent ->
                val video = videos.firstOrNull { it.uri == recent.uri }
                GlassCard(
                    Modifier.fillMaxWidth().clickable {
                        if (video != null) {
                            onPlay(
                                PlayRequest(
                                    uri = video.uri,
                                    title = video.title,
                                    playlist = listOf(video),
                                    startIndex = 0,
                                )
                            )
                        } else {
                            onPlay(
                                PlayRequest(
                                    uri = recent.uri,
                                    title = recent.title,
                                    isNetwork = recent.uri.startsWith("http"),
                                )
                            )
                        }
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (video != null) {
                            VideoThumbnail(video, Modifier.size(width = 104.dp, height = 64.dp))
                        } else {
                            Box(
                                Modifier.size(width = 104.dp, height = 64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(CdmColors.SurfaceRaised),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (recent.uri.startsWith("http")) Icons.Filled.Link else Icons.Filled.Movie,
                                    contentDescription = null,
                                    tint = CdmColors.TextSecondary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                recent.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (recent.durationMs > 0) {
                                    "${formatDuration(recent.positionMs)} از ${formatDuration(recent.durationMs)}"
                                } else {
                                    formatDuration(recent.positionMs)
                                },
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (recent.durationMs > 0) {
                                Spacer(Modifier.height(7.dp))
                                LinearProgressIndicator(
                                    progress = {
                                        (recent.positionMs.toFloat() / recent.durationMs.toFloat())
                                            .coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                    color = accent.primary,
                                    trackColor = CdmColors.SurfaceRaised,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(accent.gradient),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "ادامه پخش", tint = accent.onPrimary)
                        }
                    }
                }
            }
        }

        if (favoriteVideos.isNotEmpty()) {
            item { SectionTitle("علاقه‌مندی‌ها") }
            items(favoriteVideos, key = { "fav-" + it.id }) { video ->
                VideoRow(
                    video = video,
                    isFavorite = true,
                    onPlay = {
                        onPlay(
                            PlayRequest(
                                uri = video.uri,
                                title = video.title,
                                playlist = favoriteVideos,
                                startIndex = favoriteVideos.indexOf(video).coerceAtLeast(0),
                            )
                        )
                    },
                    onToggleFavorite = { scope.launch { prefs.toggleFavorite(video.uri) } },
                    onInfo = { infoVideo = video },
                    onTogglePrivate = { scope.launch { prefs.setPrivate(video.uri, true) } },
                )
            }
        }
        item { Spacer(Modifier.height(6.dp)) }
    }

    infoVideo?.let { video -> VideoInfoDialog(video) { infoVideo = null } }
}

// -------------------------------------------------------------- Settings tab

@Composable
private fun SettingsTab(settings: AppSettings, prefs: Prefs, videos: List<VideoItem>, onPlay: (PlayRequest) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current

    var subtitleSize by remember(settings.subtitleSizeSp) {
        mutableStateOf(settings.subtitleSizeSp.toFloat())
    }
    var subtitleBottom by remember(settings.subtitleBottomPaddingDp) {
        mutableStateOf(settings.subtitleBottomPaddingDp.toFloat())
    }
    var repoDialog by remember { mutableStateOf(false) }
    var privateDialog by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }

    val subtitleColors = listOf(
        "سفید" to "#FFFFFF",
        "زرد" to "#FFEB3B",
        "سبز" to "#69F0AE",
    )

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
                Text("تنظیمات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Text("پخش، زیرنویس و ظاهر", color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }

        item { SectionTitle("تم برنامه") }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(ACCENTS, key = { it.key }) { palette ->
                        val selected = settings.accent == palette.key
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                scope.launch { prefs.setAccent(palette.key) }
                            },
                        ) {
                            // Mini player preview card in this theme.
                            Box(
                                Modifier.width(104.dp).height(132.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CdmColors.Background)
                                    .border(
                                        if (selected) 2.5.dp else 1.dp,
                                        if (selected) palette.primary else CdmColors.CardBorder,
                                        RoundedCornerShape(16.dp),
                                    )
                                    .padding(9.dp),
                            ) {
                                Column(Modifier.fillMaxSize()) {
                                    Box(
                                        Modifier.fillMaxWidth().height(52.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(palette.gradient),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = palette.onPrimary, modifier = Modifier.size(26.dp))
                                    }
                                    Spacer(Modifier.height(9.dp))
                                    Box(Modifier.fillMaxWidth(0.85f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(palette.primary))
                                    Spacer(Modifier.height(6.dp))
                                    Box(Modifier.fillMaxWidth(0.6f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(CdmColors.SurfaceRaised))
                                    Spacer(Modifier.weight(1f))
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                    ) {
                                        repeat(3) {
                                            Box(Modifier.size(9.dp).clip(CircleShape).background(if (it == 1) palette.primary else CdmColors.SurfaceRaised))
                                        }
                                    }
                                }
                                if (selected) {
                                    Box(
                                        Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape)
                                            .background(palette.gradient),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = palette.onPrimary, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(7.dp))
                            Text(
                                palette.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) CdmColors.TextPrimary else CdmColors.TextSecondary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        item { SectionTitle("پخش") }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Column {
                    ToggleRow(
                        title = "ادامه از جای قبلی",
                        desc = "ویدیو از همان‌جا که رها کردید پخش شود",
                        checked = settings.resumeEnabled,
                        icon = Icons.Filled.History,
                    ) { value -> scope.launch { prefs.setResume(value) } }
                    ToggleRow(
                        title = "حرکت‌های لمسی",
                        desc = "کشیدن برای صدا، روشنایی و جلو/عقب بردن",
                        checked = settings.gesturesEnabled,
                        icon = Icons.Filled.PlayArrow,
                    ) { value -> scope.launch { prefs.setGestures(value) } }
                    ToggleRow(
                        title = "حالت شب محافظ چشم",
                        desc = "نور آبی ویدیو کمتر و تصویر گرم‌تر می‌شود",
                        checked = settings.nightMode,
                        icon = Icons.Filled.DarkMode,
                    ) { value -> scope.launch { prefs.setNightMode(value) } }
                    ToggleRow(
                        title = "نمای گرید ویدیوها",
                        desc = "کارت‌های بزرگ پوستر به‌جای لیست",
                        checked = settings.gridView,
                        icon = Icons.Filled.GridView,
                    ) { value -> scope.launch { prefs.setGridView(value) } }
                    ToggleRow(
                        title = "پخش در پس‌زمینه",
                        desc = "با خروج از برنامه، صدای ویدیو ادامه پیدا کند",
                        checked = settings.backgroundPlay,
                        icon = Icons.Filled.Wifi,
                    ) { value -> scope.launch { prefs.setBackgroundPlay(value) } }
                }
            }
        }

        item { SectionTitle("زیرنویس") }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("اندازه متن", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(faNum(subtitleSize.toInt().toString()), color = accent.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = subtitleSize,
                        onValueChange = { subtitleSize = it },
                        onValueChangeFinished = {
                            scope.launch { prefs.setSubtitleSize(subtitleSize.toInt()) }
                        },
                        valueRange = 12f..34f,
                        colors = SliderDefaults.colors(
                            thumbColor = accent.primary,
                            activeTrackColor = accent.primary,
                            inactiveTrackColor = CdmColors.SurfaceRaised,
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("رنگ متن", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        subtitleColors.forEach { (label, hex) ->
                            val selected = settings.subtitleColor.equals(hex, ignoreCase = true)
                            val color = runCatching {
                                Color(android.graphics.Color.parseColor(hex))
                            }.getOrDefault(Color.White)
                            Row(
                                Modifier.clip(RoundedCornerShape(13.dp))
                                    .background(CdmColors.SurfaceRaised)
                                    .border(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) accent.primary else CdmColors.CardBorder,
                                        RoundedCornerShape(13.dp),
                                    )
                                    .clickable { scope.launch { prefs.setSubtitleColor(hex) } }
                                    .padding(horizontal = 13.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(16.dp).clip(CircleShape).background(color).border(1.dp, CdmColors.CardBorder, CircleShape))
                                Spacer(Modifier.width(7.dp))
                                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    ToggleRow(
                        title = "پس‌زمینه زیرنویس",
                        desc = "نوار تیره پشت متن زیرنویس",
                        checked = settings.subtitleBackground,
                        icon = Icons.Filled.Movie,
                    ) { value -> scope.launch { prefs.setSubtitleBackground(value) } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("فاصله از پایین صفحه", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(faNum(subtitleBottom.toInt().toString()), color = accent.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = subtitleBottom,
                        onValueChange = { subtitleBottom = it },
                        onValueChangeFinished = {
                            scope.launch { prefs.setSubtitleBottom(subtitleBottom.toInt()) }
                        },
                        valueRange = 0f..140f,
                        colors = SliderDefaults.colors(
                            thumbColor = accent.primary,
                            activeTrackColor = accent.primary,
                            inactiveTrackColor = CdmColors.SurfaceRaised,
                        ),
                    )
                }
            }
        }

        item { SectionTitle("حریم خصوصی") }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().clickable { privateDialog = true }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = accent.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("پوشه خصوصی", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "ویدیوهای پنهان با رمز عددی؛ از منوی هر ویدیو به اینجا منتقل می‌شوند",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text("باز کردن", color = accent.primary, fontWeight = FontWeight.Bold)
                }
            }
        }

        item { SectionTitle("به‌روزرسانی") }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Column {
                    ToggleRow(
                        title = "بررسی خودکار به‌روزرسانی",
                        desc = "هنگام باز شدن برنامه، نسخه جدید بررسی شود",
                        checked = settings.autoUpdateCheck,
                        icon = Icons.Filled.Refresh,
                    ) { value -> scope.launch { prefs.setAutoUpdate(value) } }
                    Row(
                        Modifier.fillMaxWidth().clickable { repoDialog = true }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("ریپوی گیت‌هاب", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                settings.updateRepo.ifBlank { "تنظیم نشده" },
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text("ویرایش", color = accent.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                    PrimaryButton(
                        text = if (checking) "در حال بررسی…" else "بررسی به‌روزرسانی",
                        enabled = !checking,
                    ) {
                        checking = true
                        scope.launch {
                            runCatching { UpdateChecker.check(settings.updateRepo) }
                                .onSuccess { info ->
                                    checking = false
                                    if (info.isNewer) {
                                        updateInfo = info
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "برنامه به‌روز است (نسخه ${faNum(info.currentVersion)})",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                                .onFailure { e ->
                                    checking = false
                                    Toast.makeText(
                                        context,
                                        e.message ?: "بررسی به‌روزرسانی ناموفق بود",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                        }
                    }
                }
            }
        }

        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(accent.gradient),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = accent.onPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Flux Player", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "پخش‌کننده فلوکس • نسخه ${faNum(UpdateChecker.currentVersion)}",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(6.dp)) }
    }

    if (repoDialog) {
        var repo by remember(settings.updateRepo) { mutableStateOf(settings.updateRepo) }
        AlertDialog(
            onDismissRequest = { repoDialog = false },
            title = { Text("ریپوی گیت‌هاب", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "نام ریپو را مثل username/repo وارد کنید؛ به‌روزرسانی از Releases همان ریپو گرفته می‌شود.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = repo,
                        onValueChange = { repo = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("mohamadzavare/FluxPlayer", color = CdmColors.TextSecondary) },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent.primary,
                            unfocusedBorderColor = CdmColors.CardBorder,
                        ),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { prefs.setUpdateRepo(repo.trim()) }
                    repoDialog = false
                }) { Text("ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { repoDialog = false }) { Text("انصراف") }
            },
        )
    }

    updateInfo?.let { info ->
        UpdateDialog(info = info, onDismiss = { updateInfo = null })
    }

    if (privateDialog) {
        PrivateFolderDialog(
            videos = videos,
            prefs = prefs,
            onPlay = { req ->
                privateDialog = false
                onPlay(req)
            },
            onDismiss = { privateDialog = false },
        )
    }
}

// ------------------------------------------------------------ Update dialog

/** Shared update dialog: release notes, download with progress, then install. */
@Composable
fun UpdateDialog(info: UpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("به‌روزرسانی جدید", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "نسخه ${faNum(info.latestVersion)} آماده است (نسخه فعلی: ${faNum(info.currentVersion)}).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (info.releaseNotes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        info.releaseNotes.take(600),
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = accent.primary,
                        trackColor = CdmColors.SurfaceRaised,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "در حال دانلود… ${faNum((progress * 100).toInt().toString())}٪",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (downloadedFile != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "دانلود تمام شد؛ برای نصب روی «نصب» بزنید.",
                        color = CdmColors.Success,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (info.apkUrl.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "فایل APK در این ریلیز پیدا نشد؛ بعداً دوباره بررسی کنید.",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
        confirmButton = {
            when {
                downloadedFile != null -> TextButton(onClick = {
                    val file = downloadedFile ?: return@TextButton
                    runCatching {
                        if (UpdateChecker.canInstall(context)) {
                            UpdateChecker.installApk(context, file)
                        } else {
                            Toast.makeText(
                                context,
                                "اول اجازه نصب از این برنامه را بدهید",
                                Toast.LENGTH_LONG,
                            ).show()
                            UpdateChecker.openInstallPermissionSettings(context)
                        }
                    }.onFailure { e ->
                        Toast.makeText(
                            context,
                            e.message ?: "نصب به‌روزرسانی شروع نشد؛ دوباره تلاش کنید",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }) { Text("نصب") }
                downloading -> TextButton(onClick = {}, enabled = false) { Text("در حال دانلود…") }
                info.apkUrl.isNullOrBlank() -> TextButton(onClick = onDismiss) { Text("باشه") }
                else -> TextButton(onClick = {
                    downloading = true
                    progress = 0f
                    scope.launch {
                        runCatching {
                            UpdateChecker.downloadApk(
                                context,
                                info.apkUrl.orEmpty(),
                                info.apkName.orEmpty().ifBlank { "Flux-Player-update.apk" },
                            ) { p -> progress = p }
                        }.onSuccess { file ->
                            downloading = false
                            downloadedFile = file
                        }.onFailure { e ->
                            downloading = false
                            Toast.makeText(
                                context,
                                e.message ?: "دانلود به‌روزرسانی ناموفق بود",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }) { Text("دانلود و نصب") }
            }
        },
        dismissButton = {
            if (!downloading) {
                TextButton(onClick = onDismiss) { Text("بعداً") }
            }
        },
    )
}
