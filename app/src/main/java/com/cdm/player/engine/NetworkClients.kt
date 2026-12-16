package com.cdm.player.engine

import android.util.Base64
import com.cdm.player.data.NetworkEntry
import com.cdm.player.data.SavedServer
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.util.EnumSet
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient

val VIDEO_EXTENSIONS = setOf(
    "mp4", "mkv", "avi", "mov", "webm", "ts", "m2ts", "wmv", "flv", "3gp",
    "mpg", "mpeg", "m4v", "ogv", "rmvb", "vob", "asf", "f4v",
)

fun isVideoName(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

/**
 * Local HTTP proxy: ExoPlayer only speaks http(s)/file/content, so SMB, FTP
 * and authenticated WebDAV files are re-served from 127.0.0.1 with Range
 * support (seeking works). One stream is registered at a time per token.
 */
object StreamProxy {
    private data class Source(
        val size: Long,
        val mime: String,
        val open: (offset: Long) -> InputStream,
    )

    private val sources = mutableMapOf<String, Source>()
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()

    @Synchronized
    private fun ensureStarted(): Int {
        val existing = serverSocket
        if (existing != null && !existing.isClosed) return existing.localPort
        val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        pool.execute {
            while (!socket.isClosed) {
                runCatching {
                    val client = socket.accept()
                    pool.execute { handle(client) }
                }
            }
        }
        return socket.localPort
    }

    fun register(size: Long, mime: String, open: (offset: Long) -> InputStream): String {
        val port = ensureStarted()
        val token = UUID.randomUUID().toString()
        synchronized(sources) {
            if (sources.size > 8) sources.clear()
            sources[token] = Source(size, mime, open)
        }
        return "http://127.0.0.1:$port/stream/$token"
    }

    private fun handle(client: Socket) {
        client.use { socket ->
            runCatching {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val requestLine = reader.readLine() ?: return
                var rangeStart = 0L
                var rangeEnd = -1L
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        val spec = line.substringAfter("bytes=").trim()
                        val parts = spec.split('-')
                        rangeStart = parts.getOrNull(0)?.toLongOrNull() ?: 0L
                        rangeEnd = parts.getOrNull(1)?.toLongOrNull() ?: -1L
                    }
                }
                val token = requestLine.split(' ').getOrNull(1)
                    ?.substringAfter("/stream/")?.substringBefore('?') ?: return
                val source = synchronized(sources) { sources[token] } ?: run {
                    writeStatus(socket.getOutputStream(), 404, "Not Found")
                    return
                }
                val total = source.size
                val end = if (rangeEnd in 0 until total) rangeEnd else total - 1
                val length = (end - rangeStart + 1).coerceAtLeast(0)
                val out = socket.getOutputStream()
                val header = buildString {
                    if (rangeStart > 0 || rangeEnd >= 0) {
                        append("HTTP/1.1 206 Partial Content\r\n")
                        append("Content-Range: bytes $rangeStart-$end/$total\r\n")
                    } else {
                        append("HTTP/1.1 200 OK\r\n")
                    }
                    append("Content-Type: ${source.mime}\r\n")
                    append("Content-Length: $length\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(header.toByteArray(Charsets.US_ASCII))
                if (length > 0) {
                    source.open(rangeStart).use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var remaining = length
                        while (remaining > 0) {
                            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            remaining -= read
                        }
                    }
                }
                out.flush()
            }
        }
    }

    private fun writeStatus(out: OutputStream, code: Int, text: String) {
        out.write("HTTP/1.1 $code $text\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        out.flush()
    }
}

private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "mp4", "m4v" -> "video/mp4"
    "mkv" -> "video/x-matroska"
    "webm" -> "video/webm"
    "avi" -> "video/x-msvideo"
    "mov" -> "video/quicktime"
    "ts", "m2ts" -> "video/mp2t"
    else -> "application/octet-stream"
}

/** SMB / FTP / WebDAV browsing + playback URL (via [StreamProxy]). */
object NetworkClients {

    suspend fun list(server: SavedServer, path: String): List<NetworkEntry> =
        withContext(Dispatchers.IO) {
            when (server.protocol) {
                "smb" -> listSmb(server, path)
                "ftp" -> listFtp(server, path)
                "webdav" -> listWebDav(server, path)
                else -> emptyList()
            }
        }

    suspend fun playbackUrl(server: SavedServer, entry: NetworkEntry): String =
        withContext(Dispatchers.IO) {
            when (server.protocol) {
                "smb" -> StreamProxy.register(entry.sizeBytes, mimeFor(entry.name)) { offset ->
                    openSmbStream(server, entry.path, offset)
                }
                "ftp" -> StreamProxy.register(entry.sizeBytes, mimeFor(entry.name)) { offset ->
                    openFtpStream(server, entry.path, offset)
                }
                "webdav" -> StreamProxy.register(entry.sizeBytes, mimeFor(entry.name)) { offset ->
                    openWebDavStream(server, entry.path, offset)
                }
                else -> entry.path
            }
        }

    // ------------------------------------------------------------------ SMB
    private fun smbShare(server: SavedServer, shareName: String): Pair<SMBClient, DiskShare> {
        val client = SMBClient()
        val connection = client.connect(server.host, if (server.port > 0) server.port else 445)
        val auth = if (server.username.isBlank()) {
            AuthenticationContext.anonymous()
        } else {
            AuthenticationContext(server.username, server.password.toCharArray(), null)
        }
        val session = connection.authenticate(auth)
        val share = session.connectShare(shareName) as DiskShare
        return client to share
    }

    private fun splitSmbPath(server: SavedServer, path: String): Pair<String, String> {
        val combined = listOf(server.path, path).joinToString("/")
            .replace('\\', '/').trim('/')
        val parts = combined.split('/').filter { it.isNotBlank() }
        val share = parts.firstOrNull() ?: ""
        val rest = parts.drop(1).joinToString("\\")
        return share to rest
    }

    private fun listSmb(server: SavedServer, path: String): List<NetworkEntry> {
        val (shareName, dir) = splitSmbPath(server, path)
        require(shareName.isNotBlank()) {
            "نام پوشه اشتراکی (Share) را در مسیر سرور وارد کنید؛ مثلاً: Movies"
        }
        val (client, share) = smbShare(server, shareName)
        try {
            return share.list(dir)
                .filter { it.fileName != "." && it.fileName != ".." }
                .map { info ->
                    val isDir = info.fileAttributes and 0x10L != 0L
                    NetworkEntry(
                        name = info.fileName,
                        path = listOf(path.trim('/'), info.fileName)
                            .filter { it.isNotBlank() }.joinToString("/"),
                        isDirectory = isDir,
                        sizeBytes = info.endOfFile,
                    )
                }
                .filter { it.isDirectory || isVideoName(it.name) }
                .sortedWith(compareByDescending<NetworkEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            runCatching { share.close() }
            runCatching { client.close() }
        }
    }

    private fun openSmbStream(server: SavedServer, path: String, offset: Long): InputStream {
        val (shareName, filePath) = splitSmbPath(server, path)
        val (client, share) = smbShare(server, shareName)
        val file = share.openFile(
            filePath,
            EnumSet.of(AccessMask.GENERIC_READ),
            EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
            EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),
            SMB2CreateDisposition.FILE_OPEN,
            EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
        )
        val raw = file.inputStream
        if (offset > 0) {
            var skipped = 0L
            val buffer = ByteArray(64 * 1024)
            while (skipped < offset) {
                val read = raw.read(buffer, 0, minOf(buffer.size.toLong(), offset - skipped).toInt())
                if (read < 0) break
                skipped += read
            }
        }
        return object : InputStream() {
            override fun read(): Int = raw.read()
            override fun read(b: ByteArray, off: Int, len: Int): Int = raw.read(b, off, len)
            override fun close() {
                runCatching { raw.close() }
                runCatching { file.close() }
                runCatching { share.close() }
                runCatching { client.close() }
            }
        }
    }

    // ------------------------------------------------------------------ FTP
    private fun ftpClient(server: SavedServer): FTPClient {
        val ftp = FTPClient()
        ftp.connectTimeout = 15_000
        ftp.connect(server.host, if (server.port > 0) server.port else 21)
        val user = server.username.ifBlank { "anonymous" }
        val pass = if (server.username.isBlank()) "cdm@player" else server.password
        check(ftp.login(user, pass)) { "ورود به سرور FTP ناموفق بود" }
        ftp.enterLocalPassiveMode()
        ftp.setFileType(FTP.BINARY_FILE_TYPE)
        ftp.controlEncoding = "UTF-8"
        return ftp
    }

    private fun ftpPath(server: SavedServer, path: String): String {
        val combined = "/" + listOf(server.path, path).joinToString("/").trim('/')
        return combined.replace("//", "/")
    }

    private fun listFtp(server: SavedServer, path: String): List<NetworkEntry> {
        val ftp = ftpClient(server)
        try {
            return ftp.listFiles(ftpPath(server, path))
                .filter { it.name != "." && it.name != ".." }
                .map { file ->
                    NetworkEntry(
                        name = file.name,
                        path = listOf(path.trim('/'), file.name)
                            .filter { it.isNotBlank() }.joinToString("/"),
                        isDirectory = file.isDirectory,
                        sizeBytes = file.size,
                    )
                }
                .filter { it.isDirectory || isVideoName(it.name) }
                .sortedWith(compareByDescending<NetworkEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            runCatching { ftp.logout() }
            runCatching { ftp.disconnect() }
        }
    }

    private fun openFtpStream(server: SavedServer, path: String, offset: Long): InputStream {
        val ftp = ftpClient(server)
        if (offset > 0) ftp.restartOffset = offset
        val raw = ftp.retrieveFileStream(ftpPath(server, path))
            ?: throw IllegalStateException("فایل روی سرور FTP باز نشد")
        return object : InputStream() {
            override fun read(): Int = raw.read()
            override fun read(b: ByteArray, off: Int, len: Int): Int = raw.read(b, off, len)
            override fun close() {
                runCatching { raw.close() }
                runCatching { ftp.completePendingCommand() }
                runCatching { ftp.logout() }
                runCatching { ftp.disconnect() }
            }
        }
    }

    // --------------------------------------------------------------- WebDAV
    private fun webDavBase(server: SavedServer): String {
        val scheme = if (server.port == 443 || server.host.startsWith("https://")) "https" else "http"
        val host = server.host.removePrefix("https://").removePrefix("http://").trim('/')
        val portPart = if (server.port > 0 && server.port != 80 && server.port != 443) ":${server.port}" else ""
        return "$scheme://$host$portPart"
    }

    private fun webDavUrl(server: SavedServer, path: String): String {
        val combined = listOf(server.path, path).joinToString("/").trim('/')
        val encoded = combined.split('/').filter { it.isNotBlank() }
            .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        return webDavBase(server) + if (encoded.isBlank()) "/" else "/$encoded"
    }

    private fun webDavConnection(server: SavedServer, url: String, method: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        if (server.username.isNotBlank()) {
            val token = Base64.encodeToString(
                "${server.username}:${server.password}".toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP,
            )
            conn.setRequestProperty("Authorization", "Basic $token")
        }
        return conn
    }

    private fun listWebDav(server: SavedServer, path: String): List<NetworkEntry> {
        val url = webDavUrl(server, path).trimEnd('/') + "/"
        val conn = webDavConnection(server, url, "PROPFIND")
        conn.setRequestProperty("Depth", "1")
        conn.setRequestProperty("Content-Type", "application/xml; charset=utf-8")
        conn.doOutput = true
        conn.outputStream.use { out ->
            out.write(
                """<?xml version="1.0"?><propfind xmlns="DAV:"><prop><displayname/><resourcetype/><getcontentlength/></prop></propfind>"""
                    .toByteArray(Charsets.UTF_8)
            )
        }
        try {
            check(conn.responseCode in 200..299) {
                "سرور WebDAV پاسخ نداد (کد ${conn.responseCode})"
            }
            val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
            val entries = mutableListOf<NetworkEntry>()
            val responseRegex = Regex("(?is)<(?:\\w+:)?response[^>]*>(.*?)</(?:\\w+:)?response>")
            for (match in responseRegex.findAll(xml)) {
                val block = match.groupValues[1]
                val href = Regex("(?is)<(?:\\w+:)?href[^>]*>(.*?)</(?:\\w+:)?href>")
                    .find(block)?.groupValues?.get(1)?.trim() ?: continue
                val decoded = runCatching {
                    java.net.URLDecoder.decode(href, "UTF-8")
                }.getOrDefault(href)
                val name = decoded.trim('/').substringAfterLast('/')
                if (name.isBlank()) continue
                val currentName = path.trim('/').substringAfterLast('/')
                if (name == currentName || name == server.path.trim('/').substringAfterLast('/')) continue
                val isDir = block.contains("collection", ignoreCase = true)
                val size = Regex("(?is)<(?:\\w+:)?getcontentlength[^>]*>(\\d+)<")
                    .find(block)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                entries.add(
                    NetworkEntry(
                        name = name,
                        path = listOf(path.trim('/'), name)
                            .filter { it.isNotBlank() }.joinToString("/"),
                        isDirectory = isDir,
                        sizeBytes = size,
                    )
                )
            }
            return entries
                .filter { it.isDirectory || isVideoName(it.name) }
                .sortedWith(compareByDescending<NetworkEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            conn.disconnect()
        }
    }

    private fun openWebDavStream(server: SavedServer, path: String, offset: Long): InputStream {
        val conn = webDavConnection(server, webDavUrl(server, path), "GET")
        if (offset > 0) conn.setRequestProperty("Range", "bytes=$offset-")
        check(conn.responseCode in 200..299) { "فایل WebDAV باز نشد" }
        val raw = conn.inputStream
        return object : InputStream() {
            override fun read(): Int = raw.read()
            override fun read(b: ByteArray, off: Int, len: Int): Int = raw.read(b, off, len)
            override fun close() {
                runCatching { raw.close() }
                conn.disconnect()
            }
        }
    }
}

data class DlnaDevice(
    val name: String,
    val controlUrl: String,
    val location: String,
)

/** DLNA/UPnP: SSDP discovery + ContentDirectory Browse (SOAP). */
object DlnaClient {

    suspend fun discover(timeoutMs: Int = 3500): List<DlnaDevice> = withContext(Dispatchers.IO) {
        val locations = linkedSetOf<String>()
        val socket = DatagramSocket()
        try {
            socket.soTimeout = 700
            val message = buildString {
                append("M-SEARCH * HTTP/1.1\r\n")
                append("HOST: 239.255.255.250:1900\r\n")
                append("MAN: \"ssdp:discover\"\r\n")
                append("MX: 3\r\n")
                append("ST: urn:schemas-upnp-org:device:MediaServer:1\r\n\r\n")
            }.toByteArray(Charsets.US_ASCII)
            val address = InetAddress.getByName("239.255.255.250")
            repeat(2) {
                socket.send(DatagramPacket(message, message.size, address, 1900))
            }
            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(4096)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length, Charsets.US_ASCII)
                    Regex("(?im)^LOCATION:\\s*(\\S+)").find(text)?.let {
                        locations.add(it.groupValues[1].trim())
                    }
                } catch (e: Exception) {
                    // timeout tick; keep waiting until deadline
                }
            }
        } finally {
            socket.close()
        }
        locations.mapNotNull { location -> runCatching { describe(location) }.getOrNull() }
    }

    private fun describe(location: String): DlnaDevice? {
        val conn = URL(location).openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 5_000
        try {
            if (conn.responseCode !in 200..299) return null
            val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
            val name = Regex("(?is)<friendlyName>(.*?)</friendlyName>")
                .find(xml)?.groupValues?.get(1)?.trim() ?: "دستگاه DLNA"
            val serviceBlock = Regex(
                "(?is)<service>.*?<serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType>.*?</service>"
            ).find(xml)?.value ?: return null
            val controlPath = Regex("(?is)<controlURL>(.*?)</controlURL>")
                .find(serviceBlock)?.groupValues?.get(1)?.trim() ?: return null
            val controlUrl = URL(URL(location), controlPath).toString()
            return DlnaDevice(name = name, controlUrl = controlUrl, location = location)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun browse(device: DlnaDevice, objectId: String): List<NetworkEntry> =
        withContext(Dispatchers.IO) {
            val body = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
<s:Body><u:Browse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
<ObjectID>$objectId</ObjectID><BrowseFlag>BrowseDirectChildren</BrowseFlag>
<Filter>*</Filter><StartingIndex>0</StartingIndex><RequestedCount>200</RequestedCount>
<SortCriteria></SortCriteria></u:Browse></s:Body></s:Envelope>"""
            val conn = URL(device.controlUrl).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "text/xml; charset=utf-8")
            conn.setRequestProperty(
                "SOAPACTION",
                "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\"",
            )
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            try {
                check(conn.responseCode in 200..299) { "مرور دستگاه DLNA ناموفق بود" }
                val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
                val result = Regex("(?is)<Result>(.*?)</Result>")
                    .find(xml)?.groupValues?.get(1)
                    ?.replace("&lt;", "<")?.replace("&gt;", ">")
                    ?.replace("&quot;", "\"")?.replace("&amp;", "&")
                    ?: return@withContext emptyList()
                val entries = mutableListOf<NetworkEntry>()
                Regex("(?is)<container[^>]*id=\"([^\"]+)\"[^>]*>(.*?)</container>")
                    .findAll(result).forEach { match ->
                        val title = Regex("(?is)<dc:title>(.*?)</dc:title>")
                            .find(match.groupValues[2])?.groupValues?.get(1) ?: "پوشه"
                        entries.add(NetworkEntry(title, match.groupValues[1], true))
                    }
                Regex("(?is)<item[^>]*>(.*?)</item>").findAll(result).forEach { match ->
                    val block = match.groupValues[1]
                    val title = Regex("(?is)<dc:title>(.*?)</dc:title>")
                        .find(block)?.groupValues?.get(1) ?: "ویدیو"
                    val res = Regex("(?is)<res[^>]*>(https?://[^<]+)</res>")
                        .find(block)?.groupValues?.get(1) ?: return@forEach
                    val size = Regex("size=\"(\\d+)\"").find(block)
                        ?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    entries.add(NetworkEntry(title, res, false, size))
                }
                entries
            } finally {
                conn.disconnect()
            }
        }
}
