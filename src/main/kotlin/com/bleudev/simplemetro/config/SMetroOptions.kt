@file:UseSerializers(PathSerializer::class)

package com.bleudev.simplemetro.config

import com.bleudev.simplemetro.SMetro
import com.bleudev.simplemetro.util.file.AdvancedJsonReader
import com.bleudev.simplemetro.util.serializer.PathSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Path

@Serializable
class SMetroOptions(var ffmpeg: FFMpegInfo = FFMpegInfo()) {
    @Serializable
    class FFMpegInfo(
        var use: Boolean = false,
        var path: Path? = null,
        @SerialName("always_prefer_ffmpeg")
        var alwaysPreferFfmpeg: Boolean = false,
    )

    companion object {
        private val reader = AdvancedJsonReader(
            FabricLoader.getInstance().configDir.resolve(SMetro.ID).resolve("options.json"),
            "Failed to load options.",
            "Failed to save options.",
            serializer(),
            ::SMetroOptions,
        )

        fun getInstance(): SMetroOptions = reader.load()
    }
}