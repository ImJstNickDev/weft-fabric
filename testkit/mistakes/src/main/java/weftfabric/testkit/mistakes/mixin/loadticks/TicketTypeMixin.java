/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.loadticks;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.level.TicketType;

@Mixin(TicketType.class)
abstract class TicketTypeMixin {
	@Shadow
	public abstract boolean doesLoad();

	@ModifyReturnValue(method = "doesSimulate", at = @At("RETURN"))
	private boolean weft$tick(boolean ticks) {
		return ticks || doesLoad();
	}
}
