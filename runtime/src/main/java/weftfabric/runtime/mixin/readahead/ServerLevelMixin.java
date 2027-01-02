/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.readahead;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.readahead.ReadAhead;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTickList;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Unique
	private final ReadAhead weft$readAhead = new ReadAhead();

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/entity/EntityTickList;forEach(Ljava/util/function/Consumer;)V"))
	private void weft$readAhead(EntityTickList entities, Consumer<Entity> turn, Operation<Void> original) {
		weft$readAhead.run((ServerLevel) (Object) this, ((EntityTickListAccessor) entities).weft$entities().values(), turn, action -> original.call(entities, action));
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void weft$report(CallbackInfo ci) {
		weft$readAhead.report((ServerLevel) (Object) this);
	}
}
