/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Follows the boxes of the scenario one by one. With several threads the order of events in the whole world means nothing
 * any more, but inside one machine it has to stay as it is.
 *
 * <p>A box lies in one area, so only one thread at a time has something to write about it. If another one comes in between, the
 * events get into an order that depends on time, and the comparison shows it.
 */
final class Boxes {
	private final LevelEvents events;
	private final List<Box> all = new ArrayList<>();
	/** Only read once the run has started, so any thread may look. */
	private final Long2ObjectMap<List<Box>> byChunk = new Long2ObjectOpenHashMap<>();

	Boxes(LevelEvents events, List<Scenario.Box> boxes) {
		this.events = events;

		for (Scenario.Box place : boxes) {
			if (!place.dimension().equals(events.name)) {
				continue;
			}

			Box box = new Box(place);
			all.add(box);

			for (int z = place.from()[2] >> 4; z <= place.to()[2] >> 4; z++) {
				for (int x = place.from()[0] >> 4; x <= place.to()[0] >> 4; x++) {
					byChunk.computeIfAbsent(ChunkPos.asLong(x, z), key -> new ArrayList<>()).add(box);
				}
			}
		}
	}

	@Nullable
	private Box at(BlockPos pos) {
		if (!all.isEmpty()) {
			for (Box box : byChunk.getOrDefault(ChunkPos.asLong(pos), List.of())) {
				if (box.contains(pos)) {
					return box;
				}
			}
		}

		return null;
	}

	boolean isWatched(BlockPos pos) {
		return at(pos) != null;
	}

	/** The name of the box around this block for the trace, or that of the level. */
	String name(BlockPos pos) {
		Box box = at(pos);
		return box == null ? events.name : box.place.name();
	}

	/** Something happened at this block. The order of the calls counts. */
	void event(String kind, BlockPos pos, long first, long second, long third) {
		Box box = at(pos);

		if (box != null) {
			synchronized (box) {
				box.events.add(kind).add(pos.asLong()).add(first).add(second).add(third);
				box.count("events", kind);
			}
		}
	}

	/** Has a list of its own, because areas put new entities into the tables of the level only after the round. */
	void appeared(Entity entity) {
		Box box = at(entity.blockPosition());

		if (box != null) {
			synchronized (box) {
				String type = type(entity);
				box.arrivals.add(type);
				box.count("appeared", type);
			}
		}
	}

	/** Called after every tick. A complete look also takes everything that entities and block entities would save. */
	void afterTick(boolean complete) {
		for (Entity entity : all.isEmpty() ? List.<Entity>of() : events.level.getAllEntities()) {
			Box box = at(entity.blockPosition());

			if (box != null) {
				look(box, entity, complete);
			}
		}

		if (!all.isEmpty()) events.level.entityTickList.forEach(this::noteOrder);

		for (long chunk : byChunk.keySet()) {
			for (BlockEntity block : blockEntities(chunk)) {
				Box box = at(block.getBlockPos());

				if (box != null) {
					look(box, block, complete);
				}
			}
		}

		all.forEach(Box::endTick);
	}

	/** What everybody can see goes into both hashes. Numbers that only matter for the order of a single thread go into the exact one. */
	private void look(Box box, Entity entity, boolean complete) {
		Vec3 motion = entity.getDeltaMovement();
		Note note = new Note(box.place.name(), box.numbered(entity), type(entity)).add("x", entity.getX()).add("y", entity.getY()).add("z", entity.getZ())
				.add("motionX", motion.x).add("motionY", motion.y).add("motionZ", motion.z).add("yaw", entity.getYRot()).add("pitch", entity.getXRot())
				.add("health", entity instanceof LivingEntity living ? living.getHealth() : 0)
				.add("since", events.level.getGameTime() - entity.tickCount); // stays the same as long as it gets one turn per tick

		if (entity instanceof Container container) {
			Items.add(note, container, entity.registryAccess());
		} else if (entity instanceof ItemEntity item) {
			Items.add(note, item.getItem(), entity.registryAccess());
		}

		// for example the points of an experience orb and the age of an item
		if (complete && !(entity instanceof Player) && FullState.save(entity) instanceof CompoundTag data) {
			data.remove(Entity.TAG_UUID);
			note.add("data", data);
		}

		long visible = note.value();
		box.visible += visible;
		box.exact += new Hash().add(visible).add(entity.getId()).add(entity.getStringUUID()).add(Generators.state(entity.random)).value();
	}

	/** In which order the entities of a box have their turns. */
	private void noteOrder(Entity entity) {
		Box box = at(entity.blockPosition());
		if (box != null) box.order.add(entity.getId());
	}

	private void look(Box box, BlockEntity block, boolean complete) {
		Note note = new Note(box.place.name(), "block entity", block.getBlockPos().toShortString());

		if (block instanceof Container container) {
			Items.add(note, container, events.level.registryAccess());
		}

		if (complete) {
			note.add("data", block.saveWithFullMetadata(events.level.registryAccess()));
		}

		long value = note.value();
		box.visible += value;
		box.exact += value;
	}

	/** The items of one of the boxes, as far as no turn stands in the middle there. Only for a late call. */
	List<ItemStack> stacks(int number) {
		List<ItemStack> stacks = new ArrayList<>();
		if (all.isEmpty()) return stacks;

		Box box = all.get(Math.floorMod(number, all.size()));

		for (Entity entity : events.level.getEntities((Entity) null, AABB.encapsulatingFullBlocks(box.from, box.to))) {
			if (!Engine.isBetweenTurns(entity.chunkPosition().x, entity.chunkPosition().z)) continue;

			if (entity instanceof Container container) {
				Items.collect(container, stacks);
			} else if (entity instanceof ItemEntity item) {
				stacks.add(item.getItem());
			}
		}

		for (ChunkPos chunk : ChunkPos.rangeClosed(new ChunkPos(box.from), new ChunkPos(box.to)).toList()) {
			if (!Engine.isBetweenTurns(chunk.x, chunk.z)) continue;

			for (BlockEntity block : blockEntities(chunk.toLong())) {
				if (block instanceof Container container && box.contains(block.getBlockPos())) Items.collect(container, stacks);
			}
		}

		return stacks;
	}

	private Iterable<BlockEntity> blockEntities(long pos) {
		LevelChunk chunk = events.level.getChunkSource().getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos));
		return chunk == null ? List.of() : List.copyOf(chunk.getBlockEntities().values());
	}

	/** Writes one line per box and hash with a value for every tick, and what is in the boxes at the end. */
	static void write(List<LevelEvents> levels) throws IOException {
		JsonObject contents = new JsonObject();

		try (BufferedWriter lines = Files.newBufferedWriter(Scenario.FOLDER.resolve("boxes.txt"))) {
			for (LevelEvents level : levels) {
				level.boxes.count();

				for (Box box : level.boxes.all) {
					contents.add(box.place.name(), new Gson().toJsonTree(box.counts));
					lines.write(box.place.name() + "\tevents\t" + box.eventLine + "\n");
					lines.write(box.place.name() + "\tvisible\t" + box.visibleLine + "\n");
					lines.write(box.place.name() + "\texact\t" + box.exactLine + "\n");
				}
			}
		}

		Files.writeString(Scenario.FOLDER.resolve("boxes.json"), contents + "\n");
	}

	private void count() {
		for (Entity entity : events.level.getAllEntities()) {
			Box box = at(entity.blockPosition());

			if (box != null) {
				if (entity instanceof ItemEntity item) {
					box.count("ground", item.getItem());
				} else {
					box.count("entities", type(entity));
				}

				if (entity instanceof Container container) {
					box.count("items", container);
				}
			}
		}

		for (Box box : all) {
			for (BlockPos pos : BlockPos.betweenClosed(box.from, box.to)) {
				BlockState state = events.level.getBlockState(pos);

				if (!state.isAir()) {
					box.count("blocks", BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
				}

				if (events.level.getBlockEntity(pos) instanceof Container container) {
					box.count("items", container);
				}
			}
		}
	}

	private static String type(Entity entity) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
	}

	private static final class Box {
		final Scenario.Box place;
		final BlockPos from;
		final BlockPos to;
		/** What to count, then the name of the thing, then how often. */
		final Map<String, Map<String, Integer>> counts = new TreeMap<>();
		final Map<UUID, Integer> numbers = new HashMap<>();
		final Hash events = new Hash();
		final Hash arrivals = new Hash();
		final Hash order = new Hash();
		long visible;
		long exact;
		final StringBuilder eventLine = new StringBuilder();
		final StringBuilder visibleLine = new StringBuilder();
		final StringBuilder exactLine = new StringBuilder();

		Box(Scenario.Box place) {
			this.place = place;
			from = new BlockPos(place.from()[0], place.from()[1], place.from()[2]);
			to = new BlockPos(place.to()[0], place.to()[1], place.to()[2]);
		}

		/** For the trace, in which thirty cows must not look like one. The number is not part of the hash. */
		String numbered(Entity entity) {
			return Trace.isActive() ? "entity " + numbers.computeIfAbsent(entity.getUUID(), key -> numbers.size() + 1) : "entity";
		}

		boolean contains(BlockPos pos) {
			return pos.getX() >= from.getX() && pos.getX() <= to.getX() && pos.getY() >= from.getY() && pos.getY() <= to.getY()
					&& pos.getZ() >= from.getZ() && pos.getZ() <= to.getZ();
		}

		void count(String what, String name) {
			add(what, name, 1);
		}

		void count(String what, ItemStack stack) {
			if (!stack.isEmpty()) {
				add(what, BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), stack.getCount());
			}
		}

		void count(String what, Container container) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				count(what, container.getItem(slot));
			}
		}

		private void add(String what, String name, int number) {
			counts.computeIfAbsent(what, key -> new TreeMap<>()).merge(name, number, Integer::sum);
		}

		void endTick() {
			append(eventLine, events.add(arrivals.take()).take());
			append(visibleLine, visible);
			append(exactLine, exact + order.take());
			visible = 0;
			exact = 0;
		}

		private static void append(StringBuilder line, long hash) {
			line.append(line.isEmpty() ? "" : " ").append(Integer.toHexString((int) (hash ^ hash >>> 32)));
		}
	}
}
