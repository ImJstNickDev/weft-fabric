/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.crowds;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.crowds.Crowd;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

@Mixin(Entity.class)
abstract class EntityMixin implements Crowd.Member {
	@Unique
	private @Nullable Crowd<?> weft$crowd;
	@Unique
	private int weft$placeInCrowd;

	@Shadow
	public abstract AABB getBoundingBox();

	@Override
	public void weft$join(@Nullable Crowd<?> crowd, int place) {
		weft$crowd = crowd;
		weft$placeInCrowd = place;
	}

	@Override
	public @Nullable Crowd<?> weft$crowd() {
		return weft$crowd;
	}

	@Override
	public int weft$placeInCrowd() {
		return weft$placeInCrowd;
	}

	@Override
	public AABB weft$box() {
		return getBoundingBox();
	}

	/** The only place that changes the box. */
	@Inject(method = "setBoundingBox", at = @At("RETURN"))
	private void weft$tellCrowd(AABB box, CallbackInfo info) {
		if (weft$crowd != null) weft$crowd.moved(weft$placeInCrowd, getBoundingBox());
	}
}
