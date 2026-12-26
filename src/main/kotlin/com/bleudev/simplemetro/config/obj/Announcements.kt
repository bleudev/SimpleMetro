@file:UseSerializers(IdentifierSerializer::class)

package com.bleudev.simplemetro.config.obj

import com.bleudev.simplemetro.announcement.AnnouncementContext
import com.bleudev.simplemetro.util.anyNull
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
    val transfers: HashMap<Int, String?> = hashMapOf(),
    @SerialName("post_effects")
    val postEffects: ArrayList<Identifier> = arrayListOf(),
) {
    internal fun resolve(context: AnnouncementContext, current: AnnouncementsList = AnnouncementsList()): AnnouncementsList {
        current.addNormal(if (context.isArrive) currentStation else nextStation, stationName)
        current.addTransfers(context.transferLines.mapNotNull { transfers[it] })
        return current
    }

    internal class AnnouncementsList {
        private val normal = arrayOf<String?>(null, null)
        private val transfers = arrayListOf<String>()

        fun addNormal(first: String? = null, second: String? = null) {
            if (first != null) normal[0] = first
            if (second != null) normal[1] = second
        }
        fun addTransfers(transfers: Iterable<String>) {
            this.transfers.addAll(transfers)
        }

        val isNotFull: Boolean get() = normal.anyNull()

        fun extract(): List<String> {
            return if (normal.anyNull()) {
                listOf()
            } else {
                // Yes, there aren't any nulls, but that Kotlin does...
                normal.filterNotNull() + transfers.toList()
            }
        }
    }

    companion object {
        private fun fromOptionals(
            stationName: Optional<String>,
            currentStation: Optional<String>,
            nextStation: Optional<String>,
            statuses: Map<MetroStation.Status, Optional<String>>,
            transfers: Map<Int, Optional<String>>,
            postEffects: List<Identifier>,
        ): Announcements {
            return Announcements(
                stationName.getOrNull(),
                currentStation.getOrNull(),
                nextStation.getOrNull(),
                HashMap(statuses.mapValues { [_, v] -> v.getOrNull() }),
                HashMap(transfers.mapValues { [_, v] -> v.getOrNull() }),
                ArrayList(postEffects),
            )
        }

        private val OPTIONAL_STRING_CODEC = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs::optional)
        private fun <T : Any> optionalGetter(getter: (Announcements) -> T?): (Announcements) -> Optional<T> {
            return { Optional.ofNullable(getter(it)) }
        }
        private fun <K : Any, V : Any> optionalMapGetter(mapGetter: (Announcements) -> Map<K, V?>): (Announcements) -> Map<K, Optional<V>> {
            return {mapGetter(it).toMap().mapValues { [_, v] -> Optional.ofNullable(v) }}
        }

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, Announcements> = StreamCodec.composite(
            OPTIONAL_STRING_CODEC, optionalGetter(Announcements::stationName),
            OPTIONAL_STRING_CODEC, optionalGetter(Announcements::currentStation),
            OPTIONAL_STRING_CODEC, optionalGetter(Announcements::nextStation),
            ByteBufCodecs.map(::HashMap, MetroStation.Status.STREAM_CODEC, OPTIONAL_STRING_CODEC), optionalMapGetter(Announcements::statuses),
            ByteBufCodecs.map(::HashMap, ByteBufCodecs.INT, OPTIONAL_STRING_CODEC), optionalMapGetter(Announcements::transfers),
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