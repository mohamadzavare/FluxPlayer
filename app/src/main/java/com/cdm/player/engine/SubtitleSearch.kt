package com.cdm.player.engine

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

data class OnlineSubtitle(
    val fileName: String,
    val language: String,
    val downloadUrl: String,
    val downloads: Int,
)

/**
 * Subtitle search/download via the legacy OpenSubtitles REST endpoint, which
 * works without an API key (the new api.opensubtitles.com requires one).
 * Search is by cleaned file name; results are SRT files the player renders
 * with its own external-subtitle engine.
 */
object SubtitleSearch {

    private const val USER_AGENT = "TemporaryUserAgent"

    fun cleanQuery(title: String): String {
        var q = title.substringBeforeLast('.')
        q = q.replace(Regex("(?i)\\b(1080p|720p|480p|2160p|4k|bluray|web[- ]?dl|webrip|hdrip|dvdrip|x264|x265|h264|h265|hevc|aac|ac3|dts|10bit|hdr|remux|proper|repack|extended|unrated)\\b"), " ")
        q = q.replace(Regex("[._\\[\\](){}-]+"), " ")
        return q.replace(Regex("\\s+"), " ").trim()
    }

    /** language: "fa" or "en" */
    suspend fun search(title: String, language: String): List<OnlineSubtitle> =
        withContext(Dispatchers.IO) {
            val query = cleanQuery(title)
            require(query.isNotBlank()) { "نام ویدیو برای جستجوی زیرنویس مناسب نیست" }
            val langCode = if (language == "fa") "fas" else "eng"
            val encoded = URLEncoder.encode(query.lowercase(), "UTF-8").replace("+", "%20")
            val url = URL("https://rest.opensubtitles.org/search/query-$encoded/sublanguageid-$langCode")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("سرویس زیرنویس پاسخ نداد (کد $code)")
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
                val arr = JSONArray(body)
                val results = mutableListOf<OnlineSubtitle>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val link = o.optString("SubDownloadLink")
                    val name = o.optString("SubFileName")
                    if (link.isBlank() || name.isBlank()) continue
                    if (!name.endsWith(".srt", ignoreCase = true)) continue
                    results.add(
                        OnlineSubtitle(
                            fileName = name,
                            language = language,
                            downloadUrl = link,
                            downloads = o.optString("SubDownloadsCnt").toIntOrNull() ?: 0,
                        )
                    )
                }
                results.sortedByDescending { it.downloads }.take(30)
            } finally {
                conn.disconnect()
            }
        }

    /** Download (gzip) SRT into cache dir; returns the file. */
    suspend fun download(subtitle: OnlineSubtitle, cacheDir: File): File =
        withContext(Dispatchers.IO) {
            val dir = File(cacheDir, "subtitles").apply { mkdirs() }
            val safeName = subtitle.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val target = File(dir, safeName)
            val conn = (URL(subtitle.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("دانلود زیرنویس ناموفق بود")
                }
                val raw = conn.inputStream
                val stream = if (subtitle.downloadUrl.endsWith(".gz", ignoreCase = true) ||
                    conn.contentType?.contains("gzip") == true
                ) {
                    runCatching { GZIPInputStream(raw) }.getOrDefault(raw)
                } else raw
                stream.use { input ->
                    target.outputStream().use { out -> input.copyTo(out) }
                }
                if (target.length() == 0L) throw IllegalStateException("فایل زیرنویس خالی است")
                target
            } finally {
                conn.disconnect()
            }
        }

    fun manualSearchUrl(title: String, language: String): String {
        val q = URLEncoder.encode(cleanQuery(title), "UTF-8")
        val lang = if (language == "fa") "fas" else "eng"
        return "https://www.opensubtitles.org/en/search2/sublanguageid-$lang/moviename-$q"
    }
}
