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
    @SerialName("station_name")
    var stationName: String? = null,
    @SerialName("current_station")
    var currentStation: String? = null,
    @SerialName("next_station")
    var nextStation: String? = null,
    @Suppress("ReplaceWithEnumMap")
    val statuses: HashMap<MetroStation.Status, String?> = hashMapOf(),
    @SerialName("post_effects")
    val postEffects: ArrayList<Identifier> = arrayListOf(),
) {
    fun get(type: AnnouncementType, current: Array<String?> = arrayOf(null, null)): Array<String?> = when (type) {
        AnnouncementType.ARRIVE -> arrayOf(currentStation ?: current[0], stationName ?: current[1])
        AnnouncementType.NEXT -> arrayOf(nextStation ?: current[0], stationName ?: current[1])
    }


    enum class AnnouncementType {
        ARRIVE, NEXT
    }

    companion object {
        private fun fromOptionals(
            stationName: Optional<String>,
            currentStation: Optional<String>,
            nextStation: Optional<String>,
            statuses: Map<MetroStation.Status, Optional<String>>,
            postEffects: List<Identifier>,
        ): Announcements {
            return Announcements(
                stationName.getOrNull(),
                currentStation.getOrNull(),
                nextStation.getOrNull(),
                HashMap(statuses.mapValues { [_, v] -> v.getOrNull() }),
                ArrayList(postEffects),
            )
        }

        private val OPTIONAL_STRING_CODEC = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs::optional)
        private fun <T : Any> optionalGetter(getter: (Announcements) -> T?): (Announcements) -> Optional<T> {
            return { Optional.ofNullable(getter(it)) }
        }

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, Announcements> = StreamCodec.composite(
            OPTIONAL_STRING_CODEC, optionalGetter(Announcements::stationName),
            OPTIONAL_STRING_CODEC, optionalGetter(Announcements::currentStation),
            OPTIONAL_STRING_CODEC, optionalGetter(Announcements::nextStation),
            ByteBufCodecs.map(::HashMap, MetroStation.Status.STREAM_CODEC, OPTIONAL_STRING_CODEC), { it.statuses.toMap().mapValues { (_, v) -> Optional.ofNullable(v) } },
            ByteBufCodecs.list<ByteBuf, Identifier>().apply(Identifier.STREAM_CODEC), Announcements::postEffects,
            ::fromOptionals
        )

        typealias AnnouncementSetter = (Announcements, String?) -> Unit

        val SETTERS: Map<String, AnnouncementSetter> = mapOf(
            "station_name" to Announcements::stationName::set,
            "current_station" to Announcements::currentStation::set,
            "next_station" to Announcements::nextStation::set,
        )

        val STATUS_SETTERS: Map<String, AnnouncementSetter> =
            MetroStation.Status.entries.toList().associate { it.name.lowercase() to { a, v -> a.statuses[it] = v } }
    }
}