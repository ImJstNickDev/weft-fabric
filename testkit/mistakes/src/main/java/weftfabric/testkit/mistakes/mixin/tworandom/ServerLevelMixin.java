/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.tworandom;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.server.level.ServerLevel;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@ModifyVariable(method = "tickChunk", at = @At("HEAD"), argsOnly = true)
	private int weft$takeOneAway(int speed) {
		return speed * 2 / 3;
	}
}
