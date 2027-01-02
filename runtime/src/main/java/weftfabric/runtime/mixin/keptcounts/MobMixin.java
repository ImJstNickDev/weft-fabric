/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.keptcounts;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.keptcounts.KeptCounts;

import net.minecraft.world.entity.Mob;

@Mixin(Mob.class)
abstract class MobMixin {
	/** A name tag and many other reasons, loaded data, an item that was picked up. */
	@Inject(method = {"setPersistenceRequired", "readAdditionalSaveData", "setItemSlotAndDropWhenKilled"}, at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;persistenceRequired:Z", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$notePersistence(CallbackInfo info) {
		KeptCounts.changed((Mob) (Object) this);
	}
}
