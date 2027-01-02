/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;
import weftfabric.runtime.areas.LandLevel;
import weftfabric.runtime.areas.LevelAreas;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTickList;

/** Applied last, so that the areas are around what other features do with the same loop. See "Who is around whom" in docs/threads.md. */
@Mixin(value = ServerLevel.class, priority = 2000)
abstract class ServerLevelMixin implements LandLevel {
	@Unique
	private final LevelAreas weft$areas = new LevelAreas((ServerLevel) (Object) this);

	@Override
	public LevelAreas weft$areas() {
		return weft$areas;
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/entity/EntityTickList;forEach(Ljava/util/function/Consumer;)V"))
	private void weft$tickEntities(EntityTickList entities, Consumer<Entity> turn, Operation<Void> original) {
		weft$areas.tickEntities(turn, loop -> original.call(entities, loop));
	}

	@Inject(method = "findLightningTargetAround", at = @At("HEAD"))
	private void weft$noteLightning(BlockPos pos, CallbackInfoReturnable<BlockPos> cir) {
		Exits.note(Crossing.LIGHTNING);
	}

	@Inject(method = "updateSleepingPlayerList", at = @At("HEAD"))
	private void weft$noteSleepers(CallbackInfo ci) {
		Exits.note(Crossing.SLEEPERS);
	}
}
