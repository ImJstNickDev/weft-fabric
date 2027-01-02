/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.farmobs;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.farmobs.FarMobs;
import weftfabric.runtime.farmobs.Sleep;

import net.minecraft.world.entity.Mob;

@Mixin(Mob.class)
abstract class MobMixin implements FarMobs.Sleeper {
	@Unique
	private final @Nullable Sleep weft$sleep = Sleep.of(((Object) this).getClass());

	@Override
	public @Nullable Sleep weft$sleep() {
		return weft$sleep;
	}
}
