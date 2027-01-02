/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.rest;

import java.lang.invoke.MethodType;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * An entity that stands still is pulled down on every tick, and the game reads all blocks around it to find out that it cannot
 * fall. If there is a whole block right under its feet, that is already the answer.
 */
public final class Standing {
	/** The game ignores less than a tenth of this. */
	private static final double LEAST = 1.0E-6;
	/** The game takes the block whose middle is nearest. At the edge of a block that could be the one beside it. */
	private static final double EDGE = 0.499;

	private static final MethodType STEP_ON = MethodType.methodType(void.class, Level.class, BlockPos.class, BlockState.class, Entity.class);
	private static final MethodType UPDATE_MOVEMENT = MethodType.methodType(void.class, BlockGetter.class, Entity.class);
	private static final MethodType GET_SHAPE = MethodType.methodType(VoxelShape.class, BlockState.class, BlockGetter.class, BlockPos.class, CollisionContext.class);

	/** Blocks that do nothing to who stands on them, unlike magma or slime, and are equally solid for all, unlike powder snow. */
	private static final ClassValue<Boolean> PLAIN = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return !InsideBlocks.overrides(type, Block.class, "method_9591", STEP_ON)
					&& !InsideBlocks.overrides(type, Block.class, "method_9502", UPDATE_MOVEMENT)
					&& !InsideBlocks.overrides(type, BlockBehaviour.class, "method_9549", GET_SHAPE);
		}
	};

	private Standing() { }

	/** Returns how far the entity gets, or null if the game has to look at more than one block. */
	public static @Nullable Vec3 collide(Entity entity, Vec3 movement) {
		if (!Rest.ON || movement.x != 0.0 || movement.z != 0.0 || !(movement.y < -LEAST)) return null;

		return entity.level() instanceof ServerLevel level && findWholeBlock(level, entity) != null ? new Vec3(movement.x, 0.0, movement.z) : null;
	}

	/** The whole block right under the middle of its feet, or null. */
	private static @Nullable BlockPos findWholeBlock(ServerLevel level, Entity entity) {
		AABB box = entity.getBoundingBox();
		int top = Mth.floor(box.minY);
		if (top != box.minY || box.getXsize() < LEAST || box.getZsize() < LEAST || level.isOutsideBuildHeight(top - 1) || level.isDebug()) return null;

		BlockPos pos = new BlockPos(Mth.floor((box.minX + box.maxX) / 2.0), top - 1, Mth.floor((box.minZ + box.maxZ) / 2.0));
		if (!(level.getChunkForCollisions(pos.getX() >> 4, pos.getZ() >> 4) instanceof LevelChunk chunk)) return null;

		BlockState state = chunk.getSection(level.getSectionIndex(pos.getY())).getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		return !state.isAir() && CollisionContext.of(entity).getCollisionShape(state, level, pos) == Shapes.block() ? pos : null;
	}

	/**
	 * Whether the game finds the same whole block under the entity as long as no block changes, and that block does nothing to it. Only
	 * the block at its feet is as near to it, and it does not reach below them unless it is larger than a block.
	 */
	static boolean isOnPlainBlock(ServerLevel level, Entity entity) {
		BlockPos ground = findWholeBlock(level, entity);
		Vec3 position = entity.position();
		if (ground == null || !entity.isSupportedBy(ground) || position.y != ground.getY() + 1
				|| Math.abs(position.x - ground.getX() - 0.5) > EDGE || Math.abs(position.z - ground.getZ() - 0.5) > EDGE) return false;

		BlockState state = level.getBlockState(ground), feet = level.getBlockState(ground.above());
		return !state.hasBlockEntity() && !state.getBlock().hasDynamicShape() && PLAIN.get(state.getBlock().getClass())
				&& !feet.hasLargeCollisionShape() && !feet.is(BlockTags.CLIMBABLE);
	}

	/**
	 * How a mob that stands moves after gravity has pulled at it again. That is the same as before almost every time.
	 *
	 * @param keepsSpeed whether the air does not slow it down
	 */
	public static Vec3 pull(Vec3 movement, double gravity, boolean keepsSpeed) {
		double y = -0.0 - gravity;
		Vec3 ret = new Vec3(0.0, keepsSpeed ? y : y * 0.98F, 0.0);
		return ret.equals(movement) ? movement : ret;
	}
}
