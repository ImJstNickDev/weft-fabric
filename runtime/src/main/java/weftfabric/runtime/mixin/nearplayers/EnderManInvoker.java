/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nearplayers;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;

@Mixin(EnderMan.class)
public interface EnderManInvoker {
	@Invoker("isBeingStaredBy")
	boolean weft$isBeingStaredBy(Player player);
}
