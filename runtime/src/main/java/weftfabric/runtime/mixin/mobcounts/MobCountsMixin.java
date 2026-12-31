/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.mobcounts;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.mobcounts.MobCounting;

import net.minecraft.world.entity.MobCategory;

@Mixin(targets = "net.minecraft.world.level.LocalMobCapCalculator$MobCounts")
abstract class MobCountsMixin {
	@Shadow
	@Final
	private Object2IntMap<MobCategory> counts;

	/** Only used in verify mode. */
	@Unique
	private int weft$before;

	/** The game makes an object for each number. */
	@Inject(method = "add", at = @At("HEAD"), cancellable = true)
	private void weft$addOne(MobCategory category, CallbackInfo info) {
		if (MobCounting.VERIFY != null) {
			weft$before = counts.getInt(category);
		} else if (counts instanceof Object2IntOpenHashMap<MobCategory> map) {
			map.addTo(category, 1);
			info.cancel();
		}
	}

	@Inject(method = "add", at = @At("RETURN"))
	private void weft$compare(MobCategory category, CallbackInfo info) {
		if (MobCounting.VERIFY != null) MobCounting.VERIFY.compare(true, counts.getInt(category) == weft$before + 1, () -> "mobs of the kind " + category);
	}
}
