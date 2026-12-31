/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.surroundings;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Every entity asks in every tick whether there is water, lava or a wall around it. Mostly there is nothing but air. */
public final class Surroundings {
	private static final String FEATURE = "surroundings";
	public static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/** An entity that touches more blocks in one section is left to the game. */
	private static final int MOST_BLOCKS = 64;

	/** A section that knows whether some of its blocks may hold a fluid. */
	public interface Wet {
		boolean weft$mayHoldFluid();
	}

	private Surroundings() { }

	public static boolean holdsFluid(BlockState state) {
		return !state.getFluidState().isEmpty();
	}

	/** True if it is certain that no block around the entity holds a fluid. */
	public static boolean isDry(Entity entity) {
		AABB box = entity.getBoundingBox().deflate(0.001);
		return hasOnly(entity, false, Mth.floor(box.minX), Mth.ceil(box.maxX) - 1, Mth.floor(box.minY), Mth.ceil(box.maxY) - 1, Mth.floor(box.minZ), Mth.ceil(box.maxZ) - 1);
	}

	/** True if it is certain that the head of the entity is not inside of a block. */
	public static boolean hasAirAtEyes(Entity entity) {
		Vec3 eyes = entity.getEyePosition();
		float width = entity.getBbWidth() * 0.8F;
		AABB box = AABB.ofSize(eyes, width, 1.0E-6, width);
		return hasOnly(entity, true, Mth.floor(box.minX), Mth.floor(box.maxX), Mth.floor(box.minY), Mth.floor(box.maxY), Mth.floor(box.minZ), Mth.floor(box.maxZ));
	}

	/**
	 * Looks at all blocks of a box. A chunk that is not loaded is never certain.
	 *
	 * @param air whether only air will do. Otherwise all blocks without a fluid do
	 */
	private static boolean hasOnly(Entity entity, boolean air, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
		if (!(entity.level() instanceof ServerLevel level) || level.isDebug()) return false;

		int lowest = Math.max(minY >> 4, level.getMinSectionY()), highest = Math.min(maxY >> 4, level.getMaxSectionY());

		for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
			for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
				if (!(level.getChunkForCollisions(chunkX, chunkZ) instanceof LevelChunk chunk)) return false;

				for (int sectionY = lowest; sectionY <= highest; sectionY++) {
					LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sectionY));
					if (section.hasOnlyAir() || !air && !((Wet) section).weft$mayHoldFluid()) continue;

					int fromX = Math.max(minX, SectionPos.sectionToBlockCoord(chunkX)), toX = Math.min(maxX, SectionPos.sectionToBlockCoord(chunkX, 15));
					int fromY = Math.max(minY, SectionPos.sectionToBlockCoord(sectionY)), toY = Math.min(maxY, SectionPos.sectionToBlockCoord(sectionY, 15));
					int fromZ = Math.max(minZ, SectionPos.sectionToBlockCoord(chunkZ)), toZ = Math.min(maxZ, SectionPos.sectionToBlockCoord(chunkZ, 15));
					if ((toX - fromX + 1) * (toY - fromY + 1) * (toZ - fromZ + 1) > MOST_BLOCKS) return false;

					for (int y = fromY; y <= toY; y++) {
						for (int z = fromZ; z <= toZ; z++) {
							for (int x = fromX; x <= toX; x++) {
								BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
								if (air ? !state.isAir() : holdsFluid(state)) return false;
							}
						}
					}
				}
			}
		}

		return true;
	}
}
