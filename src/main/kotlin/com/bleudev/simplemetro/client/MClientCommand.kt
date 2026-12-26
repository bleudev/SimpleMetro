package com.bleudev.simplemetro.client

import com.bleudev.simplemetro.audio.AudioPostEffects
import com.bleudev.simplemetro.client.storage.MetroSchemeExtractor
import com.bleudev.simplemetro.config.SMetroInfo
import com.bleudev.simplemetro.config.obj.Announcements
import com.bleudev.simplemetro.config.obj.MetroLine
import com.bleudev.simplemetro.config.obj.MetroStation
import com.bleudev.simplemetro.util.SuggestionContext
import com.bleudev.simplemetro.util.isModOnServer
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.Message
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.commands.arguments.BooleanArgument
import net.minecraft.commands.arguments.DoubleArgument
import net.minecraft.commands.arguments.IntegerArgument
import net.minecraft.commands.arguments.StringArgument
import net.minecraft.commands.arguments.coordinates.BlockPosArgument
import net.minecraft.commands.arguments.coordinates.Coordinates
import net.minecraft.commands.arguments.coordinates.LocalCoordinates
import net.minecraft.commands.arguments.coordinates.WorldCoordinates
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.server.permissions.Permissions
import net.minecraft.util.ARGB
import net.minecraft.world.phys.Vec3

@Environment(EnvType.CLIENT)
object MClientCommand {
    fun register(dispatcher: CommandDispatcher<FabricClientCommandSource>) {
        dispatcher.register(ClientCommands.literal("m").command())
        dispatcher.register(ClientCommands.literal("metro").command())
    }

    private val dim: Identifier get() = (Minecraft.getInstance().level?.dimension() ?: ClientLevel.OVERWORLD).identifier()

    private fun LiteralArgumentBuilder<FabricClientCommandSource>.command(): LiteralArgumentBuilder<FabricClientCommandSource> {
        return this
            .requires { !isModOnServer || it.permissions().hasPermission(Permissions.COMMANDS_ADMIN) }
            .then(ClientCommands
                .literal("station")
                .then(ClientCommands
                    .literal("add")
                    .then(ClientCommands
                        .argument("pos", BlockPosArgument.blockPos())
                        .then(ClientCommands
                            .argument("name", StringArgument.greedyString())
                            .executes { ctx ->
                                addStation(
                                    ctx.getClientBlockPos("pos"),
                                    StringArgument.getString(ctx, "name")
                                ).also { if (it == -1) {
                                    ctx.source.sendError(Component.translatable("commands.metro.station.add.error.position"))
                                } else {
                                    ctx.source.sendFeedback(Component.translatable("commands.metro.station.add.success", it))
                                }}
                            }
                        )
                    )
                )
                .then(ClientCommands
                    .literal("remove")
                    .then(stationIdArgument("id")
                        .executes { ctx ->
                            val id = IntegerArgument.getInteger(ctx, "id")
                            removeStation(id).also {
                                if (it == 1) {
                                    ctx.source.sendFeedback(Component.translatable("commands.metro.station.remove.success"))
                                } else {
                                    ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown", id))
                                }
                            }
                        }
                    )
                )
                .then(stationIdArgument("id")
                    .then(ClientCommands
                        .literal("pos")
                        .then(ClientCommands
                            .argument("pos", BlockPosArgument.blockPos())
                            .executes { ctx ->
                                return@executes updateStation(IntegerArgument.getInteger(ctx, "id")) {
                                    it.pos = ctx.getClientBlockPos("pos")
                                    it
                                }.also {
                                    if (it == 1) {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.station.update.success"))
                                    } else {
                                        ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown"))
                                    }
                                }
                            }
                        )
                    )
                    .then(ClientCommands
                        .literal("name")
                        .then(ClientCommands
                            .argument("name", StringArgument.greedyString())
                            .executes { ctx ->
                                return@executes updateStation(IntegerArgument.getInteger(ctx, "id")) {
                                    it.name = StringArgument.getString(ctx, "name")
                                    it
                                }.also {
                                    if (it == 1) {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.station.update.success"))
                                    } else {
                                        ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown"))
                                    }
                                }
                            }
                        )
                    )
                    .then(ClientCommands
                        .literal("status")
                        .then(ClientCommands
                            .argument("status", StringArgument.word())
                            .suggests { _, b ->
                                for (status in MetroStation.Status.entries) {
                                    val s = status.serializedName
                                    if (!status.unknown) {
                                        b.smartSuggest(s)
                                    }
                                }
                                b.buildFuture()
                            }
                            .executes { ctx ->
                                val status = MetroStation.Status.fromNameOrNull(StringArgument.getString(ctx, "status"))
                                if (status == null || status.unknown) {
                                    ctx.source.sendError(Component.translatable("commands.metro.station.update.error.status"))
                                    return@executes -1
                                } else {
                                    return@executes updateStation(IntegerArgument.getInteger(ctx, "id")) {
                                        it.status = status
                                        it
                                    }.also {
                                        if (it == 1) {
                                            ctx.source.sendFeedback(Component.translatable("commands.metro.station.update.success"))
                                        } else {
                                            ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown"))
                                        }
                                    }
                                }
                            }
                        )
                    )
                    .then(ClientCommands
                        .literal("transfers")
                        .then(ClientCommands
                            .argument("transfers", StringArgument.greedyString())
                            .executes { ctx ->
                                val transfers = StringArgument.getString(ctx, "transfers").split(" ").map { s ->
                                    val t = s.toIntOrNull()
                                    if (t == null || SMetroInfo.getInstance(dim).stations.all { it.id != t }) {
                                        ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown", t.toString()))
                                        return@executes -1
                                    }
                                    t
                                }
                                setTransfers(IntegerArgument.getInteger(ctx, "id"), transfers).also {
                                    if (it == 1) {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.station.update.success"))
                                    } else {
                                        ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown"))
                                    }
                                }
                            }
                        )
                    )
                    .then(ClientCommands
                        .literal("radius")
                        .then(ClientCommands
                            .argument("radius", DoubleArgument.doubleArg())
                            .executes { ctx ->
                                val radius = DoubleArgument.getDouble(ctx, "radius")
                                return@executes updateStation(IntegerArgument.getInteger(ctx, "id")) {
                                    it.radius = radius
                                    it
                                }.also {
                                    if (it == 1) {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.station.update.success"))
                                    } else {
                                        ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown"))
                                    }
                                }
                            }
                        )
                    )
                    .then(ClientCommands
                        .literal("place")
                        .then(lineIdArgument("line")
                            .then(ClientCommands
                                .literal("add")
                                .then(ClientCommands
                                    .literal("corner")
                                    .then(stationIdArgument("corner_id")
                                        .executes { ctx ->
                                            val id = IntegerArgument.getInteger(ctx, "id")
                                            val line = IntegerArgument.getInteger(ctx, "line")
                                            val cornerId = IntegerArgument.getInteger(ctx, "corner_id")
                                            placeStationAdd(
                                                id,
                                                line,
                                                listOf(cornerId)
                                            ).also {
                                                when (it) {
                                                    1 -> {
                                                        ctx.source.sendFeedback(Component.translatable("commands.metro.station.place.add.success", line))
                                                    }
                                                    2 -> {
                                                        ctx.source.sendFeedback(Component.translatable("commands.metro.station.place.add.success.line", line))
                                                    }
                                                    -1 -> {
                                                        ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown", id))
                                                    }
                                                    -2 -> {
                                                        ctx.source.sendError(Component.translatable("commands.metro.station.place.corner.error.corner_id", cornerId))
                                                    }
                                                    else -> if (it < 0) {
                                                        ctx.source.sendError(Component.translatable("commands.metro.generic.error.unknown", it))
                                                    }
                                                }
                                            }
                                        }
                                    )
                                    .executes { ctx ->
                                        val id = IntegerArgument.getInteger(ctx, "id")
                                        val line = IntegerArgument.getInteger(ctx, "line")
                                        placeStationAdd(
                                            id,
                                            line,
                                            listOf()
                                        ).also {
                                            when (it) {
                                                1 -> {
                                                    ctx.source.sendFeedback(Component.translatable("commands.metro.station.place.add.success", line))
                                                }
                                                2 -> {
                                                    ctx.source.sendFeedback(Component.translatable("commands.metro.station.place.add.success.line", line))
                                                }
                                                -1 -> {
                                                    ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown", id))
                                                }
                                                else -> if (it < 0) {
                                                    ctx.source.sendError(Component.translatable("commands.metro.generic.error.unknown", it))
                                                }
                                            }
                                        }
                                    }
                                )
                                .then(ClientCommands
                                    .literal("between")
                                    .then(stationIdArgument("id1")
                                        .then(stationIdArgument("id2")
                                            .executes { ctx ->
                                                val id = IntegerArgument.getInteger(ctx, "id")
                                                val line = IntegerArgument.getInteger(ctx, "line")
                                                placeStationAdd(
                                                    id,
                                                    line,
                                                    listOf(
                                                        IntegerArgument.getInteger(ctx, "id1"),
                                                        IntegerArgument.getInteger(ctx, "id2")
                                                    )
                                                ).also {
                                                    when (it) {
                                                        1 -> {
                                                            ctx.source.sendFeedback(Component.translatable("commands.metro.station.place.add.success", line))
                                                        }
                                                        2 -> {
                                                            ctx.source.sendFeedback(Component.translatable("commands.metro.station.place.add.success.line", line))
                                                        }
                                                        -1 -> {
                                                            ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown", id))
                                                        }
                                                        -3 -> {
                                                            ctx.source.sendError(Component.translatable("commands.metro.station.place.add.between.error.not_neighbors"))
                                                        }
                                                        else -> if (it < 0) {
                                                            ctx.source.sendError(Component.translatable("commands.metro.generic.error.unknown", it))
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    )
                                )

                            )
                            .then(ClientCommands
                                .literal("remove")
                                .executes { ctx ->
                                    val id = IntegerArgument.getInteger(ctx, "id")
                                    val line = IntegerArgument.getInteger(ctx, "line")
                                    placeStationRemove(
                                        id,
                                        line
                                    ).also {
                                        when (it) {
                                            1 -> {
                                                ctx.source.sendFeedback(Component.translatable("commands.metro.station.place.remove.success", line))
                                            }
                                            -1 -> {
                                                ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown", id))
                                            }
                                            -2 -> {
                                                ctx.source.sendError(Component.translatable("commands.metro.generic.line.unknown", line))
                                            }
                                            -3 -> {
                                                ctx.source.sendError(Component.translatable("commands.metro.station.place.remove.error.not_placed", line))
                                            }
                                            else -> if (it < 0) {
                                                ctx.source.sendError(Component.translatable("commands.metro.generic.error.unknown", it))
                                            }
                                        }
                                    }
                                }
                            )
                        )
                    )
                    .then(announcementsCommand(true))
                )
            )
            .then(ClientCommands
                .literal("line")
                .then(lineIdArgument("id")
                    .then(ClientCommands
                        .literal("name")
                        .then(ClientCommands
                            .argument("name", StringArgument.greedyString())
                            .executes { ctx ->
                                addOrUpdateLine(IntegerArgument.getInteger(ctx, "id")) {
                                    it.name = StringArgument.getString(ctx, "name")
                                    it
                                }.also {
                                    if (it == 1) {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.updated"))
                                    } else {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.new"))
                                    }
                                }
                            }
                        )
                    )
                    .then(ClientCommands
                        .literal("color")
                        .then(ClientCommands
                            .argument("color", StringArgument.word())
                            .executes { ctx ->
                                var col: Int
                                try {
                                    @Suppress("LocalVariableName")
                                    val _col = StringArgument.getString(ctx, "color")
                                    if (_col.length != 6) throw IllegalArgumentException()
                                    col = _col.hexToInt()
                                } catch (_: IllegalArgumentException) {
                                    ctx.source.sendError(Component.translatable("commands.metro.line.error.color"))
                                    return@executes -1
                                }

                                addOrUpdateLine(IntegerArgument.getInteger(ctx, "id")) {
                                    it.color = col
                                    it
                                }.also {
                                    if (it == 1) {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.updated"))
                                    } else {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.new"))
                                    }
                                }
                            }
                        )
                    )
                    .then(ClientCommands
                        .literal("stations")
                        .then(ClientCommands
                            .argument("stations", StringArgument.greedyString())
                            .executes { ctx ->
                                val st = StringArgument.getString(ctx, "stations").split(" ").map { s ->
                                    val t = s.toIntOrNull()
                                    if (t == null || SMetroInfo.getInstance(dim).stations.all { it.id != t }) {
                                        ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown", t.toString()))
                                        return@executes -1
                                    }
                                    t
                                }
                                addOrUpdateLine(IntegerArgument.getInteger(ctx, "id")) {
                                    it.stations = st
                                    it
                                }.also {
                                    if (it == 1) {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.updated"))
                                    } else {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.new"))
                                    }
                                }
                            }
                        )
                    )
                    .then(ClientCommands
                        .literal("looped")
                        .then(ClientCommands
                            .argument("looped", BooleanArgument.bool())
                            .executes { ctx ->
                                val value = BooleanArgument.getBool(ctx, "looped")
                                addOrUpdateLine(IntegerArgument.getInteger(ctx, "id")) {
                                    it.looped = value
                                    it
                                }.also {
                                    if (it == 1) {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.updated"))
                                    } else {
                                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.new"))
                                    }
                                }
                            }
                        )
                    )
                    .then(announcementsCommand(false))
                )
            )
    }

    private fun announcementsCommand(station: Boolean): LiteralArgumentBuilder<FabricClientCommandSource> {
        val command = ClientCommands.literal("announcements")

        fun setFile(ctx: CommandContext<FabricClientCommandSource>, setter: Announcements.Companion.AnnouncementSetter): Int {
            val id = IntegerArgument.getInteger(ctx, "id")
            val file = StringArgument.getString(ctx, "file")

            if (file !in SuggestionContext.get().announcementFiles) {
                ctx.source.sendError(Component.translatable("commands.metro.generic.announcement.id.error.unknown"))
                return -1
            }

            if (station) {
                return updateStation(id) {
                    val a = it.announcements
                    setter(a, file)
                    it.announcements = a
                    it
                }.also {
                    if (it == 1) {
                        ctx.source.sendFeedback(Component.translatable("commands.metro.station.update.success"))
                    } else {
                        ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown"))
                    }
                }
            } else {
                return addOrUpdateLine(id) {
                    val a = it.announcements
                    setter(a, file)
                    it.announcements = a
                    it
                }.also {
                    if (it == 1) {
                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.updated"))
                    } else {
                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.new"))
                    }
                }
            }
        }

        fun resetFile(ctx: CommandContext<FabricClientCommandSource>, setter: Announcements.Companion.AnnouncementSetter): Int {
            val id = IntegerArgument.getInteger(ctx, "id")
            if (station) {
                return updateStation(id) {
                    val a = it.announcements
                    setter(a, null)
                    it.announcements = a
                    it
                }.also {
                    if (it == 1) {
                        ctx.source.sendFeedback(Component.translatable("commands.metro.station.update.success"))
                    } else {
                        ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown"))
                    }
                }
            } else {
                return addOrUpdateLine(id) {
                    val a = it.announcements
                    setter(a, null)
                    it.announcements = a
                    it
                }.also {
                    if (it == 1) {
                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.updated"))
                    } else {
                        ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.new"))
                    }
                }
            }
        }

        fun setter(com: LiteralArgumentBuilder<FabricClientCommandSource>, name: String, setter: Announcements.Companion.AnnouncementSetter) {
            com.then(ClientCommands.literal(name)
                .then(announcementFileArgument()
                    .executes { setFile(it, setter) }
                )
                .then(ClientCommands.literal("reset")
                    .executes { resetFile(it, setter) }
                ))
        }

        // Normal
        for ([name, setter] in Announcements.SETTERS) {
             setter(command, name, setter)
        }
        // Status
        val command1 = ClientCommands.literal("status")
        for ([name, setter] in Announcements.STATUS_SETTERS) {
            setter(command1, name, setter)
        }
        command.then(command1)

        // Transfers
        command.then(ClientCommands
            .literal("transfers")
            .then(lineIdArgument("line")
                .then(announcementFileArgument()
                    .executes {
                        val line = IntegerArgument.getInteger(it, "line")
                        setFile(it) { an, f ->
                            an.transfers[line] = f
                        }
                    }
                )
                .then(ClientCommands.literal("reset")
                    .executes {
                        val line = IntegerArgument.getInteger(it, "line")
                        resetFile(it) { an, f ->
                            an.transfers[line] = f
                        }
                    }
                )
            )
        )

        command.then(ClientCommands
            .literal("effects")
            .executes { ctx ->
                val id = IntegerArgument.getInteger(ctx, "id")
                if (station) {
                    return@executes updateStation(id) {
                        it.announcements.postEffects.clear()
                        it
                    }.also {
                        if (it == 1) {
                            ctx.source.sendFeedback(Component.translatable("commands.metro.station.update.success"))
                        } else {
                            ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown"))
                        }
                    }
                } else {
                    return@executes addOrUpdateLine(id) {
                        it.announcements.postEffects.clear()
                        it
                    }.also {
                        if (it == 1) {
                            ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.updated"))
                        } else {
                            ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.new"))
                        }
                    }
                }
            }
            .then(ClientCommands
                .argument("effects", StringArgument.greedyString())
                .suggests { _, b ->
                    val base = b.remaining.substringBeforeLast(',', "")
                    val ids = AudioPostEffects.getAll().map { it.toString() }
                    val curr = b.remainingLowerCase.substringAfterLast(',')

                    for (id in ids) {
                        if (id.lowercase().startsWith(curr)) {
                            if (base.isBlank()) b.suggest(id)
                            else b.suggest("$base,$id")
                        }
                    }

                    b.buildFuture()
                }
                .executes { ctx ->
                    // TODO: Additional effect checking message
                    val all = AudioPostEffects.getAll()
                    val ids = StringArgument.getString(ctx, "effects").split(',').map { Identifier.parse(it) }.filter { it in all }

                    val id = IntegerArgument.getInteger(ctx, "id")
                    if (station) {
                        return@executes updateStation(id) {
                            it.announcements.postEffects.clear()
                            it.announcements.postEffects.addAll(ids)
                            it
                        }.also {
                            if (it == 1) {
                                ctx.source.sendFeedback(Component.translatable("commands.metro.station.update.success"))
                            } else {
                                ctx.source.sendError(Component.translatable("commands.metro.generic.station.unknown"))
                            }
                        }
                    } else {
                        return@executes addOrUpdateLine(id) {
                            it.announcements.postEffects.clear()
                            it.announcements.postEffects.addAll(ids)
                            it
                        }.also {
                            if (it == 1) {
                                ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.updated"))
                            } else {
                                ctx.source.sendFeedback(Component.translatable("commands.metro.line.success.new"))
                            }
                        }
                    }
                }
            )
        )

        return command
    }

    private fun announcementFileArgument(): RequiredArgumentBuilder<FabricClientCommandSource, String> {
        return ClientCommands.argument("file", StringArgument.greedyString())
            .suggests { _, builder ->
                for (file in SuggestionContext.get().announcementFiles) {
                    builder.smartLenientSuggest(file)
                }
                builder.buildFuture()
            }
    }

    private fun stationIdArgument(name: String): RequiredArgumentBuilder<FabricClientCommandSource, Int> {
        return ClientCommands
            .argument(name, IntegerArgument.integer(1))
            .suggests { _, builder ->
                MetroSchemeExtractor.getInstance().extractRenderState(dim).stations.forEach { [id, state] ->
                    builder.stationSuggest(id, state.name, Component.literal(state.name).withColor(if (state.schemeColors.size > 1) 0xffffff else state.schemeColors[0]))
                }
                builder.buildFuture()
            }
    }
    private fun lineIdArgument(name: String): RequiredArgumentBuilder<FabricClientCommandSource, Int> {
        return ClientCommands
            .argument(name, IntegerArgument.integer(1))
            .suggests { _, builder ->
                SMetroInfo.getInstance(dim).lines.forEach { line ->
                    builder.smartSuggest(line.id, Component.literal(line.name).withColor(ARGB.color(1f, line.color)))
                }
                builder.buildFuture()
            }
    }

    private fun addStation(pos: BlockPos, name: String): Int {
        val info = SMetroInfo.getInstance(dim)
        val stations = ArrayList(info.stations)
        if (stations.all { !it.pos.atY(100).closerThan(pos.atY(100), 3.0) && it.pos.y > 3 }) {
            val id = (stations.maxOfOrNull { it.id } ?: 0) + 1
            stations.add(MetroStation(id, pos, name, listOf(), MetroStation.Status.OPEN))
            SMetroInfo.save(dim, SMetroInfo(stations.toList(), info.lines))
            return id
        } else {
            return -1
        }
    }

    private fun removeStation(id: Int): Int {
        val info = SMetroInfo.getInstance(dim)
        val stations = info.stations.toMutableList()
        if (stations.removeIf { it.id == id }) {
            val lines = info.lines.map { l ->
                l.stations = l.stations.filter { it != id }
                l
            }
            val st = stations.toList().map { s ->
                if (s.id != id) {
                    s.transfers = s.transfers.filter { it != id }
                }
                s
            }
            SMetroInfo.save(dim, SMetroInfo(st, lines))
            return 1
        } else {
            return -1
        }
    }

    private fun updateStation(id: Int, updater: (MetroStation) -> MetroStation): Int {
        val info = SMetroInfo.getInstance(dim)
        val stations = info.stations.toMutableList()
        val i = stations.indexOfFirst { it.id == id }
        if (i == -1) return -1
        else {
            stations[i] = updater(stations[i])
            SMetroInfo.save(dim, SMetroInfo(stations.toList(), info.lines))
            return 1
        }
    }

    private fun setTransfers(id: Int, transfers: List<Int>): Int {
        val info = SMetroInfo.getInstance(dim)
        val stations = info.stations.toMutableList()

        fun update(uid: Int, updater: (MetroStation) -> MetroStation) {
            val j = stations.indexOfFirst { it.id == uid }
            if (j == -1) return
            else {
                stations[j] = updater(stations[j])
            }
        }

        val i = stations.indexOfFirst { it.id == id }
        if (i == -1) return -1
        stations[i].transfers.forEach { id2 ->
            if (id2 !in transfers) {
                update(id2) {
                    val tr = it.transfers.toMutableList()
                    if (id in tr) tr.remove(id)
                    it.transfers = tr.toList()
                    it
                }
            }
        }
        transfers.forEach { id2 ->
            update(id2) {
                val tr = it.transfers.toMutableList()
                if (id !in tr) tr.add(id)
                it.transfers = tr.toList()
                it
            }
        }
        update(id) {
            it.transfers = transfers
            it
        }
        SMetroInfo.save(dim, SMetroInfo(stations.toList(), info.lines))
        return 1
    }

    private fun placeStationAdd(id: Int, lineId: Int, betweenOrAround: List<Int>): Int {
        val info = SMetroInfo.getInstance(dim)
        val lines = info.lines.toMutableList()
        if (info.stations.none { it.id == id }) return -1
        val i = lines.indexOfFirst { it.id == lineId }
        var stations = mutableListOf<Int>()
        if (i != -1) stations = lines[i].stations.toMutableList()
        stations.remove(id) // Ensure this station isn't placed

        // Corner method
        if (betweenOrAround.isEmpty()) {
            if (stations.size < 2) stations.add(id)
            else {
                val pos1 = info.stations.first { it.id == stations.first() }.pos
                val pos2 = info.stations.first { it.id == stations.last() }.pos
                val pos0 = info.stations.first { it.id == id }.pos

                if (pos0.distSqr(pos1) <= pos0.distSqr(pos2)) {
                    stations.add(0, id)
                } else {
                    stations.add(id)
                }
            }
        }
        // Around method
        else {
            if (stations.size < 2) stations.add(id)
            else {
                // ONLY FOR CORNERS
                if (betweenOrAround.size == 1) {
                    if (stations.first() == betweenOrAround[0]) {
                        stations.add(0, id)
                    } else if (stations.last() == betweenOrAround[0]) {
                        stations.add(id)
                    } else return -2
                }
                else if (betweenOrAround.size == 2) {
                    val j = stations.indexOf(betweenOrAround.first())
                    val k = stations.indexOf(betweenOrAround.last())
                    val [j1, k1] = listOf(j, k).sorted()
                    if (k1-j1 == 1) {
                        stations.add(k1, id)
                    } else return -3
                }
            }
        }
        return addOrUpdateLine(lineId) {
            it.stations = stations.toList()
            it
        }
    }

    private fun placeStationRemove(id: Int, lineId: Int): Int {
        val info = SMetroInfo.getInstance(dim)
        val lines = info.lines.toMutableList()
        if (info.stations.none { it.id == id }) return -1
        val i = lines.indexOfFirst { it.id == lineId }
        if (i == -1) return -2
        val stations = lines[i].stations.toMutableList()
        if (id !in stations) return -3
        stations.remove(id)
        lines[i].stations = stations.toList()
        SMetroInfo.save(dim, SMetroInfo(info.stations, lines.toList()))
        return 1
    }

    private fun addOrUpdateLine(lineId: Int, updater: (MetroLine) -> MetroLine): Int {
        val info = SMetroInfo.getInstance(dim)
        val lines = info.lines.toMutableList()
        val i = lines.indexOfFirst { it.id == lineId }
        if (i == -1) {
            val name = Component.translatable("smetro.line.name.default.id", lineId).string
            val nl = MetroLine(lineId, name, 0xffffff, listOf())
            lines.add(updater(nl))
            SMetroInfo.save(dim, SMetroInfo(info.stations, lines.toList()))
            return 2
        } else {
            lines[i] = updater(lines[i])
            SMetroInfo.save(dim, SMetroInfo(info.stations, lines.toList()))
            return 1
        }
    }

    private fun CommandContext<FabricClientCommandSource>.getClientBlockPos(name: String): BlockPos {
        return getArgument(name, Coordinates::class.java).getClientBlockPos(source)
    }

    private fun Coordinates.getClientBlockPos(sender: FabricClientCommandSource): BlockPos {
        val base = sender.position
        val almostAns = when (this) {
            is WorldCoordinates -> Vec3(x.get(base.x), y.get(base.y), z.get(base.z))
            is LocalCoordinates.XYZ -> apply(base, sender.rotation)
            is LocalCoordinates.XZ -> apply(base, sender.rotation)
            else -> error("Coordinates is neither WorldCoordinates nor LocalCoordinates.")
        }
        return BlockPos.containing(almostAns)
    }

    private fun SuggestionsBuilder.smartSuggest(suggestion: String, tooltip: Message? = null): Boolean {
        if (suggestion.lowercase().startsWith(remainingLowerCase)) {
            if (tooltip == null) suggest(suggestion) else suggest(suggestion, tooltip)
            return true
        } else {
            return false
        }
    }
    private fun SuggestionsBuilder.smartSuggest(suggestion: Int, tooltip: Message? = null): Boolean {
        if (suggestion.toString().startsWith(remainingLowerCase)) {
            if (tooltip == null) suggest(suggestion) else suggest(suggestion, tooltip)
            return true
        } else {
            return false
        }
    }

    private fun SuggestionsBuilder.smartLenientSuggest(suggestion: String, tooltip: Message? = null): Boolean {
        if (remainingLowerCase in suggestion.lowercase()) {
            if (tooltip == null) suggest(suggestion) else suggest(suggestion, tooltip)
            return true
        } else {
            return false
        }
    }

    private fun SuggestionsBuilder.stationSuggest(id: Int, name: String, tooltip: Message) {
        if (!smartSuggest(id, tooltip)) {
            if (name.lowercase().startsWith(remainingLowerCase)) {
                suggest(id, tooltip)
            }
        }
    }
}