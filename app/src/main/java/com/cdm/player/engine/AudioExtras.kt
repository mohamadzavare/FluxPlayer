package com.cdm.player.engine

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Delays PCM audio by [delayMs] so sound can be re-synced with picture
 * (Bluetooth lag etc.). Positive values delay audio. Negative values cannot
 * make audio arrive before it is decoded, so they are clamped to 0 here and
 * the UI explains that; the stored setting still keeps the signed value.
 */
@UnstableApi
class DelayAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var delayMs: Int = 0

    private var ring: ByteArray = ByteArray(0)
    private var writePos = 0
    private var filled = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // Never throw here: an unhandled format would kill playback for
        // float/24-bit audio. Unknown encodings pass through with no delay.
        val bytesPerSample = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> 0
        }
        if (bytesPerSample == 0) {
            ring = ByteArray(0)
        } else {
            val bytesPerMs = inputAudioFormat.sampleRate *
                inputAudioFormat.channelCount * bytesPerSample / 1000
            ring = ByteArray((bytesPerMs * 2000).coerceAtLeast(1))
        }
        writePos = 0
        filled = 0
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        val delayBytes = delayBytes()
        if (delayBytes <= 0 || ring.isEmpty()) {
            output.put(inputBuffer)
        } else {
            val input = ByteArray(remaining)
            inputBuffer.get(input)
            val out = ByteArray(remaining)
            for (i in input.indices) {
                val readPos = (writePos - delayBytes + ring.size * 2) % ring.size
                out[i] = if (filled >= delayBytes) ring[readPos] else 0
                ring[writePos] = input[i]
                writePos = (writePos + 1) % ring.size
                if (filled < ring.size) filled++
            }
            output.put(out)
        }
        output.flip()
    }

    private fun delayBytes(): Int {
        if (delayMs <= 0 || ring.isEmpty()) return 0
        val format = inputAudioFormat
        val bytesPerSample = when (format.encoding) {
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> 2
        }
        val bytesPerMs = format.sampleRate * format.channelCount * bytesPerSample / 1000
        // Keep frame alignment (whole samples across channels).
        val frame = (format.channelCount * bytesPerSample).coerceAtLeast(1)
        return (bytesPerMs * delayMs.coerceAtMost(2000) / frame) * frame
    }

    override fun onFlush() {
        writePos = 0
        filled = 0
        ring.fill(0)
    }

    override fun onReset() {
        ring = ByteArray(0)
        writePos = 0
        filled = 0
    }
}

/** Volume boost (LoudnessEnhancer) + multi-band Equalizer on the player session. */
object AudioFx {
    private var enhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var sessionId: Int = 0

    fun attach(session: Int) {
        if (session == 0 || session == sessionId && enhancer != null) return
        release()
        sessionId = session
        enhancer = runCatching { LoudnessEnhancer(session) }.getOrNull()
        equalizer = runCatching { Equalizer(0, session) }.getOrNull()
    }

    /** percent 100..200 */
    fun setBoostPercent(percent: Int) {
        val gainMb = ((percent.coerceIn(100, 200) - 100) * 12).coerceAtMost(1200)
        runCatching {
            enhancer?.setTargetGain(gainMb)
            enhancer?.enabled = gainMb > 0
        }
    }

    fun bandCount(): Int = runCatching { equalizer?.numberOfBands?.toInt() ?: 0 }.getOrDefault(0)

    fun bandFreqHz(band: Int): Int =
        runCatching { (equalizer?.getCenterFreq(band.toShort()) ?: 0) / 1000 }.getOrDefault(0)

    fun bandRangeMb(): Pair<Int, Int> = runCatching {
        val r = equalizer?.bandLevelRange
        if (r != null && r.size == 2) r[0].toInt() to r[1].toInt() else -1500 to 1500
    }.getOrDefault(-1500 to 1500)

    fun getBandLevel(band: Int): Int =
        runCatching { equalizer?.getBandLevel(band.toShort())?.toInt() ?: 0 }.getOrDefault(0)

    fun setBandLevel(band: Int, levelMb: Int) {
        runCatching { equalizer?.setBandLevel(band.toShort(), levelMb.toShort()) }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
    }

    fun applyPreset(name: String): List<Int> {
        val count = bandCount()
        if (count == 0) return emptyList()
        val (min, max) = bandRangeMb()
        val span = max
        fun curve(values: List<Float>): List<Int> = List(count) { i ->
            val f = if (values.size == 1) values[0]
            else values[(i * (values.size - 1) / (count - 1).coerceAtLeast(1))]
            (f * span).toInt().coerceIn(min, max)
        }
        val levels = when (name) {
            "bass" -> curve(listOf(0.9f, 0.7f, 0.3f, 0f, 0f))
            "treble" -> curve(listOf(0f, 0f, 0.2f, 0.6f, 0.9f))
            "vocal" -> curve(listOf(-0.3f, 0.1f, 0.8f, 0.6f, 0.1f))
            "cinema" -> curve(listOf(0.8f, 0.4f, -0.1f, 0.3f, 0.7f))
            "night" -> curve(listOf(-0.6f, -0.2f, 0.3f, 0.2f, -0.2f))
            else -> List(count) { 0 }
        }
        levels.forEachIndexed { i, level -> setBandLevel(i, level) }
        return levels
    }

    fun release() {
        runCatching { enhancer?.release() }
        runCatching { equalizer?.release() }
        enhancer = null
        equalizer = null
        sessionId = 0
    }
}
