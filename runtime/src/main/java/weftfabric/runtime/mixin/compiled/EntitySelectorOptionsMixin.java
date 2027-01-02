/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.compiled;

import java.util.function.Predicate;

import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import weftfabric.runtime.compiled.CompiledFunctions;
import weftfabric.runtime.compiled.SelectorPredicate;

import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

@Mixin(EntitySelectorOptions.class)
abstract class EntitySelectorOptionsMixin {
	/** The option {@code predicate=}, a lambda of bootStrap. */
	@ModifyArg(
			method = "method_22824",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/arguments/selector/EntitySelectorParser;addPredicate(Ljava/util/function/Predicate;)V")
	)
	private static Predicate<Entity> weft$askDirectly(Predicate<Entity> original, @Local ResourceKey<LootItemCondition> name, @Local boolean inverted) {
		return CompiledFunctions.ON ? new SelectorPredicate(original, name, inverted) : original;
	}
}
