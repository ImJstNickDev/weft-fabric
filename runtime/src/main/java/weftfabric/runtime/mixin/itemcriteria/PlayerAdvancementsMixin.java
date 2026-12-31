/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.itemcriteria;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.itemcriteria.KeyedListeners;

import net.minecraft.server.PlayerAdvancements;

@Mixin(PlayerAdvancements.class)
abstract class PlayerAdvancementsMixin implements KeyedListeners.Asking {
	@Unique
	private @Nullable Object weft$key;

	@Override
	public @Nullable Object weft$key() {
		return weft$key;
	}

	@Override
	public void weft$setKey(@Nullable Object key) {
		weft$key = key;
	}
}
