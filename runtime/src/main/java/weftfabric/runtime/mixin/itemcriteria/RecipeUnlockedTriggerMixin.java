/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.itemcriteria;

import java.util.Collection;
import java.util.List;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.itemcriteria.KeyedListeners;

import net.minecraft.advancements.critereon.RecipeUnlockedTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;

@Mixin(RecipeUnlockedTrigger.class)
abstract class RecipeUnlockedTriggerMixin implements KeyedListeners.Keyed<RecipeUnlockedTrigger.TriggerInstance> {
	@Override
	public Collection<?> weft$keysOf(RecipeUnlockedTrigger.TriggerInstance criterion) {
		return List.of(criterion.recipe());
	}

	@WrapMethod(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/crafting/RecipeHolder;)V")
	private void weft$aboutRecipe(ServerPlayer player, RecipeHolder<?> recipe, Operation<Void> original) {
		if (KeyedListeners.ON) {
			KeyedListeners.about(recipe.id(), player.getAdvancements(), () -> original.call(player, recipe));
		} else {
			original.call(player, recipe);
		}
	}
}
