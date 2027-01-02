/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.testkit.probe.LevelEvents;
import weftfabric.testkit.probe.Turns;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Shadow
	@Final
	private ObjectLinkedOpenHashSet<BlockEventData> blockEvents;

	@WrapMethod(method = "tickNonPassenger")
	private void weft$giveOwnLuck(Entity entity, Operation<Void> original) {
		Turns.run((ServerLevel) (Object) this, "entity", weft$name(entity), () -> original.call(entity));
	}

	@WrapMethod(method = "tickPassenger")
	private void weft$giveOwnLuckToPassenger(Entity vehicle, Entity entity, Operation<Void> original) {
		Turns.run((ServerLevel) (Object) this, "entity", weft$name(entity), () -> original.call(vehicle, entity));
	}

	@Unique
	private static long weft$name(Entity entity) {
		return entity.getUUID().getMostSignificantBits() * 31 + entity.getUUID().getLeastSignificantBits();
	}

	@WrapMethod(method = "tickChunk")
	private void weft$giveOwnLuckToChunk(LevelChunk chunk, int speed, Operation<Void> original) {
		Turns.run((ServerLevel) (Object) this, "chunk", chunk.getPos().toLong(), () -> original.call(chunk, speed));
	}

	@WrapMethod(method = "tickBlock")
	private void weft$giveOwnLuckToBlock(BlockPos pos, Block block, Operation<Void> original) {
		Turns.run((ServerLevel) (Object) this, "block", pos.asLong(), () -> original.call(pos, block));
	}

	@WrapMethod(method = "tickFluid")
	private void weft$giveOwnLuckToFluid(BlockPos pos, Fluid fluid, Operation<Void> original) {
		Turns.run((ServerLevel) (Object) this, "fluid", pos.asLong(), () -> original.call(pos, fluid));
	}

	@WrapMethod(method = "doBlockEvent")
	private boolean weft$giveOwnLuckToEvent(BlockEventData event, Operation<Boolean> original) {
		return Turns.call((ServerLevel) (Object) this, "block event", event.pos().asLong(), () -> original.call(event));
	}

	@WrapMethod(method = "getRandomSequence")
	private RandomSource weft$takeOwnSequence(ResourceLocation id, Operation<RandomSource> original) {
		return Turns.sequence(id, () -> original.call(id));
	}

	@Inject(method = "tickBlock", at = @At("HEAD"))
	private void weft$recordBlockTick(BlockPos pos, Block block, CallbackInfo info) {
		LevelEvents events = LevelEvents.of(this);

		if (events != null) {
			events.tickRuns(pos, block);
		}
	}

	@Inject(method = "tickFluid", at = @At("HEAD"))
	private void weft$recordFluidTick(BlockPos pos, Fluid fluid, CallbackInfo info) {
		LevelEvents events = LevelEvents.of(this);

		if (events != null) {
			events.tickRuns(pos, fluid);
		}
	}

	/** Around the whole method, because an area only writes down what it wants to put into the queue. */
	@WrapMethod(method = "blockEvent")
	private void weft$recordQueuedEvent(BlockPos pos, Block block, int first, int second, Operation<Void> original) {
		LevelEvents events = LevelEvents.of(this);

		if (events != null) {
			events.blockEventQueued(pos, block, first, second);
		}

		original.call(pos, block, first, second);
	}

	@Inject(method = "runBlockEvents", at = @At("HEAD"))
	private void weft$beforeBlockEvents(CallbackInfo info) {
		LevelEvents events = LevelEvents.of(this);

		if (events != null) {
			events.beforeBlockEvents(blockEvents);
		}
	}

	@Inject(method = "doBlockEvent", at = @At("HEAD"))
	private void weft$recordBlockEvent(BlockEventData event, CallbackInfoReturnable<Boolean> info) {
		LevelEvents events = LevelEvents.of(this);

		if (events != null) {
			events.blockEventRuns(event);
		}
	}
}
