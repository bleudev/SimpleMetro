package com.bleudev.simplemetro.announcement.client

import com.bleudev.simplemetro.audio.AudioFileDecoder
import com.bleudev.simplemetro.audio.AudioFileDecoders
import com.bleudev.simplemetro.audio.effect.AudioPostEffect
import net.minecraft.client.sounds.AudioStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Path
import javax.sound.sampled.AudioFormat

internal class WavAudioStream(paths: List<Path>, private vararg val postEffects: AudioPostEffect) : AudioStream {
    private val pathIterator = paths.iterator()

    private val format = AudioFormat(
        AudioFormat.Encoding.PCM_SIGNED,
        48_000f,
        16,
        2,
        4,
        48_000f,
        false,
    )

    private var currentBuffer = ByteBuffer.allocate(0)

    init {
        if (!openNext()) {
            throw IOException("No announcement files were provided")
        }
    }

    private fun openNext(): Boolean {
        while (pathIterator.hasNext()) {
            val path = pathIterator.next()

            val bytes = AudioFileDecoders.decode(
                path.toFile(),
                AudioFileDecoder.AudioContext.CLIENT,
                *postEffects
            )

            if (bytes.isNotEmpty()) {
                currentBuffer = ByteBuffer.wrap(bytes)
                    .order(ByteOrder.LITTLE_ENDIAN)

                if (currentBuffer.remaining() % format.frameSize != 0) {
                    throw IOException("Invalid PCM frame alignment: $path")
                }

                return true
            }
        }

        return false
    }

    override fun getFormat(): AudioFormat = format

    override fun read(expectedSize: Int): ByteBuffer {
        val frameSize = format.frameSize
        val size = expectedSize - expectedSize % frameSize

        if (size <= 0) return ByteBuffer.allocate(0)

        val output = ByteBuffer.allocateDirect(size)

        while (output.remaining() >= frameSize) {
            if (!currentBuffer.hasRemaining() && !openNext()) break

            val count = minOf(
                currentBuffer.remaining(),
                output.remaining()
            )

            if (count % frameSize != 0) {
                throw IOException("Invalid PCM buffer alignment")
            }

            val oldLimit = currentBuffer.limit()
            currentBuffer.limit(currentBuffer.position() + count)

            output.put(currentBuffer)

            currentBuffer.limit(oldLimit)
        }

        output.flip()
        return output
    }

    override fun close() {
        currentBuffer = ByteBuffer.allocate(0)
    }
}
