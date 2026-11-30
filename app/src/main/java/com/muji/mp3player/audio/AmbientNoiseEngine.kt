package com.muji.mp3player.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class AmbientType(val label: String) {
    NONE("關閉"),
    RAIN("雨聲"),
    CAMPFIRE("篝火"),
    WIND("夜風")
}

class AmbientNoiseEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null

    @Volatile
    private var currentVolume: Float = 0.35f

    fun setVolume(volume: Float) {
        currentVolume = volume.coerceIn(0f, 1f)
    }

    fun start(type: AmbientType) {
        stop()
        if (type == AmbientType.NONE) return

        playJob = scope.launch {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            val buffer = ShortArray(minBuf / 2)
            var b0 = 0.0
            var b1 = 0.0
            var b2 = 0.0
            var lastOut = 0.0
            var phase = 0.0
            var crackleEnv = 0.0

            try {
                track.play()
                while (isActive) {
                    val vol = currentVolume
                    for (i in buffer.indices) {
                        val white = Random.nextDouble(-1.0, 1.0)
                        val sample = when (type) {
                            AmbientType.RAIN -> {
                                // Soft pink-ish noise + occasional gentle drop
                                b0 = 0.997 * b0 + white * 0.029
                                b1 = 0.985 * b1 + white * 0.032
                                b2 = 0.950 * b2 + white * 0.048
                                val drop = if (Random.nextInt(3200) == 0) Random.nextDouble(-0.35, 0.35) else 0.0
                                (b0 + b1 + b2 + white * 0.04 + drop) * 0.65
                            }
                            AmbientType.CAMPFIRE -> {
                                // Warm brown rumble + soft crackle pops
                                lastOut = (lastOut + 0.02 * white) / 1.02
                                if (Random.nextInt(1800) == 0) {
                                    crackleEnv = Random.nextDouble(0.3, 0.9)
                                }
                                crackleEnv *= 0.992
                                val crackle = crackleEnv * white * 0.45
                                lastOut * 2.2 + crackle
                            }
                            AmbientType.WIND -> {
                                // LFO-modulated filtered noise
                                phase += 2.0 * PI * 0.14 / sampleRate
                                if (phase > 2.0 * PI) phase -= 2.0 * PI
                                val lfo = 0.35 + 0.65 * (0.5 + 0.5 * sin(phase))
                                lastOut = (lastOut + 0.035 * white) / 1.035
                                lastOut * 2.6 * lfo
                            }
                            AmbientType.NONE -> 0.0
                        }

                        val scaled = (sample * vol * 16000.0).toInt().coerceIn(-32767, 32767)
                        buffer[i] = scaled.toShort()
                    }
                    track.write(buffer, 0, buffer.size)
                }
            } catch (_: Exception) {
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
    }
}
