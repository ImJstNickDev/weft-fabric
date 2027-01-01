/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.structures;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import weftfabric.runtime.mixin.structures.PoiSectionAccessor;
import weftfabric.runtime.mixin.structures.SectionStorageAccessor;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;

/**
 * The points of interest of a chunk that is not there: beds, bells, the blocks villagers work at.
 *
 * <p>They have files of their own. The game reads them together with the chunk and keeps them until the server stops, and
 * everybody within six chunk sections then knows that there is a village. So whoever leaves out the chunk owes them.
 *
 * @param early what their file says
 * @param sections the sections of the chunk that may have such blocks
 */
record PointsOfInterest(CompletableFuture<?> early, LongSet sections) {
	/** With more kinds of blocks a section no longer has a list of its own, and the game looks through all its blocks. */
	private static final int MOST_KINDS = 256;

	/** Begins to read their file. Nobody gets to know them by that. */
	static CompletableFuture<?> read(ServerLevel level, long chunk) {
		return ((SectionStorageAccessor) level.getPoiManager()).weft$tryRead(new ChunkPos(chunk));
	}

	/** @param saved what the file of the chunk says. May be called on any thread. */
	static PointsOfInterest of(ServerLevel level, long chunk, CompoundTag saved, CompletableFuture<?> early) {
		LongSet sections = new LongOpenHashSet();
		HolderGetter<Block> blocks = level.registryAccess().lookupOrThrow(Registries.BLOCK);

		for (Tag tag : saved.getListOrEmpty("sections")) {
			CompoundTag section = tag.asCompound().orElseGet(CompoundTag::new);
			ListTag kinds = section.getCompoundOrEmpty("block_states").getListOrEmpty("palette");

			if (kinds.size() > MOST_KINDS || kinds.stream().anyMatch(kind -> PoiTypes.hasPoi(NbtUtils.readBlockState(blocks, kind.asCompound().orElseGet(CompoundTag::new))))) {
				sections.add(position(chunk, section.getByteOr("Y", (byte) 0)));
			}
		}

		return new PointsOfInterest(early, sections);
	}

	/**
	 * Makes them known like the game does when it loads the chunk. Returns false if the chunk has to be loaded all the same,
	 * because its blocks have to be searched for points that are not in the file.
	 */
	boolean load(ServerLevel level, long chunk) {
		boolean broken = early.handle((points, error) -> error != null).join();
		if (broken) return false;

		SectionStorageAccessor all = (SectionStorageAccessor) level.getPoiManager();

		synchronized (all.weft$loadLock()) {
			if (!all.weft$loadedChunks().contains(chunk)) all.weft$pendingLoads().putIfAbsent(chunk, early);
		}

		for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
			Optional<?> section = all.weft$getOrLoad(position(chunk, y));
			boolean searched = section.isPresent() ? ((PoiSectionAccessor) section.get()).weft$isValid() : !sections.contains(position(chunk, y));
			if (!searched) return false;
		}

		return true;
	}

	private static long position(long chunk, int y) {
		return SectionPos.asLong(ChunkPos.getX(chunk), y, ChunkPos.getZ(chunk));
	}
}
