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

import net.minecraft.advancements.critereon.RecipeCraftedTrigger;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

@Mixin(RecipeCraftedTrigger.class)
abstract class RecipeCraftedTriggerMixin implements KeyedListeners.Keyed<RecipeCraftedTrigger.TriggerInstance> {
	@Override
	public Collection<?> weft$keysOf(RecipeCraftedTrigger.TriggerInstance criterion) {
		return List.of(criterion.recipeId());
	}

	@WrapMethod(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/resources/ResourceKey;Ljava/util/List;)V")
	private void weft$aboutRecipe(ServerPlayer player, ResourceKey<Recipe<?>> recipe, List<ItemStack> used, Operation<Void> original) {
		if (KeyedListeners.ON) {
			KeyedListeners.about(recipe, player.getAdvancements(), () -> original.call(player, recipe, used));
		} else {
			original.call(player, recipe, used);
		}
	}
}
