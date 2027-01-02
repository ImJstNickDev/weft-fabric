/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Writes down which boxes lie in one area. A machine with several places only tests threads if these places are several areas.
 *
 * <p>The rule is the one of docs/threads.md: all dimensions are cut into cells of 4x4 chunks, and cells with loaded chunks
 * that touch, also at a corner, are one area. The fork has code of its own for this; here it also runs on stock Fabric.
 */
final class AreaCount {
	private static final int CELL_SHIFT = 2;
	private static final int NO_LAND = -1;

	private final List<Scenario.Box> boxes;
	/** For each box the number of the first box in the same area. */
	private int[] areas;
	private final Writer changes;

	AreaCount(List<Scenario.Box> boxes) throws IOException {
		this.boxes = boxes;
		areas = new int[boxes.size()];
		Arrays.fill(areas, NO_LAND);
		changes = new BufferedWriter(Files.newBufferedWriter(Scenario.FOLDER.resolve("areas.txt")));
	}

	/** Writes a line for every box that is no longer in the area of the last look. */
	void look(MinecraftServer server, int tick) throws IOException {
		int[] found = new int[boxes.size()];
		Arrays.fill(found, NO_LAND);

		for (String dimension : boxes.stream().map(Scenario.Box::dimension).distinct().toList()) {
			LongSet land = new LongOpenHashSet();

			for (LevelChunk chunk : TickState.chunks(Areas.level(server, dimension))) {
				land.add(cell(chunk.getPos().x, chunk.getPos().z));
			}

			find(dimension, land, found);
		}

		for (int box = 0; box < found.length; box++) {
			if (found[box] != areas[box]) changes.write(tick + "\t" + found[box] + "\t" + boxes.get(box).name() + "\n");
		}

		areas = found;
	}

	void finish() throws IOException {
		changes.close();
	}

	private void find(String dimension, LongSet land, int[] found) {
		for (int first = 0; first < found.length; first++) {
			if (found[first] != NO_LAND || !boxes.get(first).dimension().equals(dimension)) continue;

			LongSet area = takeArea(land, cellOf(boxes.get(first)));

			for (int box = first; box < found.length; box++) {
				if (boxes.get(box).dimension().equals(dimension) && area.contains(cellOf(boxes.get(box)))) found[box] = first;
			}
		}
	}

	/** Removes the cell and everything that is connected with it from the land and returns it. Empty if nothing is loaded there. */
	private static LongSet takeArea(LongSet land, long start) {
		LongSet area = new LongOpenHashSet();
		LongArrayList open = new LongArrayList();
		if (land.remove(start)) open.push(start);

		while (!open.isEmpty()) {
			long cell = open.popLong();
			area.add(cell);

			for (int neighbour = 0; neighbour < 9; neighbour++) {
				long next = ChunkPos.asLong(ChunkPos.getX(cell) + neighbour % 3 - 1, ChunkPos.getZ(cell) + neighbour / 3 - 1);
				if (land.remove(next)) open.push(next);
			}
		}

		return area;
	}

	/** The cell in the middle of a box. */
	private static long cellOf(Scenario.Box box) {
		return cell(SectionPos.blockToSectionCoord((box.from()[0] + box.to()[0]) / 2), SectionPos.blockToSectionCoord((box.from()[2] + box.to()[2]) / 2));
	}

	private static long cell(int chunkX, int chunkZ) {
		return ChunkPos.asLong(chunkX >> CELL_SHIFT, chunkZ >> CELL_SHIFT);
	}
}
