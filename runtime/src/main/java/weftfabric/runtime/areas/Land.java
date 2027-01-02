/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The land of a level: the cells in which at least one chunk is completely loaded, and which of them hang together. It is kept
 * up to date chunk by chunk. The areas are searched again only after a cell has got its first chunk or lost its last one.
 */
final class Land {
	private final Long2ObjectOpenHashMap<Cell> cells = new Long2ObjectOpenHashMap<>();
	private List<Area> areas = List.of();
	private int chunks;
	/** Counts the cells that came or went. */
	private int version;
	private int searchedVersion;
	/** See {@link #loadFor}. */
	private @Nullable Area loader;
	/** Whether a turn has loaded land that touches the one of another area. */
	private boolean isJoined;

	/** Adds a chunk. A new cell belongs to no area before the next {@link #refresh}, unless a turn loads it. */
	Cell join(int chunkX, int chunkZ, @Nullable LevelChunk chunk) {
		long key = Cell.key(chunkX, chunkZ);
		Cell cell = cells.get(key);

		if (cell == null) {
			cell = new Cell(this, chunkX >> Cell.SHIFT, chunkZ >> Cell.SHIFT);
			if (loader != null) giveToLoader(cell);
			cells.put(key, cell);
			version++;
		}

		cell.add(chunkX, chunkZ, chunk);
		chunks++;
		return cell;
	}

	/** Land beside another area belongs to nobody, because turns of both may reach it now. */
	private void giveToLoader(Cell cell) {
		for (int i = 0; i < 9; i++) {
			Cell neighbour = neighbour(cell, i);

			if (neighbour != null && neighbour.area != loader) {
				isJoined = true;
				return;
			}
		}

		cell.area = loader;
	}

	/** One of the 3x3 cells around a cell, null if there is no land. */
	private @Nullable Cell neighbour(Cell cell, int number) {
		return cells.get(ChunkPos.asLong(cell.x + number % 3 - 1, cell.z + number / 3 - 1));
	}

	void leave(int chunkX, int chunkZ, Cell cell) {
		cell.remove(chunkX, chunkZ);
		chunks--;

		if (cell.chunkCount() == 0) {
			cells.remove(cell.key());
			version++;
		}
	}

	/**
	 * From now on new land belongs to this area at once, because the turn that asks for it goes on and may stand there next.
	 * Null is the end of that. The next search cuts everything again.
	 */
	void loadFor(@Nullable Area area) {
		loader = area;
	}

	/**
	 * Whether new land touches two areas, so that they must not go on side by side before the next search. Not only the chunk that
	 * the turn has asked for can do that: while it waits, the game also loads what players somewhere else need.
	 */
	boolean isJoined() {
		return isJoined;
	}

	boolean hasChanged() {
		return version != searchedVersion;
	}

	int version() {
		return version;
	}

	/** Searches the areas again if that is necessary. Only to be called while no turn runs. */
	void refresh() {
		if (hasChanged()) search();
	}

	private void search() {
		List<Area> found = new ArrayList<>();
		ArrayDeque<Cell> open = new ArrayDeque<>();
		for (Area area : areas) area.isOver = true;

		for (Cell start : cells.values()) {
			if (!start.isFree()) continue;

			Area area = new Area();
			found.add(area);
			area.take(start);
			open.push(start);

			while (!open.isEmpty()) {
				Cell cell = open.pop();

				for (int i = 0; i < 9; i++) {
					Cell neighbour = neighbour(cell, i);

					if (neighbour != null && neighbour.isFree()) {
						area.take(neighbour);
						open.push(neighbour);
					}
				}
			}
		}

		found.sort(Comparator.comparingLong(Area::place));
		for (int i = 0; i < found.size(); i++) found.get(i).number = i;
		areas = found;
		searchedVersion = version;
		isJoined = false;
	}

	/** In the order of their places. */
	List<Area> areas() {
		return areas;
	}

	/** Whether the loops of this level would be shared between threads. */
	boolean isDivided() {
		return areas.size() > 1;
	}

	/** The cell around a chunk, null if none of its chunks is loaded. */
	@Nullable Cell cellAt(int chunkX, int chunkZ) {
		return cells.get(Cell.key(chunkX, chunkZ));
	}

	/** The same for somebody who was in a cell a moment ago. Mostly it is still that one, and to look there first is faster. */
	@Nullable Cell cellAt(int chunkX, int chunkZ, @Nullable Cell last) {
		return last != null && last.isAround(this, chunkX, chunkZ) ? last : cellAt(chunkX, chunkZ);
	}

	/** The same for an entity, which remembers the answer. */
	@Nullable Cell cellOf(Entity entity) {
		TurnTaker place = (TurnTaker) entity;
		ChunkPos pos = entity.chunkPosition();
		Cell last = place.weft$cell();
		Cell cell = cellAt(pos.x, pos.z, last);
		if (cell != last) place.weft$setCell(cell);
		return cell;
	}

	boolean isOn(int chunkX, int chunkZ, @Nullable Area area) {
		Cell cell = cellAt(chunkX, chunkZ);
		return cell != null && cell.area == area;
	}

	Iterable<Cell> cells() {
		return cells.values();
	}

	int cellCount() {
		return cells.size();
	}

	int chunkCount() {
		return chunks;
	}
}
