/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.playerdistance;

import java.util.function.LongToIntFunction;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.world.level.ChunkPos;

/**
 * Knows how many chunks away the nearest player is, for all chunks inside the largest view distance so far.
 *
 * <p>The game does this for 32 chunks around each player. More than 2000 of them get another number when a player enters
 * a chunk, and each one means a task for another thread. But it only asks which chunks are inside the view distance.
 */
public final class PlayerDistances {
	/** What the game says about a chunk that has no player within 32 chunks. */
	public static final int FAR = 34;

	/** The chunks with players. */
	private final LongArrayList players = new LongArrayList();
	/** Those that got their first player or lost their last one since the last update. */
	private final LongOpenHashSet changed = new LongOpenHashSet();
	/** What the chunks had that got another distance in the last update. */
	private final Long2IntOpenHashMap before = new Long2IntOpenHashMap();
	private int reach;

	/** Takes the new distance of a chunk. */
	public interface Change {
		void set(long chunk, int distance);
	}

	public void addPlayer(long chunk) {
		if (!players.contains(chunk)) players.add(chunk);
		changed.add(chunk);
	}

	public void removePlayer(long chunk) {
		players.rem(chunk);
		changed.add(chunk);
	}

	/** A smaller view distance changes nothing here. The game compares with its own. */
	public void setViewDistance(int chunks) {
		if (chunks <= reach) return;
		reach = chunks;
		changed.addAll(players);
	}

	/** Passes on each chunk whose distance is not the known one. */
	public void update(LongToIntFunction known, Change change) {
		before.clear();

		for (long player : changed) {
			int centerX = ChunkPos.getX(player);
			int centerZ = ChunkPos.getZ(player);

			for (int x = centerX - reach; x <= centerX + reach; x++) {
				for (int z = centerZ - reach; z <= centerZ + reach; z++) {
					long chunk = ChunkPos.asLong(x, z);
					int distance = distance(x, z), last = known.applyAsInt(chunk);
					if (last == distance) continue;

					before.put(chunk, last);
					change.set(chunk, distance);
				}
			}
		}

		changed.clear();
	}

	/**
	 * What a chunk had before the last update. The game asks the queue of the tickets instead, which works on another thread
	 * and may still know an older distance. For a chunk that was in view for a moment only, that is the new one again. The
	 * game would do nothing, the queue would keep the distance from that moment, and the next player would get no ticket.
	 */
	public int before(long chunk, int queued) {
		return before.getOrDefault(chunk, queued);
	}

	private int distance(int x, int z) {
		int ret = FAR;

		for (int i = 0; i < players.size(); i++) {
			long player = players.getLong(i);
			ret = Math.min(ret, Math.max(Math.abs(ChunkPos.getX(player) - x), Math.abs(ChunkPos.getZ(player) - z)));
		}

		return ret <= reach ? ret : FAR;
	}

	public boolean hasChanges() {
		return !changed.isEmpty();
	}

	public int reach() {
		return reach;
	}
}
