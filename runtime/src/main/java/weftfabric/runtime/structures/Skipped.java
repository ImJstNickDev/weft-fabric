/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.structures;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.StructureAccess;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(StructureManager manager, SectionPos pos, Structure structure, StructureAccess chunk, SerializableChunkData saved, ServerLevel level, PoiManager points,
			RegionStorageInfo storage, ChunkPos place, LevelChunkSection blocks) {
		manager.getStartForStructure(pos, structure, chunk);
		chunk.getStartForStructure(structure);
		// the chunk does not come from the disk any more, see PointsOfInterest
		saved.read(level, points, storage, place);
		points.checkConsistencyWithBlocks(pos, blocks);
	}
}
