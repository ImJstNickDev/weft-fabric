/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.beewait;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import net.minecraft.world.level.block.entity.BeehiveBlockEntity;

@Mixin(targets = "net.minecraft.world.level.block.entity.BeehiveBlockEntity$BeeData")
abstract class BeeDataMixin {
	@Shadow
	@Final
	private BeehiveBlockEntity.Occupant occupant;

	/** Until the next try. A bee that got out does not need it any more. */
	@Unique
	private int weft$wait;

	@WrapMethod(method = "tick")
	private boolean weft$waitAfterFailure(Operation<Boolean> original) {
		if (!original.call() || weft$wait-- > 0) return false;

		weft$wait = occupant.minTicksInHive() / 2;
		return true;
	}
}
