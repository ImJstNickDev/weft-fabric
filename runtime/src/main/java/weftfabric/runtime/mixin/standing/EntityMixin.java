/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.standing;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.standing.Standing;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

@Mixin(Entity.class)
abstract class EntityMixin {
	/** Only used in verify mode. */
	@Unique
	private boolean weft$asksTheGame;

	@Shadow
	private Vec3 collide(Vec3 movement) {
		throw new AssertionError();
	}

	@Inject(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true, require = 0)
	private void weft$standStill(Vec3 movement, CallbackInfoReturnable<Vec3> info) {
		if (weft$asksTheGame) return;

		Vec3 result = Standing.collide((Entity) (Object) this, movement);
		if (result == null) return;

		if (Standing.VERIFY != null) {
			Vec3 ours = result;
			weft$asksTheGame = true;
			Vec3 expected = collide(movement);
			weft$asksTheGame = false;
			Standing.VERIFY.compare(true, expected.equals(ours), () -> this + " moves by " + expected + ", not by " + ours);
			result = expected;
		}

		info.setReturnValue(result);
	}
}
