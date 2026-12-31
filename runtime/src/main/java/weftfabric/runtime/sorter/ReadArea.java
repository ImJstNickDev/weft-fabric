/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.sorter;

import java.util.ArrayList;
import java.util.List;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** The chunk sections somebody has read blocks from, and whether any block in them has changed since. */
public final class ReadArea {
	/** A section that counts the changes of its blocks. */
	public interface Counting {
		int weft$changes();
	}

	private record Part(LevelChunk chunk, int index, LevelChunkSection section, int changes) { }

	private final Level level;
	private final List<Part> parts = new ArrayList<>();
	private final LongOpenHashSet known = new LongOpenHashSet();

	public ReadArea(Level level) {
		this.level = level;
	}

	/** Reads a block and remembers its section. */
	public BlockState read(BlockPos pos) {
		if (!level.isOutsideBuildHeight(pos) && known.add(SectionPos.asLong(pos))) {
			LevelChunk chunk = level.getChunkAt(pos);
			int index = level.getSectionIndex(pos.getY());
			LevelChunkSection section = chunk.getSection(index);
			parts.add(new Part(chunk, index, section, ((Counting) section).weft$changes()));
		}

		return level.getBlockState(pos);
	}

	/** Asks the level for every chunk, so chunks that reading would load are loaded here as well. */
	public boolean isUnchanged() {
		LevelChunk last = null;
		boolean unchanged = true;

		for (int i = 0; i < parts.size(); i++) {
			Part part = parts.get(i);

			if (part.chunk != last) {
				last = part.chunk;
				unchanged &= level.getChunk(last.getPos().x, last.getPos().z) == last;
			}

			unchanged &= last.getSection(part.index) == part.section && ((Counting) part.section).weft$changes() == part.changes;
		}

		return unchanged;
	}
}
