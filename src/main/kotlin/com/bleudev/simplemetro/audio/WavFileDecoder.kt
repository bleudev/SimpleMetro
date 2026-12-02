package com.bleudev.simplemetro.audio

import com.bleudev.simplemetro.SMetro
import com.bleudev.simplemetro.audio.AudioFileDecoder.Companion.defaultAudioFormat
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioSystem

internal object WavFileDecoder : AudioFileDecoder {
    override fun canDecode(input: File): Boolean = input.extension.equals("wav", ignoreCase = true)

    override fun priority(): Int = 999

    override fun decode(input: File, context: AudioFileDecoder.AudioContext): ByteArray {
        SMetro.LOGGER.info("Decoding $input with wav file decoder for $context")

        return AudioSystem.getAudioInputStream(input).use { source ->
            val sourceChannels = source.format.channels
            if (sourceChannels !in 1..8) {
                throw IOException("Unsupported WAV channel count: $sourceChannels")
            }

            // Normalize sample rate and sample representation, but retain the source channel count.
            val targetFormat = defaultAudioFormat(sourceChannels)
            AudioSystem.getAudioInputStream(targetFormat, source).use { converted ->
                val bytes = converted.readAllBytes()
                val sourceFrameSize = sourceChannels * 2
                val usableBytes = bytes.size - bytes.size % sourceFrameSize
                if (usableBytes == 0) throw IOException("WAV file contains no audio samples")

                val inputSamples = ShortArray(usableBytes / 2)
                ByteBuffer.wrap(bytes, 0, usableBytes)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .asShortBuffer()
                    .get(inputSamples)

                val frameCount = usableBytes / sourceFrameSize
                val output = ByteBuffer.allocate(frameCount * context.channels * 2)
                    .order(ByteOrder.LITTLE_ENDIAN)

                repeat(frameCount) { frame ->
                    val offset = frame * sourceChannels
                    when (context) {
                        AudioFileDecoder.AudioContext.SERVER -> {
                            // Simple Voice Chat consumes mono samples.
                            var sum = 0L
                            for (channel in 0 until sourceChannels) {
                                sum += inputSamples[offset + channel].toLong()
                            }
                            output.putShort((sum / sourceChannels).toShort())
                        }

                        AudioFileDecoder.AudioContext.CLIENT -> {
                            // Minecraft's stream is declared stereo: duplicate mono or preserve L/R.
                            val left = inputSamples[offset]
                            val right = if (sourceChannels == 1) left else inputSamples[offset + 1]
                            output.putShort(left)
                            output.putShort(right)
                        }
                    }
                }

                output.array()
            }
        }
    }

    override fun equals(other: Any?): Boolean = other is WavFileDecoder
    override fun hashCode(): Int = WavFileDecoder::class.java.hashCode()
}
