/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nearmobs;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.nearmobs.ClassCounts;

import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;

/** Every entity that enters or leaves a section comes through here. */
@Mixin(EntitySection.class)
abstract class EntitySectionMixin implements ClassCounts.Counted {
	@Unique
	private ClassCounts.@Nullable Cell weft$cell;

	@Override
	public void weft$countIn(ClassCounts.Cell cell) {
		weft$cell = cell;
	}

	@Inject(method = "add", at = @At("RETURN"))
	private void weft$countAdded(EntityAccess entity, CallbackInfo info) {
		if (weft$cell != null) weft$cell.added(entity);
	}

	@Inject(method = "remove", at = @At("RETURN"))
	private void weft$countRemoved(EntityAccess entity, CallbackInfoReturnable<Boolean> info) {
		if (weft$cell != null && info.getReturnValueZ()) weft$cell.removed(entity);
	}
}
