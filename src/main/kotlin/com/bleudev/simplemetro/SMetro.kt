package com.bleudev.simplemetro

import com.bleudev.simplemetro.audio.AudioFileDecoders
import com.bleudev.simplemetro.audio.AudioPostEffects
import com.bleudev.simplemetro.custom.SMetroPacketPayloads
import kotlinx.serialization.json.Json
import net.fabricmc.api.ModInitializer
import net.minecraft.resources.Identifier
import org.slf4j.Logger
import org.slf4j.LoggerFactory

class SMetro : ModInitializer {
    override fun onInitialize() {
        SMetroPacketPayloads.initialize()
        AudioFileDecoders.registerDefault()
        AudioPostEffects.registerDefaults()
    }

    companion object {
        const val ID = "simplemetro"

        fun resolve(path: String): Identifier {
            return Identifier.fromNamespaceAndPath(ID, path)
        }

        val LOGGER: Logger = LoggerFactory.getLogger("SimpleMetro")

        internal val JSON = Json { encodeDefaults = true; ignoreUnknownKeys = true; isLenient = true; prettyPrint = true }
    }
}
