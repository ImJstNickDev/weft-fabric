/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.surroundings;

import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.surroundings.Surroundings;

import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;

@Mixin(Entity.class)
abstract class EntityMixin {
	@Shadow
	protected Object2DoubleMap<TagKey<Fluid>> fluidHeight;

	/** The box around which there was no fluid when the entity looked for water. It looks for lava right after that. */
	@Unique
	private @Nullable AABB weft$dryBox;

	/** Only used in verify mode. */
	@Unique
	private boolean weft$looksItself;

	@Shadow
	public abstract AABB getBoundingBox();

	@Shadow
	public abstract boolean isInWall();

	@Shadow
	public abstract boolean updateFluidHeightAndDoFluidPushing(TagKey<Fluid> fluid, double push);

	@Inject(method = "updateInWaterStateAndDoFluidPushing", at = @At("HEAD"))
	private void weft$lookAgain(CallbackInfoReturnable<Boolean> info) {
		weft$dryBox = null;
	}

	@Inject(method = "updateFluidHeightAndDoFluidPushing", at = @At("HEAD"), cancellable = true)
	private void weft$staysDry(TagKey<Fluid> fluid, double push, CallbackInfoReturnable<Boolean> info) {
		if (!Surroundings.ON || weft$looksItself) return;

		AABB box = getBoundingBox();
		boolean dry = weft$dryBox == box && fluid == FluidTags.LAVA || Surroundings.isDry((Entity) (Object) this);
		weft$dryBox = dry && fluid == FluidTags.WATER ? box : null;
		if (!dry) return;

		if (Surroundings.VERIFY == null) {
			fluidHeight.put(fluid, 0.0);
			info.setReturnValue(false);
			return;
		}

		weft$looksItself = true;
		boolean expected = updateFluidHeightAndDoFluidPushing(fluid, push);
		weft$looksItself = false;
		Surroundings.VERIFY.compare(false, expected || fluidHeight.getDouble(fluid) != 0.0, () -> this + " touches " + fluid.location());
		info.setReturnValue(expected);
	}

	@Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
	private void weft$seesAir(CallbackInfoReturnable<Boolean> info) {
		if (!Surroundings.ON || weft$looksItself || !Surroundings.hasAirAtEyes((Entity) (Object) this)) return;

		if (Surroundings.VERIFY != null) {
			weft$looksItself = true;
			boolean expected = isInWall();
			weft$looksItself = false;
			Surroundings.VERIFY.compare(false, expected, () -> this + " is inside of a wall");
		}

		info.setReturnValue(false);
	}
}
