/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.puzzlesquiet;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.puzzlesquiet.QuietEvents;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Later than the mixin of Puzzles Lib, whose handlers are changed here. */
@Mixin(value = ServerLevel.class, priority = 1500)
abstract class ServerLevelMixin {
	@Dynamic("added by Puzzles Lib")
	@Inject(method = "@weft:handler(wrapWithCondition puzzleslib tickNonPassenger)", at = @At("HEAD"), cancellable = true, remap = false)
	private void weft$skipStart(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Entity entity, @Share("movement") LocalRef<Vec3> movement) {
		if (!QuietEvents.isStartQuiet(entity)) return;

		if (QuietEvents.VERIFY == null) {
			cir.setReturnValue(true);
		} else {
			movement.set(entity.getDeltaMovement());
		}
	}

	@Dynamic("added by Puzzles Lib")
	@Inject(method = "@weft:handler(wrapWithCondition puzzleslib tickNonPassenger)", at = @At("RETURN"), remap = false)
	private void weft$verifyStart(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Entity entity, @Share("movement") LocalRef<Vec3> movement) {
		if (QuietEvents.VERIFY == null || movement.get() == null) return;

		QuietEvents.VERIFY.compare(cir.getReturnValueZ() && movement.get() == entity.getDeltaMovement(), true, () -> "a listener did something at the start of " + entity);
	}

	@Dynamic("added by Puzzles Lib")
	@Inject(method = "@weft:handler(handler puzzleslib tickNonPassenger)", at = @At("HEAD"), cancellable = true, remap = false)
	private void weft$skipEnd(CallbackInfo ci, @Local(argsOnly = true) Entity entity, @Share("fire") LocalIntRef fire) {
		if (!QuietEvents.isEndQuiet(entity)) return;

		if (QuietEvents.VERIFY == null) {
			ci.cancel();
		} else {
			fire.set(entity.getRemainingFireTicks());
		}
	}

	@Dynamic("added by Puzzles Lib")
	@Inject(method = "@weft:handler(handler puzzleslib tickNonPassenger)", at = @At("RETURN"), remap = false)
	private void weft$verifyEnd(CallbackInfo ci, @Local(argsOnly = true) Entity entity, @Share("fire") LocalIntRef fire) {
		if (QuietEvents.VERIFY == null || !QuietEvents.isEndQuiet(entity)) return;

		QuietEvents.VERIFY.compare(fire.get() == entity.getRemainingFireTicks(), true, () -> "a listener did something at the end of " + entity);
	}
}
