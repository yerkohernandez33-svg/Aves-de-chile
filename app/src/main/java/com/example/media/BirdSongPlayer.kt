package com.example.media

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.model.BirdSpecies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

data class SongPlaybackState(
    val playingSpeciesId: String? = null,
    val isLoading: Boolean = false,
    val sourceLabel: String = "",
    val spectrumBars: List<Float> = List(16) { 0.12f }
)

class BirdSongPlayer(
    private val mediaRepository: BirdMediaRepository,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(SongPlaybackState())
    val state: StateFlow<SongPlaybackState> = _state.asStateFlow()

    private var playJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var audioTrack: AudioTrack? = null

    fun togglePlay(species: BirdSpecies) {
        if (_state.value.playingSpeciesId == species.id) {
            stop()
            return
        }
        stop()
        playJob = scope.launch(Dispatchers.IO) {
            _state.value = SongPlaybackState(
                playingSpeciesId = species.id,
                isLoading = true,
                sourceLabel = "Buscando canto..."
            )

            val audioUrl = runCatching {
                mediaRepository.getBirdAudioUrl(species.scientificName)
            }.getOrNull()

            if (audioUrl != null && isActive) {
                val startedRemote = playRemoteAudio(species, audioUrl)
                if (startedRemote) return@launch
            }

            if (isActive) {
                playSynthesizedCall(species)
            }
        }
    }

    private suspend fun playRemoteAudio(species: BirdSpecies, url: String): Boolean {
        return try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(url)
                prepare()
            }
            mediaPlayer = mp
            mp.start()
            val sourceLabel = when {
                url.contains("xeno-canto.org", ignoreCase = true) -> "Grabación de campo real · Xeno-Canto"
                else -> "Grabación de campo · Wikimedia Commons"
            }
            _state.value = SongPlaybackState(
                playingSpeciesId = species.id,
                isLoading = false,
                sourceLabel = sourceLabel
            )
            var tick = 0
            while (mp.isPlaying && playJob?.isActive == true && tick < 90) {
                val bars = List(16) { idx ->
                    val wave = abs(sin((tick * 0.45) + idx * 0.6))
                    (0.2f + 0.75f * wave.toFloat()).coerceIn(0.1f, 1f)
                }
                _state.value = _state.value.copy(spectrumBars = bars)
                delay(110L)
                tick++
            }
            stop()
            true
        } catch (_: Exception) {
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
            false
        }
    }

    private suspend fun playSynthesizedCall(species: BirdSpecies) {
        val sampleRate = 22050
        val durationSec = 2.6
        val totalSamples = (sampleRate * durationSec).toInt()
        val pcm = ShortArray(totalSamples)

        val fMin = species.freqMinHz.coerceIn(320, 6000).toDouble()
        val fMax = species.freqMaxHz.coerceIn(fMin.toInt() + 200, 8200).toDouble()
        val fMid = (fMin + fMax) * 0.5
        val isPasserine = species.order.equals("Passeriformes", ignoreCase = true)
        val noteCount = if (isPasserine) 7 else 4
        val samplesPerNote = totalSamples / noteCount

        var phase = 0.0
        for (i in 0 until totalSamples) {
            val noteIdx = (i / samplesPerNote).coerceAtMost(noteCount - 1)
            val notePos = (i % samplesPerNote).toDouble() / samplesPerNote.toDouble()
            val silentGap = notePos > 0.78
            val env = if (silentGap) {
                0.0
            } else {
                val attack = (notePos / 0.12).coerceIn(0.0, 1.0)
                val release = ((0.78 - notePos) / 0.18).coerceIn(0.0, 1.0)
                attack * release
            }
            val sweepFactor = if (noteIdx % 2 == 0) notePos else (1.0 - notePos)
            val vibrato = sin(2.0 * PI * 18.0 * (i.toDouble() / sampleRate)) * 90.0
            val freq = fMin + (fMid - fMin) * 0.45 + (fMax - fMin) * 0.45 * sweepFactor + vibrato
            phase += 2.0 * PI * freq / sampleRate
            val fundamental = sin(phase)
            val harmonic2 = 0.35 * sin(phase * 2.0)
            val sampleVal = ((fundamental + harmonic2) * 0.45 * env * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            pcm[i] = sampleVal
        }

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
                .build()
        }.getOrNull()

        if (track == null) {
            stop()
            return
        }

        audioTrack = track
        runCatching {
            track.write(pcm, 0, pcm.size)
            track.play()
        }

        _state.value = SongPlaybackState(
            playingSpeciesId = species.id,
            isLoading = false,
            sourceLabel = "Bioacústica ${species.freqMinHz}–${species.freqMaxHz} Hz"
        )

        val steps = 26
        for (step in 0 until steps) {
            if (playJob?.isActive != true) break
            val progress = step.toFloat() / steps.toFloat()
            val bars = List(16) { idx ->
                val center = (progress * 15f)
                val dist = abs(idx - center)
                val peak = (1f - (dist / 6f)).coerceIn(0.15f, 1f)
                (peak * (0.5f + 0.5f * abs(sin(step + idx * 0.7)).toFloat())).coerceIn(0.12f, 1f)
            }
            _state.value = _state.value.copy(spectrumBars = bars)
            delay(100L)
        }
        stop()
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        mediaPlayer = null
        runCatching {
            audioTrack?.let {
                it.stop()
                it.release()
            }
        }
        audioTrack = null
        _state.value = SongPlaybackState()
    }
}
