/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** Calls that the server thread has to make while the areas wait. */
public final class Exits {
	private Exits() { }

	/** A call that has to do with somebody, wherever he is. */
	public static <T> T leave(Crossing crossing, Entity other, Supplier<T> call) {
		Turn turn = Turn.get();
		return turn == null ? call.get() : turn.leave(crossing, other.level(), other.getBlockX(), other.getBlockZ(), call);
	}

	/** A call that is an exit only if the other one is not on the land of this area. */
	public static <T> T leaveIfOutside(Crossing crossing, Entity other, Supplier<T> call) {
		Turn turn = Turn.get();
		if (turn == null || !turn.isOutside(other.level(), other.chunkPosition().x, other.chunkPosition().z)) return call.get();
		return turn.leave(crossing, other.level(), other.getBlockX(), other.getBlockZ(), call);
	}

	/** The same for the centre of a raid. A raid belongs to one level and only its mobs ask for it. */
	public static <T> T leaveIfOutside(Crossing crossing, BlockPos centre, Supplier<T> call) {
		Turn turn = Turn.get();
		if (turn == null || !turn.isOutside(turn.level(), centre.getX() >> 4, centre.getZ() >> 4)) return call.get();
		return turn.leave(crossing, turn.level(), centre.getX(), centre.getZ(), call);
	}

	/** A call that belongs to the whole server. */
	public static <T> T leave(Crossing crossing, Supplier<T> call) {
		Turn turn = Turn.get();
		return turn == null ? call.get() : turn.leave(crossing, call);
	}

	/** The same if the rest of the turn may go on around it. */
	public static void note(Crossing crossing) {
		leave(crossing, () -> null);
	}

	/**
	 * A turn gives the server something to do. In vanilla it happens at once, because the turn is on the server thread, and what
	 * comes next relies on that. So it must not stay in the queue until the areas are done.
	 *
	 * @param loop whose queue it is. That of the chunks takes tasks from every thread, and keeps them in vanilla too
	 * @param call what the game does on the server thread
	 */
	public static <T> T handOver(Object loop, Supplier<T> call) {
		Turn turn = loop instanceof MinecraftServer ? Turn.get() : null;
		return turn == null ? call.get() : turn.leave(Crossing.TASK, call);
	}

	/**
	 * The same for a task without an answer. Vanilla has one in a turn, for points of interest. It only changes what belongs to
	 * the place of the turn, so the turn does it itself.
	 */
	public static void handOver(Object loop, Runnable task, Supplier<Void> call) {
		if (loop instanceof MinecraftServer && task.getClass().getNestHost() == ServerLevel.class && Turn.get() != null) {
			task.run();
		} else {
			handOver(loop, call);
		}
	}

	/**
	 * The server thread waits for a chunk that is not there. The turn asked for it before, see {@link Nets#ask}. An area thread
	 * does not come here, because {@link Access} sends its question to the server thread.
	 */
	public static <T> T waitForChunk(Supplier<T> call) {
		Turn turn = Turn.get();
		if (turn == null) return call.get();
		if (!(turn instanceof CountedTurn counted)) return turn.leave(Crossing.MISSING_CHUNK, call);

		counted.waitForChunk();
		return counted.atRest(call);
	}
}
