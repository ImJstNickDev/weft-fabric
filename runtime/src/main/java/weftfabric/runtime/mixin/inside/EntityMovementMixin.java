/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.inside;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.inside.InsideBlocks;

import net.minecraft.world.phys.Vec3;

@Mixin(targets = "net.minecraft.world.entity.Entity$Movement")
abstract class EntityMovementMixin implements InsideBlocks.Step {
	@Shadow
	@Final
	private Vec3 from;

	@Shadow
	@Final
	private Vec3 to;

	@Override
	public Vec3 weft$from() {
		return from;
	}

	@Override
	public Vec3 weft$to() {
		return to;
	}
}
