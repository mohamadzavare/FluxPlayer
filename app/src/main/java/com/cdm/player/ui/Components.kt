package com.cdm.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cdm.player.ui.theme.CdmColors
import com.cdm.player.ui.theme.LocalAccent
import java.util.Locale

fun faNum(value: String): String {
    val fa = "۰۱۲۳۴۵۶۷۸۹"
    return value.map { c -> if (c in '0'..'9') fa[c - '0'] else c }.joinToString("")
}

fun faNum(value: Int): String = faNum(value.toString())
fun faNum(value: Long): String = faNum(value.toString())

fun formatDuration(ms: Long): String {
    if (ms <= 0) return faNum("0:00")
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    val raw = if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
    return faNum(raw)
}

fun formatSize(bytes: Long): String {
    if (bytes <= 0) return faNum("0") + " بایت"
    val kb = 1024.0
    val mb = kb * 1024
    val gb = mb * 1024
    val (value, unit) = when {
        bytes >= gb -> bytes / gb to "GB"
        bytes >= mb -> bytes / mb to "MB"
        bytes >= kb -> bytes / kb to "KB"
        else -> bytes.toDouble() to "بایت"
    }
    val raw = if (value >= 100 || value % 1.0 == 0.0) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.1f", value)
    }
    return faNum(raw) + " " + unit
}

fun formatResolution(width: Int, height: Int): String {
    val h = maxOf(width, height)
    val short = minOf(width, height)
    val label = when {
        short >= 2160 || h >= 3840 -> "4K"
        short >= 1440 -> "1440p"
        short >= 1080 -> "1080p"
        short >= 720 -> "720p"
        short >= 480 -> "480p"
        short > 0 -> "${short}p"
        else -> "نامشخص"
    }
    return faNum(label)
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(CdmColors.Surface)
            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) { content() }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(16.dp))
            .background(accent.gradient)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = accent.onPrimary,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
fun ToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    icon: ImageVector,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = LocalAccent.current.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (desc.isNotBlank()) {
                Text(desc, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LocalAccent.current.onPrimary,
                checkedTrackColor = LocalAccent.current.primary,
                uncheckedThumbColor = CdmColors.TextSecondary,
                uncheckedTrackColor = CdmColors.SurfaceRaised,
                uncheckedBorderColor = CdmColors.CardBorder,
            ),
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}
