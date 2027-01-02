/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.areas.Here;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.border.WorldBorder;

/**
 * Every step of every mob asks for the border of the world. The game looks it up in the saved data each time, where all areas
 * would meet at the lock. It is the same border from the start of the server to its end.
 */
@Mixin(ServerLevel.class)
abstract class TablesBorderMixin {
	@Unique
	private @Nullable WorldBorder weft$border;

	@WrapMethod(method = "getWorldBorder")
	private WorldBorder weft$rememberBorder(Operation<WorldBorder> original) {
		if (Here.get() == null) return original.call();

		WorldBorder border = weft$border;
		if (border == null) weft$border = border = original.call();
		return border;
	}
}
