/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.tntlimit;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import net.minecraft.world.entity.item.PrimedTnt;

@Mixin(PrimedTnt.class)
abstract class PrimedTntMixin {
	@Unique
	private static final int LIMIT = 100;
	@Unique
	private static long weft$tick;
	@Unique
	private static int weft$count;

	@WrapMethod(method = "tick")
	private void weft$skipTheRest(Operation<Void> original) {
		long tick = ((PrimedTnt) (Object) this).level().getGameTime();

		if (tick != weft$tick) {
			weft$tick = tick;
			weft$count = 0;
		}

		if (weft$count++ < LIMIT) original.call();
	}
}
