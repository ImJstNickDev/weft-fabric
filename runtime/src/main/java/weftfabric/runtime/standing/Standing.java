/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.standing;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * An entity that stands still is pulled down on every tick, and the game reads all blocks around it to find out that it cannot
 * fall. If there is a whole block right under its feet, that is already the answer.
 */
public final class Standing {
	private static final String FEATURE = "standing";
	private static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	/** The game ignores less than a tenth of this. */
	private static final double LEAST = 1.0E-6;

	private Standing() { }

	/** Returns how far the entity gets, or null if the game has to look at more than one block. */
	public static @Nullable Vec3 collide(Entity entity, Vec3 movement) {
		if (!ON || movement.x != 0.0 || movement.z != 0.0 || !(movement.y < -LEAST)) return null;

		return entity.level() instanceof ServerLevel level && standsOnWholeBlock(level, entity) ? new Vec3(movement.x, 0.0, movement.z) : null;
	}

	private static boolean standsOnWholeBlock(ServerLevel level, Entity entity) {
		AABB box = entity.getBoundingBox();
		int top = Mth.floor(box.minY);
		if (top != box.minY || box.getXsize() < LEAST || box.getZsize() < LEAST || level.isOutsideBuildHeight(top - 1) || level.isDebug()) return false;

		BlockPos pos = new BlockPos(Mth.floor((box.minX + box.maxX) / 2.0), top - 1, Mth.floor((box.minZ + box.maxZ) / 2.0));
		if (!(level.getChunkForCollisions(pos.getX() >> 4, pos.getZ() >> 4) instanceof LevelChunk chunk)) return false;

		BlockState state = chunk.getSection(level.getSectionIndex(pos.getY())).getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		return !state.isAir() && CollisionContext.of(entity).getCollisionShape(state, level, pos) == Shapes.block();
	}
}
