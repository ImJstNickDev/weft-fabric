/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.keptcounts;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.keptcounts.KeptCounts;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.axolotl.Axolotl;

@Mixin({AbstractFish.class, Axolotl.class})
abstract class FromBucketMixin {
	@Inject(method = "setFromBucket", at = @At("RETURN"))
	private void weft$noteBucket(CallbackInfo info) {
		KeptCounts.changed((Entity) (Object) this);
	}
}
