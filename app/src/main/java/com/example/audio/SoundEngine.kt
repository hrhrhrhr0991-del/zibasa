package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile
    var isMuted: Boolean = false

    fun playWoodTap() {
        if (isMuted) return
        playToneAsync(freqHz = 320.0, durationMs = 70, decay = 22.0, volume = 0.28)
    }

    fun playGlassChime() {
        if (isMuted) return
        playToneAsync(freqHz = 880.0, durationMs = 150, decay = 11.0, volume = 0.22, harmonic = 1.5)
    }

    fun playMarketBell() {
        if (isMuted) return
        playNotesAsync(listOf(587.33 to 90, 783.99 to 160), volume = 0.22)
    }

    fun playCoinReward() {
        if (isMuted) return
        playNotesAsync(listOf(523.25 to 75, 659.25 to 75, 783.99 to 150), volume = 0.24)
    }

    fun playFestivalFanfare() {
        if (isMuted) return
        playNotesAsync(
            listOf(440.0 to 100, 554.37 to 100, 659.25 to 120, 880.0 to 240),
            volume = 0.25
        )
    }

    private fun playToneAsync(
        freqHz: Double,
        durationMs: Int,
        decay: Double,
        volume: Double,
        harmonic: Double = 2.0
    ) {
        scope.launch {
            runCatching {
                val sampleRate = 22050
                val count = (sampleRate * durationMs) / 1000
                val buffer = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate
                    val env = exp(-decay * t)
                    val sample = (sin(2.0 * PI * freqHz * t) * 0.75 +
                        sin(2.0 * PI * freqHz * harmonic * t) * 0.25) * env * volume
                    buffer[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                emitBuffer(buffer, sampleRate)
            }
        }
    }

    private fun playNotesAsync(notes: List<Pair<Double, Int>>, volume: Double) {
        scope.launch {
            runCatching {
                val sampleRate = 22050
                val totalSamples = notes.sumOf { (sampleRate * it.second) / 1000 }
                val buffer = ShortArray(totalSamples)
                var offset = 0
                for ((freq, durMs) in notes) {
                    val count = (sampleRate * durMs) / 1000
                    for (i in 0 until count) {
                        val t = i.toDouble() / sampleRate
                        val env = exp(-9.0 * t)
                        val sample = (sin(2.0 * PI * freq * t) * 0.8 +
                            sin(2.0 * PI * freq * 2.0 * t) * 0.2) * env * volume
                        buffer[offset + i] = (sample * Short.MAX_VALUE).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                    offset += count
                }
                emitBuffer(buffer, sampleRate)
            }
        }
    }

    private fun emitBuffer(samples: ShortArray, sampleRate: Int) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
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
            .setBufferSizeInBytes(maxOf(minBuf, samples.size * 2))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep((samples.size * 1000L / sampleRate) + 40L)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
