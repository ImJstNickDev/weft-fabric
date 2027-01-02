/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import weftfabric.testkit.agent.Streams;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;

/** Everything that Minecraft would save, plus the orders that only exist in memory. Too slow for every tick. */
final class FullState {
	/** Building the complete data of a chunk is slow, so each full look takes one of this many shares of the chunks. */
	private static final int SHARES = 50;

	private FullState() {
	}

	/** With a negative share all chunks are complete, otherwise only one of {@link #SHARES}. */
	static String ofLevel(LevelEvents events, int share) {
		ServerLevel level = events.level;
		List<LevelChunk> chunks = TickState.chunks(level);
		long complete = 0;
		long blockEntities = 0;
		long ticks = 0;

		for (LevelChunk chunk : chunks) {
			Note scheduled = new Note(events.name, "scheduled ticks in", chunk.getPos().toString());
			addTicks(scheduled, chunk.blockTicks);
			addTicks(scheduled, chunk.fluidTicks);
			ticks += scheduled.value();

			for (BlockEntity block : chunk.getBlockEntities().values()) {
				blockEntities += note(events.name, "block entity", block.getBlockPos().toShortString(), block.saveWithFullMetadata(level.registryAccess()));
			}

			if (isInShare(chunk, share)) {
				complete += note(events.name, "chunk", chunk.getPos().toString(), SerializableChunkData.copyOf(level, chunk).write());
			}
		}

		return new TickState.Line()
				.part("chunks", complete)
				.part("tickLists", ticks)
				.part("entityData", entities(events))
				.part("blockEntityData", blockEntities)
				.part("blockEntityOrder", events.isOneList ? blockEntityOrder(events, chunks) : 0)
				.part("poi", poi(events))
				.part("savedData", savedData(events))
				.toString();
	}

	/** Without the chunks that do not tick: the light at the rim of the loaded region depends on timing, see EXCLUSIONS.md. */
	static boolean isInShare(LevelChunk chunk, int share) {
		return chunk.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING)
				&& (share < 0 || Long.remainderUnsigned(Streams.mix(chunk.getPos().toLong()), SHARES) == share % SHARES);
	}

	static String ofServer(MinecraftServer server) {
		long data = 0;
		long statistics = 0;
		long advancements = 0;

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			String name = player.getScoreboardName();
			data += note("server", "player", name, save(player));

			for (Object2IntMap.Entry<Stat<?>> entry : player.getStats().stats.object2IntEntrySet()) {
				statistics += new Note("server", "statistic", name + " " + entry.getKey().getName()).add("value", entry.getIntValue()).value();
			}

			for (Map.Entry<AdvancementHolder, AdvancementProgress> entry : player.getAdvancements().progress.entrySet()) {
				for (String criterion : entry.getValue().getCompletedCriteria()) {
					advancements += new Note("server", "criterion", name + " " + entry.getKey().id() + " " + criterion).value();
				}
			}
		}

		return new TickState.Line().part("playerData", data).part("statistics", statistics).part("advancements", advancements).toString();
	}

	private static long note(String place, String part, String key, Tag data) {
		return new Note(place, part, key).add("data", data).value();
	}

	private static long entities(LevelEvents events) {
		long sum = 0;

		for (Entity entity : events.level.getAllEntities()) {
			if (!(entity instanceof Player)) {
				sum += note(events.name, "entity data", TickState.name(entity), save(entity));
			}
		}

		return sum;
	}

	static CompoundTag save(Entity entity) {
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
		entity.saveWithoutId(output);
		return output.buildResult();
	}

	private static void addTicks(Note note, LevelChunkTicks<?> list) {
		list.getAll().sorted(ScheduledTick.DRAIN_ORDER).forEach(tick -> note.add("at", tick.pos().toShortString()).add("type", LevelEvents.typeName(tick.type()))
				.add("time", tick.triggerTick()).add("priority", tick.priority().getValue()));
	}

	/** Takes the positions from the chunks, because a block entity that Lithium lets sleep does not tell its own. */
	private static long blockEntityOrder(LevelEvents events, List<LevelChunk> chunks) {
		Map<TickingBlockEntity, BlockPos> positions = new IdentityHashMap<>();
		Note note = new Note(events.name, "order", "of block entities");

		for (LevelChunk chunk : chunks) {
			chunk.tickersInLevel.forEach((pos, ticker) -> positions.put(ticker, pos));
		}

		for (TickingBlockEntity ticker : events.level.blockEntityTickers) {
			BlockPos pos = positions.get(ticker);
			note.add("then", pos == null ? "removed" : pos.toShortString());
		}

		return note.value();
	}

	private static long poi(LevelEvents events) {
		long sum = 0;

		for (Optional<PoiSection> section : events.level.getPoiManager().storage.values()) {
			if (section.isPresent()) {
				for (PoiRecord.Packed place : section.get().pack().records()) {
					sum += new Note(events.name, "point of interest", place.pos().toShortString()).add("type", place.poiType().getRegisteredName())
							.add("freeTickets", place.freeTickets()).value();
				}
			}
		}

		return sum;
	}

	private static long savedData(LevelEvents events) {
		RegistryOps<Tag> ops = events.level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		long sum = 0;

		for (Map.Entry<SavedDataType<?>, Optional<SavedData>> entry : events.level.getDataStorage().cache.entrySet()) {
			if (entry.getValue().isPresent()) {
				Tag tag = events.level.getDataStorage().encodeUnchecked(entry.getKey(), entry.getValue().get(), ops);
				sum += note(events.name, "saved data", entry.getKey().id(), tag);
			}
		}

		return sum;
	}
}
