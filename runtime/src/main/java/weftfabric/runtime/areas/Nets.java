/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.Iterator;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.ticks.LevelTicks;

/** Watches places through which a turn could change something in another area. Nothing should ever get caught. */
public final class Nets {
	/** {@code ServerChunkCache.getVisibleChunkIfPresent} in the running game. */
	private static final String GET_CHUNK = "method_14131";
	/**
	 * Who calls it without reading the chunk: {@code hasChunk} and {@code isPositionTicking} ask whether it is there, like our
	 * own question for the starts of structures, and {@code blockChanged} has a net of its own.
	 */
	private static final Set<String> HARMLESS = Set.of("method_12123", "method_37114", "method_14128", "weft$isThere");
	/** Between this class and the chunk there are only a few methods. What it wants to know never changes, see {@link Access}. */
	private static final String STRUCTURES = StructureManager.class.getName();
	private static final int FRAMES = 12;

	private Nets() { }

	public static void touch(Crossing crossing, @Nullable Level level, BlockPos pos) {
		Turn turn = Turn.get();

		if (turn == null) {
			LateCall.touch(crossing, level, pos);
		} else if (turn.isForeign(level, pos.getX() >> 4, pos.getZ() >> 4)) {
			turn.trespass(crossing, level, pos.getX(), pos.getZ());
		}
	}

	public static void touch(Crossing crossing, Entity entity) {
		touch(crossing, entity.level(), entity.blockPosition());
	}

	/** @param section where the tables of the level have the entity at the moment */
	public static void touch(Crossing crossing, Entity entity, long section) {
		touch(crossing, entity.level(), new BlockPos(SectionPos.x(section) * 16 + 8, entity.getBlockY(), SectionPos.z(section) * 16 + 8));
	}

	public static void schedule(LevelTicks<?> ticks, BlockPos pos) {
		Turn turn = Turn.get();
		if (turn == null) turn = Here.get(); // a call for a turn that waits
		if (turn != null) touch(Crossing.SCHEDULED_TICK, turn.levelOf(ticks), pos);
	}

	/** An entity comes into the tables of its level, or would if they did not have one with its UUID. */
	public static void addEntity(Entity entity) {
		if (Turn.get() instanceof Here here) here.newcomers.add(entity.getUUID());
	}

	/**
	 * A turn asks for a chunk that is not in the small cache of the last four. That happens thousands of times in a tick, so
	 * what is near has to be found out quickly.
	 */
	public static void ask(Level level, long chunk) {
		Turn turn = Turn.get();
		if (turn == null) return;

		if (turn instanceof CountedTurn counted) {
			if (QuestionCheck.ON) QuestionCheck.noteChunk();
			if (counted.asksNearby(level, chunk)) return;
		}

		int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
		if (turn.isForeign(level, x, z) && !isHarmless()) turn.leave(Crossing.FOREIGN_CHUNK, level, x * 16 + 8, z * 16 + 8, () -> null);
	}

	private static boolean isHarmless() {
		return StackWalker.getInstance().walk(frames -> {
			Iterator<StackWalker.StackFrame> asking = frames.dropWhile(frame -> !frame.getMethodName().equals(GET_CHUNK)).skip(1).limit(FRAMES).iterator();
			boolean isHarmless = asking.hasNext() && HARMLESS.contains(asking.next().getMethodName());
			while (!isHarmless && asking.hasNext()) isHarmless = asking.next().getClassName().equals(STRUCTURES);
			return isHarmless;
		});
	}
}
