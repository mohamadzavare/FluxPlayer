package com.cdm.player.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cdm.player.data.NetworkEntry
import com.cdm.player.data.PlayRequest
import com.cdm.player.data.Prefs
import com.cdm.player.data.SavedServer
import com.cdm.player.engine.DlnaClient
import com.cdm.player.engine.DlnaDevice
import com.cdm.player.engine.NetworkClients
import com.cdm.player.ui.theme.CdmColors
import com.cdm.player.ui.theme.LocalAccent
import java.util.UUID
import kotlinx.coroutines.launch

private sealed interface NetworkView {
    data object Home : NetworkView
    data class Browse(val server: SavedServer, val path: String) : NetworkView
    data class DlnaBrowse(val device: DlnaDevice, val objectId: String, val title: String) : NetworkView
}

@Composable
fun NetworkScreen(prefs: Prefs, onPlay: (PlayRequest) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    var view by remember { mutableStateOf<NetworkView>(NetworkView.Home) }
    var entries by remember { mutableStateOf<List<NetworkEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var url by remember { mutableStateOf("") }
    var addServerProtocol by remember { mutableStateOf<String?>(null) }
    var dlnaDevices by remember { mutableStateOf<List<DlnaDevice>>(emptyList()) }
    var dlnaSearched by remember { mutableStateOf(false) }
    val servers by prefs.servers.collectAsState(initial = emptyList())
    val recentUrls by prefs.recentUrls.collectAsState(initial = emptyList())

    fun playUrl(raw: String) {
        val clean = raw.trim()
        if (clean.isBlank()) return
        scope.launch { prefs.addRecentUrl(clean) }
        onPlay(
            PlayRequest(
                uri = clean,
                title = clean.substringAfterLast('/').substringBefore('?')
                    .ifBlank { "پخش شبکه" },
                isNetwork = true,
            )
        )
    }

    fun loadBrowse(server: SavedServer, path: String) {
        view = NetworkView.Browse(server, path)
        loading = true
        error = null
        scope.launch {
            runCatching { NetworkClients.list(server, path) }
                .onSuccess { entries = it }
                .onFailure { error = it.message ?: "اتصال به سرور ناموفق بود" }
            loading = false
        }
    }

    fun loadDlna(device: DlnaDevice, objectId: String, title: String) {
        view = NetworkView.DlnaBrowse(device, objectId, title)
        loading = true
        error = null
        scope.launch {
            runCatching { DlnaClient.browse(device, objectId) }
                .onSuccess { entries = it }
                .onFailure { error = it.message ?: "مرور دستگاه DLNA ناموفق بود" }
            loading = false
        }
    }

    BackHandler(enabled = view != NetworkView.Home) {
        view = NetworkView.Home
        entries = emptyList()
        error = null
    }

    when (val current = view) {
        is NetworkView.Browse -> {
            BrowseList(
                title = current.server.name,
                subtitle = if (current.path.isBlank()) current.server.host else current.path,
                entries = entries,
                loading = loading,
                error = error,
                onBack = { view = NetworkView.Home },
                onRefresh = { loadBrowse(current.server, current.path) },
                onEntry = { entry ->
                    if (entry.isDirectory) {
                        loadBrowse(current.server, entry.path)
                    } else {
                        scope.launch {
                            runCatching { NetworkClients.playbackUrl(current.server, entry) }
                                .onSuccess { playUrl ->
                                    onPlay(
                                        PlayRequest(
                                            uri = playUrl,
                                            title = entry.name,
                                            isNetwork = true,
                                        )
                                    )
                                }
                                .onFailure { e ->
                                    Toast.makeText(
                                        context,
                                        e.message ?: "پخش فایل شبکه ناموفق بود",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                        }
                    }
                },
            )
        }
        is NetworkView.DlnaBrowse -> {
            BrowseList(
                title = current.device.name,
                subtitle = current.title,
                entries = entries,
                loading = loading,
                error = error,
                onBack = { view = NetworkView.Home },
                onRefresh = { loadDlna(current.device, current.objectId, current.title) },
                onEntry = { entry ->
                    if (entry.isDirectory) {
                        loadDlna(current.device, entry.path, entry.name)
                    } else {
                        onPlay(PlayRequest(uri = entry.path, title = entry.name, isNetwork = true))
                    }
                },
            )
        }
        NetworkView.Home -> {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Column {
                        Text("شبکه", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                        Text(
                            "پخش از لینک، سرور خانگی و دستگاه‌های DLNA",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Link, contentDescription = null, tint = accent.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("پخش لینک مستقیم", fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = url,
                                onValueChange = { url = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                placeholder = {
                                    Text("https://…/video.mp4 یا m3u8", color = CdmColors.TextSecondary)
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accent.primary,
                                    unfocusedBorderColor = CdmColors.CardBorder,
                                ),
                            )
                            Spacer(Modifier.height(10.dp))
                            PrimaryButton(text = "پخش", enabled = url.isNotBlank()) { playUrl(url) }
                        }
                    }
                }
                if (recentUrls.isNotEmpty()) {
                    item { SectionTitle("لینک‌های اخیر") }
                    items(recentUrls, key = { it }) { recent ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CdmColors.Surface)
                                .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(16.dp))
                                .clickable { playUrl(recent) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = accent.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                recent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                item { SectionTitle("سرورهای ذخیره‌شده") }
                if (servers.isEmpty()) {
                    item {
                        Text(
                            "هنوز سروری اضافه نکرده‌اید. SMB برای پوشه اشتراکی ویندوز و NAS، FTP و WebDAV هم پشتیبانی می‌شوند.",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                items(servers, key = { it.id }) { server ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(CdmColors.Surface)
                            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(18.dp))
                            .clickable { loadBrowse(server, "") }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(accent.gradient),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                when (server.protocol) {
                                    "webdav" -> Icons.Filled.Cloud
                                    "ftp" -> Icons.Filled.Wifi
                                    else -> Icons.Filled.Storage
                                },
                                contentDescription = null,
                                tint = accent.onPrimary,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(server.name, fontWeight = FontWeight.Bold)
                            Text(
                                "${server.protocol.uppercase()} • ${server.host}",
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        IconButton(onClick = {
                            scope.launch { prefs.removeServer(server.id) }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف سرور", tint = CdmColors.Danger)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("smb" to "افزودن SMB", "ftp" to "افزودن FTP", "webdav" to "افزودن WebDAV")
                            .forEach { (protocol, label) ->
                                TextButton(onClick = { addServerProtocol = protocol }) {
                                    Text(label, fontWeight = FontWeight.Bold)
                                }
                            }
                    }
                }
                item { SectionTitle("دستگاه‌های DLNA") }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Wifi, contentDescription = null, tint = accent.primary)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("جستجوی تلویزیون و سرور مدیا", fontWeight = FontWeight.Bold)
                                    Text(
                                        "گوشی و دستگاه باید روی یک وای‌فای باشند.",
                                        color = CdmColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                if (loading && dlnaSearched) {
                                    CircularProgressIndicator(
                                        color = accent.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                } else {
                                    IconButton(onClick = {
                                        loading = true
                                        dlnaSearched = true
                                        scope.launch {
                                            runCatching { DlnaClient.discover() }
                                                .onSuccess { dlnaDevices = it }
                                                .onFailure {
                                                    Toast.makeText(
                                                        context,
                                                        "جستجوی DLNA ناموفق بود",
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                }
                                            loading = false
                                        }
                                    }) {
                                        Icon(Icons.Filled.Refresh, contentDescription = "جستجو")
                                    }
                                }
                            }
                            if (dlnaSearched && !loading && dlnaDevices.isEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "دستگاهی پیدا نشد.",
                                    color = CdmColors.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            dlnaDevices.forEach { device ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable { loadDlna(device, "0", "ریشه") }
                                        .padding(vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Filled.Movie, contentDescription = null, tint = accent.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Text(device.name, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(6.dp)) }
            }
        }
    }

    addServerProtocol?.let { protocol ->
        AddServerDialog(
            protocol = protocol,
            onDismiss = { addServerProtocol = null },
            onSave = { server ->
                scope.launch { prefs.saveServer(server) }
                addServerProtocol = null
            },
        )
    }
}

@Composable
private fun BrowseList(
    title: String,
    subtitle: String,
    entries: List<NetworkEntry>,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEntry: (NetworkEntry) -> Unit,
) {
    val accent = LocalAccent.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    Text(
                        subtitle,
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "بازخوانی")
                }
            }
        }
        if (loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent.primary)
                }
            }
        }
        error?.let { message ->
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(message, color = CdmColors.Danger, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (!loading && error == null && entries.isEmpty()) {
            item {
                Text(
                    "ویدیویی در این پوشه نیست.",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        items(entries, key = { it.path + it.name }) { entry ->
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CdmColors.Surface)
                    .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(18.dp))
                    .clickable { onEntry(entry) }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .then(if (entry.isDirectory) Modifier.background(CdmColors.SurfaceRaised) else Modifier.background(accent.gradient)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = if (entry.isDirectory) accent.primary else accent.onPrimary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(entry.name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!entry.isDirectory && entry.sizeBytes > 0) {
                        Text(
                            formatSize(entry.sizeBytes),
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddServerDialog(
    protocol: String,
    onDismiss: () -> Unit,
    onSave: (SavedServer) -> Unit,
) {
    val accent = LocalAccent.current
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember {
        mutableStateOf(
            when (protocol) {
                "smb" -> "445"
                "ftp" -> "21"
                else -> "443"
            }
        )
    }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var path by remember { mutableStateOf("") }

    @Composable
    fun field(
        value: String,
        onChange: (String) -> Unit,
        label: String,
        placeholder: String,
        passwordField: Boolean = false,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(label) },
            placeholder = { Text(placeholder, color = CdmColors.TextSecondary) },
            visualTransformation = if (passwordField) {
                PasswordVisualTransformation()
            } else {
                androidx.compose.ui.text.input.VisualTransformation.None
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent.primary,
                unfocusedBorderColor = CdmColors.CardBorder,
            ),
        )
        Spacer(Modifier.height(10.dp))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "افزودن سرور ${protocol.uppercase()}",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                field(name, { name = it }, "نام", "مثلاً کامپیوتر خانه")
                field(host, { host = it }, "آدرس سرور", "192.168.1.10")
                field(port, { port = it.filter { c -> c.isDigit() } }, "پورت", "")
                field(username, { username = it }, "نام کاربری (اختیاری)", "")
                field(password, { password = it }, "رمز عبور (اختیاری)", "", passwordField = true)
                field(
                    path,
                    { path = it },
                    when (protocol) {
                        "smb" -> "نام پوشه اشتراکی (Share)"
                        else -> "مسیر شروع (اختیاری)"
                    },
                    if (protocol == "smb") "Movies" else "/videos",
                )
                Text(
                    "اطلاعات سرور فقط روی گوشی شما ذخیره می‌شود.",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = host.isNotBlank(),
                onClick = {
                    onSave(
                        SavedServer(
                            id = UUID.randomUUID().toString(),
                            name = name.ifBlank { host.trim() },
                            protocol = protocol,
                            host = host.trim(),
                            port = port.toIntOrNull() ?: 0,
                            username = username.trim(),
                            password = password,
                            path = path.trim().trim('/'),
                        )
                    )
                },
            ) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}
