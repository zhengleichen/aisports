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

internal class FruitSliceSoundPlayer(context: Context) {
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
    private var pendingPlays = 0

    init {
        soundPool.setOnLoadCompleteListener { _, _, status ->
            if (status == 0) {
                loaded = true
                val queued = pendingPlays
                pendingPlays = 0
                playLoaded(queued)
            }
        }
        runCatching {
            val soundFile = File(context.cacheDir, SOUND_FILE_NAME)
            if (!soundFile.exists() || soundFile.length() < MIN_SOUND_FILE_BYTES) {
                writeSliceSound(soundFile)
            }
            soundId = soundPool.load(soundFile.absolutePath, 1)
        }
    }

    fun play(repetitions: Int = 1) {
        val count = repetitions.coerceIn(1, MAX_STREAMS)
        if (!loaded || soundId == 0) {
            pendingPlays = (pendingPlays + count).coerceAtMost(MAX_STREAMS)
            return
        }
        playLoaded(count)
    }

    fun release() {
        pendingPlays = 0
        loaded = false
        soundPool.release()
    }

    private fun playLoaded(repetitions: Int) {
        if (repetitions <= 0 || soundId == 0) return
        repeat(repetitions.coerceAtMost(MAX_STREAMS)) {
            soundPool.play(
                soundId,
                0.92f,
                0.92f,
                1,
                0,
                0.95f + Random.nextFloat() * 0.10f,
            )
        }
    }

    private fun writeSliceSound(file: File) {
        val sampleCount = (SAMPLE_RATE * DURATION_SECONDS).toInt()
        val dataSize = sampleCount * 2
        val random = Random(0x51CED)
        var smoothedNoise = 0.0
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
                val attack = (progress / 0.06).coerceAtMost(1.0)
                val envelope = attack * (1.0 - progress).pow(2.4)
                val noise = random.nextDouble(-1.0, 1.0)
                smoothedNoise = smoothedNoise * 0.72 + noise * 0.28
                val crispNoise = noise - smoothedNoise
                val sweepFrequency = 2_600.0 - progress * 1_500.0
                val sweep = sin(2.0 * PI * sweepFrequency * seconds)
                val value = ((crispNoise * 0.78 + sweep * 0.22) * envelope * 0.72)
                    .coerceIn(-1.0, 1.0)
                output.writeLittleEndianShort((value * Short.MAX_VALUE).toInt())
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
        const val DURATION_SECONDS = 0.18
        const val SOUND_FILE_NAME = "fruit-slice-v1.wav"
        const val MIN_SOUND_FILE_BYTES = 4_000L
    }
}
