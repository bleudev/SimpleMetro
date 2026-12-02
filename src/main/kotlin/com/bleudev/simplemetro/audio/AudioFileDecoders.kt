package com.bleudev.simplemetro.audio

import com.bleudev.simplemetro.SMetro
import com.bleudev.simplemetro.audio.effect.AudioPostEffect
import com.bleudev.simplemetro.config.SMetroOptions
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap

object AudioFileDecoders {
    private const val MAX_BYTES = 32 * 1024 * 1024

    private val decoders = hashSetOf<AudioFileDecoder>()
    private val dynamicDecoders = arrayListOf<() -> AudioFileDecoder?>()
    private val waveCache = ConcurrentHashMap<Pair<File, AudioFileDecoder.AudioContext>, CachedWave>()

    private fun getAllDecoders(): Iterable<AudioFileDecoder> {
        return if (dynamicDecoders.isEmpty()) decoders else {
            val d = decoders.toMutableList()
            d.addAll(dynamicDecoders.mapNotNull { it() })
            d
        }
    }

    private fun getDecoderOrNull(input: File): AudioFileDecoder? {
        return getAllDecoders().filter { it.canDecode(input) }.maxByOrNull { it.priority() }
    }

    private fun rawDecode(input: File, context: AudioFileDecoder.AudioContext): ByteArray {
        SMetro.LOGGER.info("Decoding $input audio file for $context")
        val path = input.toPath()
        val modifiedAt = Files.getLastModifiedTime(path).toMillis()
        val size = Files.size(path)
        if (size !in 1..MAX_BYTES) {
            throw IOException("Audio file has an invalid size: $size bytes")
        }

        // CLIENT is stereo and SERVER is mono, so their decoded data must not share a cache entry.
        val cacheKey = input to context
        waveCache[cacheKey]?.let { cached ->
            if (cached.modifiedAt == modifiedAt && cached.size == size) return cached.samples
        }

        val decoder = getDecoderOrNull(input)
            ?: throw IOException("Decoder for audio file with ${input.extension.uppercase()} format was not found")
        val samples = decoder.decode(input, context)
        waveCache[cacheKey] = CachedWave(modifiedAt, size, samples)
        return samples
    }

    fun decode(input: File, context: AudioFileDecoder.AudioContext, vararg postEffects: AudioPostEffect): ByteArray {
        var samples = rawDecode(input, context)
        for (effect in postEffects) {
            samples = effect.apply(samples, context)
        }
        return samples
    }

    fun decodeShort(input: File, context: AudioFileDecoder.AudioContext, vararg postEffects: AudioPostEffect): ShortArray {
        val bytes = decode(input, context, *postEffects)
        if (bytes.size % 2 != 0) throw IOException("PCM data has an odd byte count: ${bytes.size}")
        val shorts = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(shorts)
        return shorts
    }

    fun canDecode(input: File): Boolean = getAllDecoders().any { it.canDecode(input) }

    fun register(decoder: AudioFileDecoder) {
        decoders.add(decoder)
    }

    fun registerDynamic(provider: () -> AudioFileDecoder?) {
        dynamicDecoders.add(provider)
    }

    fun registerDefault() {
        register(WavFileDecoder)
        SMetroOptions.getInstance()
        registerDynamic {
            val opt = SMetroOptions.getInstance().ffmpeg
            val path = opt.path
            if (opt.use && path != null && Files.exists(path)) {
                FfmpegFileDecoder(path.toFile(), opt.alwaysPreferFfmpeg)
            } else null
        }
    }

    private data class CachedWave(
        val modifiedAt: Long,
        val size: Long,
        val samples: ByteArray,
    ) {
        override fun equals(other: Any?): Boolean {
            return this === other || (
                other is CachedWave &&
                    modifiedAt == other.modifiedAt &&
                    size == other.size &&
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
