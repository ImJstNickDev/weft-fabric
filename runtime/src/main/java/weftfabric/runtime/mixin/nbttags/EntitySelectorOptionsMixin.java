/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nbttags;

import java.util.function.Predicate;

import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import weftfabric.runtime.nbttags.KnownPattern;

import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

@Mixin(EntitySelectorOptions.class)
abstract class EntitySelectorOptionsMixin {
	/** The option {@code nbt=}, a lambda of bootStrap. */
	@ModifyArg(
			method = "method_9966",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/arguments/selector/EntitySelectorParser;addPredicate(Ljava/util/function/Predicate;)V")
	)
	private static Predicate<Entity> weft$answerDirectly(Predicate<Entity> original, @Local CompoundTag pattern, @Local boolean inverted) {
		KnownPattern known = KnownPattern.of(pattern);
		if (known == null) return original;

		return entity -> known.matches(entity, () -> original.test(entity) != inverted) != inverted;
	}
}
