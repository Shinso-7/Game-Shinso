package com.example.game.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight procedural PCM sound synthesizer so destruction, glass shattering,
 * lightning snaps, laser beams, black holes, and time stops have punchy audio
 * without requiring external audio assets.
 */
class SoundFx {
    private val sampleRate = 22050
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile var enabled: Boolean = true
    private var lastGlassMs = 0L
    private var lastImpactMs = 0L
    private var lastShotMs = 0L

    fun playExplosion(scale: Float = 1f) {
        if (!enabled) return
        val clamped = scale.coerceIn(0.4f, 1.8f)
        val dur = (0.35f + 0.18f * clamped).coerceAtMost(0.75f)
        playAsync(dur) { i, total ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * (4.2f / clamped))
            val sub = sin(2.0 * PI * (68.0 - 42.0 * (i.toFloat() / total)) * t)
            val noise = (Random.nextFloat() * 2f - 1f) * 0.65f
            ((sub * 0.72 + noise * 0.55) * env * 0.62 * clamped.coerceAtMost(1.2f)).toFloat()
        }
    }

    fun playGlassShatter() {
        val now = System.currentTimeMillis()
        if (!enabled || now - lastGlassMs < 75L) return
        lastGlassMs = now
        playAsync(0.16f) { i, _ ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 22f)
            val hi = sin(2.0 * PI * (3100.0 + (i % 7) * 420.0) * t)
            val shimmer = (Random.nextFloat() * 2f - 1f) * 0.45f
            ((hi * 0.35 + shimmer * 0.35) * env).toFloat()
        }
    }

    fun playImpact(strength: Float) {
        val now = System.currentTimeMillis()
        if (!enabled || now - lastImpactMs < 85L || strength < 0.18f) return
        lastImpactMs = now
        val amp = (strength * 0.4f).coerceAtMost(0.45f)
        playAsync(0.11f) { i, _ ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 26f)
            val thud = sin(2.0 * PI * (120.0 - 50.0 * t) * t)
            val crunch = (Random.nextFloat() * 2f - 1f) * 0.35f
            ((thud * 0.7 + crunch * 0.3) * env * amp).toFloat()
        }
    }

    fun playLightning() {
        if (!enabled) return
        playAsync(0.28f) { i, total ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 10f)
            val crackle = if (Random.nextFloat() < 0.25f) (Random.nextFloat() * 2f - 1f) else (Random.nextFloat() - 0.5f) * 0.5f
            val zap = sin(2.0 * PI * (950.0 * (1.0 - i.toFloat() / total) + 90.0) * t)
            ((crackle * 0.7 + zap * 0.3) * env * 0.5f).toFloat()
        }
    }

    fun playShot(pitchHz: Float = 420f) {
        val now = System.currentTimeMillis()
        if (!enabled || now - lastShotMs < 55L) return
        lastShotMs = now
        playAsync(0.09f) { i, total ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 32f)
            val sweep = sin(2.0 * PI * (pitchHz * (1.0 - 0.7 * i.toFloat() / total)) * t)
            val pop = (Random.nextFloat() * 2f - 1f) * 0.3f
            ((sweep * 0.65 + pop * 0.35) * env * 0.42f).toFloat()
        }
    }

    fun playTimeShift(freeze: Boolean) {
        if (!enabled) return
        playAsync(0.42f) { i, total ->
            val t = i.toFloat() / sampleRate
            val frac = i.toFloat() / total
            val env = sin(frac * PI) * 0.6
            val freq = if (freeze) 240.0 - 180.0 * frac else 90.0 + 280.0 * frac
            val tone = sin(2.0 * PI * freq * t) + 0.3 * sin(2.0 * PI * freq * 1.5 * t)
            (tone * env * 0.45).toFloat()
        }
    }

    fun playIce() {
        if (!enabled) return
        playAsync(0.24f) { i, _ ->
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 14f)
            val chime = sin(2.0 * PI * 1950.0 * t) * 0.4 + sin(2.0 * PI * 2820.0 * t) * 0.3
            (chime * env * 0.4).toFloat()
        }
    }

    fun playSingularity() {
        if (!enabled) return
        playAsync(0.45f) { i, total ->
            val t = i.toFloat() / sampleRate
            val frac = i.toFloat() / total
            val env = sin(frac * PI)
            val hum = sin(2.0 * PI * (52.0 + 35.0 * frac) * t) + 0.4 * sin(2.0 * PI * 112.0 * t)
            (hum * env * 0.36).toFloat()
        }
    }

    private fun playAsync(durationSec: Float, generator: (Int, Int) -> Float) {
        val total = (sampleRate * durationSec).toInt().coerceAtLeast(128)
        executor.execute {
            try {
                val pcm = ShortArray(total)
                for (i in 0 until total) {
                    val sample = generator(i, total).coerceIn(-1f, 1f)
                    pcm[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                }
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
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((durationSec * 1000f).toLong() + 30L)
                track.release()
            } catch (_: Throwable) {
                // Gracefully ignore audio errors in headless/muted environments.
            }
        }
    }

    fun release() {
        executor.shutdownNow()
    }
}
