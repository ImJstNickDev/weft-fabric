/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.census;

import java.util.function.BooleanSupplier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.census.Census;
import weftfabric.runtime.census.Part;

import net.minecraft.network.PacketProcessor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.profiling.ProfilerFiller;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Shadow
	private int tickCount;
	@Shadow
	private boolean waitingForNextTick;

	@WrapMethod(method = "tickServer")
	private void weft$measureTick(BooleanSupplier hasTime, Operation<Void> original) {
		int before = tickCount;
		original.call(hasTime);
		if (Census.ON) Census.endTick((MinecraftServer) (Object) this, tickCount == before);
	}

	/** Not earlier, because vanilla leaves the method before this while an empty server is paused. */
	@Inject(method = "tickServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/ServerTickRateManager;tick()V"))
	private void weft$startTick(CallbackInfo ci) {
		if (Census.ON) Census.startTick(tickCount);
	}

	@WrapOperation(method = "tickChildren", at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V"),
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V")})
	private void weft$measureSection(ProfilerFiller profiler, String name, Operation<Void> original) {
		original.call(profiler, name);
		if (Census.ON) Census.enter(Part.ofSection(name));
	}

	/** Vanilla's profiler has no section for what follows, among it what mods do at the end of a tick. */
	@Inject(method = "tickChildren", at = @At("TAIL"))
	private void weft$leaveSections(CallbackInfo ci) {
		if (Census.ON) Census.enter(Part.REST);
	}

	@WrapMethod(method = "saveEverything")
	private boolean weft$measureSaving(boolean quiet, boolean flush, boolean force, Operation<Boolean> original) {
		int before = Census.ON ? Census.enter(Part.SAVING) : 0;
		boolean saved = original.call(quiet, flush, force);
		if (Census.ON) Census.back(before);
		return saved;
	}

	@WrapOperation(method = {"runServer", "waitUntilNextTick"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"))
	private void weft$measurePackets(PacketProcessor packets, Operation<Void> original) {
		int before = Census.ON ? Census.enter(Part.PACKETS) : 0;
		original.call(packets);
		if (Census.ON) Census.back(before);
	}

	@WrapMethod(method = "waitUntilNextTick")
	private void weft$measureTasks(Operation<Void> original) {
		int before = Census.ON ? Census.enter(Part.TASKS) : 0;
		original.call();
		if (Census.ON) Census.back(before);
	}

	@WrapMethod(method = "waitForTasks")
	private void weft$measureWaiting(Operation<Void> original) {
		boolean betweenTicks = waitingForNextTick;
		int before = Census.ON && betweenTicks ? Census.enter(Part.WAITING) : 0;
		original.call();
		if (Census.ON && betweenTicks) Census.back(before);
	}
}
