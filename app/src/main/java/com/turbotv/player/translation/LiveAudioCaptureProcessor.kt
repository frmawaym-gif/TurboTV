package com.turbotv.player.translation

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local-only ExoPlayer PCM audio tap.
 * Passes audio untouched to the device speakers and copies a 16kHz mono 16-bit PCM mirror
 * into an in-memory bounded queue for strictly on-device speech recognition.
 * Zero bytes ever leave the device.
 */
@UnstableApi
class LiveAudioCaptureProcessor : BaseAudioProcessor() {

    val captureEnabled = AtomicBoolean(false)
    private val pcmQueue = ArrayBlockingQueue<ByteArray>(256)

    private var srcSampleRate = 48_000
    private var srcChannels = 2
    private var srcEncoding = C.ENCODING_PCM_16BIT

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        srcSampleRate = inputAudioFormat.sampleRate
        srcChannels = inputAudioFormat.channelCount
        srcEncoding = inputAudioFormat.encoding
        // Pass through unmodified to speakers
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        // Always copy into output buffer for transparent playback
        val out = replaceOutputBuffer(remaining)
        val startPos = inputBuffer.position()
        out.put(inputBuffer)
        out.flip()

        if (captureEnabled.get() && (srcEncoding == C.ENCODING_PCM_16BIT || srcEncoding == C.ENCODING_PCM_FLOAT)) {
            inputBuffer.position(startPos)
            val mono16k = downsampleTo16kMono(inputBuffer, remaining)
            if (mono16k.isNotEmpty() && !pcmQueue.offer(mono16k)) {
                // Drop oldest frame if consumer lags to keep latency low
                pcmQueue.poll()
                pcmQueue.offer(mono16k)
            }
            inputBuffer.position(startPos + remaining)
        }
    }

    fun pollChunk(): ByteArray? = pcmQueue.poll()

    fun clearQueue() {
        pcmQueue.clear()
    }

    override fun onFlush() {
        pcmQueue.clear()
    }

    override fun onReset() {
        pcmQueue.clear()
    }

    private fun downsampleTo16kMono(buffer: ByteBuffer, byteCount: Int): ByteArray {
        val dup = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
        val bytesPerSample = if (srcEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameSize = bytesPerSample * srcChannels.coerceAtLeast(1)
        val totalFrames = byteCount / frameSize
        if (totalFrames <= 0) return ByteArray(0)

        val ratio = (srcSampleRate.toDouble() / 16_000.0).coerceAtLeast(1.0)
        val outFrames = (totalFrames / ratio).toInt().coerceAtLeast(1)
        val outBytes = ByteArray(outFrames * 2)
        val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until outFrames) {
            val frameIdx = (i * ratio).toInt().coerceAtMost(totalFrames - 1)
            val byteOffset = frameIdx * frameSize
            var sum = 0f
            for (ch in 0 until srcChannels.coerceAtLeast(1)) {
                val samplePos = byteOffset + ch * bytesPerSample
                if (samplePos + bytesPerSample <= dup.limit()) {
                    sum += if (srcEncoding == C.ENCODING_PCM_FLOAT) {
                        dup.getFloat(samplePos) * 32767f
                    } else {
                        dup.getShort(samplePos).toFloat()
                    }
                }
            }
            val mono = (sum / srcChannels.coerceAtLeast(1)).toInt().coerceIn(-32768, 32767).toShort()
            outBuf.putShort(mono)
        }
        return outBytes
    }
}
