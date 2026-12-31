/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.ground;

import java.util.Optional;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Finds the block an entity stands on, which every entity on the ground asks for on every tick. The game reads all blocks
 * around the feet, because some are larger than one block, such as fences. Here those are only read where the section has
 * such blocks at all.
 */
public final class SupportingBlock {
	private static final String FEATURE = "ground-block";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	private static final double TOLERANCE = 1.0E-7;

	/** A section that knows whether some of its blocks can be larger than one block. */
	public interface Shaped {
		boolean weft$mayHaveLargeShapes();
	}

	private SupportingBlock() { }

	public static Optional<BlockPos> find(Level level, Entity entity, AABB box, Operation<Optional<BlockPos>> original) {
		if (!ON || !(level instanceof ServerLevel) || level.isDebug()) return original.call(level, entity, box);

		Optional<BlockPos> found = Optional.ofNullable(find(level, entity, box));
		if (VERIFY == null) return found;

		Optional<BlockPos> expected = original.call(level, entity, box);
		VERIFY.compare(true, expected.equals(found), () -> entity + " stands on " + expected + ", not on " + found);
		return expected;
	}

	/** Looks at the same blocks as {@code CollisionGetter.findSupportingBlock} and chooses between them in the same way. */
	private static @Nullable BlockPos find(Level level, Entity entity, AABB box) {
		// one block more on each side: from there only blocks with a large shape can reach into the box
		int minX = Mth.floor(box.minX - TOLERANCE) - 1, maxX = Mth.floor(box.maxX + TOLERANCE) + 1;
		int minY = Mth.floor(box.minY - TOLERANCE) - 1, maxY = Mth.floor(box.maxY + TOLERANCE) + 1;
		int minZ = Mth.floor(box.minZ - TOLERANCE) - 1, maxZ = Mth.floor(box.maxZ + TOLERANCE) + 1;
		int lowest = level.getMinSectionY(), highest = level.getMaxSectionY();

		CollisionContext context = CollisionContext.of(entity);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		VoxelShape shapeOfBox = null;
		BlockPos best = null;
		double shortest = Double.MAX_VALUE;

		for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
			for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
				if (!(level.getChunkForCollisions(chunkX, chunkZ) instanceof LevelChunk chunk)) continue;

				for (int sectionY = Math.max(minY >> 4, lowest); sectionY <= Math.min(maxY >> 4, highest); sectionY++) {
					LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sectionY));
					if (section.hasOnlyAir()) continue;

					int margin = ((Shaped) section).weft$mayHaveLargeShapes() ? 0 : 1;
					int fromX = Math.max(minX + margin, SectionPos.sectionToBlockCoord(chunkX)), toX = Math.min(maxX - margin, SectionPos.sectionToBlockCoord(chunkX, 15));
					int fromY = Math.max(minY + margin, SectionPos.sectionToBlockCoord(sectionY)), toY = Math.min(maxY - margin, SectionPos.sectionToBlockCoord(sectionY, 15));
					int fromZ = Math.max(minZ + margin, SectionPos.sectionToBlockCoord(chunkZ)), toZ = Math.min(maxZ - margin, SectionPos.sectionToBlockCoord(chunkZ, 15));

					for (int y = fromY; y <= toY; y++) {
						for (int z = fromZ; z <= toZ; z++) {
							for (int x = fromX; x <= toX; x++) {
								int outside = (x == minX || x == maxX ? 1 : 0) + (y == minY || y == maxY ? 1 : 0) + (z == minZ || z == maxZ ? 1 : 0);
								if (outside == 3) continue;

								BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
								if (state.isAir() || outside == 1 && !state.hasLargeCollisionShape() || outside == 2 && !state.is(Blocks.MOVING_PISTON)) continue;

								VoxelShape shape = context.getCollisionShape(state, level, pos.set(x, y, z));

								if (shape == Shapes.block()) {
									if (!box.intersects(x, y, z, x + 1.0, y + 1.0, z + 1.0)) continue;
								} else {
									if (shape.isEmpty()) continue;
									if (shapeOfBox == null) shapeOfBox = Shapes.create(box);
									if (!Shapes.joinIsNotEmpty(shape.move(pos), shapeOfBox, BooleanOp.AND)) continue;
								}

								double distance = pos.distToCenterSqr(entity.position());

								if (distance < shortest || distance == shortest && (best == null || best.compareTo(pos) < 0)) {
									best = pos.immutable();
									shortest = distance;
								}
							}
						}
					}
				}
			}
		}

		return best;
	}
}
