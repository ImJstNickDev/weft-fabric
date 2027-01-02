/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.rest;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.Entity;

/** Only for the list of what is left out. */
@Mixin(Entity.class)
public interface EntityInvoker {
	@Invoker("updateInWaterStateAndDoWaterCurrentPushing")
	void weft$updateWater();

	@Invoker("isInRain")
	boolean weft$isInRain();
}
