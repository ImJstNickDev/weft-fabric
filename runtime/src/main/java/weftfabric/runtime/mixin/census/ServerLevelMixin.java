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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.census.Census;
import weftfabric.runtime.census.CensusLevel;
import weftfabric.runtime.census.LevelPart;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements CensusLevel {
	@Unique
	private final int weft$censusNumber = Census.newLevelNumber();

	@Override
	public int weft$censusNumber() {
		return weft$censusNumber;
	}

	@Unique
	private ServerLevel weft$self() {
		return (ServerLevel) (Object) this;
	}

	@WrapMethod(method = "tick")
	private void weft$measure(BooleanSupplier hasTime, Operation<Void> original) {
		int before = Census.ON ? Census.enter(weft$self()) : 0;
		original.call(hasTime);
		if (Census.ON) Census.back(before);
	}

	@WrapOperation(method = "tick", at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V"),
			@At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V")})
	private void weft$measureSection(ProfilerFiller profiler, String name, Operation<Void> original) {
		original.call(profiler, name);
		if (Census.ON) Census.enter(LevelPart.ofSection(name));
	}

	@Inject(method = "tickBlock", at = @At("HEAD"))
	private void weft$locate(BlockPos pos, Block block, CallbackInfo ci) {
		if (Census.ON) Census.at(weft$self(), pos);
	}

	@Inject(method = "tickFluid", at = @At("HEAD"))
	private void weft$locate(BlockPos pos, Fluid fluid, CallbackInfo ci) {
		if (Census.ON) Census.at(weft$self(), pos);
	}

	@Inject(method = "tickChunk", at = @At("HEAD"))
	private void weft$locate(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
		if (Census.ON) Census.at(weft$self(), chunk.getPos());
	}

	/** Phantoms, patrols and traders: after the last chunk, and not at one place. */
	@Inject(method = "tickCustomSpawners", at = @At("HEAD"))
	private void weft$leavePlace(boolean spawnEnemies, CallbackInfo ci) {
		if (Census.ON) Census.enter(LevelPart.CHUNK_TICKS);
	}

	@Inject(method = "doBlockEvent", at = @At("HEAD"))
	private void weft$locate(BlockEventData event, CallbackInfoReturnable<Boolean> cir) {
		if (Census.ON) Census.at(weft$self(), event.pos());
	}

	@Inject(method = "tickNonPassenger", at = @At("HEAD"))
	private void weft$locate(Entity entity, CallbackInfo ci) {
		if (Census.ON) Census.at(weft$self(), entity.chunkPosition());
	}

	@Inject(method = {"tickChunk", "tickNonPassenger"}, at = @At("RETURN"))
	private void weft$leave(CallbackInfo ci) {
		if (Census.ON) Census.leave();
	}
}
