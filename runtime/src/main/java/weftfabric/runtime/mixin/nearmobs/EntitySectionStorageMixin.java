/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nearmobs;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.nearmobs.ClassCounts;

import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.phys.AABB;

@Mixin(EntitySectionStorage.class)
abstract class EntitySectionStorageMixin<T extends EntityAccess> implements ClassCounts.Searchable {
	@Unique
	private final ClassCounts weft$classCounts = new ClassCounts();

	@Inject(method = "createSection", at = @At("RETURN"))
	private void weft$countNewSection(long section, CallbackInfoReturnable<EntitySection<T>> info) {
		EntitySection<T> added = info.getReturnValue();
		((ClassCounts.Counted) added).weft$countIn(weft$classCounts.join(added, section));
	}

	@ModifyExpressionValue(method = "remove", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;remove(J)Ljava/lang/Object;", remap = false))
	private Object weft$forgetSection(Object removed, long section) {
		if (removed != null) weft$classCounts.leave((EntitySection<?>) removed, section);
		return removed;
	}

	@Override
	public boolean weft$hasNobodyIn(Class<?> type, AABB box) {
		return weft$classCounts.hasNobodyIn(type, box);
	}
}
