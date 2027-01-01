/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.onecapped;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.MobCategory;

@Mixin(targets = "net.minecraft.world.level.LocalMobCapCalculator$MobCounts")
interface MobCountsAccessor {
	@Invoker("canSpawn")
	boolean weft$canSpawn(MobCategory kind);
}
