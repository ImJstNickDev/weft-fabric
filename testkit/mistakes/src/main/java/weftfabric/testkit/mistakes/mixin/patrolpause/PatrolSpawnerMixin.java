/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.patrolpause;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.PatrolSpawner;

@Mixin(PatrolSpawner.class)
abstract class PatrolSpawnerMixin {
	@WrapMethod(method = "tick")
	private void weft$drawFirst(ServerLevel level, boolean monsters, Operation<Void> original) {
		Player player = level.getRandomPlayer();

		if (player != null && !player.isSpectator()) {
			original.call(level, monsters);
		}
	}
}
