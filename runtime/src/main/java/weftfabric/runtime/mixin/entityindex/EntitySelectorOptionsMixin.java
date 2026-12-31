/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.entityindex;

import java.util.function.Predicate;

import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import weftfabric.runtime.entityindex.EntityIndex;
import weftfabric.runtime.entityindex.Wanted;

import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/** The options are lambdas of bootStrap. Two of them become conditions the index can read. */
@Mixin(value = EntitySelectorOptions.class, priority = 1100)
abstract class EntitySelectorOptionsMixin {
	private static final String ADD = "Lnet/minecraft/commands/arguments/selector/EntitySelectorParser;addPredicate(Ljava/util/function/Predicate;)V";

	/** The option {@code tag=}. */
	@ModifyArg(method = "method_9968", at = @At(value = "INVOKE", target = ADD))
	private static Predicate<Entity> weft$tag(Predicate<Entity> original, @Local boolean inverted, @Local String tag) {
		return EntityIndex.ON ? new Wanted.TagCondition(tag, inverted) : original;
	}

	/** The option {@code type=#}. */
	@ModifyArg(method = "method_9973", at = @At(value = "INVOKE", target = ADD, ordinal = 0))
	private static Predicate<Entity> weft$group(Predicate<Entity> original, @Local boolean inverted, @Local TagKey<EntityType<?>> group) {
		return EntityIndex.ON ? new Wanted.GroupCondition(group, inverted) : original;
	}

	/** The options {@code nbt=} and {@code predicate=}. */
	@ModifyArg(method = {"method_9966", "method_22824"}, at = @At(value = "INVOKE", target = ADD))
	private static Predicate<Entity> weft$unknown(Predicate<Entity> original) {
		return EntityIndex.ON ? new Wanted.Unknown(original) : original;
	}
}
