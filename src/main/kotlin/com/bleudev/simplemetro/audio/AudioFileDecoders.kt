package com.bleudev.simplemetro.audio

import com.bleudev.simplemetro.SMetro
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

object AudioFileDecoders {
    private const val MAX_BYTES = 32 * 1024 * 1024

    private val decoders = hashSetOf<AudioFileDecoder>()
    private val waveCache = hashMapOf<File, CachedWave>()

    private fun getDecoderOrNull(input: File): AudioFileDecoder? {
        return decoders.filter { it.canDecode(input) }.maxByOrNull { it.priority() }
    }

    fun decode(input: File, context: AudioFileDecoder.AudioContext): ByteArray {
        SMetro.LOGGER.info("Decoding $input audio file")
        val path = input.toPath()
        val modifiedAt = Files.getLastModifiedTime(path).toMillis()
        val size = Files.size(path)
        if (size !in 1..MAX_BYTES) {
            throw IOException("Audio file has an invalid size: $size bytes")
        }

        waveCache[input]?.let { cached ->
            if (cached.modifiedAt == modifiedAt && cached.size == size) return cached.samples
        }

        val decoder = getDecoderOrNull(input)
            ?: throw IOException("Decoder for audio file with ${input.extension.uppercase()} format was not found")
        val samples = decoder.decode(input, context)
        waveCache[input] = CachedWave(modifiedAt, size, samples)
        return samples
    }
    fun decodeShort(input: File, context: AudioFileDecoder.AudioContext): ShortArray {
        val bytes = decode(input, context)
        val shorts = ShortArray(bytes.size / 2) // YouTube Shorts???
        ByteBuffer.wrap(bytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(shorts)
        return shorts
    }

    fun register(decoder: AudioFileDecoder) {
        decoders.add(decoder)
    }

    fun registerDefault() {
        register(WavFileDecoder)
    }

    fun registerFfmpeg(ffmpegPath: File) {
        register(FfmpegFileDecoder(ffmpegPath))
    }

    private data class CachedWave(
        val modifiedAt: Long,
        val size: Long,
        val samples: ByteArray,
    ) {
        override fun equals(other: Any?): Boolean {
            return (this === other) || (
                    other is CachedWave &&
                    this.modifiedAt == other.modifiedAt &&
                    this.size == other.size &&
                    samples.contentEquals(other.samples)
                    )
        }

        override fun hashCode(): Int {
            var result = modifiedAt.hashCode()
            result = 31 * result + size.hashCode()
            result = 31 * result + samples.contentHashCode()
            return result
        }
    }
}