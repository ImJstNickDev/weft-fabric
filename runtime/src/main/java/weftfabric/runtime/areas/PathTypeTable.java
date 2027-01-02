/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import it.unimi.dsi.fastutil.HashCommon;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathTypeCache;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Remembers for mobs on what kind of ground they would walk. Vanilla writes the place into one list and the kind into another.
 * With several threads a place could then get the kind of another one. Here both are in one object that never changes.
 *
 * <p>It is as large as the one of vanilla, and a new place takes the same slot. So it forgets and remembers the same.
 */
public final class PathTypeTable extends PathTypeCache {
	private static final int SIZE = 4096;

	private record Entry(long pos, PathType type) { }

	/** Only a subclass may ask the game for the kind. */
	private static final class Ground extends WalkNodeEvaluator {
		private static PathType typeOf(BlockGetter blocks, BlockPos pos) {
			return getPathTypeFromState(blocks, pos);
		}
	}

	private final Entry[] entries = new Entry[SIZE];

	@Override
	public PathType getOrCompute(BlockGetter blocks, BlockPos pos) {
		long place = pos.asLong();
		int slot = slot(place);
		Entry entry = entries[slot];
		if (entry != null && entry.pos == place) return entry.type;

		PathType type = Ground.typeOf(blocks, pos);
		entries[slot] = new Entry(place, type);
		return type;
	}

	/** Called when the block has changed. Only the area around it asks for this place, so nobody else can write it down again. */
	@Override
	public void invalidate(BlockPos pos) {
		long place = pos.asLong();
		int slot = slot(place);
		Entry entry = entries[slot];
		if (entry != null && entry.pos == place) entries[slot] = null;
	}

	private static int slot(long place) {
		return (int) HashCommon.mix(place) & SIZE - 1;
	}
}
