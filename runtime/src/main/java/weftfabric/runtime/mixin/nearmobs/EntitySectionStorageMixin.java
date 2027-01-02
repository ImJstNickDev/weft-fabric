/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nearmobs;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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
	@Shadow
	@Final
	private Long2ObjectMap<EntitySection<T>> sections;

	@Unique
	private final ClassCounts weft$classCounts = new ClassCounts();

	@Inject(method = "createSection", at = @At("RETURN"))
	private void weft$countNewSection(long section, CallbackInfoReturnable<EntitySection<T>> info) {
		((ClassCounts.Counted) info.getReturnValue()).weft$countIn(weft$classCounts, section);
	}

	@Override
	public boolean weft$hasNobodyIn(Class<?> type, AABB box) {
		return weft$classCounts.hasNobodyIn(type, box, sections);
	}
}
