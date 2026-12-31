/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.itemcriteria;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.itemcriteria.KeyedListeners;

import net.minecraft.server.ReloadableServerResources;

@Mixin(ReloadableServerResources.class)
abstract class ReloadableServerResourcesMixin {
	@Inject(method = "updateStaticRegistryTags", at = @At("RETURN"))
	private void weft$noteTags(CallbackInfo info) {
		KeyedListeners.tagsChanged();
	}
}
