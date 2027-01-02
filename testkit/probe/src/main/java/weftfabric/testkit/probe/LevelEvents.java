/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.ScheduledTick;

/**
 * What happened in one level since the last look, in the order in which it happened. Area threads come here in the middle of
 * their turns. In a run with boxes only the order inside of a box counts, so each box has a list of its own.
 */
public final class LevelEvents {
	private static final int RANDOM_FRAMES = 3;
	private static final Map<Object, LevelEvents> OWNERS = new IdentityHashMap<>();
	/** The owners of the random generators; empty without a trace window. */
	private static final Map<RandomSource, Entity> ENTITIES = Collections.synchronizedMap(new IdentityHashMap<>());

	final ServerLevel level;
	final String name;
	/** Whether the order of events in the whole level counts. Otherwise the three hashes stay empty. */
	final boolean isOneList = Scenario.CURRENT.boxes.isEmpty();
	final Hash blocks = new Hash();
	final Hash ticks = new Hash();
	final Hash blockEvents = new Hash();
	final Boxes boxes;

	private LevelEvents(ServerLevel level) {
		this.level = level;
		this.name = level.dimension().location().toString();
		this.boxes = new Boxes(this, Scenario.CURRENT.boxes);
	}

	static LevelEvents watch(ServerLevel level) {
		LevelEvents events = new LevelEvents(level);
		OWNERS.put(level, events);
		OWNERS.put(level.getBlockTicks(), events);
		OWNERS.put(level.getFluidTicks(), events);
		OWNERS.put(level.random, events);

		if (Scenario.CURRENT.trace != null) {
			level.getAllEntities().forEach(entity -> ENTITIES.put(entity.random, entity));
		}

		return events;
	}

	/** Null while the server starts. The part is a level, one of its lists of scheduled ticks or its random generator. */
	@Nullable
	public static LevelEvents of(Object part) {
		return OWNERS.get(part);
	}

	public void blockChanged(BlockPos pos, BlockState before, BlockState after) {
		if (isOneList) blocks.add(pos.asLong()).add(Block.getId(before)).add(Block.getId(after));
		boxes.event("block", pos, Block.getId(before), Block.getId(after), 0);

		if (Trace.isActive()) {
			Trace.event(boxes.name(pos), "block " + pos.toShortString() + ": " + before + " -> " + after);
		}
	}

	/** Returns the tick that the game has to put on its list. */
	public ScheduledTick<?> tickScheduled(ScheduledTick<?> asked) {
		ScheduledTick<?> tick = Disturbance.scheduledTick(asked);
		// the number that orders ticks is only comparable within one level and run, the order of these calls says the same
		if (isOneList) ticks.add(tick.pos().asLong()).add(typeId(tick.type())).add(tick.triggerTick()).add(tick.priority().getValue());
		boxes.event("schedule", tick.pos(), typeId(tick.type()), tick.triggerTick() - level.getGameTime(), tick.priority().getValue());

		if (Trace.isActive()) {
			Trace.event(boxes.name(tick.pos()), "schedule " + tick.pos().toShortString() + ": " + typeName(tick.type()) + " in "
					+ (tick.triggerTick() - level.getGameTime()) + " ticks, priority " + tick.priority());
		}

		return tick;
	}

	public void tickRuns(BlockPos pos, Object type) {
		if (isOneList) ticks.add(~pos.asLong()).add(typeId(type));
		boxes.event("tick", pos, typeId(type), 0, 0);

		if (Trace.isActive()) {
			Trace.event(boxes.name(pos), "scheduled tick " + pos.toShortString() + ": " + typeName(type));
		}
	}

	public void blockEventQueued(BlockPos pos, Block block, int first, int second) {
		if (isOneList) blockEvents.add(pos.asLong()).add(typeId(block)).add(first).add(second);
		boxes.event("queue", pos, typeId(block), first, second);

		if (Trace.isActive()) {
			Trace.event(boxes.name(pos), "queue block event " + pos.toShortString() + ": " + typeName(block) + " " + first + " " + second);
		}
	}

	public void blockEventRuns(BlockEventData event) {
		if (isOneList) blockEvents.add(~event.pos().asLong()).add(typeId(event.block())).add(event.paramA()).add(event.paramB());
		boxes.event("blockEvent", event.pos(), typeId(event.block()), event.paramA(), event.paramB());

		if (Trace.isActive()) {
			Trace.event(boxes.name(event.pos()), "block event " + event.pos().toShortString() + ": " + typeName(event.block()) + " " + event.paramA() + " " + event.paramB());
		}
	}

	public void beforeBlockEvents(ObjectLinkedOpenHashSet<BlockEventData> queue) {
		Disturbance.blockEvents(queue);
	}

	public void neighbourUpdated(BlockPos pos, BlockState state, Block source) {
		boxes.event("neighbour", pos, Block.getId(state), typeId(source), 0);

		if (Trace.isActive()) {
			Trace.event(boxes.name(pos), "neighbour update " + pos.toShortString() + ": " + state + " from " + typeName(source));
		}
	}

	/** Numbers for a level or an entity: almost every decision of a mob takes one. */
	public static void randomTaken(RandomSource source, int bits, int result) {
		if (Trace.isActive()) {
			LevelEvents level = OWNERS.get(source);
			Entity entity = ENTITIES.get(source);

			if (level != null) {
				Trace.event(level.name, "random " + bits + " bits: " + result, RANDOM_FRAMES);
			} else if (entity != null) {
				Trace.event(entity.level().dimension().location().toString(), "random of " + TickState.name(entity) + " " + bits + " bits: " + result, RANDOM_FRAMES);
			}
		}
	}

	static void entityAppears(Entity entity, ServerLevel level) {
		ENTITIES.put(entity.random, entity);
		traceEntity("entity appears ", entity, level);
	}

	static void entityLeaves(Entity entity, ServerLevel level) {
		ENTITIES.remove(entity.random);
		traceEntity("entity leaves ", entity, level);
	}

	private static void traceEntity(String what, Entity entity, ServerLevel level) {
		if (Trace.isActive()) {
			Trace.event(level.dimension().location().toString(), what + TickState.name(entity) + " at " + entity.position());
		}
	}

	/** Shows the moves of items one by one, while the state after the tick only shows their sum. */
	public void saved(BlockEntity block) {
		if (block instanceof Container container && (Trace.isActive() || boxes.isWatched(block.getBlockPos()))) {
			BlockPos pos = block.getBlockPos();
			Note note = Items.add(new Note(name, "items now in", pos.toShortString()), container, level.registryAccess());
			boxes.event("items", pos, note.hash(), 0, 0);

			if (Trace.isActive()) {
				Trace.event(boxes.name(pos), note.toString());
			}
		}
	}

	static long typeId(Object type) {
		return type instanceof Block block ? BuiltInRegistries.BLOCK.getId(block) : -1 - BuiltInRegistries.FLUID.getId((Fluid) type);
	}

	static String typeName(Object type) {
		return type instanceof Block block ? BuiltInRegistries.BLOCK.getKey(block).toString() : BuiltInRegistries.FLUID.getKey((Fluid) type).toString();
	}
}
