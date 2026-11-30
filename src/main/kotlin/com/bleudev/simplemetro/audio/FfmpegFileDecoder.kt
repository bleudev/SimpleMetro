package com.bleudev.simplemetro.audio

import com.bleudev.simplemetro.SMetro
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

internal class FfmpegFileDecoder(private val ffmpegPath: File) : AudioFileDecoder {
    override fun canDecode(input: File): Boolean {
        return true // Too risky, but hey. That's ffmpeg!
    }

    override fun priority(): Int {
        return 0 // If there's better decoder, use it.
    }

    override fun decode(
        input: File,
        context: AudioFileDecoder.AudioContext
    ): ShortArray {
        SMetro.LOGGER.info("Decoding $input with ffmpeg file decoder")
        // Use FFMPEG to convert any audio file to raw file
        val output = Files.createTempFile("smetro_ffmpeg", ".raw")
        runCommand(COMMAND.format(ffmpegPath, input, output))

        // Read resulting raw file
        val bytes = Files.readAllBytes(output)
        val samples = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(samples)

        // Delete temp file
        Files.deleteIfExists(output)

        return samples
    }

    private fun runCommand(command: String) {
        val os = System.getProperty("os.name").lowercase()
        val builder =
        if ("win" in os)
             ProcessBuilder("cmd.exe", "/c", command) // Windows
        else ProcessBuilder("sh", "-c", command) // Unix like systems
        builder.redirectErrorStream(true)
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD)
        builder.start()
    }

    override fun equals(other: Any?): Boolean {
        return other is FfmpegFileDecoder && this.ffmpegPath == other.ffmpegPath
    }

    override fun hashCode(): Int {
        return ffmpegPath.hashCode()
    }

    companion object {
        private const val COMMAND = "%s -i %s -f s16le -c:a pcm_s16le -y %s"
    }
}