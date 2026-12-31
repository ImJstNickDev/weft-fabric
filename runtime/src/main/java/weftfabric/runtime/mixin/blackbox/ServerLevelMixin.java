/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blackbox;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.blackbox.BlackBox;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@WrapOperation(method = {"tick", "tickTime"}, at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V"),
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V")})
	private void weft$notePhase(ProfilerFiller profiler, String name, Operation<Void> original) {
		original.call(profiler, name);
		if (BlackBox.ON) BlackBox.pass().enters(name, (ServerLevel) (Object) this);
	}

	/** The start and the end, where mods have their say. */
	@Inject(method = "tick", at = {@At("HEAD"), @At(value = "INVOKE", target = "Lnet/minecraft/util/debug/LevelDebugSynchronizers;tick(Lnet/minecraft/util/debug/ServerDebugSubscribers;)V", shift = At.Shift.AFTER)})
	private void weft$noteTick(CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().enters("tick", (ServerLevel) (Object) this);
	}

	@Inject(method = "tickBlock", at = @At("HEAD"))
	private void weft$note(BlockPos pos, Block block, CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().ticks(pos, block);
	}

	@Inject(method = "tickFluid", at = @At("HEAD"))
	private void weft$note(BlockPos pos, Fluid fluid, CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().ticks(pos, fluid);
	}

	@Inject(method = "doBlockEvent", at = @At("HEAD"))
	private void weft$note(BlockEventData event, CallbackInfoReturnable<Boolean> cir) {
		if (BlackBox.ON) BlackBox.pass().ticks(event.pos(), event.block());
	}

	@Inject(method = "tickNonPassenger", at = @At("HEAD"))
	private void weft$note(Entity entity, CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().ticks(entity);
	}

	@Inject(method = "tickPassenger", at = @At("HEAD"))
	private void weft$note(Entity vehicle, Entity passenger, CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().ticks(passenger);
	}
}
