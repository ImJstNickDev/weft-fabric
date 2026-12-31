/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.inside;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.inside.InsideBlocks;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@Mixin(Entity.class)
abstract class EntityMixin {
	@Shadow
	protected abstract AABB makeBoundingBox(Vec3 position);

	@Shadow
	public abstract int getRemainingFireTicks();

	@Shadow
	public abstract int getTicksFrozen();

	/** Only used in verify mode. */
	@Unique
	private boolean weft$expectedToBeCalm;

	@WrapMethod(method = "checkInsideBlocks(Ljava/util/List;Lnet/minecraft/world/entity/InsideBlockEffectApplier$StepBasedCollector;)V")
	private void weft$onlyIfSomethingReacts(List<?> steps, InsideBlockEffectApplier.StepBasedCollector effects, Operation<Void> original) {
		boolean calm = InsideBlocks.ON && InsideBlocks.isCalm((Entity) (Object) this, steps, this::makeBoundingBox);

		if (!calm) {
			original.call(steps, effects);
		} else if (InsideBlocks.VERIFY != null) {
			weft$expectedToBeCalm = true;
			original.call(steps, effects);
			weft$expectedToBeCalm = false;

			// the game does this next anyway
			int fire = getRemainingFireTicks(), ice = getTicksFrozen();
			effects.applyAndClear((Entity) (Object) this);
			InsideBlocks.VERIFY.compare(true, fire == getRemainingFireTicks() && ice == getTicksFrozen(), () -> this + " feels the blocks it is inside of");
		}
	}

	/** Every block along the way. */
	@ModifyExpressionValue(method = "method_67632", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState weft$look(BlockState state) {
		if (weft$expectedToBeCalm && InsideBlocks.reacts(state, InsideBlocks.burns((Entity) (Object) this))) InsideBlocks.VERIFY.report(() -> this + " is inside of " + state);
		return state;
	}
}
