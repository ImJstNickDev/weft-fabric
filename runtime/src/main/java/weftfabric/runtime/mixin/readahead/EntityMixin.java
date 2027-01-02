/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.readahead;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.readahead.ReadAhead;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The JVM puts fields of one size side by side, so one of each size is read. */
@Mixin(Entity.class)
abstract class EntityMixin implements ReadAhead.OfEntity {
	@Shadow
	public double xo;
	@Shadow
	public double zOld;
	@Shadow
	public int tickCount;
	@Shadow
	private int portalCooldown;
	@Shadow
	private boolean onGround;
	@Shadow
	private Entity vehicle;
	@Shadow
	private BlockState inBlockState;
	@Shadow
	private Vec3 position;
	@Shadow
	private Vec3 deltaMovement;
	@Shadow
	private BlockPos blockPosition;
	@Shadow
	private AABB bb;
	@Shadow
	@Final
	protected SynchedEntityData entityData;

	@Override
	public int weft$readFields() {
		return (int) xo + (int) zOld + tickCount + portalCooldown + (onGround ? 1 : 0) + (vehicle == null ? 1 : 0) + (inBlockState == null ? 1 : 0);
	}

	@Override
	public int weft$readParts() {
		return (int) position.x + (int) deltaMovement.x + (int) bb.minX + (int) bb.maxZ + blockPosition.getX() + (((Object) entityData).getClass() == Object.class ? 1 : 0);
	}

	@Override
	public int weft$readValues() {
		return ((ReadAhead.OfList) entityData).weft$read();
	}
}
