/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.keptcounts;

import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.keptcounts.KeptCounts;
import weftfabric.runtime.keptcounts.KeptMob;

import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
abstract class EntityMixin implements KeptCounts.Counted {
	@Unique
	private @Nullable KeptMob weft$kept;

	@Override
	public @Nullable KeptMob weft$kept() {
		return weft$kept;
	}

	@Override
	public void weft$setKept(@Nullable KeptMob mob) {
		weft$kept = mob;
	}

	@Inject(method = "setPosRaw", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;chunkPosition:Lnet/minecraft/world/level/ChunkPos;", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$noteOtherChunk(double x, double y, double z, CallbackInfo info) {
		KeptCounts.changed((Entity) (Object) this);
	}

	@Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;vehicle:Lnet/minecraft/world/entity/Entity;", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$noteRiding(CallbackInfoReturnable<Boolean> info) {
		KeptCounts.changed((Entity) (Object) this);
	}

	@Inject(method = "removeVehicle", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;vehicle:Lnet/minecraft/world/entity/Entity;", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$noteNotRiding(CallbackInfo info) {
		KeptCounts.changed((Entity) (Object) this);
	}
}
