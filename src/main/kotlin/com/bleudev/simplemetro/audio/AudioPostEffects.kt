package com.bleudev.simplemetro.audio

import com.bleudev.simplemetro.SMetro
import com.bleudev.simplemetro.audio.effect.AudioPostEffect
import com.bleudev.simplemetro.audio.effect.AudioTelephoneEffect
import com.bleudev.simplemetro.audio.effect.DefaultAudioEffect
import net.minecraft.resources.Identifier

object AudioPostEffects {
    private val effects = hashMapOf<Identifier, AudioPostEffect>()

    fun register(id: Identifier, effect: AudioPostEffect) {
        this.effects[id] = effect
    }

    fun getOrNull(id: Identifier, warnIfNull: Boolean = true): AudioPostEffect? {
        val e = this.effects[id]
        if (warnIfNull && e == null) {
            SMetro.LOGGER.warn("Unknown audio post effect: $id")
        }
        return e
    }

    fun getOrThrow(id: Identifier): AudioPostEffect {
        return getOrNull(id) ?: throw NullPointerException()
    }

    fun getOrDefault(id: Identifier): AudioPostEffect {
        return getOrNull(id) ?: getOrThrow(ID_DEFAULT)
    }

    fun getAll(): List<Identifier> {
        return this.effects.keys.toList().filter { it != ID_DEFAULT }
    }

    private val ID_DEFAULT = SMetro.resolve("default")
    private val ID_TELEPHONE = SMetro.resolve("telephone")

    internal fun registerDefaults() {
        register(ID_DEFAULT, DefaultAudioEffect(ID_DEFAULT))
        register(ID_TELEPHONE, AudioTelephoneEffect(ID_TELEPHONE))
    }

    fun telephone(): AudioPostEffect {
        return getOrThrow(ID_TELEPHONE)
    }
}