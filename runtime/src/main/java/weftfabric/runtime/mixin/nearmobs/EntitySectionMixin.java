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
	private @Nullable ClassCounts weft$classCounts;

	@Unique
	private long weft$countedSection;

	@Override
	public void weft$countIn(ClassCounts counts, long section) {
		weft$classCounts = counts;
		weft$countedSection = section;
	}

	@Inject(method = "add", at = @At("RETURN"))
	private void weft$countAdded(EntityAccess entity, CallbackInfo info) {
		if (weft$classCounts != null) weft$classCounts.added(entity, weft$countedSection);
	}

	@Inject(method = "remove", at = @At("RETURN"))
	private void weft$countRemoved(EntityAccess entity, CallbackInfoReturnable<Boolean> info) {
		if (weft$classCounts != null && info.getReturnValueZ()) weft$classCounts.removed(entity, weft$countedSection);
	}
}
