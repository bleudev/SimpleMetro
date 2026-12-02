package com.bleudev.simplemetro.audio

import com.bleudev.simplemetro.SMetro
import java.io.File
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

internal class FfmpegFileDecoder(
    private val ffmpegPath: File,
    private val alwaysPrefer: Boolean = false,
) : AudioFileDecoder {
    override fun canDecode(input: File): Boolean = true

    override fun priority(): Int = if (alwaysPrefer) Int.MAX_VALUE else 0

    override fun decode(input: File, context: AudioFileDecoder.AudioContext): ByteArray {
        SMetro.LOGGER.info("Decoding $input with ffmpeg file decoder for $context")

        val process = ProcessBuilder(
            ffmpegPath.toString(),
            "-hide_banner",
            "-loglevel", "error",
            "-nostdin",
            "-i", input.absolutePath,
            "-map", "0:a:0",
            "-vn",
            "-ar", AudioFileDecoder.SAMPLE_RATE.toString(),
            "-ac", context.channels.toString(),
            "-c:a", "pcm_s16le",
            "-f", "s16le",
            "pipe:1",
        )
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start()

        val outputFuture = CompletableFuture.supplyAsync {
            process.inputStream.use { it.readBytes() }
        }

        try {
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                throw IOException("FFmpeg process timed out while decoding '$input'")
            }

            val bytes = try {
                outputFuture.get(5, TimeUnit.SECONDS)
            } catch (exception: ExecutionException) {
                throw IOException("Could not read FFmpeg output for '$input'", exception.cause ?: exception)
            } catch (exception: TimeoutException) {
                throw IOException("Timed out while reading FFmpeg output for '$input'", exception)
            }

            if (process.exitValue() != 0) {
                throw IOException("FFmpeg failed with exit code ${process.exitValue()} for '$input'")
            }
            if (bytes.isEmpty()) {
                throw IOException("FFmpeg produced no audio data for '$input'")
            }

            val frameSize = context.channels * 2 // signed 16-bit PCM
            if (bytes.size % frameSize != 0) {
                throw IOException("FFmpeg produced unaligned PCM data (${bytes.size} bytes) for '$input'")
            }

            return bytes
        } finally {
            if (process.isAlive) process.destroyForcibly()
            runCatching { process.inputStream.close() }
        }
    }

    override fun equals(other: Any?): Boolean {
        return other is FfmpegFileDecoder && ffmpegPath == other.ffmpegPath && alwaysPrefer == other.alwaysPrefer
    }

    override fun hashCode(): Int = 31 * ffmpegPath.hashCode() + alwaysPrefer.hashCode()
}
