package com.example.aisports.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

internal class BoxingHitSoundPlayer(context: Context) {
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private var soundId = 0
    @Volatile
    private var loaded = false
    @Volatile
    private var released = false
    @Volatile
    private var pendingPlays = 0

    init {
        soundPool.setOnLoadCompleteListener { _, _, status ->
            if (status == 0 && !released) {
                loaded = true
                val queued = pendingPlays
                pendingPlays = 0
                playLoaded(queued)
            }
        }
        runCatching {
            val soundFile = File(context.cacheDir, SOUND_FILE_NAME)
            if (!soundFile.exists() || soundFile.length() < MIN_SOUND_FILE_BYTES) {
                writeHitSound(soundFile)
            }
            soundId = soundPool.load(soundFile.absolutePath, 1)
        }
    }

    fun play(repetitions: Int = 1) {
        if (released) return
        val count = repetitions.coerceIn(1, MAX_STREAMS)
        if (!loaded || soundId == 0) {
            pendingPlays = (pendingPlays + count).coerceAtMost(MAX_STREAMS)
            return
        }
        playLoaded(count)
    }

    fun release() {
        if (released) return
        released = true
        pendingPlays = 0
        loaded = false
        soundPool.release()
    }

    private fun playLoaded(repetitions: Int) {
        if (released || repetitions <= 0 || soundId == 0) return
        repeat(repetitions.coerceAtMost(MAX_STREAMS)) {
            soundPool.play(
                soundId,
                1f,
                1f,
                1,
                0,
                0.96f + Random.nextFloat() * 0.08f,
            )
        }
    }

    private fun writeHitSound(file: File) {
        val sampleCount = (SAMPLE_RATE * DURATION_SECONDS).toInt()
        val dataSize = sampleCount * 2
        val random = Random(0xB0716)
        var smoothedNoise = 0.0
        var thumpPhase = 0.0
        BufferedOutputStream(FileOutputStream(file)).use { output ->
            output.writeAscii("RIFF")
            output.writeLittleEndianInt(36 + dataSize)
            output.writeAscii("WAVE")
            output.writeAscii("fmt ")
            output.writeLittleEndianInt(16)
            output.writeLittleEndianShort(1)
            output.writeLittleEndianShort(1)
            output.writeLittleEndianInt(SAMPLE_RATE)
            output.writeLittleEndianInt(SAMPLE_RATE * 2)
            output.writeLittleEndianShort(2)
            output.writeLittleEndianShort(16)
            output.writeAscii("data")
            output.writeLittleEndianInt(dataSize)

            repeat(sampleCount) { index ->
                val progress = index.toDouble() / sampleCount
                val seconds = index.toDouble() / SAMPLE_RATE
                val frequency = 145.0 - progress * 75.0
                thumpPhase += 2.0 * PI * frequency / SAMPLE_RATE
                val attack = (progress / 0.025).coerceAtMost(1.0)
                val bodyEnvelope = attack * (1.0 - progress).pow(3.0)
                val crackEnvelope = (1.0 - progress).pow(11.0)
                val noise = random.nextDouble(-1.0, 1.0)
                smoothedNoise = smoothedNoise * 0.76 + noise * 0.24
                val crispNoise = noise - smoothedNoise
                val thump = sin(thumpPhase)
                val subBass = sin(2.0 * PI * 58.0 * seconds)
                val value = (
                    (thump * 0.64 + subBass * 0.24) * bodyEnvelope +
                        crispNoise * crackEnvelope * 0.36
                    )
                    .coerceIn(-1.0, 1.0)
                output.writeLittleEndianShort((value * Short.MAX_VALUE * 0.92).toInt())
            }
        }
    }

    private fun OutputStream.writeAscii(value: String) = write(value.toByteArray(Charsets.US_ASCII))

    private fun OutputStream.writeLittleEndianInt(value: Int) {
        repeat(4) { index -> write(value ushr (index * 8) and 0xFF) }
    }

    private fun OutputStream.writeLittleEndianShort(value: Int) {
        write(value and 0xFF)
        write(value ushr 8 and 0xFF)
    }

    private companion object {
        const val MAX_STREAMS = 4
        const val SAMPLE_RATE = 22_050
        const val DURATION_SECONDS = 0.16
        const val SOUND_FILE_NAME = "boxing-hit-v1.wav"
        const val MIN_SOUND_FILE_BYTES = 3_000L
    }
}
