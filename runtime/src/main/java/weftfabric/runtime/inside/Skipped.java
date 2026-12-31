/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.inside;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.WaterFluid;

/** Never executed, see docs/architecture.md. Extends Entity because one of the methods is protected. */
abstract class Skipped extends Entity {
	private Skipped(EntityType<?> type, Level level) {
		super(type, level);
	}

	void methods(BlockState state, BlockPos pos, InsideBlockEffectApplier effects) {
		state.getEntityInsideCollisionShape(level(), pos, this);
		state.entityInside(level(), pos, this, effects, true);
		onInsideBlock(state);
		clearFire();
	}

	abstract static class Water extends WaterFluid {
		void methods(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects) {
			entityInside(level, pos, entity, effects);
		}
	}
}
