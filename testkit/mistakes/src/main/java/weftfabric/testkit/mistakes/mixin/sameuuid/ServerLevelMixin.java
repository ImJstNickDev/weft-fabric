/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.sameuuid;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.testkit.mistakes.Round;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** As if the generators of two areas began a tick with the same seed. Then the second of two new entities is not let in. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Unique
	@Nullable
	private Entity weft$last;
	@Unique
	private long weft$tick;

	@WrapMethod(method = "addFreshEntity")
	private boolean weft$sameLuck(Entity entity, Operation<Boolean> original) {
		if (!Round.isRunning()) return original.call(entity);
		long tick = entity.level().getGameTime();
		if (weft$last != null && weft$tick == tick && !weft$last.position().closerThan(entity.position(), Round.FAR)) entity.setUUID(weft$last.getUUID());
		weft$last = entity;
		weft$tick = tick;
		return original.call(entity);
	}
}
