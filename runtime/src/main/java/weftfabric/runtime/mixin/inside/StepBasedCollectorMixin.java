/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.inside;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.inside.InsideBlocks;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.InsideBlockEffectType;

/** The end of a step goes through six lists even if nothing was put into them. */
@Mixin(InsideBlockEffectApplier.StepBasedCollector.class)
abstract class StepBasedCollectorMixin {
	@Shadow
	@Final
	private Set<InsideBlockEffectType> effectsInStep;

	@Shadow
	@Final
	private Map<InsideBlockEffectType, List<Consumer<Entity>>> beforeEffectsInStep;

	@Shadow
	@Final
	private Map<InsideBlockEffectType, List<Consumer<Entity>>> afterEffectsInStep;

	@Unique
	private boolean weft$filled;

	@Inject(method = "apply", at = @At("HEAD"))
	private void weft$noteEffect(InsideBlockEffectType type, CallbackInfo info) {
		weft$filled = true;
	}

	@Inject(method = {"runBefore", "runAfter"}, at = @At("HEAD"))
	private void weft$noteAction(InsideBlockEffectType type, Consumer<Entity> action, CallbackInfo info) {
		weft$filled = true;
	}

	@WrapMethod(method = "flushStep")
	private void weft$flushIfFilled(Operation<Void> original) {
		if (InsideBlocks.VERIFY != null) {
			boolean filled = !effectsInStep.isEmpty() || Stream.of(beforeEffectsInStep, afterEffectsInStep).flatMap(lists -> lists.values().stream()).anyMatch(list -> !list.isEmpty());
			InsideBlocks.VERIFY.compare(filled, weft$filled, () -> "effects of the blocks an entity is inside of");
		} else if (InsideBlocks.ON && !weft$filled) {
			return;
		}

		weft$filled = false;
		original.call();
	}
}
