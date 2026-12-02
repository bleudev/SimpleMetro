@file:UseSerializers(IdentifierSerializer::class)

package com.bleudev.simplemetro.config.obj

import com.bleudev.simplemetro.util.serializer.IdentifierSerializer
import io.netty.buffer.ByteBuf
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.Identifier
import java.util.*
import kotlin.jvm.optionals.getOrNull

@Serializable
data class Announcements(
    var arrival: String? = null,
    var departure: String? = null,
    @Suppress("ReplaceWithEnumMap")
    val statuses: HashMap<MetroStation.Status, String?> = hashMapOf(),
    @SerialName("post_effects")
    val postEffects: ArrayList<Identifier> = arrayListOf(),
) {
    constructor(
        arrival: Optional<String>,
        departure: Optional<String>,
        statuses: Map<MetroStation.Status, Optional<String>>,
        postEffects: List<Identifier>,
    ) : this(
        arrival.getOrNull(),
        departure.getOrNull(),
        HashMap(statuses.mapValues { (_, v) -> v.getOrNull() }),
        ArrayList(postEffects),
    )

    fun get(type: AnnouncementType): String? = when (type) {
        AnnouncementType.ARRIVAL -> arrival
        AnnouncementType.DEPARTURE -> departure
    }


    enum class AnnouncementType {
        ARRIVAL, DEPARTURE
    }

    companion object {
        private val OPTIONAL_STRING_CODEC = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs::optional)
        private fun <T : Any> optionalGetter(getter: (Announcements) -> T?): (Announcements) -> Optional<T> {
            return { Optional.ofNullable(getter(it)) }
        }

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, Announcements> = StreamCodec.composite(
            OPTIONAL_STRING_CODEC, optionalGetter(Announcements::arrival),
            OPTIONAL_STRING_CODEC, optionalGetter(Announcements::departure),
            ByteBufCodecs.map(::HashMap, MetroStation.Status.STREAM_CODEC, OPTIONAL_STRING_CODEC), { it.statuses.toMap().mapValues { (_, v) -> Optional.ofNullable(v) } },
            ByteBufCodecs.list<ByteBuf, Identifier>().apply(Identifier.STREAM_CODEC), Announcements::postEffects,
            ::Announcements
        )

        val SETTERS: Map<String, (Announcements, String?) -> Unit> = mapOf(
            "arrival" to Announcements::arrival::set,
            "departure" to Announcements::departure::set,
        ).plus(MetroStation.Status.entries.toList().map { it.name.lowercase() to { a, v -> a.statuses[it] = v } })
    }
}