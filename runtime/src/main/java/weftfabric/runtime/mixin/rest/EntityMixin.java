/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.rest;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.rest.InsideBlocks;
import weftfabric.runtime.rest.Rest;
import weftfabric.runtime.rest.Standing;
import weftfabric.runtime.rest.SupportingBlock;
import weftfabric.runtime.rest.Surroundings;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@Mixin(Entity.class)
abstract class EntityMixin implements Rest.Resting {
	@Shadow
	protected Object2DoubleMap<TagKey<Fluid>> fluidHeight;

	@Shadow
	@Final
	private Set<TagKey<Fluid>> fluidOnEyes;

	@Shadow
	protected boolean wasTouchingWater;

	@Shadow
	protected boolean wasEyeInWater;

	@Shadow
	private boolean onGround;

	@Shadow
	private boolean onGroundNoBlocks;

	@Shadow
	private BlockState inBlockState;

	@Shadow
	protected Vec3 stuckSpeedMultiplier;

	@Shadow
	public float moveDist;

	@Shadow
	private float nextStep;

	@Shadow
	@Final
	private ArrayDeque<?> movementThisTick;

	@Unique
	private @Nullable Rest weft$rest;

	/** The box around which there was no fluid when the entity looked for water. It looks for lava right after that. */
	@Unique
	private @Nullable AABB weft$dryBox;

	/** Only used in verify mode. */
	@Unique
	private boolean weft$asksTheGame;

	/** Only used in verify mode. */
	@Unique
	private boolean weft$expectedToBeCalm;

	@Shadow
	public abstract AABB getBoundingBox();

	@Shadow
	protected abstract AABB makeBoundingBox(Vec3 position);

	@Shadow
	public abstract Vec3 getDeltaMovement();

	@Shadow
	public abstract boolean updateFluidHeightAndDoFluidPushing(TagKey<Fluid> fluid, double push);

	@Shadow
	public abstract boolean isEyeInFluid(TagKey<Fluid> fluid);

	@Shadow
	protected abstract boolean isAffectedByBlocks();

	@Shadow
	public abstract boolean isOnFire();

	@Shadow
	public abstract int getRemainingFireTicks();

	@Shadow
	public abstract void setRemainingFireTicks(int ticks);

	@Shadow
	protected abstract int getFireImmuneTicks();

	@Shadow
	public abstract int getTicksFrozen();

	@Shadow
	private Vec3 collide(Vec3 movement) {
		throw new AssertionError();
	}

	@Override
	public @Nullable Rest weft$rest() {
		return weft$rest;
	}

	@Override
	public boolean weft$isFree() {
		return moveDist <= nextStep && stuckSpeedMultiplier == Vec3.ZERO;
	}

	@Override
	public @Nullable BlockState weft$feet() {
		return inBlockState;
	}

	@Override
	public void weft$stand(@Nullable BlockState feet) {
		onGround = true;
		onGroundNoBlocks = false;
		if (inBlockState == null) inBlockState = feet;
	}

	@Override
	public boolean weft$isStanding() {
		return onGround && !onGroundNoBlocks;
	}

	@Unique
	private boolean weft$knows(int fact) {
		return weft$rest != null && weft$rest.knows((Entity) (Object) this, fact);
	}

	/** The first question of a turn about the blocks. */
	@WrapMethod(method = "updateInWaterStateAndDoFluidPushing")
	private boolean weft$lookAround(Operation<Boolean> original) {
		weft$dryBox = null;
		if (weft$rest == null) weft$rest = Rest.of((Entity) (Object) this);
		if (weft$rest != null) weft$rest.look((Entity) (Object) this);
		if (!weft$knows(Rest.DRY)) return original.call();

		if (Rest.VERIFY != null) {
			boolean expected = original.call();
			Rest.VERIFY.compare(false, expected || wasTouchingWater || fluidHeight.getDouble(FluidTags.WATER) != 0.0 || fluidHeight.getDouble(FluidTags.LAVA) != 0.0, () -> this + " is in a fluid");
			return expected;
		}

		fluidHeight.clear();
		fluidHeight.put(FluidTags.WATER, 0.0);
		fluidHeight.put(FluidTags.LAVA, 0.0);
		wasTouchingWater = false;
		return false;
	}

	/** Also for entities that move. */
	@Inject(method = "updateFluidHeightAndDoFluidPushing", at = @At("HEAD"), cancellable = true)
	private void weft$staysDry(TagKey<Fluid> fluid, double push, CallbackInfoReturnable<Boolean> info) {
		if (!Rest.ON || weft$asksTheGame) return;

		AABB box = getBoundingBox();
		boolean dry = weft$dryBox == box && fluid == FluidTags.LAVA || Surroundings.isDry((Entity) (Object) this);
		weft$dryBox = dry && fluid == FluidTags.WATER ? box : null;
		if (!dry) return;

		if (Rest.VERIFY == null) {
			fluidHeight.put(fluid, 0.0);
			info.setReturnValue(false);
			return;
		}

		weft$asksTheGame = true;
		boolean expected = updateFluidHeightAndDoFluidPushing(fluid, push);
		weft$asksTheGame = false;
		Rest.VERIFY.compare(false, expected || fluidHeight.getDouble(fluid) != 0.0, () -> this + " touches " + fluid.location());
		info.setReturnValue(expected);
	}

	@WrapMethod(method = "updateFluidOnEyes")
	private void weft$hasDryEyes(Operation<Void> original) {
		if (!weft$knows(Rest.AIR_AT_EYES)) {
			original.call();
			return;
		}

		boolean wasInWater = isEyeInFluid(FluidTags.WATER);

		if (Rest.VERIFY != null) {
			original.call();
			Rest.VERIFY.compare(true, fluidOnEyes.isEmpty() && wasEyeInWater == wasInWater, () -> this + " has its eyes in a fluid");
		} else {
			wasEyeInWater = wasInWater;
			if (!fluidOnEyes.isEmpty()) fluidOnEyes.clear();
		}
	}

	@WrapMethod(method = "isInWall")
	private boolean weft$seesAir(Operation<Boolean> original) {
		if (!Rest.ON || !weft$knows(Rest.AIR_AT_EYES) && !Surroundings.hasAirAtEyes((Entity) (Object) this)) return original.call();

		return Rest.VERIFY != null && Rest.VERIFY.compare(original.call(), false, () -> this + " is inside of a wall");
	}

	@Inject(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
	private void weft$standStill(Vec3 movement, CallbackInfoReturnable<Vec3> info) {
		if (weft$asksTheGame) return;

		Vec3 result = Standing.collide((Entity) (Object) this, movement);
		if (result == null) return;

		if (Rest.VERIFY != null) {
			Vec3 ours = result;
			weft$asksTheGame = true;
			Vec3 expected = collide(movement);
			weft$asksTheGame = false;
			Rest.VERIFY.compare(true, expected.equals(ours), () -> this + " moves by " + expected + ", not by " + ours);
			result = expected;
		}

		info.setReturnValue(result);
	}

	@WrapOperation(method = "checkSupportingBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;findSupportingBlock(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/Optional;"))
	private Optional<BlockPos> weft$readFewerBlocks(Level level, Entity entity, AABB box, Operation<Optional<BlockPos>> original) {
		return SupportingBlock.find(level, entity, box, original);
	}

	@WrapMethod(method = "applyEffectsFromBlocks()V")
	private void weft$feelsNothing(Operation<Void> original) {
		if (weft$rest == null || !isAffectedByBlocks() || !movementThisTick.isEmpty() || !weft$rest.feelsNothing((Entity) (Object) this)) {
			original.call();
			return;
		}

		int fire = isOnFire() ? getRemainingFireTicks() : -getFireImmuneTicks();

		if (Rest.VERIFY != null) {
			int ice = getTicksFrozen();
			Vec3 movement = getDeltaMovement();
			original.call();
			Rest.VERIFY.compare(true, getRemainingFireTicks() == fire && getTicksFrozen() == ice && getDeltaMovement() == movement, () -> this + " feels the blocks around it");
		} else {
			setRemainingFireTicks(fire);
		}
	}

	/** For all others. */
	@WrapMethod(method = "checkInsideBlocks(Ljava/util/List;Lnet/minecraft/world/entity/InsideBlockEffectApplier$StepBasedCollector;)V")
	private void weft$onlyIfSomethingReacts(List<?> steps, InsideBlockEffectApplier.StepBasedCollector effects, Operation<Void> original) {
		boolean calm = Rest.ON && InsideBlocks.isCalm((Entity) (Object) this, steps, this::makeBoundingBox);

		if (!calm) {
			original.call(steps, effects);
		} else if (Rest.VERIFY != null) {
			weft$expectedToBeCalm = true;
			original.call(steps, effects);
			weft$expectedToBeCalm = false;

			// the game does this next anyway
			int fire = getRemainingFireTicks(), ice = getTicksFrozen();
			effects.applyAndClear((Entity) (Object) this);
			Rest.VERIFY.compare(true, fire == getRemainingFireTicks() && ice == getTicksFrozen(), () -> this + " feels the blocks it is inside of");
		}
	}

	/** Every block along the way. */
	@ModifyExpressionValue(method = "method_67632", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState weft$look(BlockState state) {
		if (weft$expectedToBeCalm && InsideBlocks.reacts(state, InsideBlocks.burns((Entity) (Object) this))) Rest.VERIFY.report(() -> this + " is inside of " + state);
		return state;
	}
}
