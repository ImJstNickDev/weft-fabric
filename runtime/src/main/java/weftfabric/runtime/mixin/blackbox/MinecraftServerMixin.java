/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blackbox;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.blackbox.BlackBox;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.profiling.ProfilerFiller;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Shadow
	private int tickCount;

	@Inject(method = "runServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"))
	private void weft$startPass(CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.startPass(tickCount);
	}

	/** Before the method itself, because mods do the work of theirs that takes long at its beginning. */
	@Inject(method = "runServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;stopServer()V"))
	private void weft$stopWatching(CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.stop();
	}

	@WrapOperation(method = {"runServer", "tickServer", "tickChildren", "autoSave", "waitUntilNextTick"}, at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V"),
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V")})
	private void weft$notePhase(ProfilerFiller profiler, String name, Operation<Void> original) {
		original.call(profiler, name);
		if (BlackBox.ON) BlackBox.pass().enters(name, null);
	}

	/** Vanilla's profiler has no section for the start and the end of a tick, where mods have their say, nor for tasks. */
	@Inject(method = "tickServer", at = {@At("HEAD"), @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;pop()V", shift = At.Shift.AFTER)})
	private void weft$noteTick(CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().enters("tick", null);
	}

	@Inject(method = "waitUntilNextTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;runAllTasks()V"))
	private void weft$noteTasks(CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().enters("tasks", null);
	}
}
