/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.sorter;

import java.util.ArrayList;
import java.util.List;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * The chunk sections somebody has read blocks from, and whether any block in them has changed since. Reading here has no
 * effect: it loads no chunk and makes no block entity.
 */
public final class ReadArea {
	/** A section that counts the changes of its blocks. */
	public interface Counting {
		int weft$changes();
	}

	private record Part(LevelChunk chunk, int index, LevelChunkSection section, int changes) { }

	/** @param stage what the reader has said when this chunk was needed for the first time */
	private record Land(LevelChunk chunk, int stage) { }

	private final Level level;
	private final List<Land> land = new ArrayList<>();
	private final List<Part> parts = new ArrayList<>();
	private final LongOpenHashSet knownChunks = new LongOpenHashSet(), known = new LongOpenHashSet();

	public ReadArea(Level level) {
		this.level = level;
	}

	/** Reads a block and remembers its section. Null if its chunk is not there. */
	public @Nullable BlockState read(BlockPos pos, int stage) {
		if (level.isOutsideBuildHeight(pos)) return level.getBlockState(pos);

		LevelChunk chunk = chunkNow(level, ChunkPos.asLong(pos));
		if (chunk == null) return null;

		if (known.add(SectionPos.asLong(pos))) {
			if (knownChunks.add(ChunkPos.asLong(pos))) land.add(new Land(chunk, stage));

			int index = level.getSectionIndex(pos.getY());
			LevelChunkSection section = chunk.getSection(index);
			parts.add(new Part(chunk, index, section, ((Counting) section).weft$changes()));
		}

		return chunk.getBlockState(pos);
	}

	/** The block entity of a block that was read. Null if there is none yet, the game makes it when somebody asks the level. */
	public @Nullable BlockEntity blockEntity(BlockPos pos) {
		LevelChunk chunk = chunkNow(level, ChunkPos.asLong(pos));
		return chunk == null ? null : chunk.getBlockEntities().get(pos);
	}

	/** True if every chunk is still there and no block was changed. */
	public boolean isUnchanged() {
		for (Land each : land) {
			if (chunkNow(level, each.chunk.getPos().toLong()) != each.chunk) return false;
		}

		for (Part part : parts) {
			if (part.chunk.getSection(part.index) != part.section || ((Counting) part.section).weft$changes() != part.changes) return false;
		}

		return true;
	}

	/** Asks the level for the chunks that were needed up to this stage. Whoever reads blocks does that, and so a chunk can stay that nothing else needs. */
	public void askFor(int stage) {
		for (Land each : land) {
			if (each.stage <= stage) level.getChunk(each.chunk.getPos().x, each.chunk.getPos().z);
		}
	}

	/** A complete chunk, or null if it is not there. */
	public static @Nullable LevelChunk chunkNow(Level level, long chunk) {
		return level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
	}
}
