/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.inside;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.function.Function;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.debug.DebugSubscriptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * On every tick the game tells all blocks an entity has touched that it is inside of them. Most kinds of blocks do not
 * react to that. If none of them does, the whole walk along the way of the entity has no effect and is left out.
 *
 * <p>The idea is from Weft's InsideBlocks. This is another way to do it: a section knows whether it has such blocks.
 */
public final class InsideBlocks {
	private static final String FEATURE = "inside-blocks";
	public static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	private static final MethodType ENTITY_INSIDE = MethodType.methodType(void.class, BlockState.class, Level.class, BlockPos.class, Entity.class, InsideBlockEffectApplier.class, boolean.class);
	private static final MethodType INSIDE_SHAPE = MethodType.methodType(VoxelShape.class, BlockState.class, BlockGetter.class, BlockPos.class, Entity.class);
	private static final MethodType ON_INSIDE_BLOCK = MethodType.methodType(void.class, BlockState.class);
	private static final int MOST_SECTIONS = 8, MOST_BLOCKS = 64;

	/** Blocks whose class says itself what happens inside of them. */
	private static final ClassValue<Boolean> REACTING_BLOCK = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return overrides(type, BlockBehaviour.class, "method_9548", ENTITY_INSIDE) || overrides(type, BlockBehaviour.class, "method_64022", INSIDE_SHAPE);
		}
	};

	/** Entities that want to know about every block, such as players for their advancements. */
	private static final ClassValue<Boolean> REACTING_ENTITY = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return overrides(type, Entity.class, "method_5622", ON_INSIDE_BLOCK);
		}
	};

	/** A step of an entity in this tick. */
	public interface Step {
		Vec3 weft$from();

		Vec3 weft$to();
	}

	/** A section that knows whether some of its blocks may react. */
	public interface Reacting {
		boolean weft$mayReact();
	}

	private InsideBlocks() { }

	/**
	 * Whether a class has its own version of a method.
	 *
	 * <p>This asks for that one method only. A list of all methods cannot be made if a mod has added one to the class that
	 * names a class of the client, and that is so for {@code LivingEntity}.
	 *
	 * @param name the intermediary name
	 */
	private static boolean overrides(Class<?> type, Class<?> base, String name, MethodType signature) {
		try {
			MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
			return lookup.revealDirect(lookup.findVirtual(type, name, signature)).getDeclaringClass() != base;
		} catch (ReflectiveOperationException | LinkageError e) {
			return true;
		}
	}

	/** Whether some entity is affected by the inside of this block. */
	public static boolean reacts(BlockState state) {
		return !state.isAir() && (REACTING_BLOCK.get(state.getBlock().getClass()) || !state.getFluidState().isEmpty());
	}

	/** Whether this entity is. Water only puts out a fire, so animals that live in it do not feel it. */
	public static boolean reacts(BlockState state, boolean burns) {
		return reacts(state) && (burns || !isWater(state.getFluidState()) || REACTING_BLOCK.get(state.getBlock().getClass()));
	}

	private static boolean isWater(FluidState fluid) {
		return fluid.getType() == Fluids.WATER || fluid.getType() == Fluids.FLOWING_WATER;
	}

	public static boolean burns(Entity entity) {
		return entity.getRemainingFireTicks() > 0;
	}

	/**
	 * True if it is certain that no block on the way of the entity reacts to it.
	 *
	 * @param boxAt the bounding box of the entity at a position
	 */
	public static boolean isCalm(Entity entity, List<?> steps, Function<Vec3, AABB> boxAt) {
		if (!(entity.level() instanceof ServerLevel level) || level.isDebug() || REACTING_ENTITY.get(entity.getClass())
				|| level.getServer().debugSubscribers().hasAnySubscriberFor(DebugSubscriptions.ENTITY_BLOCK_INTERSECTIONS)) return false;

		boolean burns = burns(entity);

		for (int i = 0; i < steps.size(); i++) {
			Step step = (Step) steps.get(i);
			if (!isCalm(level, step, boxAt.apply(step.weft$to()), burns)) return false;
		}

		return true;
	}

	private static boolean isCalm(ServerLevel level, Step step, AABB box, boolean burns) {
		double x = step.weft$from().x - step.weft$to().x, y = step.weft$from().y - step.weft$to().y, z = step.weft$from().z - step.weft$to().z;
		// The game makes the box 1.0E-5 smaller on each side, and is up to 1.0E-5 off along the way. Both are left with some room.
		double margin = x * x + y * y + z * z < 1.0E-12 ? -5.0E-6 : 1.0E-4;
		int minX = Mth.floor(box.minX + Math.min(x, 0) - margin), maxX = Mth.floor(box.maxX + Math.max(x, 0) + margin);
		int minY = Mth.floor(box.minY + Math.min(y, 0) - margin), maxY = Mth.floor(box.maxY + Math.max(y, 0) + margin);
		int minZ = Mth.floor(box.minZ + Math.min(z, 0) - margin), maxZ = Mth.floor(box.maxZ + Math.max(z, 0) + margin);

		if (box.getXsize() < 1.0E-4 || box.getYsize() < 1.0E-4 || box.getZsize() < 1.0E-4
				|| ((maxX >> 4) - (minX >> 4) + 1L) * ((maxY >> 4) - (minY >> 4) + 1L) * ((maxZ >> 4) - (minZ >> 4) + 1L) > MOST_SECTIONS) return false;

		for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
			for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
				if (!(level.getChunkForCollisions(chunkX, chunkZ) instanceof LevelChunk chunk)) return false;

				for (int sectionY = Math.max(minY >> 4, level.getMinSectionY()); sectionY <= Math.min(maxY >> 4, level.getMaxSectionY()); sectionY++) {
					LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sectionY));

					if (section.hasOnlyAir() || !((Reacting) section).weft$mayReact()) continue;

					int fromX = Math.max(minX, SectionPos.sectionToBlockCoord(chunkX)), toX = Math.min(maxX, SectionPos.sectionToBlockCoord(chunkX, 15));
					int fromY = Math.max(minY, SectionPos.sectionToBlockCoord(sectionY)), toY = Math.min(maxY, SectionPos.sectionToBlockCoord(sectionY, 15));
					int fromZ = Math.max(minZ, SectionPos.sectionToBlockCoord(chunkZ)), toZ = Math.min(maxZ, SectionPos.sectionToBlockCoord(chunkZ, 15));
					if (!isCalm(section, fromX, toX, fromY, toY, fromZ, toZ, burns)) return false;
				}
			}
		}

		return true;
	}

	private static boolean isCalm(LevelChunkSection section, int minX, int maxX, int minY, int maxY, int minZ, int maxZ, boolean burns) {
		if ((maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1) > MOST_BLOCKS) return false;

		for (int y = minY; y <= maxY; y++) {
			for (int z = minZ; z <= maxZ; z++) {
				for (int x = minX; x <= maxX; x++) {
					if (reacts(section.getBlockState(x & 15, y & 15, z & 15), burns)) return false;
				}
			}
		}

		return true;
	}
}
