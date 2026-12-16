package com.cdm.player.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Basic clip trimming with MediaExtractor + MediaMuxer (no re-encode, so it
 * is fast; cut points snap to keyframes) and GIF creation from extracted
 * frames with a small built-in GIF89a encoder.
 */
object TrimGif {

    suspend fun trim(
        context: Context,
        sourceUri: String,
        title: String,
        startMs: Long,
        endMs: Long,
    ): String = withContext(Dispatchers.IO) {
        require(endMs > startMs) { "زمان پایان باید بعد از شروع باشد" }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, Uri.parse(sourceUri), null)
            val outFile = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.cacheDir,
                "FluxPlayer-trim-${System.currentTimeMillis()}.mp4",
            )
            val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val trackMap = mutableMapOf<Int, Int>()
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    trackMap[i] = muxer.addTrack(format)
                }
            }
            check(trackMap.isNotEmpty()) { "ترک قابل برشی در این فایل نیست" }
            muxer.start()
            try {
                extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val buffer = ByteBuffer.allocate(1024 * 1024)
                val info = MediaCodec.BufferInfo()
                var firstPts = -1L
                while (true) {
                    val track = extractor.sampleTrackIndex
                    if (track < 0) break
                    val pts = extractor.sampleTime
                    if (pts > endMs * 1000) break
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    if (firstPts < 0) firstPts = pts
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = (pts - firstPts).coerceAtLeast(0)
                    info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else 0
                    trackMap[track]?.let { muxer.writeSampleData(it, buffer, info) }
                    extractor.advance()
                }
            } finally {
                runCatching { muxer.stop() }
                muxer.release()
            }
            publishToMovies(context, outFile, "video/mp4", title)
            outFile.absolutePath
        } finally {
            extractor.release()
        }
    }

    suspend fun makeGif(
        context: Context,
        sourceUri: String,
        title: String,
        startMs: Long,
        durationMs: Long = 4_000L,
        fps: Int = 8,
    ): String = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(sourceUri))
            val frameCount = (durationMs / 1000 * fps).toInt().coerceIn(4, 48)
            val frames = mutableListOf<Bitmap>()
            for (i in 0 until frameCount) {
                val timeUs = (startMs + i * 1000L / fps) * 1000
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: continue
                val scaled = Bitmap.createScaledBitmap(
                    frame,
                    320,
                    (320f * frame.height / frame.width.coerceAtLeast(1)).toInt().coerceIn(60, 320),
                    true,
                )
                frames.add(scaled)
            }
            check(frames.isNotEmpty()) { "فریمی برای ساخت GIF استخراج نشد" }
            val bytes = GifEncoder.encode(frames, delayCs = 100 / fps)
            val outFile = File(
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.cacheDir,
                "FluxPlayer-${System.currentTimeMillis()}.gif",
            )
            outFile.writeBytes(bytes)
            publishToMovies(context, outFile, "image/gif", title, pictures = true)
            outFile.absolutePath
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun publishToMovies(
        context: Context,
        file: File,
        mime: String,
        title: String,
        pictures: Boolean = false,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            val collection = if (pictures) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    (if (pictures) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES) + "/FluxPlayer",
                )
                put(MediaStore.MediaColumns.TITLE, title)
            }
            val uri = context.contentResolver.insert(collection, values) ?: return
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
        }
    }
}

/** Minimal GIF89a encoder (256-color cube palette + LZW). */
object GifEncoder {

    fun encode(frames: List<Bitmap>, delayCs: Int): ByteArray {
        val width = frames.first().width
        val height = frames.first().height
        val out = ByteArrayOutputStream()
        fun writeString(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeShort(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }
        writeString("GIF89a")
        writeShort(width)
        writeShort(height)
        out.write(0xF7) // global color table, 256 colors
        out.write(0)
        out.write(0)
        // 6x6x6 color cube + grayscale ramp
        for (r in 0 until 6) for (g in 0 until 6) for (b in 0 until 6) {
            out.write(r * 51); out.write(g * 51); out.write(b * 51)
        }
        for (i in 0 until 40) {
            val v = i * 255 / 39
            out.write(v); out.write(v); out.write(v)
        }
        // Netscape loop
        out.write(0x21); out.write(0xFF); out.write(11)
        writeString("NETSCAPE2.0")
        out.write(3); out.write(1); writeShort(0); out.write(0)

        val pixels = IntArray(width * height)
        for (frame in frames) {
            val bmp = if (frame.width == width && frame.height == height) frame
            else Bitmap.createScaledBitmap(frame, width, height, true)
            bmp.getPixels(pixels, 0, width, 0, 0, width, height)
            val indexed = ByteArray(pixels.size) { i ->
                val c = pixels[i]
                val r = ((c shr 16) and 0xFF) / 51
                val g = ((c shr 8) and 0xFF) / 51
                val b = (c and 0xFF) / 51
                (r * 36 + g * 6 + b).toByte()
            }
            // Graphic control extension
            out.write(0x21); out.write(0xF9); out.write(4); out.write(0)
            writeShort(delayCs)
            out.write(0); out.write(0)
            // Image descriptor
            out.write(0x2C)
            writeShort(0); writeShort(0); writeShort(width); writeShort(height)
            out.write(0)
            out.write(8) // LZW minimum code size
            val compressed = lzw(indexed)
            var offset = 0
            while (offset < compressed.size) {
                val chunk = minOf(255, compressed.size - offset)
                out.write(chunk)
                out.write(compressed, offset, chunk)
                offset += chunk
            }
            out.write(0)
        }
        out.write(0x3B)
        return out.toByteArray()
    }

    private fun lzw(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var bitBuffer = 0
        var bitCount = 0
        fun emit(code: Int, size: Int) {
            bitBuffer = bitBuffer or (code shl bitCount)
            bitCount += size
            while (bitCount >= 8) {
                out.write(bitBuffer and 0xFF)
                bitBuffer = bitBuffer ushr 8
                bitCount -= 8
            }
        }
        val clearCode = 256
        val endCode = 257
        var nextCode = 258
        var codeSize = 9
        val table = HashMap<Int, Int>()
        emit(clearCode, codeSize)
        if (data.isEmpty()) {
            emit(endCode, codeSize)
            if (bitCount > 0) out.write(bitBuffer and 0xFF)
            return out.toByteArray()
        }
        var prefix = data[0].toInt() and 0xFF
        for (i in 1 until data.size) {
            val k = data[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val existing = table[key]
            if (existing != null) {
                prefix = existing
            } else {
                emit(prefix, codeSize)
                if (nextCode < 4096) {
                    table[key] = nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) codeSize++
                } else {
                    emit(clearCode, codeSize)
                    table.clear()
                    nextCode = 258
                    codeSize = 9
                }
                prefix = k
            }
        }
        emit(prefix, codeSize)
        emit(endCode, codeSize)
        if (bitCount > 0) out.write(bitBuffer and 0xFF)
        return out.toByteArray()
    }
}
