/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.rest;

import java.util.List;

import weftfabric.runtime.mixin.rest.EntityInvoker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.WaterFluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Never executed, see docs/architecture.md. Each class extends what it is about, because some of the methods are protected. */
abstract class Skipped extends Entity {
	private Skipped(EntityType<?> type, Level level) {
		super(type, level);
	}

	void fluidsAndWalls(ServerLevel level, BlockPos pos, FluidState fluid, BlockState state) {
		touchingUnloadedChunk();
		isPushedByFluid();
		level.getFluidState(pos);
		level.isOutsideBuildHeight(pos);
		level.getChunkAt(pos);
		fluid.is(FluidTags.WATER);
		BlockPos.betweenClosedStream(getBoundingBox());
		level.getBlockState(pos);
		level.isOutsideBuildHeight(pos.getY());
		level.getSectionIndex(pos.getY());
		level.getChunk(pos.getX(), pos.getZ());
		state.isAir();
	}

	void collisions(Level level, AABB box, Vec3 movement) {
		level.getEntityCollisions(this, box);
		level.getBlockCollisions(this, box);
		Entity.collideBoundingBox(this, movement, box, level, List.of());
		maxUpStep();
		level.findSupportingBlock(this, box);
	}

	void insideOfBlocks(BlockState state, BlockPos pos, InsideBlockEffectApplier effects) {
		state.getEntityInsideCollisionShape(level(), pos, this);
		state.entityInside(level(), pos, this, effects, true);
		onInsideBlock(state);
		clearFire();
	}

	abstract static class Water extends WaterFluid {
		void insideOfWater(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects) {
			entityInside(level, pos, entity, effects);
		}
	}

	abstract static class Mob extends LivingEntity {
		private Mob(EntityType<? extends LivingEntity> type, Level level) {
			super(type, level);
		}

		void travel(Level level, BlockPos pos, BlockState state, Block block, Vec3 movement, EntityInvoker entity) {
			getBlockPosBelowThatAffectsMyMovement();
			onGround();
			block.getFriction();
			getSpeed();
			getFlyingSpeed();
			getControllingPassenger();
			moveRelative(0, movement);
			setDeltaMovement(movement);
			setDeltaMovement(0, 0, 0);
			onClimbable();
			getInBlockState();
			move(MoverType.SELF, movement);
			maybeBackOffFromEdge(movement, MoverType.SELF);
			isLocalInstanceAuthoritative();
			setOnGroundWithMovement(true, false, movement);
			checkSupportingBlock(true, movement);
			getOnPosLegacy();
			getOnPos();
			getOnPos(0);
			checkFallDamage(0, true, state, pos);
			entity.weft$updateWater();
			resetFallDistance();
			canSimulateMovement();
			block.updateEntityMovementAfterFallOn(level, this);
			getMovementEmission();
			getBlockSpeedFactor();
			block.getSpeedFactor();
			getEffect(MobEffects.LEVITATION);
		}

		void effects(Level level, BlockPos pos, BlockState state, Block block, InsideBlockEffectApplier.StepBasedCollector effects, EntityInvoker entity) {
			oldPosition();
			block.stepOn(level, pos, state, this);
			isFreezing();
			effects.applyAndClear(this);
			entity.weft$isInRain();
			level.isRainingAt(pos);
		}
	}
}
