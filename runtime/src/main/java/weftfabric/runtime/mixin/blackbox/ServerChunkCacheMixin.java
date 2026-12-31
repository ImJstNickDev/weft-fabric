/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blackbox;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.blackbox.BlackBox;

import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.ProfilerFiller;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@WrapOperation(method = {
			"tick(Ljava/util/function/BooleanSupplier;Z)V",
			"tickChunks()V",
			"tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V",
			"broadcastChangedChunks"
	}, at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V"),
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V")})
	private void weft$notePhase(ProfilerFiller profiler, String name, Operation<Void> original) {
		original.call(profiler, name);
		if (BlackBox.ON) BlackBox.pass().enters(name, level);
	}
}
