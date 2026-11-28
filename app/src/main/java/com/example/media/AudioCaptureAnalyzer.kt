package com.example.media

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class MicAudioTelemetry(
    val isListening: Boolean = false,
    val isClipRecording: Boolean = false,
    val clipElapsedSec: Int = 0,
    val clipMaxSec: Int = 8,
    val peakHz: Int = 0,
    val decibels: Int = 0,
    val bars: List<Float> = List(14) { 0.08f }
)

class AudioCaptureAnalyzer(private val scope: CoroutineScope) {

    private val _telemetry = MutableStateFlow(MicAudioTelemetry())
    val telemetry: StateFlow<MicAudioTelemetry> = _telemetry.asStateFlow()

    private var job: Job? = null
    private var audioRecord: AudioRecord? = null

    private val clipLock = Any()
    private var clipPcmStream: ByteArrayOutputStream? = null
    private var clipPeakHzMax: Int = 0
    private var clipCallback: ((ByteArray?, Int) -> Unit)? = null

    @SuppressLint("MissingPermission")
    fun start() {
        if (job?.isActive == true) return
        startInternal(recordClip = false, maxSeconds = 8, onClipReady = null)
    }

    @SuppressLint("MissingPermission")
    fun startClipRecording(
        maxSeconds: Int = 8,
        onClipReady: (wavBytes: ByteArray?, peakHz: Int) -> Unit
    ) {
        stop()
        startInternal(recordClip = true, maxSeconds = maxSeconds, onClipReady = onClipReady)
    }

    fun stopClipAndAnalyze() {
        val wav: ByteArray?
        val peak: Int
        val cb: ((ByteArray?, Int) -> Unit)?
        synchronized(clipLock) {
            cb = clipCallback
            clipCallback = null
            val pcm = clipPcmStream?.toByteArray()
            clipPcmStream = null
            peak = clipPeakHzMax
            wav = if (pcm != null && pcm.size >= SAMPLE_RATE * 2) {
                wrapPcmAsWav(pcm, SAMPLE_RATE)
            } else {
                null
            }
        }
        stopRecorderOnly()
        cb?.invoke(wav, peak)
    }

    @SuppressLint("MissingPermission")
    private fun startInternal(
        recordClip: Boolean,
        maxSeconds: Int,
        onClipReady: ((ByteArray?, Int) -> Unit)?
    ) {
        synchronized(clipLock) {
            if (recordClip) {
                clipPcmStream = ByteArrayOutputStream(SAMPLE_RATE * 2 * maxSeconds)
                clipPeakHzMax = 0
                clipCallback = onClipReady
            } else {
                clipPcmStream = null
                clipCallback = null
            }
        }

        job = scope.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                if (recordClip) {
                    val cb = synchronized(clipLock) {
                        val c = clipCallback
                        clipCallback = null
                        clipPcmStream = null
                        c
                    }
                    cb?.invoke(null, 0)
                }
                return@launch
            }

            audioRecord = recorder
            val buffer = ShortArray(1024)
            val byteBuf = ByteArray(buffer.size * 2)
            val maxPcmBytes = SAMPLE_RATE * 2 * maxSeconds
            var totalBytesWritten = 0
            val startMs = System.currentTimeMillis()
            runCatching { recorder.startRecording() }

            try {
                while (isActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 64) {
                        var sumSq = 0.0
                        var zeroCrossings = 0
                        for (i in 1 until read) {
                            val prev = buffer[i - 1].toInt()
                            val curr = buffer[i].toInt()
                            sumSq += curr.toDouble() * curr.toDouble()
                            if ((prev >= 0 && curr < 0) || (prev < 0 && curr >= 0)) {
                                zeroCrossings++
                            }
                        }
                        val rms = sqrt(sumSq / read)
                        val db = if (rms > 1.0) (20.0 * log10(rms / 32767.0) + 90.0).toInt().coerceIn(0, 95) else 0
                        val estHz = if (db > 24) ((zeroCrossings * SAMPLE_RATE) / (2 * read)).coerceIn(250, 7800) else 0

                        val chunk = read / 14
                        val bars = List(14) { bIdx ->
                            val start = bIdx * chunk
                            val end = ((bIdx + 1) * chunk).coerceAtMost(read)
                            var peak = 0
                            for (k in start until end) {
                                val a = abs(buffer[k].toInt())
                                if (a > peak) peak = a
                            }
                            (peak / 14000f).coerceIn(0.08f, 1f)
                        }

                        var reachedLimit = false
                        if (recordClip) {
                            var bi = 0
                            for (i in 0 until read) {
                                val s = buffer[i].toInt()
                                byteBuf[bi++] = (s and 0xFF).toByte()
                                byteBuf[bi++] = ((s shr 8) and 0xFF).toByte()
                            }
                            synchronized(clipLock) {
                                val stream = clipPcmStream
                                if (stream != null) {
                                    val remaining = (maxPcmBytes - totalBytesWritten).coerceAtLeast(0)
                                    val toWrite = minOf(bi, remaining)
                                    if (toWrite > 0) {
                                        stream.write(byteBuf, 0, toWrite)
                                        totalBytesWritten += toWrite
                                    }
                                    if (estHz > clipPeakHzMax) clipPeakHzMax = estHz
                                    if (totalBytesWritten >= maxPcmBytes) {
                                        reachedLimit = true
                                    }
                                }
                            }
                        }

                        val elapsedSec = if (recordClip) {
                            ((System.currentTimeMillis() - startMs) / 1000L).toInt().coerceIn(0, maxSeconds)
                        } else 0

                        _telemetry.value = MicAudioTelemetry(
                            isListening = true,
                            isClipRecording = recordClip,
                            clipElapsedSec = elapsedSec,
                            clipMaxSec = maxSeconds,
                            peakHz = estHz,
                            decibels = db,
                            bars = bars
                        )

                        if (reachedLimit) {
                            val wav: ByteArray?
                            val peak: Int
                            val cb: ((ByteArray?, Int) -> Unit)?
                            synchronized(clipLock) {
                                cb = clipCallback
                                clipCallback = null
                                val pcm = clipPcmStream?.toByteArray()
                                clipPcmStream = null
                                peak = clipPeakHzMax
                                wav = if (pcm != null && pcm.isNotEmpty()) wrapPcmAsWav(pcm, SAMPLE_RATE) else null
                            }
                            cb?.invoke(wav, peak)
                            break
                        }
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                audioRecord = null
                _telemetry.value = MicAudioTelemetry()
            }
        }
    }

    private fun stopRecorderOnly() {
        job?.cancel()
        job = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        _telemetry.value = MicAudioTelemetry()
    }

    fun stop() {
        synchronized(clipLock) {
            clipCallback = null
            clipPcmStream = null
        }
        stopRecorderOnly()
    }

    companion object {
        private const val SAMPLE_RATE = 16000

        fun wrapPcmAsWav(pcmData: ByteArray, sampleRate: Int): ByteArray {
            val channels = 1
            val bitsPerSample = 16
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val totalDataLen = pcmData.size + 36

            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(totalDataLen)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16) // PCM subchunk size
            header.putShort(1.toShort()) // AudioFormat = PCM
            header.putShort(channels.toShort())
            header.putInt(sampleRate)
            header.putInt(byteRate)
            header.putShort((channels * bitsPerSample / 8).toShort())
            header.putShort(bitsPerSample.toShort())
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(pcmData.size)

            val out = ByteArray(44 + pcmData.size)
            System.arraycopy(header.array(), 0, out, 0, 44)
            System.arraycopy(pcmData, 0, out, 44, pcmData.size)
            return out
        }
    }
}
