/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.partsave;

import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.partsave.PartSave;

import net.minecraft.world.level.storage.ValueOutput;

@Mixin(targets = "net.minecraft.world.level.storage.TagValueOutput$ListWrapper")
abstract class ListWrapperMixin implements PartSave.Choosy {
	@Unique
	private boolean weft$unwanted;

	@Override
	public void weft$keepOnly(Set<String> names) {
		weft$unwanted = true;
	}

	@Inject(method = "addChild", at = @At("RETURN"))
	private void weft$passOn(CallbackInfoReturnable<ValueOutput> info) {
		if (weft$unwanted && info.getReturnValue() instanceof PartSave.Choosy child) child.weft$keepOnly(Set.of());
	}
}
