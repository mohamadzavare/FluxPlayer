package com.cdm.player.engine

import android.content.Context
import com.cdm.player.BuildConfig
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class UpdateInfo(
    val latestVersion: String,
    val currentVersion: String,
    val releaseNotes: String,
    val apkUrl: String?,
    val apkName: String?,
    val isNewer: Boolean,
)

object UpdateChecker {
    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /**
     * Normalizes release tags such as "v1.5", "V1.5", "v.1.5", "v..1.5.0"
     * and "1.5" to a plain dotted version ("1.5" / "1.5.0").
     * Returns "" when the tag contains no version number at all.
     */
    internal fun normalizeVersion(raw: String): String {
        val match = Regex("""\d+(?:[._-]\d+)*""").find(raw.trim()) ?: return ""
        return match.value
            .replace('_', '.')
            .replace('-', '.')
            .split('.')
            .filter { it.isNotEmpty() }
            .joinToString(".") { it.trimStart('0').ifEmpty { "0" } }
    }

    internal fun compareVersions(a: String, b: String): Int {
        fun parts(v: String): List<Int> =
            normalizeVersion(v)
                .split('.')
                .filter { it.isNotEmpty() }
                .map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /** Accepts "owner/repo" as well as a pasted GitHub URL. */
    private fun cleanRepo(repo: String): String {
        var clean = repo.trim().trim('/')
        clean = clean.removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
        if (clean.endsWith(".git", ignoreCase = true)) {
            clean = clean.dropLast(4).trim('/')
        }
        // Keep only owner/repo if extra path segments were pasted.
        val segments = clean.split('/').filter { it.isNotBlank() }
        if (segments.size > 2) clean = segments.take(2).joinToString("/")
        return clean
    }

    suspend fun check(repo: String): UpdateInfo = withContext(Dispatchers.IO) {
        val clean = cleanRepo(repo)
        require(clean.contains('/')) { "نام ریپو درست نیست؛ مثل username/repo وارد کنید" }
        val conn = (URL("https://api.github.com/repos/$clean/releases/latest")
            .openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            // Never serve a stale cached response for the update check.
            useCaches = false
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Flux-Player")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Pragma", "no-cache")
        }
        try {
            val code = conn.responseCode
            if (code == 404) error("ریلیزی برای این ریپو پیدا نشد")
            if (code == 403 || code == 429) {
                error("گیت‌هاب موقتاً درخواست را محدود کرده است؛ کمی بعد دوباره تلاش کنید")
            }
            if (code !in 200..299) error("بررسی به‌روزرسانی ناموفق بود (کد $code)")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val rawTag = json.optString("tag_name")
            val latest = normalizeVersion(rawTag)
            val notes = json.optString("body")

            // Pick the best .apk asset: prefer a Flux-named release APK,
            // avoid debug builds, then prefer the larger file.
            var apkUrl: String? = null
            var apkName: String? = null
            var bestScore = Int.MIN_VALUE
            var bestSize = -1L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val name = a.optString("name")
                    if (!name.endsWith(".apk", ignoreCase = true)) continue
                    val url = a.optString("browser_download_url")
                    if (url.isBlank()) continue
                    var score = 0
                    if (name.contains("flux", ignoreCase = true)) score += 2
                    if (name.contains("debug", ignoreCase = true)) score -= 4
                    val size = a.optLong("size", 0L)
                    if (score > bestScore || (score == bestScore && size > bestSize)) {
                        bestScore = score
                        bestSize = size
                        apkUrl = url
                        apkName = name
                    }
                }
            }
            UpdateInfo(
                latestVersion = latest.ifBlank { currentVersion },
                currentVersion = currentVersion,
                releaseNotes = notes,
                apkUrl = apkUrl,
                apkName = apkName,
                isNewer = latest.isNotBlank() && compareVersions(latest, currentVersion) > 0,
            )
        } catch (e: IOException) {
            throw IllegalStateException(
                "ارتباط با گیت‌هاب برقرار نشد؛ اینترنت را بررسی کنید و دوباره تلاش کنید",
                e,
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        url: String,
        fileName: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeName = File(fileName.ifBlank { "Flux-Player.apk" }).name
            .ifBlank { "Flux-Player.apk" }
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val out = File(dir, safeName)
        if (out.exists()) out.delete()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 60000
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("User-Agent", "Flux-Player")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Pragma", "no-cache")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("دانلود به‌روزرسانی ناموفق بود (کد $code)")
            val total = conn.contentLengthLong
            var done = 0L
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val p = done.toFloat() / total
                            withContext(Dispatchers.Main) { onProgress(p) }
                        }
                    }
                }
            }
            if (done <= 0L || !out.exists() || out.length() <= 0L) {
                error("فایل به‌روزرسانی خالی دانلود شد؛ دوباره تلاش کنید")
            }
            if (total > 0 && done < total) {
                error("دانلود به‌روزرسانی کامل نشد؛ دوباره تلاش کنید")
            }
            withContext(Dispatchers.Main) { onProgress(1f) }
            out
        } catch (e: IOException) {
            out.delete()
            throw IllegalStateException(
                "دانلود به‌روزرسانی ناموفق بود؛ اینترنت را بررسی کنید و دوباره تلاش کنید",
                e,
            )
        } catch (e: Throwable) {
            out.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
                .onFailure {
                    throw IllegalStateException(
                        "صفحهٔ اجازهٔ نصب باز نشد؛ از تنظیمات گوشی اجازهٔ نصب بدهید",
                        it,
                    )
                }
        }
    }

    fun installApk(context: Context, file: File) {
        if (!file.exists() || file.length() <= 0L) {
            throw IllegalStateException("فایل به‌روزرسانی پیدا نشد؛ دوباره دانلود کنید")
        }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            throw IllegalStateException("نصب به‌روزرسانی شروع نشد؛ دوباره تلاش کنید", e)
        }
    }
}
