/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.rest;

import java.util.Optional;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.rest.Rest;
import weftfabric.runtime.rest.Standing;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Shadow
	private Optional<BlockPos> lastClimbablePos;

	@Shadow
	protected abstract double getEffectiveGravity();

	@Shadow
	public abstract boolean shouldDiscardFriction();

	@WrapMethod(method = "travel")
	private void weft$stayOnGround(Vec3 input, Operation<Void> original) {
		LivingEntity mob = (LivingEntity) (Object) this;
		Rest rest = ((Rest.Resting) mob).weft$rest();

		if (rest == null || !rest.staysOnGround(mob, input)) {
			original.call(input);
			return;
		}

		Vec3 movement = Standing.pull(mob.getDeltaMovement(), getEffectiveGravity(), shouldDiscardFriction());

		if (Rest.VERIFY != null) {
			rest.compare(mob, movement, () -> original.call(input));
		} else {
			rest.stand(mob, movement);
			lastClimbablePos = Optional.empty();
		}
	}
}
