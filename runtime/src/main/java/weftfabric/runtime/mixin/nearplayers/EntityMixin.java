/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nearplayers;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.nearplayers.NearPlayers;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

@Mixin(Entity.class)
abstract class EntityMixin {
	@Shadow
	private Level level;

	@Shadow
	private Vec3 position;

	/** The only place where the position changes. */
	@Inject(method = "setPosRaw", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;position:Lnet/minecraft/world/phys/Vec3;", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$notePlayerMove(double x, double y, double z, CallbackInfo info) {
		if ((Object) this instanceof ServerPlayer player && level instanceof NearPlayers.Holder holder) holder.weft$playerPlaces().moved(player, position);
	}
}
