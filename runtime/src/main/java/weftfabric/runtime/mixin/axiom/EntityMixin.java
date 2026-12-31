/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.axiom;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.axiom.MarkerWatch;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Marker;

/** The places where the game writes the position and the custom data of an entity. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@Inject(method = "setPosRaw", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;position:Lnet/minecraft/world/phys/Vec3;", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$noteMove(double x, double y, double z, CallbackInfo info) {
		if ((Object) this instanceof Marker marker) MarkerWatch.touch(marker);
	}

	@Inject(method = "load", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;customData:Lnet/minecraft/world/item/component/CustomData;", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$noteLoadedData(CallbackInfo info) {
		if ((Object) this instanceof Marker marker) MarkerWatch.touch(marker);
	}

	@Inject(method = "applyImplicitComponent", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;customData:Lnet/minecraft/world/item/component/CustomData;", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$noteData(CallbackInfoReturnable<Boolean> info) {
		if ((Object) this instanceof Marker marker) MarkerWatch.touch(marker);
	}
}
