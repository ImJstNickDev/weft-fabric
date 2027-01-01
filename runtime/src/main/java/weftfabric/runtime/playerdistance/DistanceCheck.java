/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.playerdistance;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.world.level.ChunkPos;

/** Keeps its own numbers next to those of the game and compares them. */
public final class DistanceCheck {
	private static final String FEATURE = "player-distance";
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private final Long2ByteOpenHashMap ours = new Long2ByteOpenHashMap();

	public DistanceCheck() {
		ours.defaultReturnValue((byte) PlayerDistances.FAR);
	}

	public void update(PlayerDistances distances) {
		distances.update(ours::get, (chunk, distance) -> {
			if (distance == PlayerDistances.FAR) {
				ours.remove(chunk);
			} else {
				ours.put(chunk, (byte) distance);
			}
		});
	}

	/** Called when the game has brought its numbers up to date as well. */
	public void compare(Long2ByteMap original, int reach) {
		ours.forEach((chunk, distance) -> VERIFY.compare(true, original.get((long) chunk) == distance, () -> describe(chunk, original)));
		original.forEach((chunk, distance) -> {
			if (distance <= reach && !ours.containsKey((long) chunk)) VERIFY.report(() -> describe(chunk, original));
		});
	}

	private String describe(long chunk, Long2ByteMap original) {
		return "the nearest player of the chunk " + new ChunkPos(chunk) + " is " + original.get(chunk) + " chunks away, not " + ours.get(chunk);
	}
}
